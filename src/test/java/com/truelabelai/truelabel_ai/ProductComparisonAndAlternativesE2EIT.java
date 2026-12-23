package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductComparisonAndAlternativesE2EIT extends BaseIT {

    @Test
    @DisplayName("Scenario 6: compare and alternatives endpoints with seeded products")
    void testScenario6_CompareAndAlternativesEndpointsWithSeededProducts() throws Exception {
        String token = createUserToken();
        String category = "breakfast-cereal-" + UUID.randomUUID();

        // 1. Seed Unhealthy Breakfast Cereal (Low Nutrition Score)
        Product unhealthyCereal = Product.builder()
                .productName("Sugary Frosted Flakes")
                .inputType(InputType.IMAGE)
                .category(category)
                .ingredients(List.of(
                        Ingredient.builder().name("Milled Corn").percentage(60.0).build(),
                        Ingredient.builder().name("Sugar").percentage(35.0).build()
                ))
                .composition(Composition.builder()
                        .servingSize("30g")
                        .energyKcal(380.0)
                        .proteinG(4.0)
                        .carbohydratesG(85.0)
                        .totalSugarG(35.0)
                        .totalFatG(1.0)
                        .saturatedFatG(0.5)
                        .sodiumMg(650.0)
                        .fibreG(1.0)
                        .build())
                .build();
        Product savedUnhealthy = productRepository.save(unhealthyCereal);

        // 2. Seed Healthy Breakfast Cereal (High Nutrition Score)
        Product healthyCereal = Product.builder()
                .productName("Ancient Whole Grain Oats")
                .inputType(InputType.IMAGE)
                .category(category)
                .ingredients(List.of(
                        Ingredient.builder().name("Organic Whole Rolled Oats").percentage(100.0).build()
                ))
                .composition(Composition.builder()
                        .servingSize("40g")
                        .energyKcal(360.0)
                        .proteinG(13.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(1.0)
                        .totalFatG(5.0)
                        .saturatedFatG(0.8)
                        .sodiumMg(5.0)
                        .fibreG(10.0)
                        .build())
                .build();
        Product savedHealthy = productRepository.save(healthyCereal);

        // 3. Test Compare Endpoint (/api/v1/products/compare?ids=id1,id2)
        mockMvc.perform(get("/api/v1/products/compare")
                        .param("ids", savedUnhealthy.getId() + "," + savedHealthy.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products", hasSize(2)))
                .andExpect(jsonPath("$.products[0].id", equalTo(savedUnhealthy.getId().intValue())))
                .andExpect(jsonPath("$.products[1].id", equalTo(savedHealthy.getId().intValue())))
                .andExpect(jsonPath("$.winners").exists())
                .andExpect(jsonPath("$.overallRanking", hasSize(2)));

        // 4. Test Alternatives Endpoint (/api/v1/products/{id}/alternatives)
        mockMvc.perform(get("/api/v1/products/" + savedUnhealthy.getId() + "/alternatives")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalProductId", equalTo(savedUnhealthy.getId().intValue())))
                .andExpect(jsonPath("$.alternatives", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.alternatives[*].id", hasItem(savedHealthy.getId().intValue())))
                .andExpect(jsonPath("$.alternatives[0].nutritionScore", greaterThanOrEqualTo(1)));
    }
}
