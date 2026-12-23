package com.truelabelai.truelabel_ai.ai.rag;

import java.util.List;

public record KnowledgeChunk(
        String id,
        String title,
        String category,
        String source,
        String content,
        List<String> keywords
) {
}
