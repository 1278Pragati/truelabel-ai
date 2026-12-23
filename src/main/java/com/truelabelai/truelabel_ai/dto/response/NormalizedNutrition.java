package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Normalized nutritional values standardized to 100g")
public class NormalizedNutrition {

    @Schema(description = "Energy in kcal per 100g", example = "250.0")
    private Double energyKcal;

    @Schema(description = "Protein in grams per 100g", example = "8.5")
    private Double proteinG;

    @Schema(description = "Carbohydrates in grams per 100g", example = "35.0")
    private Double carbohydratesG;

    @Schema(description = "Total sugars in grams per 100g", example = "12.0")
    private Double totalSugarG;

    @Schema(description = "Added sugars in grams per 100g", example = "5.0")
    private Double addedSugarG;

    @Schema(description = "Total fat in grams per 100g", example = "9.0")
    private Double totalFatG;

    @Schema(description = "Saturated fat in grams per 100g", example = "2.5")
    private Double saturatedFatG;

    @Schema(description = "Trans fat in grams per 100g", example = "0.0")
    private Double transFatG;

    @Schema(description = "Dietary fibre in grams per 100g", example = "4.0")
    private Double fibreG;

    @Schema(description = "Sodium in milligrams per 100g", example = "350.0")
    private Double sodiumMg;

    @Schema(description = "Basis of the 100g values", example = "CONVERTED_FROM_SERVING")
    private NutritionBasis basis;

    @Schema(description = "Whether the product is classified as a liquid beverage", example = "false")
    private Boolean isLiquid;
}
