package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.exception.ExtractionParseException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.impl.ExtractionParserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExtractionParserServiceTest {

    private ExtractionParserService parserService;

    @BeforeEach
    void setUp() {
        parserService = new ExtractionParserServiceImpl(new ObjectMapper());
    }

    @Test
    @DisplayName("Parse JSON with markdown fences successfully")
    void testParseJsonWithMarkdownFences() {
        String rawJson = """
                ```json
                {
                  "productName": "Oat Crunch Granola",
                  "ingredients": [
                    { "name": "Whole Grain Rolled Oats", "percentage": 65.0 },
                    { "name": "Honey", "percentage": 10.0 }
                  ],
                  "claims": [
                    { "text": "High in Fibre", "category": "FIBRE" }
                  ],
                  "composition": {
                    "servingSize": "45g",
                    "energyKcal": 180.0,
                    "proteinG": 6.0,
                    "carbohydratesG": 28.0,
                    "totalSugarG": 8.0,
                    "addedSugarG": 4.0,
                    "totalFatG": 4.5,
                    "sodiumMg": 50.0,
                    "additionalNutrients": {
                      "Iron": "1.8mg"
                    }
                  }
                }
                ```
                """;

        ProductExtractionDto dto = parserService.parseExtraction(rawJson);
        assertEquals("Oat Crunch Granola", dto.productName());
        assertEquals(2, dto.ingredients().size());

        List<Ingredient> ingredients = parserService.extractIngredients(rawJson);
        assertEquals(2, ingredients.size());
        assertEquals("Whole Grain Rolled Oats", ingredients.get(0).getName());
        assertEquals(1, ingredients.get(0).getOrderIndex());
        assertEquals(65.0, ingredients.get(0).getPercentage());

        List<Claim> claims = parserService.extractClaims(rawJson);
        assertEquals(1, claims.size());
        assertEquals("High in Fibre", claims.get(0).getText());
        assertEquals("FIBRE", claims.get(0).getCategory());

        Composition composition = parserService.extractComposition(rawJson);
        assertEquals("45g", composition.getServingSize());
        assertEquals(180.0, composition.getEnergyKcal());
        assertEquals(6.0, composition.getProteinG());
        assertEquals("1.8mg", composition.getAdditionalNutrients().get("Iron"));

        // Backward compatibility: old format without mayContain parses successfully
        assertNull(dto.mayContain());
        assertTrue(parserService.extractMayContain(rawJson).isEmpty());
    }

    @Test
    @DisplayName("Parse JSON with mayContain allergen statements successfully")
    void testParseJsonWithMayContain() {
        String rawJson = """
                {
                  "productName": "Dark Chocolate Almond Bar",
                  "ingredients": [
                    { "name": "Cocoa Mass", "percentage": 70.0 },
                    { "name": "Almonds", "percentage": 20.0 }
                  ],
                  "claims": [],
                  "mayContain": [
                    "peanuts",
                    "tree nuts",
                    "milk"
                  ],
                  "composition": {
                    "energyKcal": 220.0
                  }
                }
                """;

        ProductExtractionDto dto = parserService.parseExtraction(rawJson);
        assertEquals("Dark Chocolate Almond Bar", dto.productName());
        assertNotNull(dto.mayContain());
        assertEquals(List.of("peanuts", "tree nuts", "milk"), dto.mayContain());

        List<String> extractedMayContain = parserService.extractMayContain(rawJson);
        assertEquals(3, extractedMayContain.size());
        assertEquals(List.of("peanuts", "tree nuts", "milk"), extractedMayContain);
    }

    @Test
    @DisplayName("Parse JSON with category successfully")
    void testParseJsonWithCategory() {
        String rawJson = """
                {
                  "productName": "Instant Ramen Noodles",
                  "category": "instant noodles",
                  "ingredients": [],
                  "composition": {}
                }
                """;
        ProductExtractionDto dto = parserService.parseExtraction(rawJson);
        assertEquals("instant noodles", dto.category());
        assertEquals("instant noodles", parserService.extractCategory(rawJson));
    }

    @Test
    @DisplayName("Missing or null category returns null")
    void testParseJsonMissingCategory() {
        String rawJson = "{\"productName\": \"Plain Water\"}";
        assertNull(parserService.extractCategory(rawJson));
    }

    @Test
    @DisplayName("Invalid JSON throws ExtractionParseException mapped to 502")
    void testParseInvalidJsonThrowsExtractionParseException() {
        String invalidJson = "{ invalid json from gemini }";
        ExtractionParseException ex = assertThrows(ExtractionParseException.class, () ->
                parserService.parseExtraction(invalidJson)
        );
        assertEquals("Upstream returned unusable output", ex.getMessage());
    }

    @Test
    @DisplayName("Parse composition basis PER_100G sets additionalNutrients['basis'] = 'per 100g'")
    void testParseCompositionWithBasisPer100G() {
        String rawJson = """
                {
                  "productName": "Digestive Biscuits",
                  "composition": {
                    "basis": "PER_100G",
                    "servingSize": "25g",
                    "energyKcal": 480.0,
                    "proteinG": 7.0
                  }
                }
                """;

        ProductExtractionDto dto = parserService.parseExtraction(rawJson);
        assertNotNull(dto.composition());
        assertEquals("PER_100G", dto.composition().basis());

        Composition comp = parserService.extractComposition(rawJson);
        assertEquals("25g", comp.getServingSize());
        assertEquals(480.0, comp.getEnergyKcal());
        assertEquals("per 100g", comp.getAdditionalNutrients().get("basis"));
    }

    @Test
    @DisplayName("Parse composition basis PER_SERVING does not set additionalNutrients['basis'] = 'per 100g'")
    void testParseCompositionWithBasisPerServing() {
        String rawJson = """
                {
                  "productName": "Energy Bar",
                  "composition": {
                    "basis": "PER_SERVING",
                    "servingSize": "40g",
                    "energyKcal": 160.0
                  }
                }
                """;

        ProductExtractionDto dto = parserService.parseExtraction(rawJson);
        assertNotNull(dto.composition());
        assertEquals("PER_SERVING", dto.composition().basis());

        Composition comp = parserService.extractComposition(rawJson);
        assertNull(comp.getAdditionalNutrients().get("basis"));
    }

    @Test
    @DisplayName("Overloaded extractX methods work directly with pre-parsed ProductExtractionDto")
    void testOverloadedExtractMethodsFromDto() {
        String rawJson = """
                {
                  "productName": "Choco Bar",
                  "category": "chocolate",
                  "ingredients": [
                    { "name": "Sugar", "percentage": 40.0 },
                    { "name": "Cocoa", "percentage": 30.0 }
                  ],
                  "claims": [
                    { "text": "Rich Cocoa", "category": "GENERAL" }
                  ],
                  "mayContain": ["peanuts"],
                  "composition": {
                    "basis": "PER_100G",
                    "energyKcal": 520.0
                  }
                }
                """;

        ProductExtractionDto dto = parserService.parseExtraction(rawJson);
        assertEquals("Choco Bar", parserService.extractProductName(dto));
        assertEquals("chocolate", parserService.extractCategory(dto));
        assertEquals(2, parserService.extractIngredients(dto).size());
        assertEquals(1, parserService.extractClaims(dto).size());
        assertEquals(1, parserService.extractMayContain(dto).size());
        Composition comp = parserService.extractComposition(dto);
        assertEquals(520.0, comp.getEnergyKcal());
        assertEquals("per 100g", comp.getAdditionalNutrients().get("basis"));
    }
}
