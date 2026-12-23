package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Individual product profile in a comparison matrix")
public class ProductComparisonItem {

    @Schema(description = "Product database identifier", example = "1")
    private Long id;

    @Schema(description = "Product trade name", example = "Organic Hazelnut Spread")
    private String name;

    @Schema(description = "EAN / UPC barcode if available", example = "3017620422003")
    private String barcode;

    @Schema(description = "Standardized nutritional profile per 100g")
    private NormalizedNutrition normalizedNutrition;

    @Schema(description = "Original declared nutritional profile per serving (if present)")
    private PerServingNutrition perServingNutrition;

    @Schema(description = "Deterministic nutrition score and scoring factors")
    private NutritionScore nutritionScore;

    @Builder.Default
    @Schema(description = "Detected allergen categories")
    private List<String> allergens = new ArrayList<>();

    @Schema(description = "Count of detected food additives", example = "2")
    private Integer additiveCount;

    @Builder.Default
    @Schema(description = "Detected hidden sugar keywords and disguised sweeteners")
    private List<String> hiddenSugars = new ArrayList<>();

    @Builder.Default
    @Schema(description = "All detected added and disguised sugar terms")
    private List<String> addedSugarTerms = new ArrayList<>();

    @Schema(description = "NOVA food processing grade (1 to 4) if an AI report already exists; null otherwise", example = "3")
    private Integer novaClass;

    @Schema(description = "AI health evaluation score (0 to 100) if an AI report already exists; null otherwise", example = "82")
    private Integer healthScore;
}
