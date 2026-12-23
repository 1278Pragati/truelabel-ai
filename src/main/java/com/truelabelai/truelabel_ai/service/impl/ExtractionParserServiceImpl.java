package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedClaimDto;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedIngredientDto;
import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.exception.ExtractionParseException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.ExtractionParserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExtractionParserServiceImpl implements ExtractionParserService {

    private final ObjectMapper objectMapper;

    @Override
    public ProductExtractionDto parseExtraction(String rawText) {
        String cleanJson = cleanJsonText(rawText);
        try {
            return objectMapper.readValue(cleanJson, ProductExtractionDto.class);
        } catch (JsonProcessingException e) {
            log.error("Failed to parse Gemini structured JSON extraction: {}", e.getMessage(), e);
            throw new ExtractionParseException("Upstream returned unusable output", e);
        }
    }

    @Override
    public String extractProductName(String rawText) {
        return extractProductName(parseExtraction(rawText));
    }

    @Override
    public String extractProductName(ProductExtractionDto dto) {
        if (dto == null) {
            return "Unknown Product";
        }
        return (dto.productName() != null && !dto.productName().isBlank()) ? dto.productName().trim() : "Unknown Product";
    }

    @Override
    public List<Ingredient> extractIngredients(String rawText) {
        return extractIngredients(parseExtraction(rawText));
    }

    @Override
    public List<Ingredient> extractIngredients(ProductExtractionDto dto) {
        if (dto == null || dto.ingredients() == null) {
            return new ArrayList<>();
        }
        List<Ingredient> list = new ArrayList<>();
        for (int i = 0; i < dto.ingredients().size(); i++) {
            ExtractedIngredientDto item = dto.ingredients().get(i);
            list.add(Ingredient.builder()
                    .name(item.name())
                    .quantity(item.quantity())
                    .percentage(item.percentage())
                    .orderIndex(i + 1)
                    .build());
        }
        return list;
    }

    @Override
    public List<Claim> extractClaims(String rawText) {
        return extractClaims(parseExtraction(rawText));
    }

    @Override
    public List<Claim> extractClaims(ProductExtractionDto dto) {
        if (dto == null || dto.claims() == null) {
            return new ArrayList<>();
        }
        List<Claim> list = new ArrayList<>();
        for (ExtractedClaimDto claimDto : dto.claims()) {
            list.add(Claim.builder()
                    .text(claimDto.text())
                    .category(claimDto.category() != null ? claimDto.category().trim().toUpperCase() : "GENERAL")
                    .build());
        }
        return list;
    }

    @Override
    public Composition extractComposition(String rawText) {
        return extractComposition(parseExtraction(rawText));
    }

    @Override
    public Composition extractComposition(ProductExtractionDto dto) {
        if (dto == null || dto.composition() == null) {
            return Composition.builder().build();
        }

        ExtractedCompositionDto compDto = dto.composition();
        Map<String, String> additionalNutrients = new HashMap<>();
        if (compDto.additionalNutrients() != null) {
            compDto.additionalNutrients().forEach((k, v) -> {
                if (k != null && v != null) {
                    additionalNutrients.put(k, String.valueOf(v));
                }
            });
        }
        if (compDto.basis() != null && "PER_100G".equalsIgnoreCase(compDto.basis().trim())) {
            additionalNutrients.put("basis", "per 100g");
        }

        return Composition.builder()
                .servingSize(compDto.servingSize())
                .servingsPerPackage(compDto.servingsPerPackage())
                .energyKcal(compDto.energyKcal())
                .proteinG(compDto.proteinG())
                .carbohydratesG(compDto.carbohydratesG())
                .totalSugarG(compDto.totalSugarG())
                .addedSugarG(compDto.addedSugarG())
                .totalFatG(compDto.totalFatG())
                .saturatedFatG(compDto.saturatedFatG())
                .transFatG(compDto.transFatG())
                .fibreG(compDto.fibreG())
                .sodiumMg(compDto.sodiumMg())
                .additionalNutrients(additionalNutrients)
                .build();
    }

    @Override
    public List<String> extractMayContain(String rawText) {
        return extractMayContain(parseExtraction(rawText));
    }

    @Override
    public List<String> extractMayContain(ProductExtractionDto dto) {
        if (dto == null || dto.mayContain() == null) {
            return new ArrayList<>();
        }
        return dto.mayContain().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .toList();
    }

    @Override
    public String extractCategory(String rawText) {
        return extractCategory(parseExtraction(rawText));
    }

    @Override
    public String extractCategory(ProductExtractionDto dto) {
        if (dto == null) {
            return null;
        }
        return (dto.category() != null && !dto.category().isBlank()) ? dto.category().trim() : null;
    }

    private String cleanJsonText(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "{}";
        }
        String trimmed = rawText.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }
}