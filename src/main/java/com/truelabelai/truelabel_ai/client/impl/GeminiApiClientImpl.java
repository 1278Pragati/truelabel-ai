package com.truelabelai.truelabel_ai.client.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.exception.AiServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Slf4j
@Component
public class GeminiApiClientImpl implements GeminiApiClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.api.url}")
    private String apiUrl;

    @Value("${gemini.retry.base-ms:1000}")
    private long baseRetryMs = 1000L;

    public GeminiApiClientImpl(@Qualifier("geminiRestClient") RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    private static final int MAX_ATTEMPTS = 3;

    @Override
    public String generateContentWithVision(String prompt, String mimeType, byte[] imageBytes) {
        return generateContentWithVision(prompt, List.of(new VisionImage(mimeType, imageBytes)));
    }

    @Override
    public String generateContentWithVision(String prompt, List<VisionImage> images) {
        if (images == null || images.isEmpty()) {
            return generateContent(prompt);
        }

        List<Map<String, Object>> parts = new java.util.ArrayList<>();
        parts.add(Map.of("text", prompt));
        for (VisionImage img : images) {
            if (img == null || img.bytes() == null || img.bytes().length == 0) continue;
            String base64Data = Base64.getEncoder().encodeToString(img.bytes());
            parts.add(Map.of("inline_data", Map.of(
                    "mime_type", img.mimeType() != null ? img.mimeType() : "image/jpeg",
                    "data", base64Data
            )));
        }

        Map<String, Object> payload = Map.of(
                "contents", List.of(
                        Map.of("parts", parts)
                ),
                "generationConfig", Map.of(
                        "response_mime_type", "application/json"
                )
        );

        return executeWithRetry(() -> callGeminiApi(payload));
    }

    @Override
    public String generateJson(String prompt) {
        Map<String, Object> payload = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(
                                Map.of("text", prompt)
                        ))
                ),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.2,
                        "maxOutputTokens", 8192
                )
        );

        return executeWithRetry(() -> callGeminiApi(payload));
    }

    @Override
    public String generateContent(String prompt) {
        Map<String, Object> payload = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(
                                Map.of("text", prompt)
                        ))
                ),
                "generationConfig", Map.of(
                        "response_mime_type", "application/json"
                )
        );

        return executeWithRetry(() -> callGeminiApi(payload));
    }

    @Override
    public String generateText(String prompt) {
        Map<String, Object> payload = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(
                                Map.of("text", prompt)
                        ))
                ),
                "generationConfig", Map.of(
                        "temperature", 0.3
                )
        );

        return executeWithRetry(() -> callGeminiApi(payload));
    }

    private String callGeminiApi(Map<String, Object> payload) {
        String responseBody = restClient.post()
                .uri(apiUrl)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
                    String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    boolean isRateLimit = response.getStatusCode().value() == 429;
                    log.error("Gemini 4xx Error [HTTP {}]: {}", response.getStatusCode().value(), body);
                    String retryAfterHeader = response.getHeaders().getFirst("Retry-After");
                    int retryAfterSeconds = 60;
                    if (retryAfterHeader != null) {
                        try {
                            retryAfterSeconds = Integer.parseInt(retryAfterHeader);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    throw new AiServiceException("Gemini Client Error (" + response.getStatusCode().value() + "): " + body, isRateLimit, isRateLimit, retryAfterSeconds);
                })
                .onStatus(HttpStatusCode::is5xxServerError, (request, response) -> {
                    String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    log.error("Gemini 5xx Error [HTTP {}]: {}", response.getStatusCode().value(), body);
                    throw new AiServiceException("Gemini Server Error (" + response.getStatusCode().value() + "): " + body, true);
                })
                .body(String.class);

        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            JsonNode textNode = rootNode.at("/candidates/0/content/parts/0/text");

            if (textNode.isMissingNode()) {
                throw new AiServiceException("Gemini response missing text candidate: " + responseBody, false);
            }

            return textNode.asText().trim();
        } catch (Exception e) {
            if (e instanceof AiServiceException) {
                throw (AiServiceException) e;
            }
            throw new AiServiceException("Failed to deserialize Gemini response: " + e.getMessage(), e, false);
        }
    }

    private String executeWithRetry(Supplier<String> action) {
        long backoffMs = baseRetryMs;

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return action.get();
            } catch (AiServiceException e) {
                if (!e.isRetryable() || attempt == MAX_ATTEMPTS) {
                    log.error("Gemini API call failed (attempt {}/{}, retryable={}): {}",
                            attempt, MAX_ATTEMPTS, e.isRetryable(), e.getMessage());
                    throw e;
                }
                log.warn("Gemini API transient failure on attempt {}/{}. Retrying in {}ms... Reason: {}",
                        attempt, MAX_ATTEMPTS, backoffMs, e.getMessage());
                sleep(backoffMs);
                backoffMs = backoffMs * 2;
            } catch (ResourceAccessException e) {
                if (attempt == MAX_ATTEMPTS) {
                    log.error("Gemini API network timeout exhausted after {} attempts: {}", MAX_ATTEMPTS, e.getMessage());
                    throw new AiServiceException("Gemini connection timed out: " + e.getMessage(), e, true);
                }
                log.warn("Gemini network timeout on attempt {}/{}. Retrying in {}ms...", attempt, MAX_ATTEMPTS, backoffMs);
                sleep(backoffMs);
                backoffMs = backoffMs * 2;
            }
        }
        throw new AiServiceException("Gemini request failed after " + MAX_ATTEMPTS + " attempts", true);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiServiceException("Thread interrupted during retry backoff", e, false);
        }
    }
}
