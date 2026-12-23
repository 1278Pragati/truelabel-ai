package com.truelabelai.truelabel_ai.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class CategoryNormalizerTest {

    @Test
    @DisplayName("Null and blank category returns null")
    void testNullAndBlank() {
        assertNull(CategoryNormalizer.normalize(null));
        assertNull(CategoryNormalizer.normalize(""));
        assertNull(CategoryNormalizer.normalize("   "));
        assertNull(CategoryNormalizer.normalize("en:"));
        assertNull(CategoryNormalizer.normalize("---"));
    }

    @ParameterizedTest
    @CsvSource({
            "'Breakfast Cereals', 'breakfast cereal'",
            "'breakfast cereal', 'breakfast cereal'",
            "'en:breakfast-cereals', 'breakfast cereal'",
            "'en:breakfast_cereals', 'breakfast cereal'",
            "'EN:BREAKFAST-CEREALS', 'breakfast cereal'",
            "'Plant-Based Milks', 'plant based milk'",
            "'en:plant-based-milks', 'plant based milk'",
            "'Dark_Chocolates', 'dark chocolate'",
            "'Potato Chips', 'potato chip'",
            "'Energy Bars', 'energy bar'",
            "'Cookies and Biscuits', 'cookie and biscuit'",
            "'Cheeses', 'cheese'",
            "'Boxes of Chocolates', 'box of chocolate'",
            "'Berries', 'berry'",
            "'Hummus', 'hummus'",
            "'Swiss cheese', 'swiss cheese'",
            "'Snacks', 'snack'",
            "'Oats', 'oat'"
    })
    @DisplayName("Category normalization strips en: prefix, replaces dashes/underscores, lowercases, and singularises plurals")
    void testCategoryNormalization(String input, String expected) {
        assertEquals(expected, CategoryNormalizer.normalize(input));
    }
}
