package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Plain-language AI assistant reply grounded in the product's label data")
public class ProductChatResponse {

    @Schema(description = "Friendly, jargon-free answer based strictly on the product's ingredients, nutrition, and insights")
    private String reply;

    @Schema(description = "Suggested short follow-up questions the user might want to tap")
    private List<String> suggestedQuestions;

    @Schema(description = "Informational disclaimer", example = "AI-generated, informational only, not medical advice.")
    private String disclaimer;

    @Schema(description = "Authoritative RAG sources retrieved to ground this response")
    @Builder.Default
    private List<SourceCitation> citations = List.of();

    @Schema(description = "Guardrail validation outcome: PASSED, MODIFIED, or BLOCKED", example = "PASSED")
    private String guardrailStatus;

    @Schema(description = "Guardrail flags raised during input/output checks, if any")
    @Builder.Default
    private List<String> guardrailFlags = List.of();
}
