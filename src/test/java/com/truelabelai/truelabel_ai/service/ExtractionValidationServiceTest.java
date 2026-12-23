package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.extraction.ExtractedClaimDto;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedIngredientDto;
import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.exception.InvalidExtractionException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.impl.ExtractionValidationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExtractionValidationServiceTest {

    private ExtractionValidationService validationService;

    @BeforeEach
    void setUp() {
        validationService = new ExtractionValidationServiceImpl();
    }

    @Test
    @DisplayName("Valid extraction DTO passes validation")
    void testValidExtractionDto() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Organic Almond Milk",
                List.of(
                        new ExtractedIngredientDto("Water", null, 85.0),
                        new ExtractedIngredientDto("Almonds", null, 12.0)
                ),
                List.of(new ExtractedClaimDto("High Protein", "PROTEIN")),
                new ExtractedCompositionDto(
                        "250ml", 1.0, 120.0, 5.0, 8.0, 4.0, 0.0, 3.0, 0.5, 0.0, 2.0, 80.0,
                        Map.of("Calcium", "120mg")
                )
        );

        assertDoesNotThrow(() -> validationService.validateExtraction(dto));
    }

    @Test
    @DisplayName("Blank or Unknown Product name throws InvalidExtractionException")
    void testInvalidProductName() {
        ProductExtractionDto blankNameDto = new ProductExtractionDto(
                "   ",
                Collections.emptyList(),
                Collections.emptyList(),
                null
        );

        InvalidExtractionException ex1 = assertThrows(InvalidExtractionException.class,
                () -> validationService.validateExtraction(blankNameDto));
        assertTrue(ex1.getMessage().contains("missing or blank"));

        ProductExtractionDto unknownNameDto = new ProductExtractionDto(
                "Unknown Product",
                Collections.emptyList(),
                Collections.emptyList(),
                null
        );

        InvalidExtractionException ex2 = assertThrows(InvalidExtractionException.class,
                () -> validationService.validateExtraction(unknownNameDto));
        assertTrue(ex2.getMessage().contains("could not be recognized"));
    }

    @Test
    @DisplayName("Ingredient with percentage > 100% throws InvalidExtractionException")
    void testIngredientPercentageOver100() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Super Cereal",
                List.of(new ExtractedIngredientDto("Oats", null, 120.0)),
                Collections.emptyList(),
                null
        );

        InvalidExtractionException ex = assertThrows(InvalidExtractionException.class,
                () -> validationService.validateExtraction(dto));
        assertTrue(ex.getMessage().contains("invalid percentage"));
    }

    @Test
    @DisplayName("Sum of ingredient percentages exceeding 100% throws InvalidExtractionException")
    void testIngredientPercentageSumOver100() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Mixed Juice",
                List.of(
                        new ExtractedIngredientDto("Apple Juice", null, 60.0),
                        new ExtractedIngredientDto("Orange Juice", null, 50.0)
                ),
                Collections.emptyList(),
                null
        );

        InvalidExtractionException ex = assertThrows(InvalidExtractionException.class,
                () -> validationService.validateExtraction(dto));
        assertTrue(ex.getMessage().contains("Total sum of ingredient percentages exceeds 100.0%"));
    }

    @Test
    @DisplayName("Negative nutrition metric (e.g. protein or fat) throws InvalidExtractionException")
    void testNegativeNutritionValue() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Protein Bar",
                Collections.emptyList(),
                Collections.emptyList(),
                new ExtractedCompositionDto(
                        "60g", 1.0, 200.0, -5.0, 25.0, 2.0, 0.0, 6.0, 1.0, 0.0, 5.0, 100.0, null
                )
        );

        InvalidExtractionException ex = assertThrows(InvalidExtractionException.class,
                () -> validationService.validateExtraction(dto));
        assertTrue(ex.getMessage().contains("Protein (g) cannot be negative"));
    }

    @Test
    @DisplayName("Added sugar exceeding total sugar throws InvalidExtractionException")
    void testAddedSugarExceedsTotalSugar() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Sweet Soda",
                Collections.emptyList(),
                Collections.emptyList(),
                new ExtractedCompositionDto(
                        "330ml", 1.0, 150.0, 0.0, 35.0, 10.0, 25.0, 0.0, 0.0, 0.0, 0.0, 20.0, null
                )
        );

        InvalidExtractionException ex = assertThrows(InvalidExtractionException.class,
                () -> validationService.validateExtraction(dto));
        assertTrue(ex.getMessage().contains("Added sugar (25.00g) cannot exceed total sugar (10.00g)"));
    }

    @Test
    @DisplayName("Claim categories are normalized and fall back to GENERAL when unrecognized")
    void testClaimCategoryNormalization() {
        assertEquals("PROTEIN", validationService.normalizeClaimCategory("protein"));
        assertEquals("SUGAR", validationService.normalizeClaimCategory("SUGAR"));
        assertEquals("FIBRE", validationService.normalizeClaimCategory("fibre"));
        assertEquals("FAT", validationService.normalizeClaimCategory("Fat"));
        assertEquals("GENERAL", validationService.normalizeClaimCategory("UNRECOGNIZED_CATEGORY"));
        assertEquals("GENERAL", validationService.normalizeClaimCategory(null));
        assertEquals("GENERAL", validationService.normalizeClaimCategory("   "));
    }

    @Test
    @DisplayName("Back-of-pack scan with 'Unknown Product' succeeds if ingredients are extracted")
    void testUnknownProductAllowedWithIngredients() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Unknown Product",
                List.of(new ExtractedIngredientDto("Wheat Flour", null, 60.0)),
                Collections.emptyList(),
                null
        );

        assertDoesNotThrow(() -> validationService.validateExtraction(dto));
        assertDoesNotThrow(() -> validationService.validateDomainData(
                "Unknown Product",
                List.of(Ingredient.builder().name("Wheat Flour").orderIndex(1).build()),
                Collections.emptyList(),
                null
        ));
    }

    @Test
    @DisplayName("Back-of-pack scan with 'Unknown Product' succeeds if composition is extracted")
    void testUnknownProductAllowedWithComposition() {
        ProductExtractionDto dto = new ProductExtractionDto(
                "Unknown Product",
                Collections.emptyList(),
                Collections.emptyList(),
                new ExtractedCompositionDto(
                        "100g", 1.0, 400.0, 10.0, 60.0, 5.0, 0.0, 15.0, 2.0, 0.0, 4.0, 200.0, null
                )
        );

        assertDoesNotThrow(() -> validationService.validateExtraction(dto));
        assertDoesNotThrow(() -> validationService.validateDomainData(
                "Unknown Product",
                Collections.emptyList(),
                Collections.emptyList(),
                Composition.builder().energyKcal(400.0).sodiumMg(200.0).build()
        ));
    }

    @Test
    @DisplayName("All fields empty (blank/unknown name, empty ingredients, empty composition) throws InvalidExtractionException")
    void testAllFieldsEmptyThrowsException() {
        assertThrows(InvalidExtractionException.class, () -> validationService.validateDomainData(
                "Unknown Product",
                Collections.emptyList(),
                Collections.emptyList(),
                null
        ));
        assertThrows(InvalidExtractionException.class, () -> validationService.validateDomainData(
                "   ",
                null,
                Collections.emptyList(),
                Composition.builder().build()
        ));
    }
}
