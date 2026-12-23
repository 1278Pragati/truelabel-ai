package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.dto.response.AuthResponse;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.service.BarcodeLookupService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductLifecycleE2EIT extends BaseIT {

    @MockitoBean
    private BarcodeLookupService barcodeLookupService;

    private static final String SAMPLE_OCR_JSON = """
            {
              "productName": "Organic Rolled Oats",
              "category": "breakfast cereal",
              "ingredients": [
                {
                  "name": "Whole Grain Oats",
                  "quantity": "100%",
                  "percentage": 100.0
                }
              ],
              "claims": [
                {
                  "text": "High in Fibre",
                  "category": "FIBRE"
                }
              ],
              "mayContain": [
                "peanuts"
              ],
              "composition": {
                "servingSize": "40g",
                "servingsPerPackage": 10.0,
                "energyKcal": 150.0,
                "proteinG": 5.0,
                "carbohydratesG": 27.0,
                "totalSugarG": 1.0,
                "addedSugarG": 0.0,
                "totalFatG": 3.0,
                "saturatedFatG": 0.5,
                "transFatG": 0.0,
                "fibreG": 4.0,
                "sodiumMg": 2.0
              }
            }
            """;

    @Test
    @DisplayName("Scenario 1: register -> login -> upload image -> repeat upload returns same product -> scan history has 2 entries")
    void testScenario1_RegisterLoginImageUploadDeduplicationScanHistory() throws Exception {
        // 1. Register User
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setEmail("scenario1@truelabel.ai");
        registerReq.setPassword("Password123!");
        registerReq.setDisplayName("Scenario One User");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email", equalTo("scenario1@truelabel.ai")))
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // 2. Login User
        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail("scenario1@truelabel.ai");
        loginReq.setPassword("Password123!");

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        AuthResponse authResponse = objectMapper.readValue(
                loginResult.getResponse().getContentAsString(),
                AuthResponse.class
        );
        String token = authResponse.getAccessToken();

        // 3. Upload Image (First time -> 201 Created)
        when(geminiApiClient.generateContentWithVision(any(), any(), any()))
                .thenReturn(SAMPLE_OCR_JSON);

        MockMultipartFile imageFile = new MockMultipartFile(
                "image",
                "oats-front.jpg",
                "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1}
        );

        MvcResult uploadResult1 = mockMvc.perform(multipart("/api/v1/products/upload-image")
                        .file(imageFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productName", equalTo("Organic Rolled Oats")))
                .andExpect(jsonPath("$.category", equalTo("breakfast cereal")))
                .andReturn();

        Long productId = objectMapper.readTree(uploadResult1.getResponse().getContentAsString())
                .get("id").asLong();

        // 4. Repeat Upload Image (Deduplicated -> 200 OK with same ID)
        mockMvc.perform(multipart("/api/v1/products/upload-image")
                        .file(imageFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", equalTo(productId.intValue())))
                .andExpect(jsonPath("$.productName", equalTo("Organic Rolled Oats")));

        // 5. Scan History has 2 entries for this user
        mockMvc.perform(get("/api/v1/users/me/scans")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", equalTo(2)))
                .andExpect(jsonPath("$.content[0].productId", equalTo(productId.intValue())))
                .andExpect(jsonPath("$.content[1].productId", equalTo(productId.intValue())));
    }

    @Test
    @DisplayName("Scenario 2: barcode not found -> BARCODE_NOT_FOUND -> label-image upload attaches the barcode")
    void testScenario2_BarcodeNotFoundAndLabelImageUploadAttachesBarcode() throws Exception {
        String testBarcode = "737628064502";
        String token = createUserToken();

        // Mock Open Food Facts: barcode not found
        when(barcodeLookupService.lookup(testBarcode)).thenReturn(Optional.empty());

        // 1. Barcode lookup returns 404 with BARCODE_NOT_FOUND error code and suggestedAction
        mockMvc.perform(post("/api/v1/products/barcode/" + testBarcode)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode", equalTo("BARCODE_NOT_FOUND")))
                .andExpect(jsonPath("$.suggestedAction", equalTo("UPLOAD_LABEL_IMAGE")));

        // 2. Upload label image for that barcode attaches the barcode and creates product
        when(geminiApiClient.generateContentWithVision(any(), any(), any()))
                .thenReturn(SAMPLE_OCR_JSON);

        MockMultipartFile imageFile = new MockMultipartFile(
                "image",
                "label-front.jpg",
                "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1}
        );

        mockMvc.perform(multipart("/api/v1/products/barcode/" + testBarcode + "/label-image")
                        .file(imageFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.barcode", equalTo(testBarcode)))
                .andExpect(jsonPath("$.productName", equalTo("Organic Rolled Oats")))
                .andExpect(jsonPath("$.inputType", equalTo(InputType.IMAGE.name())));

        // 3. Subsequent check confirms product exists with barcode attached
        assertThat(productRepository.findByBarcode(testBarcode)).isPresent();
    }
}
