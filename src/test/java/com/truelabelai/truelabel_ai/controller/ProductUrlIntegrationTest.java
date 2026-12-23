package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.service.WebPageFetchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ProductUrlIntegrationTest {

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

    @MockitoBean
    private WebPageFetchService webPageFetchService;

    private User user;

    private static final String SAMPLE_HTML = """
            <!DOCTYPE html>
            <html>
            <head>
                <title>Healthy Millet Noodles 200g - Good Food</title>
                <meta name="description" content="Nutritious millet noodles with zero added preservatives.">
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "Product",
                  "name": "Healthy Millet Noodles",
                  "category": "instant noodles",
                  "nutrition": {
                    "@type": "NutritionInformation",
                    "servingSize": "100g",
                    "calories": "350 kcal"
                  }
                }
                </script>
            </head>
            <body>
                <h1>Healthy Millet Noodles</h1>
                <p>Ingredients: Foxtail Millet Flour (60%), Whole Wheat Flour (40%).</p>
                <p>May contain traces of soy and mustard.</p>
                <p>Serving size: 100g. Energy: 350 kcal, Protein: 11g, Carbohydrates: 70g, Sugars: 1g, Fat: 2g, Sodium: 180mg.</p>
            </body>
            </html>
            """;

    private static final String GEMINI_EXTRACTION_JSON = """
            {
              "productName": "Healthy Millet Noodles",
              "category": "instant noodles",
              "ingredients": [
                { "name": "Foxtail Millet Flour", "percentage": 60.0 },
                { "name": "Whole Wheat Flour", "percentage": 40.0 }
              ],
              "claims": [
                { "text": "High in Protein", "category": "PROTEIN" }
              ],
              "mayContain": ["soy", "mustard"],
              "composition": {
                "servingSize": "100g",
                "energyKcal": 350.0,
                "proteinG": 11.0,
                "carbohydratesG": 70.0,
                "totalSugarG": 1.0,
                "addedSugarG": 0.0,
                "totalFatG": 2.0,
                "saturatedFatG": 0.5,
                "transFatG": 0.0,
                "fibreG": 6.0,
                "sodiumMg": 180.0
              }
            }
            """;

    @BeforeEach
    void setUp() {
        userProfileRepository.deleteAll();
        userScanRepository.deleteAll();
        aiReportRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();

        user = userRepository.save(User.builder()
                .email("testurl_" + UUID.randomUUID() + "@example.com")
                .passwordHash("$2a$10$hashedpassword")
                .displayName("URL Tester")
                .role(Role.USER)
                .build());
    }

    @Test
    @DisplayName("POST /api/v1/products/url without auth token returns 401")
    void testUnauthenticatedReturns401() throws Exception {
        String body = "{\"url\": \"https://example.com/item\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("SSRF protection: rejects private IPs, loopback, metadata, and non-http schemes with 400 URL_NOT_ALLOWED")
    void testSsrfProtectionRejectsUnsafeUrls() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        String[] unsafeUrls = {
                "http://localhost:8080/admin",
                "http://127.0.0.1:9090/",
                "http://10.0.0.1/private",
                "http://172.16.0.1/router",
                "http://192.168.1.1/secret",
                "http://169.254.169.254/latest/meta-data/",
                "ftp://example.com/file",
                "http://user:password@example.com/data"
        };

        for (String unsafeUrl : unsafeUrls) {
            String body = objectMapper.writeValueAsString(java.util.Map.of("url", unsafeUrl));
            mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.errorCode").value("URL_NOT_ALLOWED"));
        }
    }

    @Test
    @DisplayName("Successful product creation from URL: 201 Created, inputType=URL, scan history recorded")
    void testSuccessfulProductCreationFromUrl() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        when(webPageFetchService.fetchHtml("https://example.com/product/millet-noodles"))
                .thenReturn(SAMPLE_HTML);
        when(geminiApiClient.generateContent(anyString()))
                .thenReturn(GEMINI_EXTRACTION_JSON);

        String body = "{\"url\": \"https://example.com/product/millet-noodles\"}";

        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.productName").value("Healthy Millet Noodles"))
                .andExpect(jsonPath("$.inputType").value("URL"))
                .andExpect(jsonPath("$.sourceUrl").value("https://example.com/product/millet-noodles"))
                .andExpect(jsonPath("$.category").value("instant noodles"))
                .andExpect(jsonPath("$.ingredients", hasSize(2)))
                .andExpect(jsonPath("$.mayContain", hasItems("soy", "mustard")));

        // Verify scan recorded
        var scans = userScanRepository.findAll();
        assertEquals(1, scans.size());
        assertEquals(InputType.URL, scans.get(0).getSource());
    }

    @Test
    @DisplayName("Deduplication by URL: second request with same URL (or tracking parameters) returns 200 and avoids Gemini call")
    void testDeduplicationByUrl() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        when(webPageFetchService.fetchHtml("https://example.com/product/noodles"))
                .thenReturn(SAMPLE_HTML);
        when(geminiApiClient.generateContent(anyString()))
                .thenReturn(GEMINI_EXTRACTION_JSON);

        // 1. Initial creation
        String firstBody = "{\"url\": \"https://example.com/product/noodles\"}";
        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isCreated());

        // 2. Second request with tracking query parameters and uppercase domain
        String secondBody = "{\"url\": \"HTTPS://EXAMPLE.COM/product/noodles?utm_source=newsletter&utm_medium=email#review-section\"}";
        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productName").value("Healthy Millet Noodles"))
                .andExpect(jsonPath("$.inputType").value("URL"));

        // Gemini should have been called only ONCE during initial creation
        verify(geminiApiClient, times(1)).generateContent(anyString());
    }

    @Test
    @DisplayName("Deduplication by content hash: different URL with identical product content returns 200")
    void testDeduplicationByContentHash() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        // First URL
        when(webPageFetchService.fetchHtml("https://store-a.com/noodles")).thenReturn(SAMPLE_HTML);
        // Second URL
        when(webPageFetchService.fetchHtml("https://store-b.com/item/1234")).thenReturn(SAMPLE_HTML);

        when(geminiApiClient.generateContent(anyString())).thenReturn(GEMINI_EXTRACTION_JSON);

        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"https://store-a.com/noodles\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"https://store-b.com/item/1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productName").value("Healthy Millet Noodles"));
    }

    @Test
    @DisplayName("Insufficient data: when extracted content contains no usable label info returns 422 INSUFFICIENT_LABEL_DATA")
    void testInsufficientDataReturns422() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        when(webPageFetchService.fetchHtml("https://example.com/empty-page"))
                .thenReturn("<html><body><h1>Welcome to our blog</h1><p>Check out our thoughts.</p></body></html>");
        when(geminiApiClient.generateContent(anyString()))
                .thenReturn("{\"productName\": null, \"ingredients\": [], \"claims\": [], \"composition\": {}}");

        String body = "{\"url\": \"https://example.com/empty-page\"}";

        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_LABEL_DATA"));
    }

    @Test
    @DisplayName("Web page fetch failure: returns 502 Bad Gateway")
    void testWebFetchFailureReturns502() throws Exception {
        var userJwt = jwt().jwt(j -> j.subject(user.getId().toString()));

        when(webPageFetchService.fetchHtml("https://example.com/error-page"))
                .thenThrow(new ExternalServiceException("Failed to reach target server"));

        String body = "{\"url\": \"https://example.com/error-page\"}";

        mockMvc.perform(post("/api/v1/products/url").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
    }
}
