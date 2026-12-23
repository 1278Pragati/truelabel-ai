package com.truelabelai.truelabel_ai.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.impl.GeminiApiClientImpl;
import com.truelabelai.truelabel_ai.config.RestClientConfig;
import com.truelabelai.truelabel_ai.exception.AiServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiApiClientTest {

    private RestClient.Builder restClientBuilder;
    private MockRestServiceServer mockServer;
    private GeminiApiClientImpl geminiApiClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final String testApiUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
    private final String testApiKey = "test-api-key";

    @BeforeEach
    void setUp() {
        restClientBuilder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        RestClient restClient = restClientBuilder.build();

        geminiApiClient = new GeminiApiClientImpl(restClient, objectMapper);
        ReflectionTestUtils.setField(geminiApiClient, "apiUrl", testApiUrl);
        ReflectionTestUtils.setField(geminiApiClient, "apiKey", testApiKey);
        ReflectionTestUtils.setField(geminiApiClient, "baseRetryMs", 1L);
    }

    @Test
    @DisplayName("HTTP 400 Client Error fails immediately without retrying")
    void testClientErrorFailsImmediately() {
        mockServer.expect(once(), requestTo(testApiUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", testApiKey))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Invalid JSON request payload\"}}"));

        AiServiceException ex = assertThrows(AiServiceException.class, () ->
                geminiApiClient.generateJson("test prompt")
        );

        assertFalse(ex.isRetryable());
        assertTrue(ex.getMessage().contains("Gemini Client Error (400)"));
        mockServer.verify();
    }

    @Test
    @DisplayName("HTTP 429 Rate Limit triggers retry and succeeds on subsequent attempt")
    void testRateLimitTriggersRetryAndSucceeds() {
        // First call fails with 429
        mockServer.expect(once(), requestTo(testApiUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", testApiKey))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Resource exhausted: quota exceeded\"}}"));

        // Second call succeeds
        String successJson = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          { "text": "{\\"healthScore\\": 85}" }
                        ]
                      }
                    }
                  ]
                }
                """;

        mockServer.expect(once(), requestTo(testApiUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", testApiKey))
                .andRespond(withSuccess(successJson, MediaType.APPLICATION_JSON));

        String result = geminiApiClient.generateJson("test prompt");

        assertEquals("{\"healthScore\": 85}", result);
        mockServer.verify();
    }

    @Test
    @DisplayName("HTTP 503 Service Unavailable triggers retries and exhausts attempts")
    void testServer503ExhaustsRetries() {
        // Expect 3 attempts (1 initial + 2 retries)
        mockServer.expect(times(3), requestTo(testApiUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", testApiKey))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Gemini backend overloaded\"}}"));

        AiServiceException ex = assertThrows(AiServiceException.class, () ->
                geminiApiClient.generateJson("test prompt")
        );

        assertTrue(ex.isRetryable());
        assertTrue(ex.getMessage().contains("Gemini Server Error (503)"));
        mockServer.verify();
    }

    @Test
    @DisplayName("HTTP 429 Rate Limit exhausts retries and throws rate-limited AiServiceException")
    void testRateLimitExhaustsRetries() {
        mockServer.expect(times(3), requestTo(testApiUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", testApiKey))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .header("Retry-After", "45")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Resource exhausted: quota exceeded\"}}"));

        AiServiceException ex = assertThrows(AiServiceException.class, () ->
                geminiApiClient.generateJson("test prompt")
        );

        assertTrue(ex.isRetryable());
        assertTrue(ex.isRateLimited());
        assertEquals(45, ex.getRetryAfterSeconds());
        mockServer.verify();
    }

    @Test
    @DisplayName("GeminiApiClient read timeout surfaces as AiServiceException with isRetryable=true")
    void testSlowUpstreamCausesTimeout() throws Exception {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(0), 0);
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {}
            byte[] response = "{\"candidates\":[]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            try {
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
                exchange.close();
            } catch (Exception ignored) {}
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            RestClient timeoutRestClient = RestClientConfig.buildRestClient(500, 50);
            GeminiApiClientImpl client = new GeminiApiClientImpl(timeoutRestClient, objectMapper);
            ReflectionTestUtils.setField(client, "apiUrl", "http://localhost:" + port + "/slow");
            ReflectionTestUtils.setField(client, "apiKey", "test-key");
            ReflectionTestUtils.setField(client, "baseRetryMs", 1L);

            AiServiceException ex = assertThrows(AiServiceException.class, () -> client.generateJson("test prompt"));
            assertTrue(ex.isRetryable(), "AiServiceException must be marked retryable on timeout");
            assertTrue(ex.getMessage().toLowerCase().contains("timed out") || ex.getMessage().toLowerCase().contains("timeout") || ex.getMessage().contains("failed after 3 attempts"));
        } finally {
            server.stop(0);
        }
    }
}
