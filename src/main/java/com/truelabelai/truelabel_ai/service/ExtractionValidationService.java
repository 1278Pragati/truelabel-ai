package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;

import java.util.List;

public interface ExtractionValidationService {
    void validateExtraction(ProductExtractionDto extractionDto);
    void validateDomainData(String productName, List<Ingredient> ingredients, List<Claim> claims, Composition composition);
    String normalizeClaimCategory(String rawCategory);
}
