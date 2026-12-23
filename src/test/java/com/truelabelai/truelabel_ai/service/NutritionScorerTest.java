package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.dto.response.NutritionScore;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NutritionScorerTest {

    private NutritionScorer scorer;

    @BeforeEach
    void setUp() {
        scorer = new NutritionScorer();
    }

    @Test
    @DisplayName("UNKNOWN basis produces null score with explanatory factor")
    void testUnknownBasisProducesNullScore() {
        NormalizedNutrition nutrition = NormalizedNutrition.builder()
                .basis(NutritionBasis.UNKNOWN)
                .build();

        NutritionScore result = scorer.calculateScore(nutrition, null);

        assertNull(result.getScore());
        assertFalse(result.getContributingFactors().isEmpty());
        assertTrue(result.getContributingFactors().get(0).contains("cannot be normalized"));
    }

    @Test
    @DisplayName("Neutral nutrition with no additives starts at baseline 70")
    void testBaselineScore() {
        NormalizedNutrition nutrition = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(100.0)
                .proteinG(2.0)
                .totalSugarG(2.0)
                .saturatedFatG(0.5)
                .transFatG(0.0)
                .sodiumMg(50.0)
                .fibreG(1.0)
                .build();

        NutritionScore result = scorer.calculateScore(nutrition, ProductInsights.builder().build());

        assertNotNull(result.getScore());
        assertEquals(70, result.getScore());
    }

    private NormalizedNutrition.NormalizedNutritionBuilder baselineNutrition() {
        return NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(100.0)
                .proteinG(2.0)
                .totalSugarG(2.0)
                .saturatedFatG(0.5)
                .transFatG(0.0)
                .sodiumMg(50.0)
                .fibreG(1.0);
    }

    @Test
    @DisplayName("UK FSA sugar bands apply correct penalties")
    void testSugarBands() {
        // High sugar (>22.5g) -> -15 pts (70 - 15 = 55)
        NormalizedNutrition highSugar = baselineNutrition()
                .totalSugarG(25.0)
                .build();
        assertEquals(55, scorer.calculateScore(highSugar, null).getScore());

        // Moderate sugar (>5.0g and <=22.5g) -> -5 pts (70 - 5 = 65)
        NormalizedNutrition modSugar = baselineNutrition()
                .totalSugarG(10.0)
                .build();
        assertEquals(65, scorer.calculateScore(modSugar, null).getScore());

        // Low sugar (<=5.0g) -> 0 pts (70)
        NormalizedNutrition lowSugar = baselineNutrition()
                .totalSugarG(3.0)
                .build();
        assertEquals(70, scorer.calculateScore(lowSugar, null).getScore());
    }

    @Test
    @DisplayName("UK FSA saturated fat and sodium bands apply correct penalties")
    void testSatFatAndSodiumBands() {
        NormalizedNutrition nutrition = baselineNutrition()
                .saturatedFatG(6.0) // high (>5g): -12 pts
                .sodiumMg(700.0)    // high (>600mg): -12 pts
                .build();

        // 70 - 12 - 12 = 46
        assertEquals(46, scorer.calculateScore(nutrition, null).getScore());
    }

    @Test
    @DisplayName("Trans fat and energy density penalties apply correctly")
    void testTransFatAndEnergyDensity() {
        NormalizedNutrition nutrition = baselineNutrition()
                .transFatG(1.0)     // high (>0.5g): -15 pts
                .energyKcal(500.0)  // very high (>450 kcal): -8 pts
                .build();

        // 70 - 15 - 8 = 47
        assertEquals(47, scorer.calculateScore(nutrition, null).getScore());
    }

    @Test
    @DisplayName("Protein and fibre bonuses add points")
    void testProteinAndFibreBonuses() {
        NormalizedNutrition nutrition = baselineNutrition()
                .proteinG(15.0) // >=12g: +8 pts
                .fibreG(7.0)    // >=6g: +8 pts
                .build();

        // 70 + 8 + 8 = 86
        assertEquals(86, scorer.calculateScore(nutrition, null).getScore());
    }

    @Test
    @DisplayName("High-risk additives and hidden sugars apply penalties")
    void testAdditivesAndHiddenSugarsPenalties() {
        NormalizedNutrition nutrition = baselineNutrition()
                .build();

        ProductInsights insights = ProductInsights.builder()
                .additives(List.of(
                        AdditiveInsight.builder().code("E102").name("Tartrazine").concern("HIGH").build(),
                        AdditiveInsight.builder().code("E300").name("Ascorbic Acid").concern("LOW").build()
                ))
                .hiddenSugars(List.of("maltodextrin", "high fructose corn syrup"))
                .build();

        // 1 HIGH risk additive (-5 pts), 2 hidden sugars (-6 pts)
        // 70 - 5 - 6 = 59
        assertEquals(59, scorer.calculateScore(nutrition, insights).getScore());
    }

    @Test
    @DisplayName("Score is clamped between 0 and 100")
    void testScoreClamping() {
        // Extreme unhealthy profile -> should not go below 0
        NormalizedNutrition unhealthy = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(600.0)   // -8
                .totalSugarG(60.0)   // -15
                .saturatedFatG(25.0) // -12
                .transFatG(5.0)      // -15
                .sodiumMg(2500.0)    // -12
                .build();

        ProductInsights badInsights = ProductInsights.builder()
                .additives(List.of(
                        AdditiveInsight.builder().concern("HIGH").build(),
                        AdditiveInsight.builder().concern("HIGH").build(),
                        AdditiveInsight.builder().concern("HIGH").build(),
                        AdditiveInsight.builder().concern("HIGH").build()
                )) // -20
                .hiddenSugars(List.of("s1", "s2", "s3", "s4", "s5")) // -15
                .build();

        NutritionScore clampedLow = scorer.calculateScore(unhealthy, badInsights);
        assertEquals(0, clampedLow.getScore());

        // Extreme superfood profile -> should not exceed 100
        NormalizedNutrition superfood = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .proteinG(30.0) // +8
                .fibreG(15.0)   // +8
                .totalSugarG(1.0)
                .saturatedFatG(0.2)
                .sodiumMg(20.0)
                .build();

        // 70 + 8 + 8 = 86 (even if starting from higher, capped at 100)
        NutritionScore superScore = scorer.calculateScore(superfood, null);
        assertTrue(superScore.getScore() <= 100);
    }

    @Test
    @DisplayName("Product with low data completeness (<=3 core nutrients) yields null score and LOW confidence")
    void testLowDataReturnsNullScoreWithLowConfidence() {
        // Only energy known -> 1 core nutrient known -> LOW confidence
        NormalizedNutrition onlyEnergy = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(250.0)
                .build();

        NutritionScore result = scorer.calculateScore(onlyEnergy, null);

        assertNull(result.getScore(), "Score must be null when confidence is LOW");
        assertEquals(ConfidenceLevel.LOW, result.getConfidence());
        assertTrue(result.getMissingNutrients().contains("sugar"));
        assertTrue(result.getMissingNutrients().contains("saturated fat"));
        assertTrue(result.getMissingNutrients().contains("sodium"));
        assertTrue(result.getMissingNutrients().contains("protein"));
        assertTrue(result.getMissingNutrients().contains("fibre"));
        assertFalse(result.getMissingNutrients().contains("energy"));
        assertTrue(result.getContributingFactors().stream().anyMatch(f -> f.contains("Not enough nutrition data to score")),
                "Must include explanatory factor 'Not enough nutrition data to score'");
    }

    @Test
    @DisplayName("Product with 4-5 core nutrients yields numeric score with MEDIUM confidence and warning factor")
    void testMediumConfidenceReturnsNumericScoreAndFlaggedFactor() {
        // 4 core nutrients known: energy, sugar, saturated fat, sodium (protein and fibre missing)
        NormalizedNutrition fourKnown = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(150.0)
                .totalSugarG(3.0)
                .saturatedFatG(0.5)
                .sodiumMg(50.0)
                .build();

        NutritionScore result = scorer.calculateScore(fourKnown, null);

        assertNotNull(result.getScore(), "Score should be numeric for MEDIUM confidence");
        assertEquals(ConfidenceLevel.MEDIUM, result.getConfidence());
        assertEquals(2, result.getMissingNutrients().size());
        assertTrue(result.getMissingNutrients().contains("protein"));
        assertTrue(result.getMissingNutrients().contains("fibre"));
        assertTrue(result.getContributingFactors().stream().anyMatch(f -> f.toLowerCase().contains("medium") || f.toLowerCase().contains("warning")),
                "Contributing factors must flag MEDIUM confidence / missing nutrients");
    }

    @Test
    @DisplayName("All 6 core nutrients known yields HIGH confidence")
    void testHighConfidenceAllNutrientsKnown() {
        NormalizedNutrition allSix = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(120.0)
                .totalSugarG(2.0)
                .saturatedFatG(0.5)
                .sodiumMg(60.0)
                .proteinG(4.0)
                .fibreG(2.0)
                .build();

        NutritionScore result = scorer.calculateScore(allSix, null);

        assertNotNull(result.getScore());
        assertEquals(ConfidenceLevel.HIGH, result.getConfidence());
        assertTrue(result.getMissingNutrients().isEmpty());
    }

    @Test
    @DisplayName("Liquids apply per-100ml drink thresholds and flag approximation")
    void testLiquidDrinkThresholdsAndApproximationFactor() {
        // Sugar: 5.0g per 100ml is MODERATE for drinks (>2.5g), but LOW for food (<=5g)
        // Sat fat: 1.0g per 100ml is MODERATE for drinks (>0.75g), but LOW for food (<=1.5g)
        // Sodium: 150mg per 100ml is MODERATE (>120mg)
        NormalizedNutrition liquidNutrition = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(40.0)
                .totalSugarG(5.0)       // Drink moderate: -5 pts
                .saturatedFatG(1.0)     // Drink moderate: -4 pts
                .sodiumMg(150.0)        // Drink moderate: -4 pts
                .proteinG(1.0)
                .fibreG(0.0)
                .isLiquid(true)
                .build();

        // 70 - 5 - 4 - 4 = 57
        NutritionScore result = scorer.calculateScore(liquidNutrition, null);

        assertTrue(result.getIsLiquid(), "isLiquid must be true");
        assertEquals(57, result.getScore(), "Should evaluate against drink thresholds: 70 - 5 (sugar) - 4 (sat fat) - 4 (sodium) = 57");
        assertTrue(result.getContributingFactors().stream().anyMatch(f -> f.toLowerCase().contains("approximate")),
                "Contributing factors must flag approximate ml ≈ g mass conversion");
    }
}
