package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.exception.InsufficientLabelDataException;
import com.truelabelai.truelabel_ai.service.impl.HtmlExtractionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HtmlExtractionServiceTest {

    private HtmlExtractionService extractionService;

    @BeforeEach
    void setUp() {
        extractionService = new HtmlExtractionServiceImpl();
    }

    @Test
    @DisplayName("Extracts title, meta description, and visible text from clean HTML")
    void testExtractBasicHtml() {
        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Organic Rolled Oats 500g - Healthy Foods</title>
                    <meta name="description" content="100% whole grain rolled oats with no added sugar or preservatives.">
                </head>
                <body>
                    <header><nav>Navigation links to ignore</nav></header>
                    <main>
                        <h1>Organic Rolled Oats</h1>
                        <p>Ingredients: 100% Whole Grain Rolled Oats.</p>
                        <div class="nutrition">
                            <h3>Nutrition Facts per 100g</h3>
                            <p>Energy: 375 kcal</p>
                            <p>Protein: 12.5g</p>
                            <p>Carbohydrates: 62g</p>
                            <p>Sugars: 1.2g</p>
                            <p>Dietary Fibre: 9.8g</p>
                            <p>Fat: 7g (Saturated: 1.3g)</p>
                            <p>Sodium: 5mg</p>
                        </div>
                    </main>
                    <footer>Footer copyright content to ignore</footer>
                </body>
                </html>
                """;

        String extracted = extractionService.extractProductText(html, "https://example.com/product/oats");

        assertNotNull(extracted);
        assertTrue(extracted.contains("Page Title: Organic Rolled Oats 500g - Healthy Foods"));
        assertTrue(extracted.contains("Meta Description: 100% whole grain rolled oats"));
        assertTrue(extracted.contains("Ingredients: 100% Whole Grain Rolled Oats."));
        assertTrue(extracted.contains("Energy: 375 kcal"));
        assertFalse(extracted.contains("Navigation links to ignore"), "Nav elements should be removed");
        assertFalse(extracted.contains("Footer copyright content to ignore"), "Footer elements should be removed");
    }

    @Test
    @DisplayName("Extracts JSON-LD Product and NutritionInformation structured data when present")
    void testExtractJsonLdData() {
        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Almond Crunch Granola</title>
                    <script type="application/ld+json">
                    {
                      "@context": "https://schema.org",
                      "@type": "Product",
                      "name": "Almond Crunch Granola",
                      "category": "breakfast cereals",
                      "nutrition": {
                        "@type": "NutritionInformation",
                        "servingSize": "40g",
                        "calories": "180 kcal",
                        "sugarContent": "5g",
                        "fiberContent": "4g",
                        "proteinContent": "6g"
                      }
                    }
                    </script>
                </head>
                <body>
                    <p>Delicious almond crunch breakfast cereal with honey and oats.</p>
                </body>
                </html>
                """;

        String extracted = extractionService.extractProductText(html, "https://example.com/product/granola");

        assertNotNull(extracted);
        assertTrue(extracted.contains("Structured Data (JSON-LD):"));
        assertTrue(extracted.contains("\"@type\": \"Product\""));
        assertTrue(extracted.contains("Almond Crunch Granola"));
        assertTrue(extracted.contains("NutritionInformation"));
    }

    @Test
    @DisplayName("Throws InsufficientLabelDataException when HTML is empty or contains no usable text")
    void testInsufficientDataThrows() {
        assertThrows(InsufficientLabelDataException.class,
                () -> extractionService.extractProductText("", "https://example.com"));

        assertThrows(InsufficientLabelDataException.class,
                () -> extractionService.extractProductText("<html><body></body></html>", "https://example.com"));

        assertThrows(InsufficientLabelDataException.class,
                () -> extractionService.extractProductText("<html><body>   Hi   </body></html>", "https://example.com"));
    }

    @Test
    @DisplayName("Truncates text to ~20,000 characters if HTML is excessively large")
    void testTruncateToLimit() {
        String hugeText = "Word ".repeat(10000);
        String html = "<html><head><title>Huge Page</title></head><body>" + hugeText + "</body></html>";

        String extracted = extractionService.extractProductText(html, "https://example.com/huge");

        assertTrue(extracted.length() <= 20000);
    }

    @Test
    @DisplayName("extractProductContext prioritizes nutrition/ingredient label images and extracts embedded storefront JSON")
    void testExtractProductContextImagesAndEmbeddedJson() {
        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Almond Flour & Cacao Cookies</title>
                    <meta property="og:image" content="https://cdn.example.com/cookies-front.jpg">
                    <script id="__NEXT_DATA__" type="application/json">
                    {
                      "props": {
                        "product": {
                          "title": "Almond Flour & Cacao Cookies",
                          "description": "<p>High protein cookies sweetened with coconut sugar.</p>",
                          "ingredients": "Almond Flour, Coconut Sugar, Cacao Powder"
                        }
                      }
                    }
                    </script>
                </head>
                <body>
                    <div class="product-gallery">
                        <img src="/images/logo.svg" alt="Brand Logo">
                        <img src="/images/cookies-lifestyle.jpg" alt="Cookies on plate">
                        <img data-src="https://cdn.example.com/back-nutrition-facts.png" alt="Nutrition Facts and Ingredients Label">
                    </div>
                    <table>
                        <tr><th>Nutrient</th><th>Per 100g</th></tr>
                        <tr><td>Protein</td><td>21.4g</td></tr>
                    </table>
                </body>
                </html>
                """;

        HtmlExtractionService.ExtractedWebPage ctx =
                extractionService.extractProductContext(html, "https://shop.example.com/products/cookies");

        assertNotNull(ctx);
        assertTrue(ctx.textContext().contains("Embedded Product Data:"));
        assertTrue(ctx.textContext().contains("Almond Flour, Coconut Sugar, Cacao Powder"));
        assertTrue(ctx.textContext().contains("Protein | 21.4g"));
        assertFalse(ctx.candidateImageUrls().isEmpty());
        assertEquals("https://cdn.example.com/back-nutrition-facts.png", ctx.candidateImageUrls().get(0));
        assertFalse(ctx.candidateImageUrls().stream().anyMatch(u -> u.contains("logo.svg")));
    }

    @Test
    @DisplayName("extractProductContext allows SPA pages that only have candidate product images")
    void testExtractProductContextAllowsImageOnlySpa() {
        String html = """
                <html>
                <head><meta property="og:image" content="https://cdn.example.com/pack-label.jpg"></head>
                <body><div id="root"></div></body>
                </html>
                """;

        HtmlExtractionService.ExtractedWebPage ctx =
                extractionService.extractProductContext(html, "https://shop.example.com/p/1");

        assertEquals(List.of("https://cdn.example.com/pack-label.jpg"), ctx.candidateImageUrls());
    }
}
