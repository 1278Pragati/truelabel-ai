package com.truelabelai.truelabel_ai.dto.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.truelabelai.truelabel_ai.dto.response.ClaimValidationItem;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiReportContentDto(
    Integer healthScore,
    String processingGrade,
    List<ClaimValidationItem> claimValidationSummary,
    String transparencySummary
) {}
