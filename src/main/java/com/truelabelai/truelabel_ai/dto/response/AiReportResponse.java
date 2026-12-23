package com.truelabelai.truelabel_ai.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiReportResponse {
    private Long id;
    private Long productId;
    private Integer healthScore;
    private Integer novaClass;
    private String novaReasoning;
    @Builder.Default
    private List<ClaimVerdict> claimVerdicts = new ArrayList<>();
    private String transparencySummary;
    @Builder.Default
    private List<String> redFlags = new ArrayList<>();
    private LocalDateTime generatedAt;
    private boolean cached;

    @Builder.Default
    private String disclaimer = "AI-generated, informational only, not medical advice.";
    private boolean regenerationThrottled;
    private NutritionScore deterministicNutritionScore;
    private NutritionScore nutritionScore;

    // RAG grounding citations & guardrail metadata
    @Builder.Default
    private List<SourceCitation> citations = new ArrayList<>();
    private String guardrailStatus;
    @Builder.Default
    private List<String> guardrailFlags = new ArrayList<>();

    // Educational structured report (v2+) — optional for backward compatibility with legacy cached reports
    private Integer reportVersion;
    private EducationalReport educationalGuide;

    // Backward-compatibility fields
    private String processingGrade;
    private List<ClaimValidationItem> claimValidationSummary;
    private LocalDateTime createdAt;
}
