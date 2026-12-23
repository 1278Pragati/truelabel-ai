package com.truelabelai.truelabel_ai.dto.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExtractedClaimDto(
    String text,
    String category
) {}
