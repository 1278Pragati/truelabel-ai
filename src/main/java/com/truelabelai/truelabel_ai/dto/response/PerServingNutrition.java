package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Nutritional values per serving as declared on the product label")
public class PerServingNutrition {

    @Schema(description = "Declared serving size string", example = "30g")
    private String servingSize;

    @Schema(description = "Declared servings per package", example = "10.0")
    private Double servingsPerPackage;

    @Schema(description = "Energy in kcal per serving", example = "75.0")
    private Double energyKcal;

    @Schema(description = "Protein in grams per serving", example = "2.5")
    private Double proteinG;

    @Schema(description = "Carbohydrates in grams per serving", example = "10.5")
    private Double carbohydratesG;

    @Schema(description = "Total sugars in grams per serving", example = "3.6")
    private Double totalSugarG;

    @Schema(description = "Added sugars in grams per serving", example = "1.5")
    private Double addedSugarG;

    @Schema(description = "Total fat in grams per serving", example = "2.7")
    private Double totalFatG;

    @Schema(description = "Saturated fat in grams per serving", example = "0.75")
    private Double saturatedFatG;

    @Schema(description = "Trans fat in grams per serving", example = "0.0")
    private Double transFatG;

    @Schema(description = "Dietary fibre in grams per serving", example = "1.2")
    private Double fibreG;

    @Schema(description = "Sodium in milligrams per serving", example = "105.0")
    private Double sodiumMg;
}
