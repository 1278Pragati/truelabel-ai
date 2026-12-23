package com.truelabelai.truelabel_ai.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Composition implements Serializable {
    private String servingSize;
    private Double servingsPerPackage;

    // Common standard fields (null if package doesn't print them)
    private Double energyKcal;
    private Double proteinG;
    private Double carbohydratesG;
    private Double totalSugarG;
    private Double addedSugarG;
    private Double totalFatG;
    private Double saturatedFatG;
    private Double transFatG;
    private Double fibreG;
    private Double sodiumMg;

    // Flexible store for any arbitrary label nutrient (e.g., "Iron": "15mg", "Erythritol": "4g")
    @Builder.Default
    private Map<String, String> additionalNutrients = new HashMap<>();
}