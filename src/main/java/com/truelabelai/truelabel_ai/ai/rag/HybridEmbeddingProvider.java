package com.truelabelai.truelabel_ai.ai.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Selects the configured RAG embedding provider:
 * - "local" (default): fast offline subword-hash dense vectors (zero API calls)
 * - "gemini": neural dense embeddings via Gemini batchEmbedContents API, with safe
 *   automatic fallback to local embeddings if no API key is configured or a network error occurs.
 */
@Slf4j
@Component
public class HybridEmbeddingProvider implements EmbeddingProvider {

    private static final int BATCH_SIZE = 64;

    private final String configuredMode;
    private final String apiKey;
    private final String embeddingUrl;
    private final ObjectMapper objectMapper;
    private final LocalHashEmbeddingProvider localFallback;
    private final HttpClient httpClient;
    private volatile boolean externalFailed = false;

    public HybridEmbeddingProvider(
            @Value("${rag.embedding.provider:local}") String configuredMode,
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${rag.embedding.url:https://generativelanguage.googleapis.com/v1beta/models/text-embedding-004:batchEmbedContents}") String embeddingUrl,
            ObjectMapper objectMapper) {
        this.configuredMode = configuredMode != null ? configuredMode.trim().toLowerCase() : "local";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.embeddingUrl = embeddingUrl != null ? embeddingUrl.trim() : "";
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.localFallback = new LocalHashEmbeddingProvider();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public HybridEmbeddingProvider() {
        this("local", "", "", new ObjectMapper());
    }

    @Override
    public float[] embed(String text) {
        if (!useGemini()) {
            return localFallback.embed(text);
        }
        List<float[]> batch = embedBatch(List.of(text == null ? "" : text));
        return batch.isEmpty() ? localFallback.embed(text) : batch.get(0);
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (!useGemini()) {
            return localFallback.embedBatch(texts);
        }

        List<float[]> allEmbeddings = new ArrayList<>(texts.size());
        try {
            String modelName = extractModelName(embeddingUrl);
            for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
                int end = Math.min(texts.size(), start + BATCH_SIZE);
                List<String> slice = texts.subList(start, end);

                List<Map<String, Object>> requests = new ArrayList<>(slice.size());
                for (String t : slice) {
                    Map<String, Object> req = new HashMap<>();
                    req.put("model", modelName);
                    req.put("content", Map.of("parts", List.of(Map.of("text", t == null ? "" : t))));
                    requests.add(req);
                }

                String body = objectMapper.writeValueAsString(Map.of("requests", requests));
                URI uri = URI.create(embeddingUrl + (embeddingUrl.contains("?") ? "&" : "?") + "key=" + apiKey);
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(20))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IllegalStateException("Gemini embeddings HTTP " + response.statusCode());
                }

                JsonNode root = objectMapper.readTree(response.body());
                JsonNode embeddings = root.get("embeddings");
                if (embeddings == null || !embeddings.isArray() || embeddings.size() != slice.size()) {
                    throw new IllegalStateException("Unexpected Gemini batchEmbedContents response shape");
                }
                for (JsonNode emb : embeddings) {
                    JsonNode values = emb.get("values");
                    float[] vec = new float[values.size()];
                    for (int i = 0; i < values.size(); i++) {
                        vec[i] = (float) values.get(i).asDouble();
                    }
                    allEmbeddings.add(vec);
                }
            }
            return allEmbeddings;
        } catch (Exception e) {
            log.warn("Gemini embedding call failed ({}); falling back to {}", e.getMessage(), localFallback.providerName());
            externalFailed = true;
            return localFallback.embedBatch(texts);
        }
    }

    @Override
    public String providerName() {
        return useGemini() ? "gemini-dense-embeddings" : localFallback.providerName();
    }

    @Override
    public boolean isExternal() {
        return useGemini();
    }

    private boolean useGemini() {
        return "gemini".equals(configuredMode) && !apiKey.isBlank() && !embeddingUrl.isBlank() && !externalFailed;
    }

    private String extractModelName(String url) {
        int modelsIdx = url.indexOf("models/");
        if (modelsIdx >= 0) {
            int colonIdx = url.indexOf(':', modelsIdx);
            if (colonIdx > modelsIdx) {
                return url.substring(modelsIdx, colonIdx);
            }
        }
        return "models/text-embedding-004";
    }
}
