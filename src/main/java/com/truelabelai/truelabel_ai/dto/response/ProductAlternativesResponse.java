package com.truelabelai.truelabel_ai.dto.response;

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
public class ProductAlternativesResponse {
    private Long originalProductId;
    private String category;
    private Integer originalNutritionScore;
    @Builder.Default
    private List<ProductAlternativeItem> alternatives = new ArrayList<>();
    @Builder.Default
    private int filteredOutCount = 0;
    private String message;
}
