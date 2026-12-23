package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.dto.request.ProductUrlRequest;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.service.WebPageFetchService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductUrlIngestionE2EIT extends BaseIT {

    @MockitoBean
    private WebPageFetchService webPageFetchService;

    private static final String MOCK_HTML = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <title>Organic Crunchy Granola - 400g</title>
                <meta name="description" content="Wholesome organic granola with nuts and honey">
            </head>
            <body>
                <h1>Organic Crunchy Granola</h1>
                <div class="ingredients">Whole Rolled Oats (70%), Almonds (15%), Honey (15%)</div>
                <table class="nutrition">
                    <tr><th>Nutrient</th><th>Per 100g</th></tr>
                    <tr><td>Energy</td><td>420 kcal</td></tr>
                    <tr><td>Protein</td><td>10 g</td></tr>
                    <tr><td>Sugars</td><td>12 g</td></tr>
                </table>
            </body>
            </html>
            """;

    private static final String MOCK_EXTRACTED_JSON = """
            {
              "productName": "Organic Crunchy Granola",
              "category": "breakfast cereal",
              "ingredients": [
                {
                  "name": "Whole Rolled Oats",
                  "percentage": 70.0
                },
                {
                  "name": "Almonds",
                  "percentage": 15.0
                },
                {
                  "name": "Honey",
                  "percentage": 15.0
                }
              ],
              "claims": [],
              "mayContain": ["tree nuts"],
              "composition": {
                "servingSize": "40g",
                "energyKcal": 168.0,
                "proteinG": 4.0,
                "carbohydratesG": 24.0,
                "totalSugarG": 4.8,
                "totalFatG": 6.0,
                "saturatedFatG": 0.8,
                "sodiumMg": 10.0,
                "fibreG": 3.0
              }
            }
            """;

    @Test
    @DisplayName("Scenario 7: URL ingestion (POST /products/url) with a mocked page")
    void testScenario7_UrlIngestionWithMockedPage() throws Exception {
        String token = createUserToken();
        String targetUrl = "https://example.com/groceries/organic-granola";

        // Mock external HTML fetching and Gemini text extraction
        when(webPageFetchService.fetchHtml(targetUrl)).thenReturn(MOCK_HTML);
        when(geminiApiClient.generateContent(any())).thenReturn(MOCK_EXTRACTED_JSON);

        ProductUrlRequest request = new ProductUrlRequest(targetUrl);

        mockMvc.perform(post("/api/v1/products/url")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productName", equalTo("Organic Crunchy Granola")))
                .andExpect(jsonPath("$.inputType", equalTo(InputType.URL.name())))
                .andExpect(jsonPath("$.sourceUrl", equalTo(targetUrl)))
                .andExpect(jsonPath("$.category", equalTo("breakfast cereal")));

        // Verify product was persisted and scan history recorded
        assertThat(productRepository.findBySourceUrl(targetUrl)).isPresent();
        assertThat(userScanRepository.findAll()).hasSize(1);
        assertThat(userScanRepository.findAll().get(0).getSource()).isEqualTo(InputType.URL);
    }
}
