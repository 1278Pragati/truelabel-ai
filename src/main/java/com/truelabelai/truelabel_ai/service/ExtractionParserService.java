package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;

import java.util.List;

public interface ExtractionParserService {
    ProductExtractionDto parseExtraction(String rawJson);

    String extractProductName(String rawText);
    String extractProductName(ProductExtractionDto dto);

    List<Ingredient> extractIngredients(String rawText);
    List<Ingredient> extractIngredients(ProductExtractionDto dto);

    List<Claim> extractClaims(String rawText);
    List<Claim> extractClaims(ProductExtractionDto dto);

    Composition extractComposition(String rawText);
    Composition extractComposition(ProductExtractionDto dto);

    List<String> extractMayContain(String rawText);
    List<String> extractMayContain(ProductExtractionDto dto);

    String extractCategory(String rawText);
    String extractCategory(ProductExtractionDto dto);
}