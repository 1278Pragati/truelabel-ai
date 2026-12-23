package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.ClaimVerdict;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport;
import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.dto.response.NutritionScore;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EducationalReportEnricherTest {

    private final EducationalReportEnricher enricher = new EducationalReportEnricher();
    private final NutritionNormalizer normalizer = new NutritionNormalizer();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Builds ingredient guide preserving order and never inventing percentages")
    void testIngredientOrderAndNoInventedPercentages() {
        Product product = Product.builder()
                .id(1L)
                .productName("Sample Confection")
                .category("snacks")
                .ingredients(List.of(
                        Ingredient.builder().name("Liquid Glucose").orderIndex(2).build(),
                        Ingredient.builder().name("Sugar").orderIndex(1).build(),
                        Ingredient.builder().name("Milk Solids").percentage(12.0).orderIndex(3).build()
                ))
                .composition(Composition.builder()
                        .totalSugarG(50.0)
                        .saturatedFatG(10.0)
                        .energyKcal(460.0)
                        .additionalNutrients(Map.of("basis", "per 100g"))
                        .build())
                .build();

        ProductInsights insights = ProductInsights.builder()
                .allergens(List.of("Milk"))
                .hiddenSugars(List.of("Liquid Glucose"))
                .additives(List.of(
                        AdditiveInsight.builder().code("E102").name("Tartrazine").concern("HIGH").note("Synthetic yellow dye").source("EFSA, JECFA, FSSAI").build(),
                        AdditiveInsight.builder().code("E903").name("Carnauba Wax").concern("LOW").note("Natural plant glazing wax").source("EFSA, JECFA").build()
                ))
                .build();

        NormalizedNutrition norm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(50.0)
                .saturatedFatG(10.0)
                .energyKcal(460.0)
                .build();

        NutritionScore score = NutritionScore.builder()
                .score(28)
                .confidence(ConfidenceLevel.HIGH)
                .isLiquid(false)
                .contributingFactors(List.of(
                        "Baseline score: 70 pts",
                        "High sugar (50.0g/100g > 22.50g): -15 pts",
                        "High saturated fat (10.0g/100g > 5.00g): -12 pts",
                        "High-risk additives (1 detected): -5 pts",
                        "Hidden sugars (1 detected): -3 pts"
                ))
                .build();

        EducationalReport report = enricher.build(
                product, insights, norm, score, 4, "Ultra-processed formulation",
                "Detailed summary.", List.of("Very high in sugar"), List.of(), null, normalizer
        );

        // OrderIndex respected: Sugar (#1), Liquid Glucose (#2), Milk Solids (#3)
        assertEquals(3, report.getIngredientGuide().getItems().size());
        assertEquals("Sugar", report.getIngredientGuide().getItems().get(0).getName());
        assertEquals(1, report.getIngredientGuide().getItems().get(0).getPosition());
        assertNull(report.getIngredientGuide().getItems().get(0).getDeclaredPercentage(), "Must never invent percentage");
        assertEquals("Liquid Glucose", report.getIngredientGuide().getItems().get(1).getName());
        assertTrue(report.getIngredientGuide().getItems().get(1).isHiddenSugar());
        assertEquals(12.0, report.getIngredientGuide().getItems().get(2).getDeclaredPercentage());
        assertEquals("Milk", report.getIngredientGuide().getItems().get(2).getAllergenFlag());

        // Additives decoded individually
        assertEquals(2, report.getAdditiveGuide().getItems().size());
        assertEquals("E102", report.getAdditiveGuide().getItems().get(0).getCode());
        assertEquals("HIGH", report.getAdditiveGuide().getItems().get(0).getConcernLevel());
        assertEquals("E903", report.getAdditiveGuide().getItems().get(1).getCode());
        assertEquals("LOW", report.getAdditiveGuide().getItems().get(1).getConcernLevel());

        // Nutrition: serving size missing -> perServing must be null, teaspoon conversion grounded
        assertNull(report.getNutritionGuide().getServingSizeGrams());
        assertNotNull(report.getNutritionGuide().getServingLimitationNote());
        assertEquals(12.5, report.getNutritionGuide().getSugarTeaspoonsPer100g());
        assertNull(report.getNutritionGuide().getSugarTeaspoonsPerServing());

        // NOVA has all 4 canonical groups with group 4 highlighted
        assertEquals(4, report.getNovaGuide().getGroups().size());
        assertTrue(report.getNovaGuide().getGroups().get(3).isCurrentProduct());
        assertFalse(report.getNovaGuide().getGroups().get(0).isCurrentProduct());

        // Score factors parsed deterministically
        assertEquals(28, report.getScoreGuide().getScore());
        assertEquals(70, report.getScoreGuide().getBaselinePoints());
        assertEquals(-15, report.getScoreGuide().getFactors().get(1).getPointsDelta());
        assertEquals("PENALTY", report.getScoreGuide().getFactors().get(1).getImpact());
    }

    @Test
    @DisplayName("Merges LLM educational explanations while preserving deterministic numbers and scores")
    void testMergesLlmTextWithoutOverridingGroundTruth() throws Exception {
        Product product = Product.builder()
                .id(2L)
                .productName("Oat Bar")
                .ingredients(List.of(Ingredient.builder().name("Rolled Oats").orderIndex(1).build()))
                .composition(Composition.builder()
                        .servingSize("40g")
                        .totalSugarG(8.0)
                        .additionalNutrients(Map.of("basis", "per 100g"))
                        .build())
                .build();

        NormalizedNutrition norm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(8.0)
                .build();
        NutritionScore score = NutritionScore.builder()
                .score(80)
                .confidence(ConfidenceLevel.HIGH)
                .contributingFactors(List.of("Baseline score: 70 pts", "Source of dietary fibre (4.0g/100g >= 3.0g): +4 pts"))
                .build();

        String llmJson = """
                {
                  "educationalGuide": {
                    "overview": {
                      "headline": "A mostly oat-based snack bar with moderate sugar.",
                      "keyTakeaways": [
                        {"title": "Whole Grain Lead", "detail": "Rolled oats sit first on the label.", "tone": "GOOD"}
                      ]
                    },
                    "ingredientGuide": {
                      "items": [
                        {"position": 1, "name": "Rolled Oats", "declaredPercentage": 99, "plainEnglishExplanation": "Steamed and flattened whole oat groats.", "typicalFunction": "Main base"}
                      ]
                    },
                    "scoreGuide": {
                      "score": 100,
                      "narrative": "Fibre bonus helped lift the score."
                    }
                  }
                }
                """;
        JsonNode root = objectMapper.readTree(llmJson);

        EducationalReport report = enricher.build(
                product, ProductInsights.builder().build(), norm, score, 3, "Minimally bound bar",
                "Summary", List.of(), List.of(new ClaimVerdict("Whole grain", "VERIFIED", "Oats are #1")),
                root, normalizer
        );

        assertEquals("A mostly oat-based snack bar with moderate sugar.", report.getOverview().getHeadline());
        assertEquals("Steamed and flattened whole oat groats.", report.getIngredientGuide().getItems().get(0).getPlainEnglishExplanation());
        assertNull(report.getIngredientGuide().getItems().get(0).getDeclaredPercentage(), "LLM must NOT inject declaredPercentage");
        assertEquals(80, report.getScoreGuide().getScore(), "LLM must NOT override deterministic score");
        assertEquals("Fibre bonus helped lift the score.", report.getScoreGuide().getNarrative());
        assertEquals(0.8, report.getNutritionGuide().getSugarTeaspoonsPerServing());
    }
}
