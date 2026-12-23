package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Side-by-side product comparison response including normalized nutrients, nutrient winners, and overall ranking")
public class ProductComparisonResponse {

    @Builder.Default
    @Schema(description = "List of compared product profiles")
    private List<ProductComparisonItem> products = new ArrayList<>();

    @Builder.Default
    @Schema(description = "Map of nutrient keys to list of product IDs achieving best score (lowest for sugar/fat/sodium/calories; highest for protein/fibre; ties included)")
    private Map<String, List<Long>> winners = new LinkedHashMap<>();

    @Builder.Default
    @Schema(description = "Overall product IDs ranked from highest nutrition score to lowest (null scores at the end)", example = "[3, 1, 2]")
    private List<Long> overallRanking = new ArrayList<>();
}
