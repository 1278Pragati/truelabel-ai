package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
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
@Schema(description = "Deterministic nutrition score and itemized contributing factors")
public class NutritionScore {

    @Schema(description = "Deterministic nutritional score from 0 to 100, or null if basis is UNKNOWN or data confidence is LOW", example = "78")
    private Integer score;

    @Schema(description = "Evaluation confidence level based on core nutrient completeness (HIGH, MEDIUM, LOW)", example = "HIGH")
    private ConfidenceLevel confidence;

    @Builder.Default
    @Schema(description = "List of core nutrients missing from the calculation")
    private List<String> missingNutrients = new ArrayList<>();

    @Schema(description = "Whether the product was evaluated under beverage/liquid thresholds", example = "false")
    private Boolean isLiquid;

    @Builder.Default
    @Schema(description = "Itemized breakdown of bonuses and penalties contributing to the score")
    private List<String> contributingFactors = new ArrayList<>();
}
