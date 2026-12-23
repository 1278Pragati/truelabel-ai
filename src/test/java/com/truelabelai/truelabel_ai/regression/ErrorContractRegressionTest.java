package com.truelabelai.truelabel_ai.regression;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.config.CustomAccessDeniedHandler;
import com.truelabelai.truelabel_ai.config.CustomAuthenticationEntryPoint;
import com.truelabelai.truelabel_ai.config.SecurityConfig;
import com.truelabelai.truelabel_ai.controller.ProductController;
import com.truelabelai.truelabel_ai.exception.AiServiceException;
import com.truelabelai.truelabel_ai.exception.BarcodeNotFoundException;
import com.truelabelai.truelabel_ai.exception.ConflictException;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.exception.ExtractionParseException;
import com.truelabelai.truelabel_ai.exception.GlobalExceptionHandler;
import com.truelabelai.truelabel_ai.exception.InsufficientLabelDataException;
import com.truelabelai.truelabel_ai.exception.RateLimitExceededException;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitingFilter;
import com.truelabelai.truelabel_ai.service.AlternativesService;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import com.truelabelai.truelabel_ai.service.ProductComparisonService;
import com.truelabelai.truelabel_ai.service.ProductService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProductController.class)
@Import({SecurityConfig.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class, ErrorContractRegressionTest.TestConfig.class})
class ErrorContractRegressionTest {

    @TestConfiguration
    static class TestConfig {
        @Bean
        public ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        public JwtDecoder jwtDecoder() {
            return mock(JwtDecoder.class);
        }

        @Bean
        public RateLimitingFilter rateLimitingFilter(ObjectMapper objectMapper) {
            com.truelabelai.truelabel_ai.ratelimit.RateLimitProperties props = new com.truelabelai.truelabel_ai.ratelimit.RateLimitProperties();
            props.setEnabled(false);
            return new RateLimitingFilter(
                    mock(com.truelabelai.truelabel_ai.ratelimit.RateLimiter.class),
                    mock(com.truelabelai.truelabel_ai.ratelimit.RateLimitTierResolver.class),
                    props,
                    objectMapper
            );
        }
    }

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ScanHistoryService scanHistoryService;

    @MockitoBean
    private ProductComparisonService productComparisonService;

    @MockitoBean
    private AlternativesService alternativesService;

    @MockitoBean
    private PersonalizationService personalizationService;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    private void assertErrorEnvelopeSanitized(MvcResult result, int expectedStatus) throws Exception {
        String content = result.getResponse().getContentAsString();
        assertThat(content).isNotBlank();

        JsonNode json = objectMapper.readTree(content);
        assertThat(json.has("timestamp")).isTrue();
        assertThat(json.has("status")).isTrue();
        assertThat(json.get("status").asInt()).isEqualTo(expectedStatus);
        assertThat(json.has("error")).isTrue();
        assertThat(json.has("message")).isTrue();
        assertThat(json.has("path")).isTrue();

        // Security check: response MUST NEVER contain stack traces, internal code locations, or tokens
        assertThat(content).doesNotContain("at com.truelabelai.");
        assertThat(content).doesNotContain("\tat ");
        assertThat(content).doesNotContain("Exception in thread");
        assertThat(content).doesNotContain("NullPointerException");
        assertThat(content).doesNotContain("SQLException");
        assertThat(content).doesNotContain("Bearer ");
        assertThat(content).doesNotContain("passwordHash");
        assertThat(content).doesNotContain("$2a$12$");
    }

    @Test
    @DisplayName("400 Bad Request error contract")
    void testBadRequestErrorContract() throws Exception {
        when(productService.getProductById(99L))
                .thenThrow(new ValidationFailedException("Invalid product parameter"));

        MvcResult result = mockMvc.perform(get("/api/v1/products/99")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 400);
    }

    @Test
    @DisplayName("401 Unauthorized error contract")
    void testUnauthorizedErrorContract() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/products/1"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 401);
    }

    @Test
    @DisplayName("403 Forbidden error contract")
    void testForbiddenErrorContract() throws Exception {
        MvcResult result = mockMvc.perform(patch("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\":\"Admin Only Action\"}"))
                .andExpect(status().isForbidden())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 403);
    }

    @Test
    @DisplayName("404 Not Found error contract")
    void testNotFoundErrorContract() throws Exception {
        when(productService.getProductById(999L))
                .thenThrow(new ResourceNotFoundException("Product not found with id: 999"));

        MvcResult result = mockMvc.perform(get("/api/v1/products/999")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isNotFound())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 404);
    }

    @Test
    @DisplayName("409 Conflict error contract")
    void testConflictErrorContract() throws Exception {
        when(productService.getProductById(1L))
                .thenThrow(new ConflictException("Product already exists with barcode: 123456789012"));

        MvcResult result = mockMvc.perform(get("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isConflict())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 409);
    }

    @Test
    @DisplayName("413 Payload Too Large error contract")
    void testPayloadTooLargeErrorContract() throws Exception {
        when(productService.processProductImage(any()))
                .thenThrow(new MaxUploadSizeExceededException(10 * 1024 * 1024));

        MockMultipartFile file = new MockMultipartFile("image", "large.png", "image/png", new byte[]{1});

        MvcResult result = mockMvc.perform(multipart("/api/v1/products/upload-image")
                        .file(file)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf()))
                .andExpect(status().isPayloadTooLarge())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 413);
    }

    @Test
    @DisplayName("422 Unprocessable Entity error contract")
    void testUnprocessableEntityErrorContract() throws Exception {
        when(productService.getProductById(1L))
                .thenThrow(new InsufficientLabelDataException("No ingredients text detected"));

        MvcResult result = mockMvc.perform(get("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 422);
    }

    @Test
    @DisplayName("429 Too Many Requests error contract")
    void testRateLimitExceededErrorContract() throws Exception {
        when(productService.getProductById(1L))
                .thenThrow(new RateLimitExceededException("Rate limit exceeded for tier EXPENSIVE", "RATE_LIMIT_EXCEEDED", 30));

        MvcResult result = mockMvc.perform(get("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isTooManyRequests())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 429);
    }

    @Test
    @DisplayName("500 Internal Server Error does not leak stack trace or internal details")
    void testInternalServerErrorContract() throws Exception {
        when(productService.getProductById(1L))
                .thenThrow(new RuntimeException("Simulated catastrophic null pointer or database crash at line 42"));

        MvcResult result = mockMvc.perform(get("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isInternalServerError())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 500);
        // Ensure raw exception message with code line is NOT exposed
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("Simulated catastrophic null pointer");
    }

    @Test
    @DisplayName("502 Bad Gateway does not leak upstream raw body or keys")
    void testBadGatewayErrorContract() throws Exception {
        when(productService.getProductById(1L))
                .thenThrow(new ExternalServiceException("Upstream OFF returned HTTP 500 with sensitive header X-Api-Key=secret123"));

        MvcResult result = mockMvc.perform(get("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isBadGateway())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 502);
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("secret123");
    }

    @Test
    @DisplayName("503 Service Unavailable for AI rate-limits does not leak API keys")
    void testServiceUnavailableErrorContract() throws Exception {
        when(productService.getProductById(1L))
                .thenThrow(new AiServiceException("Gemini quota exceeded 429: API_KEY=AIzaSySecretToken", true, true, 60));

        MvcResult result = mockMvc.perform(get("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isServiceUnavailable())
                .andReturn();

        assertErrorEnvelopeSanitized(result, 503);
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("AIzaSySecretToken");
    }
}
