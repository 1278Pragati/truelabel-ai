package com.truelabelai.truelabel_ai.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
@JsonIgnoreProperties(ignoreUnknown = true)
public class EducationalReport {

    private ProductOverviewGuide overview;
    private IngredientEducationGuide ingredientGuide;
    private HiddenIngredientsGuide hiddenIngredients;
    private AdditiveEducationGuide additiveGuide;
    private NutritionEducationGuide nutritionGuide;
    private String claimInvestigationNote;
    private NovaEducationGuide novaGuide;
    private ScoreExplanationGuide scoreGuide;
    private ShopperTakeawaysGuide takeaways;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProductOverviewGuide {
        private String productName;
        private String category;
        private String headline;
        private String introduction;
        private String whatLabelReveals;
        @Builder.Default
        private List<KeyTakeaway> keyTakeaways = new ArrayList<>();
        @Builder.Default
        private List<String> dataLimitations = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class KeyTakeaway {
        private String title;
        private String detail;
        private String tone; // GOOD, WATCH, INFO
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IngredientEducationGuide {
        private String orderingRuleExplanation;
        private String firstThreeSpotlight;
        private String groupedCategoriesNote;
        @Builder.Default
        private List<IngredientExplanation> items = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IngredientExplanation {
        private int position;
        private String name;
        private Double declaredPercentage;
        private String category;
        private String plainEnglishExplanation;
        private String typicalFunction;
        private String nutritionalSignificance;
        private String allergenFlag;
        private boolean hiddenSugar;
        private String limitations;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class HiddenIngredientsGuide {
        private String summary;
        @Builder.Default
        private List<IngredientCategoryGroup> groups = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IngredientCategoryGroup {
        private String category;
        private String label;
        private String whyItMatters;
        @Builder.Default
        private List<GroupedIngredientItem> items = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupedIngredientItem {
        private String name;
        private String role;
        private String nutritionalImpact;
        private boolean addedSugar;
        private String note;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AdditiveEducationGuide {
        private String overview;
        @Builder.Default
        private List<AdditiveExplanation> items = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AdditiveExplanation {
        private String code;
        private String insLabel;
        private String name;
        private String functionalCategory;
        private String concernLevel; // LOW, MEDIUM, HIGH
        private String source;
        private String catalogNote;
        private String plainEnglishPurpose;
        private String roleInThisProduct;
        private String regulatoryAndSafetyContext;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NutritionEducationGuide {
        private String servingSizeDeclared;
        private Double servingSizeGrams;
        private String basisUsed; // PER_100G, CONVERTED_FROM_SERVING, UNKNOWN
        private boolean isLiquid;
        private Double sugarTeaspoonsPer100g;
        private Double sugarTeaspoonsPerServing;
        private String teaspoonAssumptionNote;
        private String servingLimitationNote;
        private String overview;
        @Builder.Default
        private List<NutrientExplanation> nutrients = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NutrientExplanation {
        private String key;
        private String label;
        private String unit;
        private Double valuePer100g;
        private Double valuePerServing;
        private String band; // LOW, MODERATE, HIGH, INFO, MISSING
        private Double benchmarkValue;
        private String benchmarkLabel;
        private String benchmarkSource;
        private Integer percentOfBenchmarkPer100g;
        private Integer percentOfBenchmarkPerServing;
        private String whatItMeans;
        private String whyItMatters;
        private String productInterpretation;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NovaEducationGuide {
        private int assignedClass;
        private String headlineReasoning;
        @Builder.Default
        private List<String> supportingIngredients = new ArrayList<>();
        private String whyItMatters;
        private String whatNovaDoesAndDoesNotTellYou;
        @Builder.Default
        private List<NovaGroupDefinition> groups = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NovaGroupDefinition {
        private int groupNumber;
        private String title;
        private String shortDescription;
        private String examples;
        private boolean currentProduct;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ScoreExplanationGuide {
        private Integer score;
        private String confidence;
        private boolean isLiquid;
        private Integer baselinePoints;
        @Builder.Default
        private List<ScoreFactorItem> factors = new ArrayList<>();
        @Builder.Default
        private List<String> missingNutrients = new ArrayList<>();
        private String narrative;
        private String methodologyNote;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ScoreFactorItem {
        private String label;
        private Integer pointsDelta;
        private String impact; // BASELINE, PENALTY, BONUS, WARNING, CLAMP, INFO
        private String detail;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ShopperTakeawaysGuide {
        @Builder.Default
        private List<String> mostImportantFindings = new ArrayList<>();
        @Builder.Default
        private List<String> whatToWatchOutFor = new ArrayList<>();
        @Builder.Default
        private List<String> claimsToVerifyFurther = new ArrayList<>();
        @Builder.Default
        private List<String> whatToCompareWhenShopping = new ArrayList<>();
        @Builder.Default
        private List<String> whatYouLearned = new ArrayList<>();
        private String finalAssessment;
    }
}
