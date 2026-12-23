package com.truelabelai.truelabel_ai.dto.extraction;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExtractedCompositionDto(
    String basis,
    String servingSize,
    Double servingsPerPackage,
    Double energyKcal,
    Double proteinG,
    Double carbohydratesG,
    @JsonAlias({"sugarsG", "sugarG", "totalSugarsG"}) Double totalSugarG,
    Double addedSugarG,
    @JsonAlias({"fatG", "fatsG"}) Double totalFatG,
    Double saturatedFatG,
    Double transFatG,
    @JsonAlias({"fiberG"}) Double fibreG,
    Double sodiumMg,
    Map<String, Object> additionalNutrients
) {
    public ExtractedCompositionDto(
        String servingSize,
        Double servingsPerPackage,
        Double energyKcal,
        Double proteinG,
        Double carbohydratesG,
        Double totalSugarG,
        Double addedSugarG,
        Double totalFatG,
        Double saturatedFatG,
        Double transFatG,
        Double fibreG,
        Double sodiumMg,
        Map<String, Object> additionalNutrients
    ) {
        this(null, servingSize, servingsPerPackage, energyKcal, proteinG, carbohydratesG,
             totalSugarG, addedSugarG, totalFatG, saturatedFatG, transFatG, fibreG, sodiumMg, additionalNutrients);
    }
}
