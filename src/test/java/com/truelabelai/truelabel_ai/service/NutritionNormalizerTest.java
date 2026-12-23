package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import com.truelabelai.truelabel_ai.model.Composition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NutritionNormalizerTest {

    private NutritionNormalizer normalizer;

    @BeforeEach
    void setUp() {
        normalizer = new NutritionNormalizer();
    }

    @Test
    @DisplayName("Null composition produces UNKNOWN basis with null values")
    void testNullComposition() {
        NormalizedNutrition result = normalizer.normalize(null);
        assertNotNull(result);
        assertEquals(NutritionBasis.UNKNOWN, result.getBasis());
        assertNull(result.getEnergyKcal());
    }

    @Test
    @DisplayName("Original 'per 100g' in additionalNutrients preserves declared values without scaling")
    void testPer100gBasisOriginal() {
        Composition comp = Composition.builder()
                .servingSize("30g")
                .energyKcal(400.0)
                .proteinG(10.0)
                .carbohydratesG(60.0)
                .totalSugarG(20.0)
                .addedSugarG(15.0)
                .totalFatG(15.0)
                .saturatedFatG(4.0)
                .transFatG(0.1)
                .fibreG(5.0)
                .sodiumMg(300.0)
                .additionalNutrients(Map.of("basis", "per 100g"))
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.PER_100G_ORIGINAL, result.getBasis());
        assertEquals(400.0, result.getEnergyKcal());
        assertEquals(10.0, result.getProteinG());
        assertEquals(60.0, result.getCarbohydratesG());
        assertEquals(20.0, result.getTotalSugarG());
        assertEquals(15.0, result.getAddedSugarG());
        assertEquals(15.0, result.getTotalFatG());
        assertEquals(4.0, result.getSaturatedFatG());
        assertEquals(0.1, result.getTransFatG());
        assertEquals(5.0, result.getFibreG());
        assertEquals(300.0, result.getSodiumMg());
    }

    @Test
    @DisplayName("Standard '30g' serving size scales 3.333x correctly")
    void testServingSize30g() {
        Composition comp = Composition.builder()
                .servingSize("30g")
                .energyKcal(120.0)
                .proteinG(3.0)
                .totalSugarG(6.0)
                .saturatedFatG(1.5)
                .sodiumMg(90.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.CONVERTED_FROM_SERVING, result.getBasis());
        assertEquals(400.0, result.getEnergyKcal()); // 120 * (100 / 30) = 400.0
        assertEquals(10.0, result.getProteinG());    // 3 * (100 / 30) = 10.0
        assertEquals(20.0, result.getTotalSugarG()); // 6 * (100 / 30) = 20.0
        assertEquals(5.0, result.getSaturatedFatG()); // 1.5 * (100 / 30) = 5.0
        assertEquals(300.0, result.getSodiumMg());   // 90 * (100 / 30) = 300.0
    }

    @Test
    @DisplayName("Serving size with whitespace '30 g' scales correctly")
    void testServingSize30WithSpace() {
        Composition comp = Composition.builder()
                .servingSize("30 g")
                .energyKcal(150.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.CONVERTED_FROM_SERVING, result.getBasis());
        assertEquals(500.0, result.getEnergyKcal());
    }

    @Test
    @DisplayName("Milliliter serving size '250ml' treated as 250g")
    void testServingSize250ml() {
        Composition comp = Composition.builder()
                .servingSize("250ml")
                .energyKcal(100.0)
                .totalSugarG(25.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.CONVERTED_FROM_SERVING, result.getBasis());
        assertEquals(40.0, result.getEnergyKcal());  // 100 * (100 / 250) = 40.0
        assertEquals(10.0, result.getTotalSugarG()); // 25 * (100 / 250) = 10.0
    }

    @Test
    @DisplayName("Parenthetical serving size '1 cup (240ml)' extracts 240g")
    void testParentheticalCupServing() {
        Composition comp = Composition.builder()
                .servingSize("1 cup (240ml)")
                .energyKcal(120.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.CONVERTED_FROM_SERVING, result.getBasis());
        assertEquals(50.0, result.getEnergyKcal()); // 120 * (100 / 240) = 50.0
    }

    @Test
    @DisplayName("Parenthetical serving size '2 biscuits (20g)' extracts 20g")
    void testParentheticalBiscuitsServing() {
        Composition comp = Composition.builder()
                .servingSize("2 biscuits (20g)")
                .energyKcal(90.0)
                .proteinG(2.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.CONVERTED_FROM_SERVING, result.getBasis());
        assertEquals(450.0, result.getEnergyKcal()); // 90 * 5 = 450.0
        assertEquals(10.0, result.getProteinG());    // 2 * 5 = 10.0
    }

    @Test
    @DisplayName("Serving size with no recognized unit '2 cookies' results in UNKNOWN basis")
    void testUnitlessServingSizeReturnsUnknown() {
        Composition comp = Composition.builder()
                .servingSize("2 cookies")
                .energyKcal(150.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.UNKNOWN, result.getBasis());
        assertNull(result.getEnergyKcal());
    }

    @Test
    @DisplayName("Zero grams serving '0g' results in UNKNOWN basis")
    void testZeroGramServingReturnsUnknown() {
        Composition comp = Composition.builder()
                .servingSize("0g")
                .energyKcal(0.0)
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.UNKNOWN, result.getBasis());
        assertNull(result.getEnergyKcal());
    }

    @Test
    @DisplayName("Per-100g basis with declared servingSize 30g prevents value inflation")
    void testPer100gBasisWithServingSizePreventsInflation() {
        // Label declares per-100g values (e.g. 450 kcal) along with serving size 30g.
        // With basis marker 'per 100g', values must remain 450 kcal, not 450 * 3.33 = 1500 kcal.
        Composition comp = Composition.builder()
                .servingSize("30g")
                .energyKcal(450.0)
                .proteinG(8.0)
                .totalSugarG(12.0)
                .additionalNutrients(Map.of("basis", "per 100g"))
                .build();

        NormalizedNutrition result = normalizer.normalize(comp);

        assertEquals(NutritionBasis.PER_100G_ORIGINAL, result.getBasis());
        assertEquals(450.0, result.getEnergyKcal(), "Should not inflate energyKcal");
        assertEquals(8.0, result.getProteinG(), "Should not inflate proteinG");
        assertEquals(12.0, result.getTotalSugarG(), "Should not inflate totalSugarG");
    }
}
