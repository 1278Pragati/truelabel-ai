package com.truelabelai.truelabel_ai.regression;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.config.CustomAccessDeniedHandler;
import com.truelabelai.truelabel_ai.config.CustomAuthenticationEntryPoint;
import com.truelabelai.truelabel_ai.config.SecurityConfig;
import com.truelabelai.truelabel_ai.controller.ProductController;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.dto.request.ProductUrlRequest;
import com.truelabelai.truelabel_ai.exception.GlobalExceptionHandler;
import com.truelabelai.truelabel_ai.exception.InvalidImageException;
import com.truelabelai.truelabel_ai.exception.UrlNotAllowedException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitingFilter;
import com.truelabelai.truelabel_ai.repository.ProductSpecs;
import com.truelabelai.truelabel_ai.service.AlternativesService;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.OcrService;
import com.truelabelai.truelabel_ai.service.ProductComparisonService;
import com.truelabelai.truelabel_ai.service.ProductService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import com.truelabelai.truelabel_ai.service.impl.OcrServiceImpl;
import com.truelabelai.truelabel_ai.validator.UrlSafetyValidator;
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
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProductController.class)
@Import({SecurityConfig.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class, InputAbuseRegressionTest.TestConfig.class})
class InputAbuseRegressionTest {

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
    private com.truelabelai.truelabel_ai.service.PersonalizationService personalizationService;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    private final UrlSafetyValidator urlSafetyValidator = new UrlSafetyValidator();
    private final OcrService ocrService = new OcrServiceImpl(mock(GeminiApiClient.class));

    // -------------------------------------------------------------
    // 1. Oversize upload (>10MB) -> 413
    // -------------------------------------------------------------

    @Test
    @DisplayName("Upload exceeding 10MB triggers 413 Payload Too Large")
    void testOversizeUploadReturns413() throws Exception {
        when(productService.processProductImage(any()))
                .thenThrow(new MaxUploadSizeExceededException(10 * 1024 * 1024));

        MockMultipartFile file = new MockMultipartFile(
                "image", "large_image.jpg", "image/jpeg", new byte[]{0x01, 0x02}
        );

        mockMvc.perform(multipart("/api/v1/products/upload-image")
                        .file(file)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf()))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.message").value("File size exceeds limit (Max: 10MB)"));
    }

    @Test
    @DisplayName("OcrServiceImpl directly rejects files exceeding 10MB with InvalidImageException")
    void testOcrServiceRejectsOversizeFile() {
        byte[] oversizedBytes = new byte[10 * 1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile(
                "image", "oversized.jpg", "image/jpeg", oversizedBytes
        );

        assertThatThrownBy(() -> ocrService.extractText(file))
                .isInstanceOf(InvalidImageException.class)
                .hasMessageContaining("Image exceeds maximum allowed size of 10MB");
    }

    // -------------------------------------------------------------
    // 2. Disguised file (PDF with .jpg extension) -> 400
    // -------------------------------------------------------------

    @Test
    @DisplayName("Disguised PDF with .jpg/image/jpeg is rejected with 400 Bad Request")
    void testDisguisedPdfRejected() throws Exception {
        byte[] pdfBytes = "%PDF-1.4 header disguised as image".getBytes();
        MockMultipartFile disguisedFile = new MockMultipartFile(
                "image", "label.jpg", "image/jpeg", pdfBytes
        );

        when(productService.processProductImage(any()))
                .thenThrow(new InvalidImageException("Disguised PDF file detected; only JPEG, PNG, and WebP are allowed"));

        mockMvc.perform(multipart("/api/v1/products/upload-image")
                        .file(disguisedFile)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Disguised PDF file detected; only JPEG, PNG, and WebP are allowed"));
    }

    @Test
    @DisplayName("OcrServiceImpl magic byte checker detects disguised PDF")
    void testOcrServiceDetectsDisguisedPdfMagicBytes() {
        byte[] pdfBytes = "%PDF-1.7\n%fake-image-data-here".getBytes();
        MockMultipartFile disguisedFile = new MockMultipartFile(
                "image", "photo.png", "image/png", pdfBytes
        );

        assertThatThrownBy(() -> ocrService.extractText(disguisedFile))
                .isInstanceOf(InvalidImageException.class)
                .hasMessageContaining("Disguised PDF file detected");
    }

    // -------------------------------------------------------------
    // 3. SSRF payload list for /products/url -> 400
    // -------------------------------------------------------------

    @ParameterizedTest(name = "SSRF payload blocked: {0}")
    @ValueSource(strings = {
            "http://localhost",
            "http://127.0.0.1",
            "http://sub.localhost",
            "http://internal.service.local",
            "http://service.internal",
            "http://router.home.arpa",
            "http://singlelabel",
            "http://metadata.google.internal",
            "http://169.254.169.254",
            "http://2130706433",
            "http://0177.0.0.1",
            "http://0x7f.1",
            "http://[::ffff:127.0.0.1]",
            "http://[::1]",
            "http://[fe80::1%25eth0]",
            "ftp://example.com/test",
            "http://example.com:8080/test",
            "http://admin:secret@example.com/test"
    })
    @DisplayName("SSRF payload list is rejected by UrlSafetyValidator and returns 400")
    void testSsrfPayloadListRejected(String ssrfUrl) throws Exception {
        assertThatThrownBy(() -> urlSafetyValidator.validateUrl(ssrfUrl))
                .isInstanceOf(UrlNotAllowedException.class);

        when(productService.processProductUrl(ssrfUrl))
                .thenThrow(new UrlNotAllowedException("Access to target is prohibited"));

        ProductUrlRequest req = new ProductUrlRequest(ssrfUrl);
        mockMvc.perform(post("/api/v1/products/url")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // -------------------------------------------------------------
    // 4. SQL-ish and % / _ wildcards in name filter do not break or over-match
    // -------------------------------------------------------------

    @Test
    @DisplayName("escapeLike escapes SQL LIKE wildcards (% and _) and backslashes")
    void testSqlLikeWildcardsEscaped() {
        assertThat(ProductSpecs.escapeLike("100% Juice")).isEqualTo("100\\% Juice");
        assertThat(ProductSpecs.escapeLike("product_name")).isEqualTo("product\\_name");
        assertThat(ProductSpecs.escapeLike("back\\slash")).isEqualTo("back\\\\slash");
        assertThat(ProductSpecs.escapeLike("100%_organic")).isEqualTo("100\\%\\_organic");
        assertThat(ProductSpecs.escapeLike("' OR '1'='1")).isEqualTo("' OR '1'='1");
    }

    // -------------------------------------------------------------
    // 5. Sort parameter injection -> 400
    // -------------------------------------------------------------

    @ParameterizedTest(name = "Sort injection rejected: {0}")
    @ValueSource(strings = {
            "passwordHash",
            "id; DROP TABLE products;",
            "sleep(5)",
            "users.email",
            "nonexistent_column,asc"
    })
    @DisplayName("Invalid or injected sort parameter returns 400 Bad Request")
    void testSortParameterInjectionReturns400(String sortParam) throws Exception {
        when(productService.getProducts(any(), any(), eq(0), eq(20), eq(sortParam)))
                .thenThrow(new ValidationFailedException("Invalid sort field: '" + sortParam + "'"));

        mockMvc.perform(get("/api/v1/products")
                        .param("sort", sortParam)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid sort field: '" + sortParam + "'"));
    }
}
