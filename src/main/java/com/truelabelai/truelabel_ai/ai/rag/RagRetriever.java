package com.truelabelai.truelabel_ai.ai.rag;

import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.SourceCitation;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Ingredient;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class RagRetriever {

    private static final Set<String> STOPWORDS = Set.of(
            "the", "and", "for", "that", "this", "with", "from", "have", "what", "when", "where",
            "which", "will", "would", "could", "should", "about", "into", "your", "does", "here",
            "are", "was", "were", "been", "being", "they", "them", "their", "then", "than", "also",
            "some", "such", "only", "more", "most", "much", "many", "very", "just", "like", "know",
            "tell", "mean", "good", "bad", "safe", "product", "food", "label", "pack", "item", "can", "not"
    );

    private static final Pattern ADDITIVE_CODE_PATTERN =
            Pattern.compile("(?i)\\b(?:ins\\s*|e-?)(\\d{3,4}[a-z]?)\\b");

    private static final double BM25_K1 = 1.5;
    private static final double BM25_B = 0.75;
    private static final double RRF_K = 60.0;
    private static final double BM25_RRF_WEIGHT = 1.0;
    private static final double VECTOR_RRF_WEIGHT = 0.85;
    private static final double MIN_VECTOR_SIMILARITY = 0.08;
    private static final double EXACT_MATCH_BASE_SCORE = 10.0;

    private final KnowledgeBaseLoader knowledgeBaseLoader;
    private final EmbeddingProvider embeddingProvider;
    private final Map<String, Double> idfMap = new HashMap<>();
    private final List<Map<String, Integer>> docTermFreqs = new ArrayList<>();
    private final List<Integer> docLengths = new ArrayList<>();
    private final List<float[]> docVectors = new ArrayList<>();
    /**
     * Inverted exact-match dictionary mapping normalized ingredient names, additive codes,
     * aliases, and allergen terms (e.g. "tartrazine", "maida", "ins 102", "e471", "whey")
     * to chunk indices for deterministic absolute lookup.
     */
    private final Map<String, List<Integer>> exactTermIndex = new HashMap<>();
    private final Map<String, Pattern> exactTermPatterns = new HashMap<>();
    private List<KnowledgeChunk> indexedChunks = List.of();
    private double avgDocLength = 1.0;

    @Autowired
    public RagRetriever(
            KnowledgeBaseLoader knowledgeBaseLoader,
            @Autowired(required = false) EmbeddingProvider embeddingProvider) {
        this.knowledgeBaseLoader = knowledgeBaseLoader;
        this.embeddingProvider = embeddingProvider != null ? embeddingProvider : new LocalHashEmbeddingProvider();
    }

    public RagRetriever(KnowledgeBaseLoader knowledgeBaseLoader) {
        this(knowledgeBaseLoader, new LocalHashEmbeddingProvider());
    }

    @PostConstruct
    public synchronized void buildIndex() {
        List<KnowledgeChunk> allChunks = knowledgeBaseLoader.getChunks();
        indexedChunks = allChunks;
        docTermFreqs.clear();
        docLengths.clear();
        idfMap.clear();
        docVectors.clear();
        exactTermIndex.clear();
        exactTermPatterns.clear();

        if (allChunks.isEmpty()) {
            avgDocLength = 1.0;
            return;
        }

        Map<String, Integer> docFreq = new HashMap<>();
        List<String> docTextsForEmbedding = new ArrayList<>(allChunks.size());
        long totalLen = 0L;

        for (int i = 0; i < allChunks.size(); i++) {
            KnowledgeChunk chunk = allChunks.get(i);
            String combinedText = chunk.title() + " " + chunk.category() + " " + chunk.source() + " "
                    + String.join(" ", chunk.keywords()) + " " + chunk.content();
            docTextsForEmbedding.add(combinedText);

            // 1. Register exact/absolute dictionary entries for ingredients, additives, allergens, and phrases
            registerExactTermsForChunk(i, chunk);

            // 2. Build BM25 term frequencies
            List<String> tokens = tokenize(combinedText);
            Map<String, Integer> tf = new HashMap<>();
            Set<String> uniqueTerms = new HashSet<>();
            for (String token : tokens) {
                tf.merge(token, 1, Integer::sum);
                uniqueTerms.add(token);
            }
            for (String term : uniqueTerms) {
                docFreq.merge(term, 1, Integer::sum);
            }
            docTermFreqs.add(tf);
            docLengths.add(tokens.size());
            totalLen += tokens.size();
        }

        int n = allChunks.size();
        avgDocLength = Math.max(1.0, (double) totalLen / n);
        for (Map.Entry<String, Integer> entry : docFreq.entrySet()) {
            int df = entry.getValue();
            double idf = Math.log(1.0 + (n - df + 0.5) / (df + 0.5));
            idfMap.put(entry.getKey(), idf);
        }

        // 3. Precompute dense embedding vectors for cosine similarity channel
        List<float[]> vectors = embeddingProvider.embedBatch(docTextsForEmbedding);
        docVectors.addAll(vectors);

        log.info("Built Hybrid RAG index (EXACT + BM25 + VECTOR[{}]) over {} chunks (avgLen={}, vocab={}, exactTerms={})",
                embeddingProvider.providerName(), n, String.format(Locale.ROOT, "%.1f", avgDocLength),
                idfMap.size(), exactTermIndex.size());
    }

    public List<RetrievalResult> retrieve(String query, int topK) {
        if (indexedChunks.isEmpty()) {
            buildIndex();
        }
        if (query == null || query.isBlank() || topK <= 0 || indexedChunks.isEmpty()) {
            return List.of();
        }

        String lowerQuery = normalizeForExact(query);
        List<String> queryTokens = tokenize(query);
        Set<String> explicitAdditiveCodes = extractNormalizedAdditiveCodes(query);
        int n = indexedChunks.size();

        // Channel 1: EXACT / Absolute lookup (ingredient names, aliases, E/INS codes, allergen terms)
        Map<Integer, List<String>> exactHits = new HashMap<>();
        if (!explicitAdditiveCodes.isEmpty()) {
            for (int i = 0; i < n; i++) {
                KnowledgeChunk chunk = indexedChunks.get(i);
                if ("ADDITIVE".equals(chunk.category())) {
                    String chunkCode = chunk.id().replace("ADDITIVE:", "").toUpperCase(Locale.ROOT);
                    if (explicitAdditiveCodes.contains(chunkCode)) {
                        exactHits.computeIfAbsent(i, k -> new ArrayList<>()).add(chunkCode);
                    }
                }
            }
        }
        for (Map.Entry<String, List<Integer>> entry : exactTermIndex.entrySet()) {
            String term = entry.getKey();
            // Fast substring pre-check before word-boundary regex verification
            if (!lowerQuery.contains(term)) {
                continue;
            }
            Pattern pat = exactTermPatterns.computeIfAbsent(term,
                    t -> Pattern.compile("(?<![a-z0-9])" + Pattern.quote(t) + "(?![a-z0-9])"));
            if (pat.matcher(lowerQuery).find()) {
                for (Integer idx : entry.getValue()) {
                    List<String> terms = exactHits.computeIfAbsent(idx, k -> new ArrayList<>());
                    if (!terms.contains(term)) {
                        terms.add(term);
                    }
                }
            }
        }

        // Channel 2: BM25 lexical scoring
        Map<Integer, Double> bm25Scores = new HashMap<>();
        Map<Integer, Set<String>> bm25Terms = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Map<String, Integer> tf = docTermFreqs.get(i);
            int docLen = docLengths.get(i);
            double bm25 = 0.0;
            Set<String> matched = new LinkedHashSet<>();
            for (String term : queryTokens) {
                Integer f = tf.get(term);
                if (f != null && f > 0) {
                    double idf = idfMap.getOrDefault(term, 0.1);
                    double denom = f + BM25_K1 * (1.0 - BM25_B + BM25_B * (docLen / avgDocLength));
                    bm25 += idf * ((f * (BM25_K1 + 1.0)) / denom);
                    matched.add(term);
                }
            }
            if (bm25 > 0.0) {
                KnowledgeChunk chunk = indexedChunks.get(i);
                if (!"ADDITIVE".equals(chunk.category()) && !"ALLERGEN".equals(chunk.category())) {
                    bm25 *= 1.15;
                }
                bm25Scores.put(i, bm25);
                bm25Terms.put(i, matched);
            }
        }
        List<Integer> bm25Ranked = bm25Scores.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .toList();
        Map<Integer, Integer> bm25Ranks = new HashMap<>();
        for (int r = 0; r < bm25Ranked.size(); r++) {
            bm25Ranks.put(bm25Ranked.get(r), r + 1);
        }

        // Channel 3: Dense vector cosine similarity
        Map<Integer, Double> vectorScores = new HashMap<>();
        if (docVectors.size() == n) {
            float[] qVec = embeddingProvider.embed(query);
            for (int i = 0; i < n; i++) {
                double sim = EmbeddingProvider.cosineSimilarity(qVec, docVectors.get(i));
                if (sim >= MIN_VECTOR_SIMILARITY) {
                    vectorScores.put(i, sim);
                }
            }
        }
        List<Integer> vectorRanked = vectorScores.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed())
                .limit(Math.max(25, topK * 4))
                .map(Map.Entry::getKey)
                .toList();
        Map<Integer, Integer> vectorRanks = new HashMap<>();
        for (int r = 0; r < vectorRanked.size(); r++) {
            vectorRanks.put(vectorRanked.get(r), r + 1);
        }

        // Reciprocal Rank Fusion (RRF) + deterministic EXACT priority
        Set<Integer> candidates = new LinkedHashSet<>();
        candidates.addAll(exactHits.keySet());
        candidates.addAll(bm25Ranks.keySet());
        candidates.addAll(vectorRanks.keySet());

        List<RetrievalResult> scored = new ArrayList<>(candidates.size());
        for (Integer idx : candidates) {
            KnowledgeChunk chunk = indexedChunks.get(idx);
            boolean hasExact = exactHits.containsKey(idx);
            boolean hasBm25 = bm25Ranks.containsKey(idx);
            boolean hasVector = vectorRanks.containsKey(idx);

            double fused = 0.0;
            Set<String> matchedTerms = new LinkedHashSet<>();

            if (hasExact) {
                List<String> eTerms = exactHits.get(idx);
                matchedTerms.addAll(eTerms);
                // Multi-word exact phrases & additive code matches score highest
                double exactBonus = EXACT_MATCH_BASE_SCORE;
                for (String et : eTerms) {
                    if (et.matches("E\\d{3,4}[A-Z]?")) {
                        exactBonus += 6.0;
                    } else if (et.contains(" ")) {
                        exactBonus += 2.5;
                    } else {
                        exactBonus += 1.0;
                    }
                }
                fused += exactBonus;
            }
            if (hasBm25) {
                fused += BM25_RRF_WEIGHT * (100.0 / (RRF_K + bm25Ranks.get(idx)));
                matchedTerms.addAll(bm25Terms.get(idx));
            }
            if (hasVector) {
                fused += VECTOR_RRF_WEIGHT * (100.0 / (RRF_K + vectorRanks.get(idx)));
            }

            // Slight preference for compact policy/guideline chunks on tie/close scores
            if (!"ADDITIVE".equals(chunk.category()) && !"ALLERGEN".equals(chunk.category()) && (hasBm25 || hasVector)) {
                fused += 0.15;
            }

            String matchType;
            if (hasExact && (hasBm25 || hasVector)) {
                matchType = "EXACT";
            } else if (hasExact) {
                matchType = "EXACT";
            } else if (hasBm25 && hasVector) {
                matchType = "HYBRID";
            } else if (hasBm25) {
                matchType = "BM25";
            } else {
                matchType = "VECTOR";
            }

            scored.add(new RetrievalResult(chunk, fused, new ArrayList<>(matchedTerms), matchType));
        }

        scored.sort(Comparator.comparingDouble(RetrievalResult::score).reversed());
        return scored.stream().limit(topK).toList();
    }

    /**
     * Exact/absolute dictionary lookup over raw ingredient strings — bypasses fuzzy
     * vector similarity so declared ingredients, E/INS codes, and regional allergen
     * aliases are always matched deterministically.
     */
    public List<RetrievalResult> matchExactIngredients(List<Ingredient> ingredients) {
        if (indexedChunks.isEmpty()) {
            buildIndex();
        }
        if (ingredients == null || ingredients.isEmpty()) {
            return List.of();
        }

        Map<Integer, List<String>> hitsByIdx = new HashMap<>();
        for (Ingredient ing : ingredients) {
            if (ing == null || ing.getName() == null || ing.getName().isBlank()) continue;
            String normalized = normalizeForExact(ing.getName());

            // 1. Exact E/INS code inside ingredient text
            for (String code : extractNormalizedAdditiveCodes(ing.getName())) {
                KnowledgeChunk chunk = knowledgeBaseLoader.getById("ADDITIVE:" + code);
                if (chunk != null) {
                    int idx = indexedChunks.indexOf(chunk);
                    if (idx >= 0) {
                        List<String> terms = hitsByIdx.computeIfAbsent(idx, k -> new ArrayList<>());
                        if (!terms.contains(code)) terms.add(code);
                    }
                }
            }

            // 2. Exact additive name/alias or allergen trigger match (word-boundary safe)
            for (Map.Entry<String, List<Integer>> entry : exactTermIndex.entrySet()) {
                String term = entry.getKey();
                if (!normalized.contains(term)) continue;
                Pattern pat = exactTermPatterns.computeIfAbsent(term,
                        t -> Pattern.compile("(?<![a-z0-9])" + Pattern.quote(t) + "(?![a-z0-9])"));
                if (pat.matcher(normalized).find()) {
                    for (Integer idx : entry.getValue()) {
                        KnowledgeChunk c = indexedChunks.get(idx);
                        if ("ADDITIVE".equals(c.category()) || "ALLERGEN".equals(c.category())) {
                            List<String> terms = hitsByIdx.computeIfAbsent(idx, k -> new ArrayList<>());
                            if (!terms.contains(term)) terms.add(term);
                        }
                    }
                }
            }
        }

        List<RetrievalResult> results = new ArrayList<>(hitsByIdx.size());
        for (Map.Entry<Integer, List<String>> entry : hitsByIdx.entrySet()) {
            KnowledgeChunk chunk = indexedChunks.get(entry.getKey());
            results.add(new RetrievalResult(chunk, 100.0 + entry.getValue().size(), entry.getValue(), "EXACT"));
        }
        results.sort(Comparator.comparingDouble(RetrievalResult::score).reversed());
        return results;
    }

    public List<RetrievalResult> retrieveForProduct(
            Product product,
            ProductInsights insights,
            String userQuery,
            int topK) {
        if (indexedChunks.isEmpty()) {
            buildIndex();
        }
        if (topK <= 0) {
            return List.of();
        }

        List<RetrievalResult> combined = new ArrayList<>();
        List<RetrievalResult> overflowAdditives = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();

        // Reserve room for query/guideline/allergen chunks so additive-heavy labels never starve rules
        int reservedNonAdditiveSlots = topK >= 3 ? Math.min(3, topK / 2) : 0;
        int initialAdditiveCap = Math.max(1, topK - reservedNonAdditiveSlots);

        // Priority 1A: Exact additive chunks detected by deterministic InsightsService
        if (insights != null && insights.getAdditives() != null) {
            for (AdditiveInsight ai : insights.getAdditives()) {
                if (ai == null || ai.getCode() == null) continue;
                String normalizedCode = normalizeAdditiveCode(ai.getCode());
                KnowledgeChunk chunk = knowledgeBaseLoader.getById("ADDITIVE:" + normalizedCode);
                if (chunk != null && seenIds.add(chunk.id())) {
                    RetrievalResult result = new RetrievalResult(chunk, 100.0, List.of(normalizedCode), "EXACT");
                    if (combined.size() < initialAdditiveCap) {
                        combined.add(result);
                    } else {
                        overflowAdditives.add(result);
                    }
                }
            }
        }

        // Priority 1B: Direct EXACT/absolute match over declared ingredients (names, aliases, E/INS, regional allergens)
        if (product != null && product.getIngredients() != null && !product.getIngredients().isEmpty()) {
            for (RetrievalResult exactIngHit : matchExactIngredients(product.getIngredients())) {
                if (seenIds.contains(exactIngHit.chunk().id())) continue;
                boolean isAdditive = "ADDITIVE".equals(exactIngHit.chunk().category());
                if (isAdditive) {
                    seenIds.add(exactIngHit.chunk().id());
                    if (combined.size() < initialAdditiveCap) {
                        combined.add(exactIngHit);
                    } else {
                        overflowAdditives.add(exactIngHit);
                    }
                } else if (combined.size() < topK - 1) {
                    seenIds.add(exactIngHit.chunk().id());
                    combined.add(exactIngHit);
                }
            }
        }

        // Priority 2: User query / product-context Hybrid (EXACT + BM25 + VECTOR RRF) retrieval
        StringBuilder q = new StringBuilder();
        if (userQuery != null && !userQuery.isBlank()) {
            q.append(userQuery).append(" ");
        }
        if (product != null) {
            if (product.getCategory() != null) q.append(product.getCategory()).append(" ");
            if (product.getClaims() != null && !product.getClaims().isEmpty()) {
                q.append("marketing claim verification ");
                for (Claim c : product.getClaims()) {
                    if (c.getText() != null) q.append(c.getText()).append(" ");
                }
            }
            if (product.getIngredients() != null) {
                for (Ingredient ing : product.getIngredients()) {
                    if (ing.getName() != null) q.append(ing.getName()).append(" ");
                }
            }
        }
        if (insights != null) {
            if (insights.getHiddenSugars() != null && !insights.getHiddenSugars().isEmpty()) {
                q.append("hidden added sugar ");
                q.append(String.join(" ", insights.getHiddenSugars())).append(" ");
            }
            if (insights.getAllergens() != null && !insights.getAllergens().isEmpty()) {
                q.append("allergen declaration ");
                q.append(String.join(" ", insights.getAllergens())).append(" ");
            }
            if (insights.getMayContainAllergens() != null && !insights.getMayContainAllergens().isEmpty()) {
                q.append("may contain traces cross-contamination ");
            }
        }
        // Always include core food-label principles for reports when userQuery is empty
        if (userQuery == null || userQuery.isBlank()) {
            q.append("descending ingredient order nova processing fsa sugar sodium saturated fat additive adi");
        }

        List<RetrievalResult> queryHits = retrieve(q.toString(), topK * 3);
        // Prefer policy/guideline/nutrition rules in reserved slots first
        for (RetrievalResult hit : queryHits) {
            if (combined.size() >= topK) break;
            if (!"ADDITIVE".equals(hit.chunk().category()) && seenIds.add(hit.chunk().id())) {
                combined.add(hit);
            }
        }
        // Backfill with remaining exact additives, then remaining hybrid hits
        for (RetrievalResult extra : overflowAdditives) {
            if (combined.size() >= topK) break;
            combined.add(extra);
        }
        for (RetrievalResult hit : queryHits) {
            if (combined.size() >= topK) break;
            if (seenIds.add(hit.chunk().id())) {
                combined.add(hit);
            }
        }

        return combined.stream().limit(topK).toList();
    }

    public String getEmbeddingProviderName() {
        return embeddingProvider.providerName();
    }

    public String formatForPrompt(List<RetrievalResult> results) {
        if (results == null || results.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<RETRIEVED_KNOWLEDGE>\n");
        sb.append("Use the authoritative reference snippets below to ground your explanations. ")
                .append("When referencing a rule or additive fact, do not contradict these sources:\n");
        for (RetrievalResult res : results) {
            KnowledgeChunk c = res.chunk();
            sb.append("[SRC:").append(c.id()).append("] [match:").append(res.matchType()).append("] ")
                    .append(c.title()).append(" (").append(c.source()).append("): ")
                    .append(c.content()).append("\n");
        }
        sb.append("</RETRIEVED_KNOWLEDGE>\n\n");
        return sb.toString();
    }

    public List<SourceCitation> toCitations(List<RetrievalResult> results) {
        if (results == null || results.isEmpty()) {
            return List.of();
        }
        List<SourceCitation> citations = new ArrayList<>();
        for (RetrievalResult res : results) {
            KnowledgeChunk c = res.chunk();
            String snippet = c.content().length() > 180 ? c.content().substring(0, 177) + "..." : c.content();
            citations.add(SourceCitation.builder()
                    .id(c.id())
                    .title(c.title())
                    .category(c.category())
                    .source(c.source())
                    .snippet(snippet)
                    .matchType(res.matchType())
                    .build());
        }
        return citations;
    }

    public boolean isKnownAdditiveCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return false;
        }
        return knowledgeBaseLoader.containsChunkId("ADDITIVE:" + normalizeAdditiveCode(rawCode));
    }

    public int getChunkCount() {
        return indexedChunks.isEmpty() ? knowledgeBaseLoader.getChunks().size() : indexedChunks.size();
    }

    public KnowledgeChunk getChunkById(String id) {
        return knowledgeBaseLoader.getById(id);
    }

    public static String normalizeAdditiveCode(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "")
                .replaceFirst("^INS", "E")
                .replaceFirst("^E-", "E");
        if (!cleaned.startsWith("E") && cleaned.matches("\\d{3,4}[A-Z]?")) {
            cleaned = "E" + cleaned;
        }
        return cleaned;
    }

    private void registerExactTermsForChunk(int idx, KnowledgeChunk chunk) {
        if (chunk.keywords() == null) return;
        for (String rawKw : chunk.keywords()) {
            if (rawKw == null) continue;
            String kw = normalizeForExact(rawKw);
            // Skip overly generic single words so exact index stays high-precision
            if (kw.length() < 3 || STOPWORDS.contains(kw) || kw.equals("allergen") || kw.equals("sugar")
                    || kw.equals("fat") || kw.equals("salt") || kw.equals("milk") || kw.equals("color")
                    || kw.equals("colour") || kw.equals("claim") || kw.equals("who") || kw.equals("fsa")) {
                continue;
            }
            // For allergen chunks keep specific ingredient names/aliases (e.g. "maida", "atta", "casein", "whey", "peanuts")
            // For additive chunks keep E/INS codes, additive names, and aliases
            // For guideline chunks keep multi-word exact phrases only
            boolean isEntityChunk = "ADDITIVE".equals(chunk.category()) || "ALLERGEN".equals(chunk.category());
            if (!isEntityChunk && !kw.contains(" ")) {
                continue;
            }
            exactTermIndex.computeIfAbsent(kw, k -> new ArrayList<>()).add(idx);
        }
        // Also ensure canonical additive name and allergen group name are indexed
        if ("ADDITIVE".equals(chunk.category())) {
            String code = chunk.id().replace("ADDITIVE:", "").toLowerCase(Locale.ROOT);
            exactTermIndex.computeIfAbsent(code, k -> new ArrayList<>()).add(idx);
        } else if ("ALLERGEN".equals(chunk.category()) && chunk.title() != null) {
            String groupName = chunk.title().replaceFirst("^Allergen Group\\s*[—-]\\s*", "");
            String normGroup = normalizeForExact(groupName);
            if (normGroup.length() >= 3) {
                exactTermIndex.computeIfAbsent(normGroup, k -> new ArrayList<>()).add(idx);
            }
        }
    }

    private String normalizeForExact(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s-]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private Set<String> extractNormalizedAdditiveCodes(String text) {
        Set<String> codes = new HashSet<>();
        Matcher matcher = ADDITIVE_CODE_PATTERN.matcher(text);
        while (matcher.find()) {
            codes.add("E" + matcher.group(1).toUpperCase(Locale.ROOT));
        }
        return codes;
    }

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s-]", " ");
        String[] parts = cleaned.split("\\s+");
        List<String> tokens = new ArrayList<>(parts.length);
        for (String p : parts) {
            String t = p.replaceAll("^-+|-+$", "");
            if (t.length() < 2 || STOPWORDS.contains(t)) {
                continue;
            }
            tokens.add(t);
            // Simple singularization for matching plural nouns
            if (t.length() > 4 && t.endsWith("s") && !t.endsWith("ss")) {
                tokens.add(t.substring(0, t.length() - 1));
            }
        }
        return tokens;
    }
}
