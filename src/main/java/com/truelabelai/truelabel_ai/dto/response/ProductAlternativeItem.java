package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.AlternativeSource;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductAlternativeItem {
    private Long id;
    private String productName;
    private String barcode;
    private AlternativeSource source;
    private Integer nutritionScore;
    private Integer scoreDifference;
    private List<String> reasons;
    private NormalizedNutrition normalizedNutrition;
}
