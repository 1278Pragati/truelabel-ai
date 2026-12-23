package com.truelabelai.truelabel_ai.ai.rag;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
public class KnowledgeBaseLoader {

    private final ObjectMapper objectMapper;
    private final List<KnowledgeChunk> chunks = new ArrayList<>();
    private final Map<String, KnowledgeChunk> chunksById = new LinkedHashMap<>();

    @Autowired
    public KnowledgeBaseLoader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public KnowledgeBaseLoader() {
        this(new ObjectMapper());
    }

    @PostConstruct
    public synchronized void load() {
        if (!chunks.isEmpty()) {
            return;
        }
        loadGuidelines();
        loadAdditives();
        loadAllergens();
        log.info("Loaded {} RAG knowledge chunks into memory index", chunks.size());
    }

    public List<KnowledgeChunk> getChunks() {
        if (chunks.isEmpty()) {
            load();
        }
        return Collections.unmodifiableList(chunks);
    }

    public KnowledgeChunk getById(String id) {
        if (chunksById.isEmpty()) {
            load();
        }
        return id == null ? null : chunksById.get(id.toUpperCase(Locale.ROOT));
    }

    public boolean containsChunkId(String id) {
        return getById(id) != null;
    }

    private void register(KnowledgeChunk chunk) {
        if (chunk == null || chunk.id() == null || chunk.id().isBlank()) {
            return;
        }
        String key = chunk.id().trim().toUpperCase(Locale.ROOT);
        if (!chunksById.containsKey(key)) {
            KnowledgeChunk normalized = new KnowledgeChunk(
                    key,
                    chunk.title(),
                    chunk.category(),
                    chunk.source(),
                    chunk.content(),
                    chunk.keywords() != null ? chunk.keywords() : List.of()
            );
            chunks.add(normalized);
            chunksById.put(key, normalized);
        }
    }

    private void loadGuidelines() {
        try {
            ClassPathResource resource = new ClassPathResource("knowledge/food-label-guidelines.json");
            if (!resource.exists()) {
                log.warn("RAG guidelines resource not found: knowledge/food-label-guidelines.json");
                return;
            }
            try (InputStream is = resource.getInputStream()) {
                List<KnowledgeChunk> loaded = objectMapper.readValue(is, new TypeReference<>() {});
                for (KnowledgeChunk chunk : loaded) {
                    register(chunk);
                }
            }
        } catch (Exception e) {
            log.error("Failed to load RAG guidelines knowledge base: {}", e.getMessage(), e);
        }
    }

    private void loadAdditives() {
        try {
            ClassPathResource resource = new ClassPathResource("data/additives.json");
            if (!resource.exists()) {
                log.warn("Additives catalog not found for RAG indexing: data/additives.json");
                return;
            }
            try (InputStream is = resource.getInputStream()) {
                JsonNode root = objectMapper.readTree(is);
                if (!root.isArray()) {
                    return;
                }
                for (JsonNode node : root) {
                    String code = textOrEmpty(node, "code");
                    String name = textOrEmpty(node, "name");
                    String concern = textOrEmpty(node, "concern");
                    String note = textOrEmpty(node, "note");
                    String source = textOrEmpty(node, "source");
                    if (source.isBlank()) {
                        source = "EFSA, JECFA";
                    }
                    if (code.isBlank() || name.isBlank()) {
                        continue;
                    }

                    List<String> keywords = new ArrayList<>();
                    keywords.add(code.toLowerCase(Locale.ROOT));
                    String numericPart = code.replaceFirst("^[Ee]", "");
                    if (!numericPart.isBlank()) {
                        keywords.add("ins " + numericPart.toLowerCase(Locale.ROOT));
                        keywords.add("ins" + numericPart.toLowerCase(Locale.ROOT));
                        keywords.add("e" + numericPart.toLowerCase(Locale.ROOT));
                    }
                    keywords.add(name.toLowerCase(Locale.ROOT));

                    List<String> aliases = new ArrayList<>();
                    if (node.has("aliases") && node.get("aliases").isArray()) {
                        for (JsonNode a : node.get("aliases")) {
                            if (a.isTextual() && !a.asText().isBlank()) {
                                String alias = a.asText().trim();
                                aliases.add(alias);
                                keywords.add(alias.toLowerCase(Locale.ROOT));
                            }
                        }
                    }

                    StringBuilder content = new StringBuilder();
                    content.append(code).append(" (").append(name).append(")")
                            .append(" — Concern level: ").append(concern.isBlank() ? "UNSPECIFIED" : concern).append(". ");
                    if (!note.isBlank()) {
                        content.append(note).append(" ");
                    }
                    if (!aliases.isEmpty()) {
                        content.append("Also known as: ").append(String.join(", ", aliases)).append(". ");
                    }
                    content.append("Reference authority: ").append(source).append(".");

                    register(new KnowledgeChunk(
                            "ADDITIVE:" + code.toUpperCase(Locale.ROOT),
                            code + " — " + name,
                            "ADDITIVE",
                            source,
                            content.toString().trim(),
                            keywords
                    ));
                }
            }
        } catch (Exception e) {
            log.error("Failed to index additives into RAG knowledge base: {}", e.getMessage(), e);
        }
    }

    private void loadAllergens() {
        try {
            ClassPathResource resource = new ClassPathResource("data/allergens.json");
            if (!resource.exists()) {
                return;
            }
            try (InputStream is = resource.getInputStream()) {
                Map<String, List<String>> allergenMap = objectMapper.readValue(is, new TypeReference<>() {});
                for (Map.Entry<String, List<String>> entry : allergenMap.entrySet()) {
                    String allergen = entry.getKey();
                    List<String> triggers = entry.getValue() != null ? entry.getValue() : List.of();
                    String idSuffix = allergen.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");

                    List<String> keywords = new ArrayList<>();
                    keywords.add(allergen.toLowerCase(Locale.ROOT));
                    keywords.add("allergen");
                    for (String t : triggers) {
                        if (t != null && !t.isBlank()) {
                            keywords.add(t.toLowerCase(Locale.ROOT));
                        }
                    }

                    String sampleTriggers = triggers.stream().limit(15).reduce((a, b) -> a + ", " + b).orElse(allergen);
                    String content = "Major allergen category: " + allergen + ". Common ingredient terms and regional aliases include: "
                            + sampleTriggers + ". Under FSSAI, EU FIC, and Codex rules, intentional presence must be declared clearly; "
                            + "'may contain' or 'traces of' indicates possible cross-contamination.";

                    register(new KnowledgeChunk(
                            "ALLERGEN:" + idSuffix,
                            "Allergen Group — " + allergen,
                            "ALLERGEN",
                            "FSSAI, EU FIC & Codex",
                            content,
                            keywords
                    ));
                }
            }
        } catch (Exception e) {
            log.error("Failed to index allergens into RAG knowledge base: {}", e.getMessage(), e);
        }
    }

    private String textOrEmpty(JsonNode node, String field) {
        return node.hasNonNull(field) && node.get(field).isTextual() ? node.get(field).asText().trim() : "";
    }
}
