package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProductValidatorTest {

    private final ProductValidator validator = new ProductValidator();

    @Test
    @DisplayName("addedSugarG > totalSugarG throws ValidationFailedException")
    void testAddedSugarExceedsTotalSugar() {
        Composition comp = Composition.builder()
                .totalSugarG(5.0)
                .addedSugarG(10.0)
                .build();

        ValidationFailedException ex = assertThrows(
                ValidationFailedException.class,
                () -> validator.validate(null, null, comp)
        );
        assertTrue(ex.getMessage().contains("Added sugar"));
        assertTrue(ex.getMessage().contains("cannot exceed total sugar"));
    }

    @Test
    @DisplayName("Ingredient percentage 120 throws ValidationFailedException")
    void testIngredientPercentageOver100() {
        List<Ingredient> ingredients = List.of(
                Ingredient.builder().name("Sugar").percentage(120.0).orderIndex(1).build()
        );

        ValidationFailedException ex = assertThrows(
                ValidationFailedException.class,
                () -> validator.validate(ingredients, null, null)
        );
        assertTrue(ex.getMessage().contains("120.00%"));
    }

    @Test
    @DisplayName("Invalid claim category throws ValidationFailedException")
    void testInvalidClaimCategory() {
        List<Claim> claims = List.of(
                Claim.builder().text("High Energy").category("ENERGY").build()
        );

        ValidationFailedException ex = assertThrows(
                ValidationFailedException.class,
                () -> validator.validate(null, claims, null)
        );
        assertTrue(ex.getMessage().contains("ENERGY"));
    }

    @Test
    @DisplayName("Negative nutrient value throws ValidationFailedException")
    void testNegativeNutrientValue() {
        Composition comp = Composition.builder().proteinG(-5.0).build();

        assertThrows(ValidationFailedException.class, () -> validator.validate(null, null, comp));
    }

    @Test
    @DisplayName("Valid ingredients, claims, and composition passes without exception")
    void testValidDataPassesWithoutException() {
        List<Ingredient> ingredients = List.of(
                Ingredient.builder().name("Oats").percentage(60.0).orderIndex(1).build(),
                Ingredient.builder().name("Honey").percentage(10.0).orderIndex(2).build()
        );
        List<Claim> claims = List.of(
                Claim.builder().text("High Fibre").category("FIBRE").build()
        );
        Composition comp = Composition.builder()
                .totalSugarG(10.0)
                .addedSugarG(5.0)
                .proteinG(8.0)
                .energyKcal(200.0)
                .build();

        assertDoesNotThrow(() -> validator.validate(ingredients, claims, comp));
    }
}
