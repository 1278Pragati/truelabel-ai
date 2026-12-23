package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.HealthCondition;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.SafetyVerdict;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PersonalizedInsightsE2EIT extends BaseIT {

    @Test
    @DisplayName("Scenario 5: profile + personalised-insights flow")
    void testScenario5_ProfileAndPersonalizedInsightsFlow() throws Exception {
        String userToken = createUserToken();

        // 1. Check default profile
        mockMvc.perform(get("/api/v1/users/me/profile")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietPreference", equalTo("NONE")));

        // 2. Update user profile with Peanuts allergen, Diabetes condition, max sugar = 5.0g
        UserProfileRequest profileRequest = UserProfileRequest.builder()
                .allergens(List.of("Peanuts"))
                .dietPreference(DietPreference.VEGETARIAN)
                .conditions(List.of(HealthCondition.DIABETES))
                .maxSugarGPer100g(5.0)
                .maxSodiumMgPer100g(500.0)
                .maxSatFatGPer100g(3.0)
                .build();

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profileRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allergens", hasItem("Peanuts")))
                .andExpect(jsonPath("$.dietPreference", equalTo("VEGETARIAN")))
                .andExpect(jsonPath("$.conditions", hasItem("DIABETES")))
                .andExpect(jsonPath("$.maxSugarGPer100g", equalTo(5.0)));

        // 3. Create a product that contains peanuts and high sugar (violating both rules)
        Product product = Product.builder()
                .productName("Peanut Butter Energy Bar")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Roasted Peanuts").percentage(60.0).build(),
                        Ingredient.builder().name("Cane Sugar").percentage(20.0).build()
                ))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .energyKcal(250.0)
                        .proteinG(8.0)
                        .carbohydratesG(20.0)
                        .totalSugarG(15.0) // 30g per 100g > 5.0 max
                        .totalFatG(15.0)
                        .saturatedFatG(3.0)
                        .sodiumMg(100.0)
                        .build())
                .category("snack bar")
                .build();
        Product saved = productRepository.save(product);

        // 4. Request personalized insights on product
        mockMvc.perform(get("/api/v1/products/" + saved.getId() + "/personalized-insights")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict", equalTo(SafetyVerdict.AVOID.name())))
                .andExpect(jsonPath("$.matchedAllergens", hasItem("Peanuts")))
                .andExpect(jsonPath("$.disclaimer", equalTo("Informational only, not medical advice.")));
    }
}
