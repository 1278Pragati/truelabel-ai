package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Authoritative knowledge source citation retrieved via RAG to ground AI responses")
public class SourceCitation {

    @Schema(description = "Unique knowledge chunk identifier", example = "ADDITIVE:E102")
    private String id;

    @Schema(description = "Human-readable title of the source", example = "E102 — Tartrazine")
    private String title;

    @Schema(description = "Knowledge category", example = "ADDITIVE")
    private String category;

    @Schema(description = "Authoritative body or policy source", example = "EFSA, JECFA, FSSAI")
    private String source;

    @Schema(description = "Concise excerpt used for grounding")
    private String snippet;

    @Schema(description = "Retrieval channel that surfaced this source: EXACT, BM25, VECTOR, or HYBRID", example = "EXACT")
    private String matchType;
}
