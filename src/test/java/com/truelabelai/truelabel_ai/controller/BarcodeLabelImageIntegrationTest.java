package com.truelabelai.truelabel_ai.controller;

import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.service.BarcodeLookupService;
import com.truelabelai.truelabel_ai.util.ContentHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BarcodeLabelImageIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserScanRepository userScanRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private GeminiApiClient geminiApiClient;

    @MockitoBean
    private BarcodeLookupService barcodeLookupService;

    private User testUser;

    private String generateValidBarcode() {
        long base = ThreadLocalRandom.current().nextLong(10000000000L, 99999999999L);
        String s = String.valueOf(base);
        int sum = 0;
        int weight = 3;
        for (int i = s.length() - 1; i >= 0; i--) {
            sum += (s.charAt(i) - '0') * weight;
            weight = (weight == 3) ? 1 : 3;
        }
        int checkDigit = (10 - (sum % 10)) % 10;
        return s + checkDigit;
    }

    private String createOcrJson(String productName) {
        return """
                {
                  "productName": "%s",
                  "ingredients": [
                    {
                      "name": "Oat Flakes",
                      "percentage": 60.0
                    },
                    {
                      "name": "Chia Seeds",
                      "percentage": 10.0
                    }
                  ],
                  "claims": [],
                  "composition": {
                    "energyKcal": 380.0,
                    "proteinG": 14.0,
                    "fatG": 10.0,
                    "saturatedFatG": 1.5,
                    "carbohydratesG": 55.0,
                    "sugarsG": 8.0,
                    "fiberG": 9.0,
                    "sodiumMg": 60.0
                  }
                }
                """.formatted(productName);
    }

    @BeforeEach
    void setUp() {
        userScanRepository.deleteAll();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testUser = userRepository.save(User.builder()
                .email("barcode_user_" + suffix + "@example.com")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .displayName("Barcode User")
                .role(Role.USER)
                .build());
    }

    @Test
    @DisplayName("1. Error contract: Barcode not found in OFF returns HTTP 404 with BARCODE_NOT_FOUND and UPLOAD_LABEL_IMAGE")
    void testBarcodeNotFoundContract() throws Exception {
        String testBarcode = generateValidBarcode();
        when(barcodeLookupService.lookup(testBarcode)).thenReturn(Optional.empty());

        var auth = jwt().jwt(j -> j.subject(testUser.getId().toString()));

        mockMvc.perform(post("/api/v1/products/barcode/" + testBarcode).with(auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.errorCode").value("BARCODE_NOT_FOUND"))
                .andExpect(jsonPath("$.suggestedAction").value("UPLOAD_LABEL_IMAGE"))
                .andExpect(jsonPath("$.message").value("Barcode not found in Open Food Facts"))
                .andExpect(jsonPath("$.path").value("/api/v1/products/barcode/" + testBarcode));
    }

    @Test
    @DisplayName("2. Label image creating new product when barcode does not exist: returns 201 with inputType=IMAGE and barcode set")
    void testBarcodeLabelImageCreatingNew() throws Exception {
        String testBarcode = generateValidBarcode();
        String prodName = "Granola " + UUID.randomUUID();

        when(geminiApiClient.generateContentWithVision(anyString(), anyString(), any()))
                .thenReturn(createOcrJson(prodName));

        MockMultipartFile image = new MockMultipartFile(
                "image", "label.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1}
        );

        var auth = jwt().jwt(j -> j.subject(testUser.getId().toString()));

        mockMvc.perform(multipart("/api/v1/products/barcode/" + testBarcode + "/label-image")
                        .file(image)
                        .with(auth))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.productName").value(prodName))
                .andExpect(jsonPath("$.barcode").value(testBarcode))
                .andExpect(jsonPath("$.inputType").value("IMAGE"))
                .andExpect(jsonPath("$.dataCompleteness.status").value("COMPLETE"))
                .andExpect(jsonPath("$.dataCompleteness.missingFields", hasSize(0)));

        // Verify scan history was recorded
        assertEquals(1, userScanRepository.count());
    }

    @Test
    @DisplayName("3. Attaching barcode to existing product without barcode when content hash matches")
    void testAttachingBarcodeToExistingHashMatch() throws Exception {
        String testBarcode = generateValidBarcode();
        String prodName = "Unique Hash Product " + UUID.randomUUID();

        List<Ingredient> ingredients = List.of(
                Ingredient.builder().name("Oat Flakes").percentage(60.0).orderIndex(1).build(),
                Ingredient.builder().name("Chia Seeds").percentage(10.0).orderIndex(2).build()
        );
        Composition comp = Composition.builder()
                .energyKcal(380.0)
                .proteinG(14.0)
                .totalFatG(10.0)
                .carbohydratesG(55.0)
                .totalSugarG(8.0)
                .fibreG(9.0)
                .sodiumMg(60.0)
                .build();

        String hash = ContentHasher.hash(prodName, ingredients, comp);

        // Pre-existing product scanned from image WITHOUT barcode
        Product existingNoBarcode = productRepository.save(Product.builder()
                .productName(prodName)
                .inputType(InputType.IMAGE)
                .barcode(null)
                .contentHash(hash)
                .ingredients(new ArrayList<>(ingredients))
                .composition(comp)
                .createdAt(LocalDateTime.now())
                .build());

        when(geminiApiClient.generateContentWithVision(anyString(), anyString(), any()))
                .thenReturn(createOcrJson(prodName));

        MockMultipartFile image = new MockMultipartFile(
                "image", "label.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1}
        );

        var auth = jwt().jwt(j -> j.subject(testUser.getId().toString()));

        // Upload label image for barcode -> should attach barcode to existing product
        mockMvc.perform(multipart("/api/v1/products/barcode/" + testBarcode + "/label-image")
                        .file(image)
                        .with(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existingNoBarcode.getId()))
                .andExpect(jsonPath("$.productName").value(prodName))
                .andExpect(jsonPath("$.barcode").value(testBarcode))
                .andExpect(jsonPath("$.inputType").value("IMAGE"));

        // Verify database updated in-place without duplicate
        Product reloaded = productRepository.findById(existingNoBarcode.getId()).orElseThrow();
        assertEquals(testBarcode, reloaded.getBarcode());
    }

    @Test
    @DisplayName("4. Merging into a PARTIAL product without overwriting existing non-null fields")
    void testMergingIntoPartialProductWithoutOverwriting() throws Exception {
        String testBarcode = generateValidBarcode();
        String originalName = "Authentic OFF Brand " + UUID.randomUUID();

        // Existing PARTIAL product from OFF with barcode, but missing ingredients and energyKcal
        Composition initialComp = Composition.builder()
                .proteinG(7.5) // Original value that must NOT be overwritten
                .energyKcal(null) // Missing value to be filled
                .build();

        Product partialProduct = productRepository.save(Product.builder()
                .productName(originalName) // Original name that must NOT be overwritten
                .barcode(testBarcode)
                .inputType(InputType.BARCODE)
                .ingredients(new ArrayList<>()) // Missing ingredients
                .claims(new ArrayList<>())
                .composition(initialComp)
                .createdAt(LocalDateTime.now())
                .build());

        when(geminiApiClient.generateContentWithVision(anyString(), anyString(), any()))
                .thenReturn(createOcrJson("Extracted Name That Should Not Overwrite"));

        MockMultipartFile image = new MockMultipartFile(
                "image", "label.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1}
        );

        var auth = jwt().jwt(j -> j.subject(testUser.getId().toString()));

        mockMvc.perform(multipart("/api/v1/products/barcode/" + testBarcode + "/label-image")
                        .file(image)
                        .with(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(partialProduct.getId()))
                .andExpect(jsonPath("$.productName").value(originalName)) // preserved!
                .andExpect(jsonPath("$.composition.proteinG").value(7.5)) // preserved!
                .andExpect(jsonPath("$.composition.energyKcal").value(380.0)) // filled!
                .andExpect(jsonPath("$.ingredients", hasSize(2))) // filled!
                .andExpect(jsonPath("$.dataCompleteness.status").value("COMPLETE"));
    }

    @Test
    @DisplayName("5. Trimming: Barcode is trimmed before lookup, storage, and findByBarcode")
    void testBarcodeTrimming() throws Exception {
        String testBarcode = generateValidBarcode();
        String paddedBarcode = "  " + testBarcode + "  ";

        Product product = Product.builder()
                .productName("Trimmed Product " + UUID.randomUUID())
                .barcode(testBarcode)
                .inputType(InputType.BARCODE)
                .ingredients(List.of(Ingredient.builder().name("Wheat").build()))
                .composition(Composition.builder().energyKcal(200.0).build())
                .build();

        when(barcodeLookupService.lookup(testBarcode)).thenReturn(Optional.of(product));

        var auth = jwt().jwt(j -> j.subject(testUser.getId().toString()));

        // POST /products/barcode with whitespace around barcode
        mockMvc.perform(post("/api/v1/products/barcode/" + paddedBarcode).with(auth))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.barcode").value(testBarcode));

        // Subsequent find with padding finds the existing product without failing
        mockMvc.perform(post("/api/v1/products/barcode/" + paddedBarcode).with(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.barcode").value(testBarcode));
    }
}
