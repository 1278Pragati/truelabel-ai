package com.truelabelai.truelabel_ai.dto.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExtractedIngredientDto(
    String name,
    String quantity,
    Double percentage
) {}
