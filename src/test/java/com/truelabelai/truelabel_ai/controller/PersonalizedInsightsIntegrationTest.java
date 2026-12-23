package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.*;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PersonalizedInsightsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProfileRepository userProfileRepository;

    @Autowired
    private com.truelabelai.truelabel_ai.repository.AiReportRepository aiReportRepository;

    @Autowired
    private com.truelabelai.truelabel_ai.repository.UserScanRepository userScanRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GeminiApiClient geminiApiClient;

    private User user1;
    private User user2;
    private Product peanutGranola;

    @BeforeEach
    void setUp() {
        userProfileRepository.deleteAll();
        userScanRepository.deleteAll();
        aiReportRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();

        user1 = userRepository.save(User.builder()
                .email("user1_" + UUID.randomUUID() + "@example.com")
                .passwordHash("$2a$10$hashedpassword")
                .displayName("Alice")
                .role(Role.USER)
                .build());

        user2 = userRepository.save(User.builder()
                .email("user2_" + UUID.randomUUID() + "@example.com")
                .passwordHash("$2a$10$hashedpassword")
                .displayName("Bob")
                .role(Role.USER)
                .build());

        peanutGranola = productRepository.save(Product.builder()
                .productName("Crunchy Peanut Granola")
                .inputType(InputType.BARCODE)
                .barcode("888888" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(
                        Ingredient.builder().name("Rolled Oats").build(),
                        Ingredient.builder().name("Roasted Peanuts").build()
                ))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .energyKcal(220.0)
                        .proteinG(8.0)
                        .totalSugarG(6.0)
                        .saturatedFatG(1.2)
                        .sodiumMg(80.0)
                        .build())
                .build());
    }

    @Test
    @DisplayName("GET /api/v1/users/me/profile returns defaults when no profile exists")
    void testGetProfileDefaults() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        mockMvc.perform(get("/api/v1/users/me/profile").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allergens", hasSize(0)))
                .andExpect(jsonPath("$.dietPreference").value("NONE"))
                .andExpect(jsonPath("$.conditions", hasSize(0)))
                .andExpect(jsonPath("$.maxSugarGPer100g").doesNotExist())
                .andExpect(jsonPath("$.maxSodiumMgPer100g").doesNotExist())
                .andExpect(jsonPath("$.maxSatFatGPer100g").doesNotExist())
                .andExpect(jsonPath("$.updatedAt").doesNotExist());

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("PUT /api/v1/users/me/profile updates and persists user profile")
    void testUpdateProfileSuccess() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest request = UserProfileRequest.builder()
                .allergens(List.of("Peanuts", "Gluten"))
                .dietPreference(DietPreference.VEGETARIAN)
                .conditions(List.of(HealthCondition.DIABETES))
                .maxSugarGPer100g(10.0)
                .maxSodiumMgPer100g(400.0)
                .maxSatFatGPer100g(3.0)
                .build();

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allergens", containsInAnyOrder("Peanuts", "Gluten")))
                .andExpect(jsonPath("$.dietPreference").value("VEGETARIAN"))
                .andExpect(jsonPath("$.conditions", contains("DIABETES")))
                .andExpect(jsonPath("$.maxSugarGPer100g").value(10.0))
                .andExpect(jsonPath("$.maxSodiumMgPer100g").value(400.0))
                .andExpect(jsonPath("$.maxSatFatGPer100g").value(3.0))
                .andExpect(jsonPath("$.updatedAt").exists());

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("PUT /api/v1/users/me/profile returns 400 when allergen category is unknown")
    void testUpdateProfileRejectsUnknownAllergen() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest request = UserProfileRequest.builder()
                .allergens(List.of("NonExistentAllergen"))
                .build();

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unknown allergen category")));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("User Isolation: User B cannot see User A's profile")
    void testUserIsolationProfile() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));
        var user2Jwt = jwt().jwt(j -> j.subject(user2.getId().toString()));

        UserProfileRequest request = UserProfileRequest.builder()
                .allergens(List.of("Peanuts"))
                .dietPreference(DietPreference.VEGAN)
                .build();

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        // User 2 queries profile -> sees defaults (no Peanuts, diet NONE)
        mockMvc.perform(get("/api/v1/users/me/profile").with(user2Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allergens", hasSize(0)))
                .andExpect(jsonPath("$.dietPreference").value("NONE"));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Personalized insights differ between users based on profile isolation")
    void testPersonalizedInsightsUserIsolation() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));
        var user2Jwt = jwt().jwt(j -> j.subject(user2.getId().toString()));

        // User 1 has Peanut allergy -> should get AVOID on Peanut Granola
        UserProfileRequest reqUser1 = UserProfileRequest.builder()
                .allergens(List.of("Peanuts"))
                .build();
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqUser1)))
                .andExpect(status().isOk());

        // User 1 gets AVOID
        mockMvc.perform(get("/api/v1/products/" + peanutGranola.getId() + "/personalized-insights")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("AVOID"))
                .andExpect(jsonPath("$.matchedAllergens", contains("Peanuts")))
                .andExpect(jsonPath("$.reasons[0].type").value("ALLERGEN"))
                .andExpect(jsonPath("$.reasons[0].severity").value("AVOID"))
                .andExpect(jsonPath("$.reasons[0].message").value(containsString("actual: present in ingredients")))
                .andExpect(jsonPath("$.disclaimer").value("Informational only, not medical advice."));

        // User 2 (no profile saved / defaults) gets SAFE on the same product
        mockMvc.perform(get("/api/v1/products/" + peanutGranola.getId() + "/personalized-insights")
                        .with(user2Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("SAFE"))
                .andExpect(jsonPath("$.matchedAllergens", hasSize(0)))
                .andExpect(jsonPath("$.reasons", hasSize(0)));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Personalized insights returns 404 when product ID is unknown")
    void testPersonalizedInsightsNotFound() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        mockMvc.perform(get("/api/v1/products/9999999/personalized-insights").with(user1Jwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("9999999")));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Bug A IT: Allergic user on product with no ingredients gets DATA_GAP and CAUTION")
    void testAllergicUserWithNoIngredientsReturnsDataGapCaution() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest reqUser1 = UserProfileRequest.builder()
                .allergens(List.of("Peanuts"))
                .build();
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqUser1)))
                .andExpect(status().isOk());

        Product mysteryProduct = productRepository.save(Product.builder()
                .productName("Mystery Nutrition Drink")
                .inputType(InputType.BARCODE)
                .barcode("9999" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of())
                .composition(Composition.builder()
                        .servingSize("100ml")
                        .energyKcal(50.0)
                        .totalSugarG(4.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + mysteryProduct.getId() + "/personalized-insights")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("CAUTION"))
                .andExpect(jsonPath("$.confidence").value("LOW"))
                .andExpect(jsonPath("$.dataGaps", hasItem(containsString("ingredient"))))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].severity", hasItem("CAUTION")))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].message", hasItem(containsString("ingredient"))));
    }

    @Test
    @DisplayName("Bug B IT: Diabetic user on product with null sugar gets DATA_GAP and CAUTION")
    void testDiabeticUserWithNullSugarReturnsDataGapCaution() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest reqUser1 = UserProfileRequest.builder()
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqUser1)))
                .andExpect(status().isOk());

        Product barWithoutSugar = productRepository.save(Product.builder()
                .productName("Protein Bar No Sugar Data")
                .inputType(InputType.BARCODE)
                .barcode("9998" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(Ingredient.builder().name("Whey protein").build()))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .energyKcal(200.0)
                        .proteinG(20.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + barWithoutSugar.getId() + "/personalized-insights")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("CAUTION"))
                .andExpect(jsonPath("$.confidence").value("MEDIUM"))
                .andExpect(jsonPath("$.dataGaps", hasItem(containsString("Sugar"))))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].severity", hasItem("CAUTION")))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].message", hasItem(containsString("Sugar"))));
    }

    @Test
    @DisplayName("Bug B IT: Hypertension user on product with null sodium gets DATA_GAP and CAUTION")
    void testHypertensionUserWithNullSodiumReturnsDataGapCaution() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest reqUser1 = UserProfileRequest.builder()
                .conditions(List.of(HealthCondition.HYPERTENSION))
                .build();
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqUser1)))
                .andExpect(status().isOk());

        Product crispsWithoutSodium = productRepository.save(Product.builder()
                .productName("Crisps Without Sodium Data")
                .inputType(InputType.BARCODE)
                .barcode("9997" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(Ingredient.builder().name("Potatoes").build()))
                .composition(Composition.builder()
                        .servingSize("30g")
                        .energyKcal(150.0)
                        .totalFatG(10.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + crispsWithoutSodium.getId() + "/personalized-insights")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("CAUTION"))
                .andExpect(jsonPath("$.confidence").value("MEDIUM"))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].severity", hasItem("CAUTION")))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].message", hasItem(containsString("Sodium"))));
    }

    @Test
    @DisplayName("Bug C IT: Custom threshold user on product with null nutrient gets DATA_GAP and CAUTION")
    void testCustomThresholdWithNullNutrientReturnsDataGapCaution() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest reqUser1 = UserProfileRequest.builder()
                .maxSugarGPer100g(5.0)
                .build();
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqUser1)))
                .andExpect(status().isOk());

        Product productWithoutSugar = productRepository.save(Product.builder()
                .productName("Juice Without Sugar Data")
                .inputType(InputType.BARCODE)
                .barcode("9996" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(Ingredient.builder().name("Water").build()))
                .composition(Composition.builder()
                        .servingSize("200ml")
                        .energyKcal(80.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + productWithoutSugar.getId() + "/personalized-insights")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("CAUTION"))
                .andExpect(jsonPath("$.confidence").value("MEDIUM"))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].severity", hasItem("CAUTION")))
                .andExpect(jsonPath("$.reasons[?(@.type == 'DATA_GAP')].message", hasItem(containsString("Sugar"))));
    }

    @Test
    @DisplayName("IT: Fully known safe product returns SAFE and HIGH confidence")
    void testFullyKnownSafeProductIT() throws Exception {
        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        UserProfileRequest reqUser1 = UserProfileRequest.builder()
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(user1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqUser1)))
                .andExpect(status().isOk());

        Product completeProduct = productRepository.save(Product.builder()
                .productName("Complete Healthy Oats")
                .inputType(InputType.BARCODE)
                .barcode("9995" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(Ingredient.builder().name("Rolled Oats").build()))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(370.0)
                        .proteinG(12.0)
                        .carbohydratesG(65.0)
                        .totalSugarG(1.0)
                        .totalFatG(6.0)
                        .saturatedFatG(1.0)
                        .sodiumMg(10.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + completeProduct.getId() + "/personalized-insights")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("SAFE"))
                .andExpect(jsonPath("$.confidence").value("HIGH"))
                .andExpect(jsonPath("$.dataGaps").isEmpty());
    }
}
