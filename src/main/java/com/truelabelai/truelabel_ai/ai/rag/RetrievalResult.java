package com.truelabelai.truelabel_ai.ai.rag;

import java.util.List;

public record RetrievalResult(
        KnowledgeChunk chunk,
        double score,
        List<String> matchedTerms,
        String matchType
) {
    public RetrievalResult(KnowledgeChunk chunk, double score, List<String> matchedTerms) {
        this(chunk, score, matchedTerms, "HYBRID");
    }
}
