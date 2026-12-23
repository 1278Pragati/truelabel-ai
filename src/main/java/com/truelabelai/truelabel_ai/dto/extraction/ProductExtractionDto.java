package com.truelabelai.truelabel_ai.dto.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductExtractionDto(
    String productName,
    List<ExtractedIngredientDto> ingredients,
    List<ExtractedClaimDto> claims,
    ExtractedCompositionDto composition,
    List<String> mayContain,
    String category
) {
    public ProductExtractionDto(
            String productName,
            List<ExtractedIngredientDto> ingredients,
            List<ExtractedClaimDto> claims,
            ExtractedCompositionDto composition) {
        this(productName, ingredients, claims, composition, null, null);
    }

    public ProductExtractionDto(
            String productName,
            List<ExtractedIngredientDto> ingredients,
            List<ExtractedClaimDto> claims,
            ExtractedCompositionDto composition,
            List<String> mayContain) {
        this(productName, ingredients, claims, composition, mayContain, null);
    }
}
