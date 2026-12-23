package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.TagResult;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.impl.InsightsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InsightsServiceTest {

    private InsightsServiceImpl insightsService;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() {
        insightsService = new InsightsServiceImpl(objectMapper);
        insightsService.init();
    }

    @Test
    @DisplayName("'Wheat flour (maida)' detects gluten allergen and sets GLUTEN_FREE to false")
    void testWheatFlourMaidaDetectsGlutenAndNotGlutenFree() {
        Product product = Product.builder()
                .productName("Biscuits")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Wheat flour (maida)").orderIndex(1).build(),
                        Ingredient.builder().name("Sugar").orderIndex(2).build()
                ))
                .composition(Composition.builder()
                        .carbohydratesG(30.0)
                        .fibreG(1.0)
                        .addedSugarG(10.0)
                        .build())
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Gluten"), "Gluten allergen must be detected for maida");
        TagResult glutenFreeTag = insights.getDietTags().get("GLUTEN_FREE");
        assertNotNull(glutenFreeTag);
        assertFalse(glutenFreeTag.getValue(), "GLUTEN_FREE tag must be false when gluten ingredients present");
    }

    @Test
    @DisplayName("E150d detected from ingredient declaration")
    void testE150dDetected() {
        Product product = Product.builder()
                .productName("Cola Drink")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Carbonated water").orderIndex(1).build(),
                        Ingredient.builder().name("Colour (E150d)").orderIndex(2).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertFalse(insights.getAdditives().isEmpty(), "Additives list should not be empty");
        boolean e150dFound = insights.getAdditives().stream()
                .anyMatch(a -> "E150d".equalsIgnoreCase(a.getCode()));
        assertTrue(e150dFound, "E150d must be detected");

        AdditiveInsight e150d = insights.getAdditives().stream()
                .filter(a -> "E150d".equalsIgnoreCase(a.getCode()))
                .findFirst().orElseThrow();
        assertEquals("HIGH", e150d.getConcern());
    }

    @Test
    @DisplayName("Maltodextrin flagged as hidden sugar and sets DIABETIC_FRIENDLY to false")
    void testMaltodextrinFlaggedAsHiddenSugar() {
        Product product = Product.builder()
                .productName("Energy Bar")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Oats").orderIndex(1).build(),
                        Ingredient.builder().name("maltodextrin").orderIndex(2).build()
                ))
                .composition(Composition.builder()
                        .carbohydratesG(20.0)
                        .addedSugarG(0.0)
                        .build())
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getHiddenSugars().contains("maltodextrin"),
                "Maltodextrin must be flagged in hiddenSugars");
        TagResult diabeticTag = insights.getDietTags().get("DIABETIC_FRIENDLY");
        assertNotNull(diabeticTag);
        assertFalse(diabeticTag.getValue(), "DIABETIC_FRIENDLY must be false when hidden sugar is present");
    }

    @Test
    @DisplayName("Missing nutrition returns null value with 'insufficient data' reason for nutrition-dependent diet tags")
    void testMissingNutritionReturnsNullTags() {
        Product product = Product.builder()
                .productName("Unknown Label")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Rice").orderIndex(1).build()
                ))
                .composition(null)
                .build();

        ProductInsights insights = insightsService.analyze(product);

        TagResult ketoTag = insights.getDietTags().get("KETO");
        assertNotNull(ketoTag);
        assertNull(ketoTag.getValue(), "KETO tag value must be null when nutrition is missing");
        assertEquals("insufficient data", ketoTag.getReason());

        TagResult diabeticTag = insights.getDietTags().get("DIABETIC_FRIENDLY");
        assertNotNull(diabeticTag);
        assertNull(diabeticTag.getValue(), "DIABETIC_FRIENDLY tag value must be null when nutrition is missing");
        assertEquals("insufficient data", diabeticTag.getReason());
    }

    @Test
    @DisplayName("KETO rule: net carbohydrates (carbohydratesG - fibreG) <= 10g per 100g normalized")
    void testKetoTagCalculation() {
        Product ketoProduct = Product.builder()
                .productName("Keto Snack")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Almonds").orderIndex(1).build()))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .carbohydratesG(4.0)
                        .fibreG(1.5)
                        .addedSugarG(0.0)
                        .build())
                .build();

        ProductInsights ketoInsights = insightsService.analyze(ketoProduct);
        assertTrue(ketoInsights.getDietTags().get("KETO").getValue(), "Net carbs 5g/100g <= 10g/100g should be KETO true");
        assertTrue(ketoInsights.getDietTags().get("KETO").getReason().contains("per 100g"));

        Product highCarbProduct = Product.builder()
                .productName("Carb Snack")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Rice").orderIndex(1).build()))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .carbohydratesG(15.0)
                        .fibreG(0.5)
                        .build())
                .build();

        ProductInsights highCarbInsights = insightsService.analyze(highCarbProduct);
        assertFalse(highCarbInsights.getDietTags().get("KETO").getValue(), "Net carbs 29g/100g > 10g/100g should be KETO false");

        Product unknownServingProduct = Product.builder()
                .productName("No Serving Product")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Seeds").orderIndex(1).build()))
                .composition(Composition.builder()
                        .carbohydratesG(5.0)
                        .fibreG(2.0)
                        .build())
                .build();

        ProductInsights unknownServingInsights = insightsService.analyze(unknownServingProduct);
        assertNull(unknownServingInsights.getDietTags().get("KETO").getValue(), "Missing serving size cannot normalize to 100g and must be null");
        assertEquals("insufficient data", unknownServingInsights.getDietTags().get("KETO").getReason());
    }

    @Test
    @DisplayName("Dairy product (ghee/paneer) evaluates vegetarian as true and vegan as false")
    void testDairyProductVegetarianTrueVeganFalse() {
        Product product = Product.builder()
                .productName("Paneer Makhani")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Paneer").orderIndex(1).build(),
                        Ingredient.builder().name("Ghee").orderIndex(2).build(),
                        Ingredient.builder().name("Tomatoes").orderIndex(3).build()
                ))
                .composition(Composition.builder().carbohydratesG(5.0).addedSugarG(0.0).build())
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Milk"), "Milk allergen detected from paneer/ghee");
        assertTrue(insights.getDietTags().get("VEGETARIAN").getValue(), "Paneer and ghee are vegetarian");
        assertFalse(insights.getDietTags().get("VEGAN").getValue(), "Paneer and ghee are not vegan");
    }

    @Test
    @DisplayName("Normalises mayContain synonyms to canonical allergen categories from allergens.json")
    void testNormaliseMayContainSynonymsToAllergenCategories() {
        Product product = Product.builder()
                .productName("Nutty Snack")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Corn meal").orderIndex(1).build()))
                .mayContain(List.of("wheat", "badam", "soya", "shrimp", "tree nuts"))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertNotNull(insights.getMayContainAllergens());
        assertTrue(insights.getMayContainAllergens().contains("Gluten"), "wheat should normalise to Gluten");
        assertTrue(insights.getMayContainAllergens().contains("Tree Nuts"), "badam and tree nuts should normalise to Tree Nuts");
        assertTrue(insights.getMayContainAllergens().contains("Soybeans"), "soya should normalise to Soybeans");
        assertTrue(insights.getMayContainAllergens().contains("Crustaceans"), "shrimp should normalise to Crustaceans");
    }

    @Test
    @DisplayName("GLUTEN_FREE logic Case 1: Direct gluten in ingredients sets GLUTEN_FREE to false with direct reason")
    void testGlutenFreeDirectGlutenInIngredients() {
        Product product = Product.builder()
                .productName("Wheat Wafers")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Wheat flour").orderIndex(1).build()))
                .mayContain(List.of("peanuts"))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        TagResult glutenFreeTag = insights.getDietTags().get("GLUTEN_FREE");
        assertNotNull(glutenFreeTag);
        assertFalse(glutenFreeTag.getValue());
        assertEquals("Contains gluten-containing ingredients", glutenFreeTag.getReason());
    }

    @Test
    @DisplayName("GLUTEN_FREE logic Case 2: Gluten appears only in mayContain sets GLUTEN_FREE to false with cross-contamination risk reason")
    void testGlutenFreeGlutenOnlyInMayContain() {
        Product product = Product.builder()
                .productName("Rice Crisps")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Rice flour").orderIndex(1).build(),
                        Ingredient.builder().name("Sunflower oil").orderIndex(2).build()
                ))
                .mayContain(List.of("wheat", "barley"))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        TagResult glutenFreeTag = insights.getDietTags().get("GLUTEN_FREE");
        assertNotNull(glutenFreeTag);
        assertFalse(glutenFreeTag.getValue());
        assertEquals("May contain traces of gluten (cross-contamination risk)", glutenFreeTag.getReason());
    }

    @Test
    @DisplayName("GLUTEN_FREE logic Case 3: No gluten in ingredients nor mayContain sets GLUTEN_FREE to true")
    void testGlutenFreeNoGlutenAnywhere() {
        Product product = Product.builder()
                .productName("Pure Corn Chips")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Corn masa").orderIndex(1).build(),
                        Ingredient.builder().name("Salt").orderIndex(2).build()
                ))
                .mayContain(List.of("peanuts", "sesame"))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        TagResult glutenFreeTag = insights.getDietTags().get("GLUTEN_FREE");
        assertNotNull(glutenFreeTag);
        assertTrue(glutenFreeTag.getValue());
        assertEquals("No gluten-containing ingredients detected", glutenFreeTag.getReason());
    }

    @Test
    @DisplayName("Detects additive by INS number: INS 621 -> E621 (Monosodium Glutamate)")
    void testDetectsAdditiveByInsNumber() {
        Product product = Product.builder()
                .productName("Instant Noodles")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Wheat flour").orderIndex(1).build(),
                        Ingredient.builder().name("Flavour enhancer (INS 621)").orderIndex(2).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertFalse(insights.getAdditives().isEmpty(), "Additives must not be empty");
        boolean msgFound = insights.getAdditives().stream()
                .anyMatch(a -> "E621".equalsIgnoreCase(a.getCode()));
        assertTrue(msgFound, "INS 621 must be detected as E621");
    }

    @Test
    @DisplayName("Detects additive by aliases: 'MSG' and 'ajinomoto' -> E621")
    void testDetectsAdditiveByAliasesMsgAndAjinomoto() {
        Product product = Product.builder()
                .productName("Fried Rice Seasoning")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Salt").orderIndex(1).build(),
                        Ingredient.builder().name("Ajinomoto").orderIndex(2).build(),
                        Ingredient.builder().name("Spices").orderIndex(3).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        boolean msgFound = insights.getAdditives().stream()
                .anyMatch(a -> "E621".equalsIgnoreCase(a.getCode()));
        assertTrue(msgFound, "Alias 'Ajinomoto' must be detected as E621");
    }

    @Test
    @DisplayName("Detects additive by name: 'tartrazine' -> E102")
    void testDetectsAdditiveByNameTartrazine() {
        Product product = Product.builder()
                .productName("Lemon Drops")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Sugar").orderIndex(1).build(),
                        Ingredient.builder().name("Tartrazine").orderIndex(2).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        boolean tartrazineFound = insights.getAdditives().stream()
                .anyMatch(a -> "E102".equalsIgnoreCase(a.getCode()));
        assertTrue(tartrazineFound, "Tartrazine must be detected as E102");
    }

    @Test
    @DisplayName("Detects Gluten allergen from 'maida'")
    void testDetectsGlutenAllergenFromMaida() {
        Product product = Product.builder()
                .productName("Naan Bread")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Maida").orderIndex(1).build(),
                        Ingredient.builder().name("Water").orderIndex(2).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Gluten"), "Maida must detect Gluten allergen");
        assertFalse(insights.getDietTags().get("GLUTEN_FREE").getValue(), "GLUTEN_FREE must be false for maida");
    }

    @Test
    @DisplayName("Detects Indian allergen synonyms: mungfali, kaju, badam, ghee, paneer, til, besan")
    void testDetectsIndianAllergens() {
        Product product = Product.builder()
                .productName("Indian Sweets Assortment")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Ghee").orderIndex(1).build(),
                        Ingredient.builder().name("Paneer").orderIndex(2).build(),
                        Ingredient.builder().name("Khoya").orderIndex(3).build(),
                        Ingredient.builder().name("Badam").orderIndex(4).build(),
                        Ingredient.builder().name("Kaju").orderIndex(5).build(),
                        Ingredient.builder().name("Mungfali").orderIndex(6).build(),
                        Ingredient.builder().name("Til").orderIndex(7).build(),
                        Ingredient.builder().name("Besan").orderIndex(8).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Milk"), "Ghee/paneer/khoya must detect Milk");
        assertTrue(insights.getAllergens().contains("Tree Nuts"), "Badam/kaju must detect Tree Nuts");
        assertTrue(insights.getAllergens().contains("Peanuts"), "Mungfali must detect Peanuts");
        assertTrue(insights.getAllergens().contains("Sesame"), "Til must detect Sesame");
        assertTrue(insights.getAllergens().contains("Lupin"), "Besan must detect Lupin");
    }

    // 1. Plant-Based Exclusions Tests
    @Test
    @DisplayName("Plant-based milks (coconut, soy, almond, oat) do not trigger Milk allergen and evaluate VEGAN true")
    void testPlantBasedMilksExclusion() {
        Product coconutProduct = Product.builder()
                .productName("Coconut Milk Beverage")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Water").orderIndex(1).build(),
                        Ingredient.builder().name("Coconut milk").orderIndex(2).build(),
                        Ingredient.builder().name("Cane sugar").orderIndex(3).build()
                ))
                .build();
        ProductInsights coconutInsights = insightsService.analyze(coconutProduct);
        assertFalse(coconutInsights.getAllergens().contains("Milk"), "Coconut milk must not trigger Milk allergen");
        assertTrue(coconutInsights.getDietTags().get("VEGAN").getValue(), "Coconut milk product must be VEGAN true");

        Product soyProduct = Product.builder()
                .productName("Soy Milk")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Soy milk").orderIndex(1).build()))
                .build();
        ProductInsights soyInsights = insightsService.analyze(soyProduct);
        assertFalse(soyInsights.getAllergens().contains("Milk"), "Soy milk must not trigger Milk allergen");
        assertTrue(soyInsights.getAllergens().contains("Soybeans"), "Soy milk must trigger Soybeans allergen");
        assertTrue(soyInsights.getDietTags().get("VEGAN").getValue(), "Soy milk must be VEGAN true");

        Product almondOatProduct = Product.builder()
                .productName("Almond & Oat Blend")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Almond milk").orderIndex(1).build(),
                        Ingredient.builder().name("Oat milk").orderIndex(2).build()
                ))
                .build();
        ProductInsights blendInsights = insightsService.analyze(almondOatProduct);
        assertFalse(blendInsights.getAllergens().contains("Milk"), "Almond & oat milk must not trigger Milk allergen");
        assertTrue(blendInsights.getDietTags().get("VEGAN").getValue(), "Almond & oat milk blend must be VEGAN true");
    }

    @Test
    @DisplayName("Plant-based butters (cocoa butter, shea butter, nut butters) do not trigger Milk allergen")
    void testPlantBasedButtersExclusion() {
        Product darkChocolate = Product.builder()
                .productName("Dark Chocolate")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Cocoa mass").orderIndex(1).build(),
                        Ingredient.builder().name("Cocoa butter").orderIndex(2).build(),
                        Ingredient.builder().name("Shea butter").orderIndex(3).build(),
                        Ingredient.builder().name("Nut butter").orderIndex(4).build()
                ))
                .build();
        ProductInsights chocolateInsights = insightsService.analyze(darkChocolate);
        assertFalse(chocolateInsights.getAllergens().contains("Milk"), "Cocoa/shea/nut butter must not trigger Milk allergen");
        assertTrue(chocolateInsights.getDietTags().get("VEGAN").getValue(), "Cocoa/shea/nut butter must evaluate VEGAN true");
    }

    @Test
    @DisplayName("Peanut butter triggers Peanuts allergen but NOT Milk allergen, and evaluates VEGAN true")
    void testPeanutButterTriggersPeanutsNotMilk() {
        Product pbProduct = Product.builder()
                .productName("Pure Peanut Butter")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Peanut butter").orderIndex(1).build(),
                        Ingredient.builder().name("Sea salt").orderIndex(2).build()
                ))
                .build();
        ProductInsights pbInsights = insightsService.analyze(pbProduct);
        assertTrue(pbInsights.getAllergens().contains("Peanuts"), "Peanut butter must trigger Peanuts allergen");
        assertFalse(pbInsights.getAllergens().contains("Milk"), "Peanut butter must not trigger Milk allergen");
        assertTrue(pbInsights.getDietTags().get("VEGAN").getValue(), "Pure peanut butter must be VEGAN true");
    }

    @Test
    @DisplayName("Cream of tartar, coconut cream, eggplant, butternut do not trigger Milk or Eggs allergen")
    void testNonDairyCreamEggplantButternutExclusion() {
        Product veggieProduct = Product.builder()
                .productName("Veggie Roast")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Eggplant").orderIndex(1).build(),
                        Ingredient.builder().name("Butternut squash").orderIndex(2).build(),
                        Ingredient.builder().name("Coconut cream").orderIndex(3).build(),
                        Ingredient.builder().name("Cream of tartar").orderIndex(4).build(),
                        Ingredient.builder().name("Olive oil").orderIndex(5).build()
                ))
                .build();
        ProductInsights veggieInsights = insightsService.analyze(veggieProduct);
        assertFalse(veggieInsights.getAllergens().contains("Eggs"), "Eggplant must not trigger Eggs allergen");
        assertFalse(veggieInsights.getAllergens().contains("Milk"), "Cream of tartar, coconut cream, and butternut must not trigger Milk allergen");
        assertTrue(veggieInsights.getDietTags().get("VEGAN").getValue(), "Veggie roast must be VEGAN true");
    }

    @Test
    @DisplayName("Ice cream correctly triggers Milk allergen and evaluates VEGAN false")
    void testIceCreamCorrectlyTriggersDairy() {
        Product iceCreamProduct = Product.builder()
                .productName("Vanilla Ice Cream")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Ice cream").orderIndex(1).build(),
                        Ingredient.builder().name("Vanilla extract").orderIndex(2).build()
                ))
                .build();
        ProductInsights icInsights = insightsService.analyze(iceCreamProduct);
        assertTrue(icInsights.getAllergens().contains("Milk"), "Ice cream must trigger Milk allergen");
        assertFalse(icInsights.getDietTags().get("VEGAN").getValue(), "Ice cream must be VEGAN false");
    }

    // 2. DIABETIC_FRIENDLY Added Sugar Tests
    @Test
    @DisplayName("Plain sugar as ingredient sets DIABETIC_FRIENDLY to false even if addedSugarG is missing/zero")
    void testPlainSugarSetsDiabeticFriendlyFalse() {
        Product sugaryProduct = Product.builder()
                .productName("Sweet Tea")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Water").orderIndex(1).build(),
                        Ingredient.builder().name("Sugar").orderIndex(2).build(),
                        Ingredient.builder().name("Tea leaves").orderIndex(3).build()
                ))
                .composition(Composition.builder()
                        .carbohydratesG(12.0)
                        .servingSize("200ml")
                        .build())
                .build();
        ProductInsights insights = insightsService.analyze(sugaryProduct);
        TagResult tag = insights.getDietTags().get("DIABETIC_FRIENDLY");
        assertNotNull(tag);
        assertFalse(tag.getValue(), "Plain sugar must set DIABETIC_FRIENDLY to false");
        assertTrue(tag.getReason().toLowerCase().contains("sugar"));
    }

    @Test
    @DisplayName("Various added sugar terms (cane sugar, brown sugar, jaggery powder) set DIABETIC_FRIENDLY false")
    void testAddedSugarTermsSetDiabeticFriendlyFalse() {
        Product jaggeryProduct = Product.builder()
                .productName("Traditional Sweet")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Jaggery powder").orderIndex(1).build(),
                        Ingredient.builder().name("Flour").orderIndex(2).build()
                ))
                .composition(Composition.builder().servingSize("50g").carbohydratesG(20.0).build())
                .build();
        ProductInsights insights = insightsService.analyze(jaggeryProduct);
        assertFalse(insights.getDietTags().get("DIABETIC_FRIENDLY").getValue(),
                "Jaggery powder must set DIABETIC_FRIENDLY to false");
    }

    @Test
    @DisplayName("Product with zero added sugar and no sugar terms sets DIABETIC_FRIENDLY true with non-medical reason")
    void testCleanProductSetsDiabeticFriendlyTrueNonMedicalReason() {
        Product cleanProduct = Product.builder()
                .productName("Raw Rolled Oats")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Whole Grain Rolled Oats").orderIndex(1).build()
                ))
                .composition(Composition.builder()
                        .servingSize("40g")
                        .carbohydratesG(27.0)
                        .addedSugarG(0.0)
                        .build())
                .build();
        ProductInsights insights = insightsService.analyze(cleanProduct);
        TagResult tag = insights.getDietTags().get("DIABETIC_FRIENDLY");
        assertNotNull(tag);
        assertTrue(tag.getValue(), "Clean oats should evaluate DIABETIC_FRIENDLY true");
        assertFalse(tag.getReason().toLowerCase().contains("diabetic friendly"), "Reason should avoid medical claims");
    }

    // 3. Indian-label Additive Format Tests
    @Test
    @DisplayName("Parses 'Acidity Regulators (INS 330, 331)' into E330 and E331")
    void testAcidityRegulatorsIndianFormat() {
        Product product = Product.builder()
                .productName("Tangy Drink")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Water").orderIndex(1).build(),
                        Ingredient.builder().name("Acidity Regulators (INS 330, 331)").orderIndex(2).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);
        List<String> codes = insights.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes.contains("E330"), "E330 must be parsed from INS 330");
        assertTrue(codes.contains("E331"), "E331 must be parsed from 331 list");
    }

    @Test
    @DisplayName("Parses 'Emulsifiers (471, 322)' into E471 and E322")
    void testEmulsifiersNumberList() {
        Product product = Product.builder()
                .productName("Bakery Bread")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Wheat Flour").orderIndex(1).build(),
                        Ingredient.builder().name("Emulsifiers (471, 322)").orderIndex(2).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);
        List<String> codes = insights.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes.contains("E471"), "E471 must be detected from 471");
        assertTrue(codes.contains("E322"), "E322 must be detected from 322");
    }

    @Test
    @DisplayName("Parses 'Preservative (211)' into E211")
    void testPreservativeSingleNumber() {
        Product product = Product.builder()
                .productName("Tomato Ketchup")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Tomato Paste").orderIndex(1).build(),
                        Ingredient.builder().name("Preservative (211)").orderIndex(2).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);
        List<String> codes = insights.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes.contains("E211"), "E211 must be detected from 211");
    }

    @Test
    @DisplayName("Parses 'Colour (INS 102 & 110)' into E102 and E110")
    void testColourInsWithAmpersand() {
        Product product = Product.builder()
                .productName("Yellow Drink")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Water").orderIndex(1).build(),
                        Ingredient.builder().name("Colour (INS 102 & 110)").orderIndex(2).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);
        List<String> codes = insights.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes.contains("E102"), "E102 must be detected from INS 102");
        assertTrue(codes.contains("E110"), "E110 must be detected from 110");
    }

    @Test
    @DisplayName("Parses comma-separated 'E330, E331'")
    void testCommaSeparatedENumbers() {
        Product product = Product.builder()
                .productName("Soda")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("E330, E331").orderIndex(1).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);
        List<String> codes = insights.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes.contains("E330"), "E330 must be detected");
        assertTrue(codes.contains("E331"), "E331 must be detected");
    }

    @Test
    @DisplayName("Canonicalises Open Food Facts declared allergen tags into canonical allergens.json categories")
    void testCanonicaliseDeclaredAllergens() {
        List<String> tags = List.of(
                "en:milk",
                "en:nuts",
                "en:soybeans",
                "en:gluten",
                "en:peanuts",
                "en:eggs",
                "en:fish",
                "en:sesame-seeds",
                "en:sulphur-dioxide-and-sulphites"
        );
        List<String> canonical = insightsService.canonicaliseDeclaredAllergens(tags);

        assertEquals(List.of(
                "Milk",
                "Tree Nuts",
                "Soybeans",
                "Gluten",
                "Peanuts",
                "Eggs",
                "Fish",
                "Sesame",
                "Sulphites"
        ), canonical);
    }

    @Test
    @DisplayName("Declared allergens on Product are treated as authoritative contains allergens and invalidate VEGAN")
    void testDeclaredAllergensAuthoritativeAndInvalidateVegan() {
        Product product = Product.builder()
                .productName("Milk Chocolate Bar")
                .inputType(InputType.BARCODE)
                .declaredAllergens(List.of("en:milk"))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Milk"), "Milk must be present in allergens from declaredAllergens");
        TagResult veganTag = insights.getDietTags().get("VEGAN");
        assertNotNull(veganTag);
        assertFalse(veganTag.getValue(), "VEGAN must be false when Milk is declared");
    }

    @Test
    @DisplayName("Declared allergens merge with ingredient-detected allergens without duplicates")
    void testDeclaredAllergensMergeWithIngredientDetection() {
        Product product = Product.builder()
                .productName("Nutty Bread")
                .inputType(InputType.BARCODE)
                .ingredients(List.of(
                        Ingredient.builder().name("Wheat flour").orderIndex(1).build()
                ))
                .declaredAllergens(List.of("en:nuts", "en:gluten"))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Gluten"), "Gluten must be detected");
        assertTrue(insights.getAllergens().contains("Tree Nuts"), "Tree Nuts must be detected from declaredAllergens");
        // Ensure no duplicate Gluten
        long glutenCount = insights.getAllergens().stream().filter(a -> a.equals("Gluten")).count();
        assertEquals(1, glutenCount, "Gluten should not be duplicated");
    }

    @Test
    @DisplayName("Quantities like '(25%)' and '10g' are NOT matched as additives")
    void testQuantitiesNotMatchedAsAdditives() {
        Product product = Product.builder()
                .productName("Almond Bar")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Almonds (25%)").orderIndex(1).build(),
                        Ingredient.builder().name("Water (10g)").orderIndex(2).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);
        assertTrue(insights.getAdditives().isEmpty(), "Quantities must not be recognized as additives");
    }

    @Test
    @DisplayName("Additive flags: E322 triggers Soybeans unless stated sunflower")
    void testAdditiveFlagsE322SoybeansUnlessSunflower() {
        Product soyLecithinProduct = Product.builder()
                .productName("Chocolate")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Cocoa mass").orderIndex(1).build(),
                        Ingredient.builder().name("Emulsifier (E322)").orderIndex(2).build()
                ))
                .build();
        ProductInsights soyInsights = insightsService.analyze(soyLecithinProduct);
        assertTrue(soyInsights.getAllergens().contains("Soybeans"), "E322 without sunflower must trigger Soybeans");

        Product sunflowerProduct = Product.builder()
                .productName("Dark Chocolate")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Cocoa mass").orderIndex(1).build(),
                        Ingredient.builder().name("Sunflower lecithin (E322)").orderIndex(2).build()
                ))
                .build();
        ProductInsights sunflowerInsights = insightsService.analyze(sunflowerProduct);
        assertFalse(sunflowerInsights.getAllergens().contains("Soybeans"), "Sunflower lecithin (E322) must NOT trigger Soybeans");
    }

    @Test
    @DisplayName("Additive flags: E471 'MAYBE' makes VEGAN and VEGETARIAN tags null with unverified reason")
    void testAdditiveFlagsE471MaybeMakesTagsNull() {
        Product product = Product.builder()
                .productName("Soft Bread")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Wheat flour").orderIndex(1).build(),
                        Ingredient.builder().name("Emulsifier (E471)").orderIndex(2).build(),
                        Ingredient.builder().name("Yeast").orderIndex(3).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);

        TagResult veganTag = insights.getDietTags().get("VEGAN");
        assertNotNull(veganTag);
        assertNull(veganTag.getValue(), "VEGAN tag value must be null when E471 is present");
        assertTrue(veganTag.getReason().contains("unverified") || veganTag.getReason().contains("animal or plant"));

        TagResult vegTag = insights.getDietTags().get("VEGETARIAN");
        assertNotNull(vegTag);
        assertNull(vegTag.getValue(), "VEGETARIAN tag value must be null when E471 is present");
        assertTrue(vegTag.getReason().contains("unverified") || vegTag.getReason().contains("animal sources"));
    }

    @Test
    @DisplayName("Additive flags: E120 and E441 make VEGAN and VEGETARIAN false")
    void testAdditiveFlagsE120AndE441MakeTagsFalse() {
        Product product = Product.builder()
                .productName("Gummy Candy")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Sugar").orderIndex(1).build(),
                        Ingredient.builder().name("Gelatin (E441)").orderIndex(2).build(),
                        Ingredient.builder().name("Colour (carmine E120)").orderIndex(3).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);

        TagResult veganTag = insights.getDietTags().get("VEGAN");
        assertNotNull(veganTag);
        assertFalse(veganTag.getValue());

        TagResult vegTag = insights.getDietTags().get("VEGETARIAN");
        assertNotNull(vegTag);
        assertFalse(vegTag.getValue());
    }

    @Test
    @DisplayName("Parses FSSAI style 'Contains: ...' and 'May contain: ...' clauses from ingredient text")
    void testContainsAndMayContainClausesParsing() {
        Product product = Product.builder()
                .productName("Rice Snacks")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name("Rice flour, sugar. Contains: Milk, Soy. Allergen advice: May contain peanuts.").orderIndex(1).build()
                ))
                .build();
        ProductInsights insights = insightsService.analyze(product);

        assertTrue(insights.getAllergens().contains("Milk"), "Milk must be detected from 'Contains: Milk'");
        assertTrue(insights.getAllergens().contains("Soybeans"), "Soybeans must be detected from 'Contains: Soy'");
        assertFalse(insights.getAllergens().contains("Peanuts"), "Peanuts must NOT be in allergens");
        assertTrue(insights.getMayContainAllergens().contains("Peanuts"), "Peanuts must be in mayContainAllergens");
    }

    @Test
    @DisplayName("DAIRY_FREE tag: true when no dairy, false when dairy is present")
    void testDairyFreeTagEvaluation() {
        Product dairyProduct = Product.builder()
                .productName("Ghee Rooh")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Desi ghee").orderIndex(1).build()))
                .build();
        ProductInsights dairyInsights = insightsService.analyze(dairyProduct);
        TagResult dairyTag = dairyInsights.getDietTags().get("DAIRY_FREE");
        assertNotNull(dairyTag);
        assertFalse(dairyTag.getValue(), "DAIRY_FREE must be false when ghee is present");

        Product veganProduct = Product.builder()
                .productName("Almond Milk")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Almond milk").orderIndex(1).build()))
                .build();
        ProductInsights veganInsights = insightsService.analyze(veganProduct);
        TagResult veganDairyTag = veganInsights.getDietTags().get("DAIRY_FREE");
        assertNotNull(veganDairyTag);
        assertTrue(veganDairyTag.getValue(), "DAIRY_FREE must be true for almond milk");
    }

    @Test
    @DisplayName("Indian label additives: Acidity Regulators (INS 330, 331), Emulsifiers (471, 322), Preservative (211), Colour (INS 102 & 110), E330, E331, Raising agents (500(ii), 503(ii))")
    void testIndianLabelAdditivesParsing() {
        // 1. Acidity Regulators (INS 330, 331)
        Product p1 = createProductWithIngredients("Water, Acidity Regulators (INS 330, 331)");
        ProductInsights ins1 = insightsService.analyze(p1);
        List<String> codes1 = ins1.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes1.contains("E330"), "Must detect E330 from Acidity Regulators (INS 330, 331)");
        assertTrue(codes1.contains("E331"), "Must detect E331 from Acidity Regulators (INS 330, 331)");

        // 2. Emulsifiers (471, 322)
        Product p2 = createProductWithIngredients("Flour, Emulsifiers (471, 322)");
        ProductInsights ins2 = insightsService.analyze(p2);
        List<String> codes2 = ins2.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes2.contains("E471"), "Must detect E471 from Emulsifiers (471, 322)");
        assertTrue(codes2.contains("E322"), "Must detect E322 from Emulsifiers (471, 322)");

        // 3. Preservative (211)
        Product p3 = createProductWithIngredients("Fruit pulp, Preservative (211)");
        ProductInsights ins3 = insightsService.analyze(p3);
        List<String> codes3 = ins3.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes3.contains("E211"), "Must detect E211 from Preservative (211)");

        // 4. Colour (INS 102 & 110)
        Product p4 = createProductWithIngredients("Candy, Colour (INS 102 & 110)");
        ProductInsights ins4 = insightsService.analyze(p4);
        List<String> codes4 = ins4.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes4.contains("E102"), "Must detect E102 from Colour (INS 102 & 110)");
        assertTrue(codes4.contains("E110"), "Must detect E110 from Colour (INS 102 & 110)");

        // 5. E330, E331
        Product p5 = createProductWithIngredients("Juice, E330, E331");
        ProductInsights ins5 = insightsService.analyze(p5);
        List<String> codes5 = ins5.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes5.contains("E330"), "Must detect E330 from E330, E331");
        assertTrue(codes5.contains("E331"), "Must detect E331 from E330, E331");

        // 6. Raising agents (500(ii), 503(ii))
        Product p6 = createProductWithIngredients("Biscuit dough, Raising agents (500(ii), 503(ii))");
        ProductInsights ins6 = insightsService.analyze(p6);
        List<String> codes6 = ins6.getAdditives().stream().map(AdditiveInsight::getCode).toList();
        assertTrue(codes6.contains("E500"), "Must detect E500 from Raising agents (500(ii), 503(ii))");
        assertTrue(codes6.contains("E503"), "Must detect E503 from Raising agents (500(ii), 503(ii))");
    }

    @Test
    @DisplayName("Additive parser rejects quantities such as (25%) or 10g")
    void testRejectQuantitiesNotAdditives() {
        Product p = createProductWithIngredients("Roasted Almonds (25%), Water (10g), Salt (1.5%)");
        ProductInsights ins = insightsService.analyze(p);
        assertTrue(ins.getAdditives().isEmpty(),
                "Quantities like (25%) or 10g must not be parsed as additives, found: " + ins.getAdditives());
    }

    @Test
    @DisplayName("Plain and disguised sugar terms: separate addedSugarTerms and hiddenSugars, detect gur, khandsari, mishri")
    void testSugarTermsSeparationAndIndianTerms() {
        // Plain sugar: addedSugarTerms has 'sugar', hiddenSugars does NOT
        Product pSugar = createProductWithIngredients("Sugar, Wheat flour");
        ProductInsights insSugar = insightsService.analyze(pSugar);
        assertTrue(insSugar.getAddedSugarTerms().contains("sugar"), "addedSugarTerms must contain 'sugar'");
        assertFalse(insSugar.getHiddenSugars().contains("sugar"), "hiddenSugars must not contain plain 'sugar'");
        TagResult dfSugar = insSugar.getDietTags().get("DIABETIC_FRIENDLY");
        assertNotNull(dfSugar);
        assertFalse(dfSugar.getValue(), "DIABETIC_FRIENDLY must be false when plain sugar is present");

        // Gur
        Product pGur = createProductWithIngredients("Gur, Wheat flour");
        ProductInsights insGur = insightsService.analyze(pGur);
        assertTrue(insGur.getAddedSugarTerms().contains("gur"), "addedSugarTerms must contain 'gur'");
        assertFalse(insGur.getDietTags().get("DIABETIC_FRIENDLY").getValue(), "DIABETIC_FRIENDLY false for gur");

        // Khandsari
        Product pKhandsari = createProductWithIngredients("Khandsari, Gram flour");
        ProductInsights insKhandsari = insightsService.analyze(pKhandsari);
        assertTrue(insKhandsari.getAddedSugarTerms().contains("khandsari"), "addedSugarTerms must contain 'khandsari'");
        assertFalse(insKhandsari.getDietTags().get("DIABETIC_FRIENDLY").getValue(), "DIABETIC_FRIENDLY false for khandsari");

        // Mishri
        Product pMishri = createProductWithIngredients("Mishri, Milk, Cardamom");
        ProductInsights insMishri = insightsService.analyze(pMishri);
        assertTrue(insMishri.getAddedSugarTerms().contains("mishri"), "addedSugarTerms must contain 'mishri'");
        assertFalse(insMishri.getDietTags().get("DIABETIC_FRIENDLY").getValue(), "DIABETIC_FRIENDLY false for mishri");

        // Disguised sugar: maltodextrin is in both hiddenSugars and addedSugarTerms
        Product pMaltodextrin = createProductWithIngredients("Maltodextrin, Cocoa");
        ProductInsights insMaltodextrin = insightsService.analyze(pMaltodextrin);
        assertTrue(insMaltodextrin.getHiddenSugars().contains("maltodextrin"), "hiddenSugars must contain maltodextrin");
        assertTrue(insMaltodextrin.getAddedSugarTerms().contains("maltodextrin"), "addedSugarTerms must contain maltodextrin");
    }

    @Test
    @DisplayName("Compound plant-based butter phrases like 'Almonds (Almond Flour & Butter)' and 'Cacao Butter' do not falsely flag Milk or non-Vegan")
    void testCompoundPlantButterDoesNotFalsePositiveDairyOrVegan() {
        Product p = createProductWithIngredients(
                "Almonds (Almond Flour & Butter), Vegan 70% Dark Chocolate (Cacao, Unrefined Cane Sugar, Cacao Butter), Coconut Sugar, Sea Salt"
        );
        ProductInsights insights = insightsService.analyze(p);

        assertFalse(insights.getAllergens().contains("Milk"), "Almond Flour & Butter and Cacao Butter must not trigger Milk allergen");
        assertTrue(insights.getDietTags().get("DAIRY_FREE").getValue(), "Must remain Dairy-Free");
        assertTrue(insights.getDietTags().get("VEGAN").getValue(), "Must remain Vegan");
    }

    private Product createProductWithIngredients(String ingredientNamesCsv) {
        String[] parts = ingredientNamesCsv.split(",");
        List<Ingredient> list = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            list.add(Ingredient.builder().name(parts[i].trim()).orderIndex(i + 1).build());
        }
        return Product.builder()
                .productName("Test Product")
                .inputType(InputType.IMAGE)
                .ingredients(list)
                .composition(Composition.builder().servingSize("100g").carbohydratesG(20.0).build())
                .build();
    }
}
