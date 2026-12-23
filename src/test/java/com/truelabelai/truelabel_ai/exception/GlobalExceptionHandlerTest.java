package com.truelabelai.truelabel_ai.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler exceptionHandler;
    private HttpServletRequest request;

    @BeforeEach
    void setUp() {
        exceptionHandler = new GlobalExceptionHandler();
        request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleBarcodeNotFound returns 404 with errorCode and suggestedAction")
    void handleBarcodeNotFound() {
        BarcodeNotFoundException ex = new BarcodeNotFoundException("Barcode 123456 not found");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleBarcodeNotFound(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(404);
        assertThat(body.get("error")).isEqualTo("Not Found");
        assertThat(body.get("message")).isEqualTo("Barcode 123456 not found");
        assertThat(body.get("errorCode")).isEqualTo("BARCODE_NOT_FOUND");
        assertThat(body.get("suggestedAction")).isEqualTo("UPLOAD_LABEL_IMAGE");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
        assertThat(body.get("timestamp")).isNotNull();
    }

    @Test
    @DisplayName("handleNotFound returns 404 for ResourceNotFoundException")
    void handleNotFound() {
        ResourceNotFoundException ex = new ResourceNotFoundException("Product with ID 99 not found");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleNotFound(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(404);
        assertThat(body.get("error")).isEqualTo("Not Found");
        assertThat(body.get("message")).isEqualTo("Product with ID 99 not found");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
        assertThat(body.get("timestamp")).isNotNull();
    }

    @Test
    @DisplayName("handleInvalidImage returns 400 for InvalidImageException")
    void handleInvalidImage() {
        InvalidImageException ex = new InvalidImageException("Unsupported image format");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleInvalidImage(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("message")).isEqualTo("Unsupported image format");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleUrlNotAllowed returns 400 with errorCode for UrlNotAllowedException")
    void handleUrlNotAllowed() {
        UrlNotAllowedException ex = new UrlNotAllowedException("Private IP not permitted");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleUrlNotAllowed(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("message")).isEqualTo("Private IP not permitted");
        assertThat(body.get("errorCode")).isEqualTo("URL_NOT_ALLOWED");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleValidationFailed returns 400 for ValidationFailedException")
    void handleValidationFailed() {
        ValidationFailedException ex = new ValidationFailedException("Validation rule violated");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleValidationFailed(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("message")).isEqualTo("Validation rule violated");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleConflict returns 409 for ConflictException")
    void handleConflict() {
        ConflictException ex = new ConflictException("User email already exists");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleConflict(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(409);
        assertThat(body.get("error")).isEqualTo("Conflict");
        assertThat(body.get("message")).isEqualTo("User email already exists");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleMethodArgumentNotValid returns 400 with fieldErrors map")
    void handleMethodArgumentNotValid() throws Exception {
        Method method = this.getClass().getDeclaredMethod("setUp");
        MethodParameter parameter = new MethodParameter(method, -1);

        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "testObject");
        bindingResult.addError(new FieldError("testObject", "email", "Email is required"));
        bindingResult.addError(new FieldError("testObject", "password", "Password too short"));

        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleMethodArgumentNotValid(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("message")).isEqualTo("Validation failed");
        @SuppressWarnings("unchecked")
        Map<String, String> fieldErrors = (Map<String, String>) body.get("fieldErrors");
        assertThat(fieldErrors).containsEntry("email", "Email is required");
        assertThat(fieldErrors).containsEntry("password", "Password too short");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleHttpMessageNotReadable returns 400 with Malformed or unreadable request body")
    void handleHttpMessageNotReadable() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "JSON parse error: Unexpected character",
                (org.springframework.http.HttpInputMessage) null
        );

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleHttpMessageNotReadable(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("message")).isEqualTo("Malformed or unreadable request body");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleMissingServletRequestParameter returns 400")
    void handleMissingServletRequestParameter() {
        MissingServletRequestParameterException ex = new MissingServletRequestParameterException("targetProductId", "Long");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleMissingParameterOrPart(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat((String) body.get("message")).contains("targetProductId");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleMissingServletRequestPart returns 400")
    void handleMissingServletRequestPart() {
        MissingServletRequestPartException ex = new MissingServletRequestPartException("image");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleMissingParameterOrPart(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat((String) body.get("message")).contains("image");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleMethodArgumentTypeMismatch returns 400")
    void handleMethodArgumentTypeMismatch() throws Exception {
        Method method = this.getClass().getDeclaredMethod("setUp");
        MethodParameter parameter = new MethodParameter(method, -1);
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", Long.class, "id", parameter, new NumberFormatException("For input string: \"abc\"")
        );

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleMethodArgumentTypeMismatch(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleConstraintViolation returns 400")
    void handleConstraintViolation() {
        ConstraintViolationException ex = new ConstraintViolationException("Invalid parameter value", Collections.emptySet());

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleConstraintViolation(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("error")).isEqualTo("Bad Request");
        assertThat(body.get("message")).isEqualTo("Invalid parameter value");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleHttpRequestMethodNotSupported returns 405")
    void handleHttpRequestMethodNotSupported() {
        HttpRequestMethodNotSupportedException ex = new HttpRequestMethodNotSupportedException(
                "POST", List.of("GET", "PUT")
        );

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleHttpRequestMethodNotSupported(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(405);
        assertThat(body.get("error")).isEqualTo("Method Not Allowed");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleHttpMediaTypeNotSupported returns 415")
    void handleHttpMediaTypeNotSupported() {
        HttpMediaTypeNotSupportedException ex = new HttpMediaTypeNotSupportedException(
                MediaType.TEXT_XML, List.of(MediaType.APPLICATION_JSON)
        );

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleHttpMediaTypeNotSupported(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(415);
        assertThat(body.get("error")).isEqualTo("Unsupported Media Type");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleNoResourceFound returns 404")
    void handleNoResourceFound() {
        NoResourceFoundException ex = new NoResourceFoundException(HttpMethod.GET, "/api/v1/unknown", "Resource not found");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleNoResourceFound(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(404);
        assertThat(body.get("error")).isEqualTo("Not Found");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleInvalidExtraction returns 422 for InvalidExtractionException")
    void handleInvalidExtraction() {
        InvalidExtractionException ex = new InvalidExtractionException("Missing mandatory nutrition");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleInvalidExtraction(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(422);
        assertThat(body.get("error")).isEqualTo("Unprocessable Entity");
        assertThat(body.get("message")).isEqualTo("AI extraction failed validation: Missing mandatory nutrition");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleInsufficientLabelData returns 422 with errorCode for InsufficientLabelDataException")
    void handleInsufficientLabelData() {
        InsufficientLabelDataException ex = new InsufficientLabelDataException("No nutrition table found in HTML");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleInsufficientLabelData(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(422);
        assertThat(body.get("error")).isEqualTo("Unprocessable Entity");
        assertThat(body.get("message")).isEqualTo("No nutrition table found in HTML");
        assertThat(body.get("errorCode")).isEqualTo("INSUFFICIENT_LABEL_DATA");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleExtractionParseException returns 502 with safe message")
    void handleExtractionParseException() {
        ExtractionParseException ex = new ExtractionParseException("Upstream returned unusable output");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleExtractionParseException(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(502);
        assertThat(body.get("error")).isEqualTo("Bad Gateway");
        assertThat(body.get("message")).isEqualTo("Upstream returned unusable output");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleExternalServiceException returns 502 with generic message to prevent leak")
    void handleExternalServiceException() {
        ExternalServiceException ex = new ExternalServiceException("Failed to reach Open Food Facts: raw internal server trace");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleExternalServiceException(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(502);
        assertThat(body.get("error")).isEqualTo("Bad Gateway");
        assertThat(body.get("message")).isEqualTo("Upstream service error");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleAiServiceException returns 502 with generic message to prevent leak")
    void handleAiServiceException() {
        AiServiceException ex = new AiServiceException("Gemini Client Error (400): {\"error\": \"raw payload details\"}");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleAiServiceException(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(502);
        assertThat(body.get("error")).isEqualTo("Bad Gateway");
        assertThat(body.get("message")).isEqualTo("AI service is temporarily unavailable");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleAiServiceException with 429 returns 503 and Retry-After header")
    void handleAiServiceExceptionRateLimited() {
        AiServiceException ex = new AiServiceException(
                "Gemini Client Error (429): Resource exhausted",
                true,
                true,
                30
        );

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleAiServiceException(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("30");
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(503);
        assertThat(body.get("error")).isEqualTo("Service Unavailable");
        assertThat(body.get("message")).isEqualTo("AI service is temporarily unavailable");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleMaxSize returns 413 for MaxUploadSizeExceededException")
    void handleMaxSize() {
        MaxUploadSizeExceededException ex = new MaxUploadSizeExceededException(10 * 1024 * 1024);

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleMaxSize(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(413);
        assertThat(body.get("error")).isEqualTo("Payload Too Large");
        assertThat(body.get("message")).isEqualTo("File size exceeds limit (Max: 10MB)");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleUnauthorized returns 401 for UnauthorizedException")
    void handleUnauthorized() {
        UnauthorizedException ex = new UnauthorizedException("Invalid credentials provided");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleUnauthorized(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(401);
        assertThat(body.get("error")).isEqualTo("Unauthorized");
        assertThat(body.get("message")).isEqualTo("Invalid credentials provided");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleAccessDenied returns 403 for AccessDeniedException")
    void handleAccessDenied() {
        AccessDeniedException ex = new AccessDeniedException("Access denied: insufficient permissions");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleAccessDenied(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(403);
        assertThat(body.get("error")).isEqualTo("Forbidden");
        assertThat(body.get("message")).isEqualTo("Access denied: insufficient permissions");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleAuthentication returns 401 for AuthenticationException")
    void handleAuthentication() {
        AuthenticationException ex = new BadCredentialsException("Bad credentials");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleAuthentication(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(401);
        assertThat(body.get("error")).isEqualTo("Unauthorized");
        assertThat(body.get("message")).isEqualTo("Full authentication is required to access this resource");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }

    @Test
    @DisplayName("handleGeneral rethrows AccessDeniedException and AuthenticationException")
    void handleGeneralRethrowsSecurityExceptions() {
        AccessDeniedException denied = new AccessDeniedException("Denied");
        assertThrows(AccessDeniedException.class, () -> exceptionHandler.handleGeneral(denied, request));

        AuthenticationException authEx = new BadCredentialsException("Unauthenticated");
        assertThrows(AuthenticationException.class, () -> exceptionHandler.handleGeneral(authEx, request));
    }

    @Test
    @DisplayName("handleGeneral returns 500 for general unchecked Exception")
    void handleGeneral() {
        RuntimeException ex = new RuntimeException("Unexpected internal failure");

        ResponseEntity<Map<String, Object>> response = exceptionHandler.handleGeneral(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(500);
        assertThat(body.get("error")).isEqualTo("Internal Server Error");
        assertThat(body.get("message")).isEqualTo("Internal server error");
        assertThat(body.get("path")).isEqualTo("/api/v1/test-endpoint");
    }
}
