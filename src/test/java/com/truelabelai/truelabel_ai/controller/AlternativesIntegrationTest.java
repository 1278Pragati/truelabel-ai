package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.AlternativeSource;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AlternativesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProfileRepository userProfileRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

    @Autowired
    private UserScanRepository userScanRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GeminiApiClient geminiApiClient;

    private User user;

    @BeforeEach
    void setUp() {
        userProfileRepository.deleteAll();
        userScanRepository.deleteAll();
        aiReportRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();

        user = userRepository.save(User.builder()
                .email("testuser_" + UUID.randomUUID() + "@example.com")
                .passwordHash("$2a$10$hashedpassword")
                .displayName("Tester")
                .role(Role.USER)
                .build());
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives without auth returns 401")
    void testGetAlternativesUnauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/products/1/alternatives"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives with limit < 1 or > 10 returns 400")
    void testGetAlternativesInvalidLimitsReturns400() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        mockMvc.perform(get("/api/v1/products/1/alternatives?limit=0").with(userJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Limit must be between 1 and 10"));

        mockMvc.perform(get("/api/v1/products/1/alternatives?limit=11").with(userJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Limit must be between 1 and 10"));
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives with non-existent product returns 404")
    void testGetAlternativesProductNotFoundReturns404() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        mockMvc.perform(get("/api/v1/products/99999/alternatives").with(userJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives when product has no category returns 200 with empty list and message")
    void testGetAlternativesNoCategoryReturns200WithEmptyList() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        Product product = productRepository.save(Product.builder()
                .productName("Generic Biscuit")
                .inputType(InputType.IMAGE)
                .category(null)
                .composition(Composition.builder()
                        .servingSize("30g")
                        .energyKcal(150.0)
                        .totalSugarG(10.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + product.getId() + "/alternatives").with(userJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalProductId").value(product.getId()))
                .andExpect(jsonPath("$.alternatives", hasSize(0)))
                .andExpect(jsonPath("$.message").value("Product has no category assigned. Cannot suggest alternatives."));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives finds healthier local catalog alternatives and never calls Gemini")
    void testGetAlternativesSuccessFlow() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        // Original Product: High Sugar Instant Noodles (approx score: 70 - 15 sugar - 12 satFat - 12 sodium = 31)
        Product original = productRepository.save(Product.builder()
                .productName("Super Spicy Fried Noodles")
                .inputType(InputType.IMAGE)
                .category("instant noodles")
                .ingredients(List.of(
                        Ingredient.builder().name("Wheat Flour").orderIndex(1).build(),
                        Ingredient.builder().name("Palm Oil").orderIndex(2).build(),
                        Ingredient.builder().name("Sugar").orderIndex(3).build()
                ))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(460.0)
                        .proteinG(7.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(25.0) // high sugar > 22.5
                        .totalFatG(20.0)
                        .saturatedFatG(8.0) // high sat fat > 5
                        .sodiumMg(900.0) // high sodium > 600
                        .fibreG(1.0)
                        .build())
                .build());

        // Healthier Candidate: Whole Wheat Millet Noodles in same category
        // Baseline 70 - 0 sugar - 0 sat fat - 4 sodium + 8 fibre + 8 protein = 82
        Product healthier = productRepository.save(Product.builder()
                .productName("Whole Grain Millet Noodles")
                .inputType(InputType.IMAGE)
                .category("instant noodles")
                .ingredients(List.of(
                        Ingredient.builder().name("Millet Flour").orderIndex(1).build(),
                        Ingredient.builder().name("Wheat Flour").orderIndex(2).build()
                ))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(320.0)
                        .proteinG(13.0) // high protein bonus (+8)
                        .carbohydratesG(55.0)
                        .totalSugarG(1.5) // low sugar (0 penalty)
                        .totalFatG(3.0)
                        .saturatedFatG(0.5) // low sat fat (0 penalty)
                        .sodiumMg(250.0) // moderate sodium (-4)
                        .fibreG(7.0) // high fibre bonus (+8)
                        .build())
                .build());

        // Different category: healthy rolled oats (should NOT be returned)
        productRepository.save(Product.builder()
                .productName("Rolled Oats")
                .inputType(InputType.IMAGE)
                .category("breakfast cereals")
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(350.0)
                        .proteinG(12.0)
                        .fibreG(10.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + original.getId() + "/alternatives?limit=1").with(userJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalProductId").value(original.getId()))
                .andExpect(jsonPath("$.category").value("instant noodles"))
                .andExpect(jsonPath("$.originalNutritionScore").isNumber())
                .andExpect(jsonPath("$.alternatives", hasSize(1)))
                .andExpect(jsonPath("$.alternatives[0].id").value(healthier.getId()))
                .andExpect(jsonPath("$.alternatives[0].productName").value("Whole Grain Millet Noodles"))
                .andExpect(jsonPath("$.alternatives[0].source").value("LOCAL_CATALOG"))
                .andExpect(jsonPath("$.alternatives[0].nutritionScore").isNumber())
                .andExpect(jsonPath("$.alternatives[0].scoreDifference", greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.alternatives[0].reasons", hasItem(containsString("less sugar"))))
                .andExpect(jsonPath("$.alternatives[0].reasons", hasItem(containsString("more fibre"))));

        // Gemini Vision AI must NOT be invoked at all
        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Alternatives filters out candidates that conflict with user allergen profile and increments filteredOutCount")
    void testAlternativesFiltersCandidateWhenVerdictIsAvoidForAllergen() throws Exception {
        // Configure user with Peanuts allergy
        userProfileRepository.save(com.truelabelai.truelabel_ai.entity.UserProfile.builder()
                .userId(user.getId())
                .user(user)
                .allergens(List.of("Peanuts"))
                .build());

        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        // Original Product: High Sugar Hazelnut Spread (low score)
        Product original = productRepository.save(Product.builder()
                .productName("Sugary Hazelnut Spread")
                .inputType(InputType.IMAGE)
                .category("nut spreads")
                .ingredients(List.of(
                        Ingredient.builder().name("Sugar").orderIndex(1).build(),
                        Ingredient.builder().name("Palm Oil").orderIndex(2).build()
                ))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(540.0)
                        .proteinG(5.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(55.0)
                        .totalFatG(30.0)
                        .saturatedFatG(10.0)
                        .sodiumMg(200.0)
                        .build())
                .build());

        // Better Candidate: High score but contains PEANUTS -> Verdict AVOID for this user
        Product peanutButter = productRepository.save(Product.builder()
                .productName("Organic Roasted Peanut Butter")
                .inputType(InputType.IMAGE)
                .category("nut spreads")
                .ingredients(List.of(
                        Ingredient.builder().name("Roasted Peanuts").orderIndex(1).build(),
                        Ingredient.builder().name("Sea Salt").orderIndex(2).build()
                ))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(580.0)
                        .proteinG(25.0)
                        .carbohydratesG(20.0)
                        .totalSugarG(3.0)
                        .totalFatG(50.0)
                        .saturatedFatG(7.0)
                        .sodiumMg(150.0)
                        .fibreG(8.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + original.getId() + "/alternatives").with(userJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalProductId").value(original.getId()))
                .andExpect(jsonPath("$.alternatives", hasSize(0)))
                .andExpect(jsonPath("$.filteredOutCount").value(1))
                .andExpect(jsonPath("$.message").value("All potential alternatives were filtered out based on your dietary and health preferences."));
    }

    @Test
    @DisplayName("Category matching normalizes taxonomy tags, whitespace, case, and plurals")
    void testAlternativesCrossCategoryFormatMatching() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        // Original has category "Breakfast Cereals"
        Product original = productRepository.save(Product.builder()
                .productName("Corn Flakes")
                .inputType(InputType.IMAGE)
                .category("Breakfast Cereals")
                .ingredients(List.of(Ingredient.builder().name("Corn").orderIndex(1).build()))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(380.0)
                        .proteinG(7.0)
                        .carbohydratesG(84.0)
                        .totalSugarG(10.0)
                        .totalFatG(1.0)
                        .saturatedFatG(0.2)
                        .sodiumMg(700.0)
                        .build())
                .build());

        // Candidate in DB has category from OFF tag "en:breakfast-cereals"
        Product candidate = productRepository.save(Product.builder()
                .productName("Organic Steel Cut Oats")
                .inputType(InputType.IMAGE)
                .category("en:breakfast-cereals")
                .ingredients(List.of(Ingredient.builder().name("Whole Grain Oats").orderIndex(1).build()))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(360.0)
                        .proteinG(13.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(1.0)
                        .totalFatG(6.0)
                        .saturatedFatG(1.0)
                        .sodiumMg(10.0)
                        .fibreG(10.0)
                        .build())
                .build());

        mockMvc.perform(get("/api/v1/products/" + original.getId() + "/alternatives?limit=1").with(userJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alternatives", hasSize(1)))
                .andExpect(jsonPath("$.alternatives[0].id").value(candidate.getId()))
                .andExpect(jsonPath("$.alternatives[0].productName").value("Organic Steel Cut Oats"));
    }
}
