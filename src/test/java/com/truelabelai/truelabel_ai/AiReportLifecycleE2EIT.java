package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.entity.AiReport;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiReportLifecycleE2EIT extends BaseIT {

    private static final String REPORT_JSON = """
            {
              "healthScore": 85,
              "novaClass": 1,
              "novaReasoning": "Minimally processed rolled oats without industrial additives.",
              "claimVerdicts": [
                {
                  "claimText": "High in Fibre",
                  "verdict": "VERIFIED",
                  "reasoning": "4g dietary fibre per serving meets requirements."
                }
              ],
              "transparencySummary": "Nutritious breakfast cereal with rich natural fibre.",
              "redFlags": []
            }
            """;

    private Product createSampleProduct() {
        Product product = Product.builder()
                .productName("Organic Rolled Oats")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Whole Grain Oats").percentage(100.0).build()
                ))
                .claims(List.of(
                        Claim.builder().text("High in Fibre").category("FIBRE").build()
                ))
                .composition(Composition.builder()
                        .servingSize("40g")
                        .energyKcal(150.0)
                        .proteinG(5.0)
                        .carbohydratesG(27.0)
                        .totalSugarG(1.0)
                        .totalFatG(3.0)
                        .fibreG(4.0)
                        .sodiumMg(2.0)
                        .build())
                .category("breakfast cereal")
                .build();
        return productRepository.save(product);
    }

    @Test
    @DisplayName("Scenario 3: generate report -> cached on second call -> PATCH product (as ADMIN) deletes the report")
    void testScenario3_GenerateReportCachedAndPatchDeletesReport() throws Exception {
        Product product = createSampleProduct();
        Long productId = product.getId();
        String userToken = createUserToken();
        String adminToken = createAdminToken();

        when(geminiApiClient.generateJson(any())).thenReturn(REPORT_JSON);

        // 1. Generate Report (First Call: generated and cached=false -> 201 Created)
        mockMvc.perform(post("/api/v1/products/" + productId + "/report")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productId", equalTo(productId.intValue())))
                .andExpect(jsonPath("$.cached", equalTo(false)))
                .andExpect(jsonPath("$.transparencySummary", equalTo("Nutritious breakfast cereal with rich natural fibre.")));

        assertThat(aiReportRepository.findByProductId(productId)).isPresent();

        // 2. Second Call: Returns cached report (cached=true), Gemini not called again
        mockMvc.perform(post("/api/v1/products/" + productId + "/report")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId", equalTo(productId.intValue())))
                .andExpect(jsonPath("$.cached", equalTo(true)));

        verify(geminiApiClient, times(1)).generateJson(any());

        // 3. PATCH Product as ADMIN -> Modifies product and deletes stale AI report
        ProductUpdateRequest updateRequest = new ProductUpdateRequest();
        updateRequest.setProductName("Premium Organic Rolled Oats");

        mockMvc.perform(patch("/api/v1/products/" + productId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productName", equalTo("Premium Organic Rolled Oats")));

        // 4. Verify AI report was deleted
        assertThat(aiReportRepository.findByProductId(productId)).isEmpty();
    }

    @Test
    @DisplayName("Scenario 4: delete product cascades to reports and scans")
    void testScenario4_DeleteProductCascadesToReportsAndScans() throws Exception {
        Product product = createSampleProduct();
        Long productId = product.getId();
        String adminToken = createAdminToken();

        User user = createTestUser("scanuser@truelabel.ai", Role.USER);

        // Seed scan history
        UserScan scan = UserScan.builder()
                .user(user)
                .product(product)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now())
                .build();
        userScanRepository.save(scan);

        // Seed AI report
        AiReport report = AiReport.builder()
                .product(product)
                .report(REPORT_JSON)
                .build();
        aiReportRepository.save(report);

        // Verify entities exist prior to deletion
        assertThat(productRepository.existsById(productId)).isTrue();
        assertThat(userScanRepository.findByUserId(user.getId(), org.springframework.data.domain.Pageable.unpaged()).getContent()).isNotEmpty();
        assertThat(aiReportRepository.findByProductId(productId)).isPresent();

        // Perform DELETE as ADMIN
        mockMvc.perform(delete("/api/v1/products/" + productId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // Verify product, scan, and report cascaded
        assertThat(productRepository.existsById(productId)).isFalse();
        assertThat(aiReportRepository.findByProductId(productId)).isEmpty();
        assertThat(userScanRepository.findAll()).isEmpty();
    }
}
