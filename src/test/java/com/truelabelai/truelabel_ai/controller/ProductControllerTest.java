package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.ProductResponse;
import com.truelabelai.truelabel_ai.dto.response.TagResult;
import com.truelabelai.truelabel_ai.dto.response.UploadResult;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ConflictException;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.ProductService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@WithMockUser(roles = "ADMIN")
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ScanHistoryService scanHistoryService;

    @MockitoBean
    private com.truelabelai.truelabel_ai.service.ProductComparisonService productComparisonService;

    @MockitoBean
    private com.truelabelai.truelabel_ai.service.PersonalizationService personalizationService;

    @MockitoBean
    private com.truelabelai.truelabel_ai.service.AlternativesService alternativesService;

    @Test
    @DisplayName("GET /api/v1/products with invalid sort property returns 400")
    void testInvalidSortReturns400() throws Exception {
        when(productService.getProducts(any(), any(), anyInt(), anyInt(), eq("hacker")))
                .thenThrow(new ValidationFailedException("Invalid sort field: 'hacker'. Allowed sort fields are: [id, productName, createdAt]"));

        mockMvc.perform(get("/api/v1/products").param("sort", "hacker"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("DELETE /api/v1/products/{id} returns 204")
    void testDeleteReturns204() throws Exception {
        doNothing().when(productService).deleteProduct(1L);

        mockMvc.perform(delete("/api/v1/products/1"))
                .andExpect(status().isNoContent());

        verify(productService, times(1)).deleteProduct(1L);
    }

    @Test
    @DisplayName("DELETE /api/v1/products/{id} returns 404 when product not found")
    void testDeleteNotFoundReturns404() throws Exception {
        doThrow(new ResourceNotFoundException("Product not found with id: 999"))
                .when(productService).deleteProduct(999L);

        mockMvc.perform(delete("/api/v1/products/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("PATCH with ingredient percentage 120 from ProductValidator -> 400")
    void testPatchIngredientPercentage120Returns400() throws Exception {
        ProductUpdateRequest request = ProductUpdateRequest.builder()
                .ingredients(List.of(
                        Ingredient.builder().name("Sugar").percentage(120.0).orderIndex(1).build()
                ))
                .build();

        when(productService.updateProduct(eq(1L), any(ProductUpdateRequest.class)))
                .thenThrow(new ValidationFailedException(
                        "Ingredient 'Sugar' has invalid percentage: 120.00% (must be between 0.0 and 100.0%)"));

        mockMvc.perform(patch("/api/v1/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("PATCH with hash collision returns 409 Conflict")
    void testPatchHashCollisionReturns409() throws Exception {
        ProductUpdateRequest request = ProductUpdateRequest.builder()
                .productName("Duplicate Product")
                .composition(Composition.builder().energyKcal(100.0).sodiumMg(20.0).build())
                .build();

        when(productService.updateProduct(eq(2L), any(ProductUpdateRequest.class)))
                .thenThrow(new ConflictException(
                        "A product with identical content already exists with id: 99"));

        mockMvc.perform(patch("/api/v1/products/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("PATCH with empty productName (length 0) returns 400 via @Valid")
    void testPatchEmptyNameReturns400ViaConstraint() throws Exception {
        ProductUpdateRequest request = ProductUpdateRequest.builder()
                .productName("")
                .build();

        mockMvc.perform(patch("/api/v1/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/products/barcode/{code} returns 201 when new product is created")
    void testProcessBarcodeCreatedReturns201() throws Exception {
        ProductResponse response = ProductResponse.builder()
                .id(10L)
                .productName("Nutella")
                .inputType(InputType.BARCODE)
                .barcode("3017620422003")
                .build();
        when(productService.processBarcode("3017620422003"))
                .thenReturn(new UploadResult(response, true));

        mockMvc.perform(post("/api/v1/products/barcode/3017620422003"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.productName").value("Nutella"))
                .andExpect(jsonPath("$.barcode").value("3017620422003"));
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 201 when new product created from URL")
    void testProcessProductUrlCreatedReturns201() throws Exception {
        ProductResponse response = ProductResponse.builder()
                .id(20L)
                .productName("Organic Oats")
                .inputType(InputType.URL)
                .sourceUrl("https://example.com/product/oats")
                .build();
        when(productService.processProductUrl("https://example.com/product/oats"))
                .thenReturn(new UploadResult(response, true));

        String body = "{\"url\": \"https://example.com/product/oats\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.productName").value("Organic Oats"))
                .andExpect(jsonPath("$.inputType").value("URL"))
                .andExpect(jsonPath("$.sourceUrl").value("https://example.com/product/oats"));

        verify(scanHistoryService).recordScan(20L, InputType.URL);
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 200 when deduplicated")
    void testProcessProductUrlDeduplicatedReturns200() throws Exception {
        ProductResponse response = ProductResponse.builder()
                .id(20L)
                .productName("Organic Oats")
                .inputType(InputType.URL)
                .sourceUrl("https://example.com/product/oats")
                .build();
        when(productService.processProductUrl("https://example.com/product/oats"))
                .thenReturn(new UploadResult(response, false));

        String body = "{\"url\": \"https://example.com/product/oats\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20));
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 400 when unsafe URL")
    void testProcessProductUrlUnsafeReturns400() throws Exception {
        when(productService.processProductUrl("http://localhost:8080"))
                .thenThrow(new com.truelabelai.truelabel_ai.exception.UrlNotAllowedException("Access to target IP address is prohibited"));

        String body = "{\"url\": \"http://localhost:8080\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value("URL_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 422 when insufficient data")
    void testProcessProductUrlInsufficientDataReturns422() throws Exception {
        when(productService.processProductUrl("https://example.com/empty"))
                .thenThrow(new com.truelabelai.truelabel_ai.exception.InsufficientLabelDataException("Insufficient food label data"));

        String body = "{\"url\": \"https://example.com/empty\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_LABEL_DATA"));
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 502 on fetch failure")
    void testProcessProductUrlFetchFailureReturns502() throws Exception {
        when(productService.processProductUrl("https://example.com/fail"))
                .thenThrow(new com.truelabelai.truelabel_ai.exception.ExternalServiceException("Failed to fetch web page"));

        String body = "{\"url\": \"https://example.com/fail\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 422 when disallowed by robots.txt")
    void testProcessProductUrlRobotsDisallowedReturns422() throws Exception {
        when(productService.processProductUrl("https://example.com/disallowed"))
                .thenThrow(new com.truelabelai.truelabel_ai.exception.RobotsDisallowedException("Access disallowed by robots.txt"));

        String body = "{\"url\": \"https://example.com/disallowed\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.errorCode").value("ROBOTS_DISALLOWED"));
    }

    @Test
    @DisplayName("POST /api/v1/products/url returns 429 when host rate limit exceeded")
    void testProcessProductUrlHostRateLimitedReturns429() throws Exception {
        when(productService.processProductUrl("https://example.com/rate-limited"))
                .thenThrow(new com.truelabelai.truelabel_ai.exception.RateLimitExceededException("Rate limit exceeded for host: example.com", "HOST_RATE_LIMITED", 60));

        String body = "{\"url\": \"https://example.com/rate-limited\"}";

        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.errorCode").value("HOST_RATE_LIMITED"));
    }

    @Test
    @DisplayName("POST /api/v1/products/barcode/{code} returns 200 when cached product is returned")
    void testProcessBarcodeCachedReturns200() throws Exception {
        ProductResponse response = ProductResponse.builder()
                .id(10L)
                .productName("Nutella")
                .inputType(InputType.BARCODE)
                .barcode("3017620422003")
                .build();
        when(productService.processBarcode("3017620422003"))
                .thenReturn(new UploadResult(response, false));

        mockMvc.perform(post("/api/v1/products/barcode/3017620422003"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.productName").value("Nutella"));
    }

    @Test
    @DisplayName("POST /api/v1/products/barcode/{code} returns 400 on invalid barcode")
    void testProcessBarcodeInvalidReturns400() throws Exception {
        when(productService.processBarcode("invalid123"))
                .thenThrow(new ValidationFailedException("Invalid barcode checksum"));

        mockMvc.perform(post("/api/v1/products/barcode/invalid123"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("POST /api/v1/products/barcode/{code} returns 404 when OFF status 0 / not found")
    void testProcessBarcodeNotFoundInOffReturns404() throws Exception {
        when(productService.processBarcode("3017620422003"))
                .thenThrow(new ResourceNotFoundException("Barcode not found in Open Food Facts"));

        mockMvc.perform(post("/api/v1/products/barcode/3017620422003"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /api/v1/products/barcode/{code} returns 502 on OFF network failure")
    void testProcessBarcodeOffNetworkFailureReturns502() throws Exception {
        when(productService.processBarcode("3017620422003"))
                .thenThrow(new ExternalServiceException("Failed to reach Open Food Facts"));

        mockMvc.perform(post("/api/v1/products/barcode/3017620422003"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/insights returns 200 with ProductInsights")
    void testGetProductInsightsReturns200() throws Exception {
        ProductInsights insights = ProductInsights.builder()
                .allergens(List.of("Gluten"))
                .hiddenSugars(List.of("maltodextrin"))
                .build();
        insights.getDietTags().put("GLUTEN_FREE", new TagResult(false, "Contains gluten"));

        when(productService.getProductInsights(1L)).thenReturn(insights);

        mockMvc.perform(get("/api/v1/products/1/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allergens[0]").value("Gluten"))
                .andExpect(jsonPath("$.hiddenSugars[0]").value("maltodextrin"))
                .andExpect(jsonPath("$.dietTags.GLUTEN_FREE.value").value(false));
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/insights returns 404 when product missing")
    void testGetProductInsightsMissingReturns404() throws Exception {
        when(productService.getProductInsights(999L))
                .thenThrow(new ResourceNotFoundException("Product not found with id: 999"));

        mockMvc.perform(get("/api/v1/products/999/insights"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives returns 200 with alternatives")
    void testGetAlternativesReturns200() throws Exception {
        com.truelabelai.truelabel_ai.dto.response.ProductAlternativesResponse response =
                com.truelabelai.truelabel_ai.dto.response.ProductAlternativesResponse.builder()
                        .originalProductId(1L)
                        .category("breakfast cereal")
                        .originalNutritionScore(60)
                        .alternatives(List.of(
                                com.truelabelai.truelabel_ai.dto.response.ProductAlternativeItem.builder()
                                        .id(2L)
                                        .productName("Healthy Oats")
                                        .source(com.truelabelai.truelabel_ai.enums.AlternativeSource.LOCAL_CATALOG)
                                        .nutritionScore(85)
                                        .scoreDifference(25)
                                        .reasons(List.of("42% less sugar per 100g", "2.1g more fibre per 100g"))
                                        .build()
                        ))
                        .build();

        when(alternativesService.getAlternatives(eq(1L), eq(5))).thenReturn(response);

        mockMvc.perform(get("/api/v1/products/1/alternatives?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalProductId").value(1))
                .andExpect(jsonPath("$.category").value("breakfast cereal"))
                .andExpect(jsonPath("$.originalNutritionScore").value(60))
                .andExpect(jsonPath("$.alternatives[0].productName").value("Healthy Oats"))
                .andExpect(jsonPath("$.alternatives[0].nutritionScore").value(85))
                .andExpect(jsonPath("$.alternatives[0].scoreDifference").value(25))
                .andExpect(jsonPath("$.alternatives[0].reasons[0]").value("42% less sugar per 100g"));
    }

    @Test
    @DisplayName("GET /api/v1/products/{id}/alternatives with invalid limit returns 400")
    void testGetAlternativesInvalidLimitReturns400() throws Exception {
        when(alternativesService.getAlternatives(eq(1L), eq(15)))
                .thenThrow(new ValidationFailedException("Limit must be between 1 and 10"));

        mockMvc.perform(get("/api/v1/products/1/alternatives?limit=15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Limit must be between 1 and 10"));
    }

    @Test
    @DisplayName("Malformed JSON body returns 400 with Malformed or unreadable request body")
    void testMalformedJsonBodyReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/products/url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": invalid-json}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Malformed or unreadable request body"))
                .andExpect(jsonPath("$.path").value("/api/v1/products/url"));
    }

    @Test
    @DisplayName("Missing multipart 'image' part returns 400")
    void testMissingImagePartReturns400() throws Exception {
        mockMvc.perform(multipart("/api/v1/products/upload-image"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @DisplayName("GET /api/v1/products/abc returns 400 on type mismatch")
    void testMethodArgumentTypeMismatchReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/products/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @DisplayName("Unknown route returns 404")
    void testUnknownRouteReturns404() throws Exception {
        mockMvc.perform(get("/api/v1/non-existent-route"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
    }
}
