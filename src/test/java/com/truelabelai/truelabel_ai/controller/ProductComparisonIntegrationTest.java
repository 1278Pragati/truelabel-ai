package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.entity.AiReport;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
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
class ProductComparisonIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GeminiApiClient geminiApiClient;

    private Product product1;
    private Product product2;
    private Product product3;
    private Product productUnknownBasis;

    @BeforeEach
    void setUp() {
        aiReportRepository.deleteAll();
        productRepository.deleteAll();

        // Product 1: Granola (healthy profile, has cached AI report)
        product1 = productRepository.save(Product.builder()
                .productName("Organic Granola")
                .inputType(InputType.BARCODE)
                .barcode("111111" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(
                        Ingredient.builder().name("Rolled Oats").build(),
                        Ingredient.builder().name("Almonds").build()
                ))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .energyKcal(200.0) // 400 per 100g
                        .proteinG(6.0)     // 12 per 100g
                        .totalSugarG(5.0)  // 10 per 100g
                        .saturatedFatG(1.0)// 2 per 100g
                        .transFatG(0.0)    // 0 per 100g
                        .fibreG(4.0)       // 8 per 100g
                        .sodiumMg(100.0)   // 200 per 100g
                        .build())
                .build());

        // Pre-existing AI report for product 1
        aiReportRepository.save(AiReport.builder()
                .product(product1)
                .report("""
                        {
                          "novaClass": 3,
                          "healthScore": 84,
                          "novaReasoning": "Processed food with added nuts",
                          "claimVerdicts": [],
                          "redFlags": []
                        }
                        """)
                .createdAt(LocalDateTime.now())
                .build());

        // Product 2: Sugary Cereal (less healthy profile, no AI report)
        product2 = productRepository.save(Product.builder()
                .productName("Choco Flakes")
                .inputType(InputType.BARCODE)
                .barcode("222222" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(
                        Ingredient.builder().name("Corn Flour").build(),
                        Ingredient.builder().name("Sugar").build(),
                        Ingredient.builder().name("Tartrazine E102").build(),
                        Ingredient.builder().name("High fructose corn syrup").build()
                ))
                .composition(Composition.builder()
                        .servingSize("30g")
                        .energyKcal(150.0) // 500 per 100g
                        .proteinG(1.5)     // 5 per 100g
                        .totalSugarG(10.0) // 33.3 per 100g
                        .saturatedFatG(2.0)// 6.67 per 100g
                        .transFatG(0.2)    // 0.67 per 100g
                        .fibreG(0.6)       // 2 per 100g
                        .sodiumMg(250.0)   // 833.3 per 100g
                        .build())
                .build());

        // Product 3: Protein Bar
        product3 = productRepository.save(Product.builder()
                .productName("Power Protein Bar")
                .inputType(InputType.BARCODE)
                .barcode("333333" + UUID.randomUUID().toString().substring(0, 6))
                .ingredients(List.of(
                        Ingredient.builder().name("Whey protein").build(),
                        Ingredient.builder().name("Peanuts").build()
                ))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .energyKcal(180.0) // 360 per 100g
                        .proteinG(10.0)    // 20 per 100g
                        .totalSugarG(5.0)  // 10 per 100g (ties with Granola: 10g per 100g!)
                        .saturatedFatG(0.8)// 1.6 per 100g
                        .transFatG(0.0)
                        .fibreG(3.5)       // 7 per 100g
                        .sodiumMg(90.0)    // 180 per 100g
                        .build())
                .build());

        // Product 4: Product with unknown serving size basis
        productUnknownBasis = productRepository.save(Product.builder()
                .productName("Mystery Cookie")
                .inputType(InputType.BARCODE)
                .barcode("444444" + UUID.randomUUID().toString().substring(0, 6))
                .composition(Composition.builder()
                        .servingSize("2 cookies")
                        .energyKcal(120.0)
                        .build())
                .build());
    }

    @Test
    @DisplayName("Compare 2 products successfully with normalized nutrition, scores, and winners")
    void testCompareTwoProductsSuccess() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", product1.getId() + "," + product2.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products", hasSize(2)))
                .andExpect(jsonPath("$.products[0].id").value(product1.getId()))
                .andExpect(jsonPath("$.products[0].name").value("Organic Granola"))
                .andExpect(jsonPath("$.products[0].normalizedNutrition.basis").value("CONVERTED_FROM_SERVING"))
                .andExpect(jsonPath("$.products[0].normalizedNutrition.energyKcal").value(400.0))
                .andExpect(jsonPath("$.products[0].normalizedNutrition.proteinG").value(12.0))
                .andExpect(jsonPath("$.products[0].normalizedNutrition.totalSugarG").value(10.0))
                .andExpect(jsonPath("$.products[0].perServingNutrition.servingSize").value("50g"))
                .andExpect(jsonPath("$.products[0].perServingNutrition.energyKcal").value(200.0))
                .andExpect(jsonPath("$.products[0].nutritionScore.confidence").value("HIGH"))
                .andExpect(jsonPath("$.products[0].nutritionScore.isLiquid").value(false))
                .andExpect(jsonPath("$.products[0].novaClass").value(3))
                .andExpect(jsonPath("$.products[0].healthScore").value(84))
                .andExpect(jsonPath("$.products[1].id").value(product2.getId()))
                .andExpect(jsonPath("$.products[1].novaClass").doesNotExist())
                .andExpect(jsonPath("$.products[1].healthScore").doesNotExist())
                .andExpect(jsonPath("$.products[1].additiveCount").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.winners.sugar[0]").value(product1.getId()))
                .andExpect(jsonPath("$.winners.energy[0]").value(product1.getId()))
                .andExpect(jsonPath("$.winners.protein[0]").value(product1.getId()))
                .andExpect(jsonPath("$.overallRanking[0]").value(product1.getId()))
                .andExpect(jsonPath("$.overallRanking[1]").value(product2.getId()));

        // Crucial requirement: Gemini vision or report generation must NEVER be called
        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Nutrient winners accurately reflect ties across multiple products")
    void testCompareWithTiesInWinners() throws Exception {
        // Product 1 and Product 3 both have normalized totalSugarG = 10.0g per 100g
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", product1.getId() + "," + product2.getId() + "," + product3.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products", hasSize(3)))
                .andExpect(jsonPath("$.winners.sugar", hasSize(2)))
                .andExpect(jsonPath("$.winners.sugar", containsInAnyOrder(product1.getId().intValue(), product3.getId().intValue())))
                // Highest protein winner is Product 3 (20g per 100g)
                .andExpect(jsonPath("$.winners.protein", hasSize(1)))
                .andExpect(jsonPath("$.winners.protein[0]").value(product3.getId()));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Product with UNKNOWN nutrition basis produces null score and ranks last in overall ranking")
    void testCompareWithUnknownBasisProduct() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", product1.getId() + "," + productUnknownBasis.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products", hasSize(2)))
                .andExpect(jsonPath("$.products[1].normalizedNutrition.basis").value("UNKNOWN"))
                .andExpect(jsonPath("$.products[1].nutritionScore.score").doesNotExist())
                .andExpect(jsonPath("$.products[1].nutritionScore.confidence").value("LOW"))
                .andExpect(jsonPath("$.products[1].nutritionScore.missingNutrients", not(empty())))
                // Product 1 has non-null score, Mystery Cookie has null score -> Product 1 first, Cookie last
                .andExpect(jsonPath("$.overallRanking[0]").value(product1.getId()))
                .andExpect(jsonPath("$.overallRanking[1]").value(productUnknownBasis.getId()))
                // Mystery Cookie ignored in winners due to null normalized values
                .andExpect(jsonPath("$.winners.energy[0]").value(product1.getId()));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Validation failure 400: single product ID")
    void testValidationFailsForSingleId() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", product1.getId().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("between 2 and 4")));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Validation failure 400: more than 4 product IDs")
    void testValidationFailsForFiveIds() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", "1,2,3,4,5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("between 2 and 4")));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Validation failure 400: duplicate product IDs")
    void testValidationFailsForDuplicateIds() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", product1.getId() + "," + product1.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("distinct")));

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Validation failure 400: missing ids parameter")
    void testValidationFailsForMissingIdsParam() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(geminiApiClient);
    }

    @Test
    @DisplayName("Resource not found 404: when any requested product ID does not exist")
    void testNotFoundForUnknownProductId() throws Exception {
        mockMvc.perform(get("/api/v1/products/compare")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .param("ids", product1.getId() + ",9999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("9999999")));

        verifyNoInteractions(geminiApiClient);
    }
}
