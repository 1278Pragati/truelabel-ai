package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DataCompletenessTest {

    @Test
    @DisplayName("Product with ingredients, composition, and all required nutrients evaluates to COMPLETE")
    void testCompleteProduct() {
        Product product = Product.builder()
                .productName("Crunchy Granola")
                .barcode("737628064502")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Oats").orderIndex(1).build()))
                .composition(Composition.builder()
                        .energyKcal(350.0)
                        .proteinG(8.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(10.0)
                        .totalFatG(5.0)
                        .saturatedFatG(1.5)
                        .sodiumMg(120.0)
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);

        assertEquals(DataCompleteness.Status.COMPLETE, completeness.getStatus());
        assertTrue(completeness.getMissingFields().isEmpty());
        assertNull(completeness.getHint());
        assertTrue(completeness.isAllergenInfoVerified());
        assertTrue(DataCompleteness.isComplete(product));
    }

    @Test
    @DisplayName("Product with empty ingredients evaluates to PARTIAL with hint")
    void testEmptyIngredientsIsPartial() {
        Product product = Product.builder()
                .productName("Mystery Food")
                .barcode("737628064502")
                .inputType(InputType.BARCODE)
                .ingredients(Collections.emptyList())
                .composition(Composition.builder().energyKcal(150.0).build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);

        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("ingredients"));
        assertNotNull(completeness.getHint());
        assertTrue(completeness.getHint().contains("/label-image"));
        assertFalse(DataCompleteness.isComplete(product));
    }

    @Test
    @DisplayName("Product with null energyKcal evaluates to PARTIAL")
    void testNullEnergyKcalIsPartial() {
        Product product = Product.builder()
                .productName("Nut Bar")
                .barcode("737628064502")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Almonds").build()))
                .composition(Composition.builder().proteinG(12.0).build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);

        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("energyKcal"));
        assertFalse(DataCompleteness.isComplete(product));
    }

    @Test
    @DisplayName("Product with null composition evaluates to PARTIAL")
    void testNullCompositionIsPartial() {
        Product product = Product.builder()
                .productName("Raw Leaf")
                .barcode("737628064502")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Kale").build()))
                .composition(null)
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);

        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("composition"));
        assertTrue(completeness.getMissingFields().contains("energyKcal"));
        assertFalse(DataCompleteness.isComplete(product));
    }

    @Test
    @DisplayName("Product missing sugar evaluates to PARTIAL")
    void testMissingSugarIsPartial() {
        Product product = Product.builder()
                .productName("Crunchy Granola")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .energyKcal(350.0)
                        .proteinG(8.0)
                        .carbohydratesG(60.0)
                        .totalFatG(5.0)
                        .sodiumMg(120.0)
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("sugar"));
    }

    @Test
    @DisplayName("Product missing fat (neither totalFat nor saturatedFat) evaluates to PARTIAL")
    void testMissingFatIsPartial() {
        Product product = Product.builder()
                .productName("Crunchy Granola")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .energyKcal(350.0)
                        .proteinG(8.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(10.0)
                        .sodiumMg(120.0)
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("totalFat"));
        assertTrue(completeness.getMissingFields().contains("saturatedFat"));
    }

    @Test
    @DisplayName("Product with saturatedFat but null totalFat evaluates to PARTIAL")
    void testSaturatedFatAloneDoesNotSatisfyFatRequirement() {
        Product product = Product.builder()
                .productName("Crunchy Granola")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .energyKcal(350.0)
                        .proteinG(8.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(10.0)
                        .saturatedFatG(2.0)
                        .sodiumMg(120.0)
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("totalFat"));
        assertFalse(completeness.getMissingFields().contains("saturatedFat"));
    }

    @Test
    @DisplayName("COMPLETE requires both total fat and saturated fat; missing total fat results in PARTIAL")
    void testMissingTotalFatResultsInPartial() {
        Product product = Product.builder()
                .productName("Crunchy Granola")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .energyKcal(350.0)
                        .proteinG(8.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(10.0)
                        .saturatedFatG(2.0)
                        .sodiumMg(120.0)
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("totalFat"));
        assertTrue(completeness.isAllergenInfoVerified());
    }

    @Test
    @DisplayName("allergenInfoVerified is false when ingredients are empty")
    void testAllergenInfoVerifiedFalseWhenIngredientsMissing() {
        Product product = Product.builder()
                .productName("Mystery Food")
                .ingredients(Collections.emptyList())
                .composition(Composition.builder().energyKcal(150.0).build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertFalse(completeness.isAllergenInfoVerified());
    }

    @Test
    @DisplayName("Product missing sodium evaluates to PARTIAL")
    void testMissingSodiumIsPartial() {
        Product product = Product.builder()
                .productName("Crunchy Granola")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .energyKcal(350.0)
                        .proteinG(8.0)
                        .carbohydratesG(60.0)
                        .totalSugarG(10.0)
                        .totalFatG(5.0)
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("sodium"));
    }

    @Test
    @DisplayName("Composition with only servingSize (e.g. 100g) does not count as having composition values")
    void testServingSizeAloneDoesNotCountAsCompositionValues() {
        Product product = Product.builder()
                .productName("Open Food Facts Default Product")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .servingSize("100g")
                        .build())
                .build();

        DataCompleteness completeness = DataCompleteness.compute(product);
        assertEquals(DataCompleteness.Status.PARTIAL, completeness.getStatus());
        assertTrue(completeness.getMissingFields().contains("composition"));
        assertTrue(completeness.getMissingFields().contains("energyKcal"));
        assertTrue(completeness.getMissingFields().contains("sugar"));
        assertTrue(completeness.getMissingFields().contains("totalFat"));
        assertTrue(completeness.getMissingFields().contains("saturatedFat"));
        assertTrue(completeness.getMissingFields().contains("sodium"));
        assertTrue(completeness.getMissingFields().contains("protein"));
        assertTrue(completeness.getMissingFields().contains("carbohydrates"));
    }
}
