package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.ClaimVerdict;
import com.truelabelai.truelabel_ai.dto.response.DataCompleteness;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.AdditiveEducationGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.AdditiveExplanation;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.GroupedIngredientItem;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.HiddenIngredientsGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.IngredientCategoryGroup;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.IngredientEducationGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.IngredientExplanation;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.KeyTakeaway;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.NovaEducationGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.NovaGroupDefinition;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.NutrientExplanation;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.NutritionEducationGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.ProductOverviewGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.ScoreExplanationGuide;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.ScoreFactorItem;
import com.truelabelai.truelabel_ai.dto.response.EducationalReport.ShopperTakeawaysGuide;
import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.dto.response.NutritionScore;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Combines deterministic ground-truth label analysis (ordered ingredients, additive catalog,
 * normalized nutrition, benchmark comparisons, NOVA definitions, and NutritionScorer factors)
 * with optional LLM-authored educational explanations.
 *
 * <p>Guarantees that exact numbers, ingredient order, declared percentages, and deterministic
 * scores are never invented or overridden by the LLM.</p>
 */
@Component
public class EducationalReportEnricher {

    private static final double GRAMS_PER_TEASPOON_SUGAR = 4.0;
    private static final Pattern SCORE_DELTA_PATTERN = Pattern.compile("([+-]\\d+)\\s*pts");
    private static final Pattern CODE_DIGITS_PATTERN = Pattern.compile("(\\d{3,4}[a-z]?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BASELINE_POINTS_PATTERN = Pattern.compile("Baseline score:\\s*(\\d+)\\s*pts", Pattern.CASE_INSENSITIVE);

    private static final String DEFAULT_ORDERING_RULE =
            "Under standard food-labelling rules (including FSSAI in India and similar Codex-aligned rules), "
                    + "ingredients are generally declared in descending order of their weight at the time of manufacture, "
                    + "subject to specific exceptions (for example, ingredients under 2% or compound sub-ingredients). "
                    + "The first few ingredients usually form the bulk of the product—however, order alone does NOT reveal exact percentages.";

    private static final String DEFAULT_ADDITIVE_OVERVIEW =
            "INS (International Numbering System) and E-numbers are shorthand codes for approved food additives grouped by function: "
                    + "100s are typically colours, 200s preservatives, 300s antioxidants/acidity regulators, "
                    + "400s emulsifiers/stabilisers/thickeners, 500s anti-caking or raising agents, and 900s glazing agents or sweeteners. "
                    + "A number code does not automatically mean an ingredient is unsafe—many are derived from natural sources, "
                    + "while certain synthetic additives carry specific regulatory restrictions or sensitivity advisories.";

    private static final String DEFAULT_TEASPOON_NOTE =
            "Approximate visual conversion using 4 g sugar ≈ 1 level teaspoon (standard consumer education reference).";

    public EducationalReport build(
            Product product,
            ProductInsights insights,
            NormalizedNutrition normalized,
            NutritionScore detScore,
            int novaClass,
            String novaReasoning,
            String transparencySummary,
            List<String> redFlags,
            List<ClaimVerdict> claimVerdicts,
            JsonNode llmRoot,
            NutritionNormalizer normalizer) {

        ProductInsights safeInsights = insights != null ? insights : ProductInsights.builder().build();
        JsonNode eduNode = (llmRoot != null && llmRoot.has("educationalGuide") && llmRoot.get("educationalGuide").isObject())
                ? llmRoot.get("educationalGuide")
                : null;

        List<Ingredient> orderedIngredients = sortIngredientsByOrder(product != null ? product.getIngredients() : null);

        ProductOverviewGuide overview = buildOverview(product, safeInsights, detScore, novaClass, transparencySummary, redFlags, eduNode);
        IngredientEducationGuide ingredientGuide = buildIngredientGuide(orderedIngredients, safeInsights, eduNode);
        HiddenIngredientsGuide hiddenIngredients = buildHiddenIngredients(orderedIngredients, safeInsights, eduNode);
        AdditiveEducationGuide additiveGuide = buildAdditiveGuide(safeInsights, eduNode);
        NutritionEducationGuide nutritionGuide = buildNutritionGuide(product, normalized, detScore, eduNode, normalizer);
        NovaEducationGuide novaGuide = buildNovaGuide(novaClass, novaReasoning, orderedIngredients, safeInsights, eduNode);
        ScoreExplanationGuide scoreGuide = buildScoreGuide(detScore, eduNode);
        ShopperTakeawaysGuide takeaways = buildTakeaways(product, redFlags, claimVerdicts, detScore, eduNode);

        String claimInvestigationNote = getText(eduNode, "claimInvestigationNote", 700);
        if (claimInvestigationNote == null || claimInvestigationNote.isBlank()) {
            if (claimVerdicts == null || claimVerdicts.isEmpty()) {
                claimInvestigationNote = "No front-of-pack marketing claims were detected on this scan. "
                        + "When shopping, watch for buzzwords like 'natural', 'wholesome', 'multigrain', or 'no added sugar'—always flip the pack to confirm them against the ingredient list and nutrition table.";
            } else {
                claimInvestigationNote = "Each claim below is checked strictly against the supplied package data. "
                        + "If a claim cannot be confirmed without extra lab or baseline comparison data, it is marked Unverifiable rather than assumed true or false.";
            }
        }

        return EducationalReport.builder()
                .overview(overview)
                .ingredientGuide(ingredientGuide)
                .hiddenIngredients(hiddenIngredients)
                .additiveGuide(additiveGuide)
                .nutritionGuide(nutritionGuide)
                .claimInvestigationNote(claimInvestigationNote)
                .novaGuide(novaGuide)
                .scoreGuide(scoreGuide)
                .takeaways(takeaways)
                .build();
    }

    private ProductOverviewGuide buildOverview(
            Product product,
            ProductInsights insights,
            NutritionScore detScore,
            int novaClass,
            String transparencySummary,
            List<String> redFlags,
            JsonNode eduNode) {

        JsonNode ovNode = getObj(eduNode, "overview");
        String productName = product != null && product.getProductName() != null ? product.getProductName() : "Scanned Product";
        String category = product != null ? product.getCategory() : null;

        String headline = getText(ovNode, "headline", 220);
        if (isBlank(headline)) {
            headline = buildFallbackHeadline(productName, detScore, novaClass);
        }

        String introduction = getText(ovNode, "introduction", 1200);
        if (isBlank(introduction)) {
            introduction = !isBlank(transparencySummary)
                    ? transparencySummary
                    : "This report breaks down the declared ingredients, additives, nutrition values, processing level, and claims for " + productName + " in plain English.";
        }

        DataCompleteness completeness = product != null ? DataCompleteness.compute(product) : null;
        String whatLabelReveals = getText(ovNode, "whatLabelReveals", 600);
        if (isBlank(whatLabelReveals)) {
            int ingCount = (product != null && product.getIngredients() != null) ? product.getIngredients().size() : 0;
            int claimCount = (product != null && product.getClaims() != null) ? product.getClaims().size() : 0;
            whatLabelReveals = String.format(Locale.ROOT,
                    "Extracted %d ingredient(s), %d declared claim(s), and %d additive code(s) from the supplied label.",
                    ingCount, claimCount, insights.getAdditives() != null ? insights.getAdditives().size() : 0);
        }

        List<KeyTakeaway> keyTakeaways = new ArrayList<>();
        JsonNode takeawaysNode = ovNode != null ? ovNode.get("keyTakeaways") : null;
        if (takeawaysNode != null && takeawaysNode.isArray()) {
            for (JsonNode kt : takeawaysNode) {
                if (keyTakeaways.size() >= 5) break;
                String title = getText(kt, "title", 100);
                String detail = getText(kt, "detail", 320);
                String tone = normalizeTone(getText(kt, "tone", 20));
                if (!isBlank(title) && !isBlank(detail)) {
                    keyTakeaways.add(KeyTakeaway.builder().title(title).detail(detail).tone(tone).build());
                }
            }
        }
        if (keyTakeaways.isEmpty()) {
            if (redFlags != null) {
                for (String rf : redFlags.stream().limit(3).toList()) {
                    keyTakeaways.add(KeyTakeaway.builder().title("Watch Out").detail(rf).tone("WATCH").build());
                }
            }
            if (keyTakeaways.isEmpty()) {
                keyTakeaways.add(KeyTakeaway.builder()
                        .title("Processing Level")
                        .detail("Classified as NOVA " + novaClass + " based on ingredient composition.")
                        .tone(novaClass == 4 ? "WATCH" : "INFO")
                        .build());
            }
        }

        List<String> dataLimitations = new ArrayList<>();
        JsonNode limNode = ovNode != null ? ovNode.get("dataLimitations") : null;
        if (limNode != null && limNode.isArray()) {
            for (JsonNode item : limNode) {
                if (dataLimitations.size() >= 6) break;
                if (item.isTextual() && !item.asText().isBlank()) {
                    dataLimitations.add(truncate(item.asText().trim(), 240));
                }
            }
        }
        if (completeness != null && completeness.getMissingFields() != null) {
            for (String missing : completeness.getMissingFields()) {
                String msg = "Missing from label scan: " + missing;
                if (dataLimitations.stream().noneMatch(existing -> existing.toLowerCase(Locale.ROOT).contains(missing.toLowerCase(Locale.ROOT)))) {
                    dataLimitations.add(msg);
                }
            }
        }
        if (product != null && product.getComposition() != null && isBlank(product.getComposition().getServingSize())) {
            String msg = "Serving size is not declared on this scan, so per-serving figures cannot be calculated.";
            if (dataLimitations.stream().noneMatch(s -> s.toLowerCase(Locale.ROOT).contains("serving size"))) {
                dataLimitations.add(msg);
            }
        }

        return ProductOverviewGuide.builder()
                .productName(productName)
                .category(category)
                .headline(headline)
                .introduction(introduction)
                .whatLabelReveals(whatLabelReveals)
                .keyTakeaways(keyTakeaways)
                .dataLimitations(dataLimitations)
                .build();
    }

    private IngredientEducationGuide buildIngredientGuide(
            List<Ingredient> orderedIngredients,
            ProductInsights insights,
            JsonNode eduNode) {

        JsonNode igNode = getObj(eduNode, "ingredientGuide");
        String orderingRule = getText(igNode, "orderingRuleExplanation", 700);
        if (isBlank(orderingRule)) {
            orderingRule = DEFAULT_ORDERING_RULE;
        }

        String firstThreeSpotlight = getText(igNode, "firstThreeSpotlight", 700);
        if (isBlank(firstThreeSpotlight)) {
            if (orderedIngredients.isEmpty()) {
                firstThreeSpotlight = "No ingredients were extracted from this scan, so the ingredient order cannot be analyzed yet.";
            } else {
                List<String> topNames = orderedIngredients.stream()
                        .limit(3)
                        .map(Ingredient::getName)
                        .filter(n -> n != null && !n.isBlank())
                        .toList();
                firstThreeSpotlight = "The first " + topNames.size() + " ingredient(s) — "
                        + String.join(", ", topNames)
                        + " — sit at the top of the list, which generally indicates they make up the largest share by weight at manufacture. "
                        + "Exact percentages are only known if explicitly printed on the pack.";
            }
        }

        String groupedNote = getText(igNode, "groupedCategoriesNote", 500);
        if (isBlank(groupedNote)) {
            groupedNote = "Manufacturers can split similar ingredients under different names (for example, sugar and liquid glucose). "
                    + "Checking ingredients by category helps you see the true picture beyond a single line item.";
        }

        // Index LLM explanations by normalized name or 1-based position
        Map<String, JsonNode> llmByName = new HashMap<>();
        Map<Integer, JsonNode> llmByPos = new HashMap<>();
        JsonNode llmItems = igNode != null ? igNode.get("items") : null;
        if (llmItems != null && llmItems.isArray()) {
            for (JsonNode it : llmItems) {
                if (it.hasNonNull("position") && it.get("position").isIntegralNumber()) {
                    llmByPos.put(it.get("position").asInt(), it);
                }
                String nm = getText(it, "name", 200);
                if (!isBlank(nm)) {
                    llmByName.put(nm.trim().toLowerCase(Locale.ROOT), it);
                }
            }
        }

        List<IngredientExplanation> items = new ArrayList<>();
        for (int i = 0; i < orderedIngredients.size(); i++) {
            Ingredient ing = orderedIngredients.get(i);
            int position = i + 1;
            String name = ing.getName() != null ? ing.getName().trim() : "";
            if (name.isEmpty()) continue;

            JsonNode match = llmByName.get(name.toLowerCase(Locale.ROOT));
            if (match == null) {
                match = llmByPos.get(position);
            }

            String allergenFlag = matchAllergen(name, insights.getAllergens());
            boolean hiddenSugar = matchesTermList(name, insights.getHiddenSugars());
            String detCategory = categorizeIngredient(name, insights, allergenFlag, hiddenSugar);

            String llmCategory = getText(match, "category", 80);
            String category = !isBlank(llmCategory) ? llmCategory : detCategory;
            String plainExp = getText(match, "plainEnglishExplanation", 420);
            if (isBlank(plainExp)) {
                plainExp = defaultIngredientExplanation(name, position, detCategory, hiddenSugar, allergenFlag);
            }
            String typicalFunc = getText(match, "typicalFunction", 220);
            if (isBlank(typicalFunc)) {
                typicalFunc = defaultIngredientFunction(detCategory);
            }
            String nutSig = getText(match, "nutritionalSignificance", 280);
            if (isBlank(nutSig)) {
                nutSig = defaultNutritionalSignificance(detCategory, hiddenSugar, allergenFlag);
            }
            String limitations = getText(match, "limitations", 240);
            if (isBlank(limitations) && ing.getPercentage() == null) {
                limitations = "Exact percentage is not declared on the label; position reflects relative weight order only.";
            }

            items.add(IngredientExplanation.builder()
                    .position(position)
                    .name(name)
                    // CRITICAL: Never invent percentages—strictly mirror label value
                    .declaredPercentage(ing.getPercentage())
                    .category(category)
                    .plainEnglishExplanation(plainExp)
                    .typicalFunction(typicalFunc)
                    .nutritionalSignificance(nutSig)
                    .allergenFlag(allergenFlag)
                    .hiddenSugar(hiddenSugar)
                    .limitations(limitations)
                    .build());
        }

        return IngredientEducationGuide.builder()
                .orderingRuleExplanation(orderingRule)
                .firstThreeSpotlight(firstThreeSpotlight)
                .groupedCategoriesNote(groupedNote)
                .items(items)
                .build();
    }

    private HiddenIngredientsGuide buildHiddenIngredients(
            List<Ingredient> orderedIngredients,
            ProductInsights insights,
            JsonNode eduNode) {

        JsonNode hiNode = getObj(eduNode, "hiddenIngredients");
        String summary = getText(hiNode, "summary", 600);

        // Deterministic category grouping from actual extracted ingredients
        Map<String, List<GroupedIngredientItem>> buckets = new LinkedHashMap<>();
        buckets.put("SUGARS", new ArrayList<>());
        buckets.put("FATS", new ArrayList<>());
        buckets.put("FLOURS", new ArrayList<>());
        buckets.put("DAIRY", new ArrayList<>());
        buckets.put("FLAVOUR", new ArrayList<>());
        buckets.put("ADDITIVES", new ArrayList<>());
        buckets.put("OTHER", new ArrayList<>());

        // Optional LLM notes keyed by lowercased ingredient name
        Map<String, JsonNode> llmItemNotes = new HashMap<>();
        if (hiNode != null && hiNode.has("groups") && hiNode.get("groups").isArray()) {
            for (JsonNode grp : hiNode.get("groups")) {
                if (grp.has("items") && grp.get("items").isArray()) {
                    for (JsonNode it : grp.get("items")) {
                        String nm = getText(it, "name", 160);
                        if (!isBlank(nm)) {
                            llmItemNotes.put(nm.trim().toLowerCase(Locale.ROOT), it);
                        }
                    }
                }
            }
        }

        for (Ingredient ing : orderedIngredients) {
            String name = ing.getName() != null ? ing.getName().trim() : "";
            if (name.isEmpty()) continue;

            boolean isHiddenSugar = matchesTermList(name, insights.getHiddenSugars());
            boolean isAddedSugar = isHiddenSugar || matchesTermList(name, insights.getAddedSugarTerms());
            String allergenFlag = matchAllergen(name, insights.getAllergens());
            String cat = categorizeIngredient(name, insights, allergenFlag, isHiddenSugar);
            String bucketKey = switch (cat) {
                case "Sugars & Sweeteners" -> "SUGARS";
                case "Fats & Oils" -> "FATS";
                case "Flour & Starches" -> "FLOURS";
                case "Dairy Ingredients" -> "DAIRY";
                case "Cocoa & Flavourings" -> "FLAVOUR";
                case "Additives & Colours" -> "ADDITIVES";
                default -> "OTHER";
            };

            JsonNode llmMatch = llmItemNotes.get(name.toLowerCase(Locale.ROOT));
            String role = getText(llmMatch, "role", 160);
            if (isBlank(role)) role = defaultIngredientFunction(cat);
            String impact = getText(llmMatch, "nutritionalImpact", 220);
            if (isBlank(impact)) impact = defaultNutritionalSignificance(cat, isHiddenSugar, allergenFlag);
            String note = getText(llmMatch, "note", 220);
            if (isBlank(note) && isHiddenSugar) {
                note = "Counts as an added/free sugar source even though it is not labelled plain 'sugar'.";
            }

            buckets.get(bucketKey).add(GroupedIngredientItem.builder()
                    .name(name)
                    .role(role)
                    .nutritionalImpact(impact)
                    .addedSugar(isAddedSugar || "SUGARS".equals(bucketKey))
                    .note(note)
                    .build());
        }

        List<IngredientCategoryGroup> groups = new ArrayList<>();
        addGroupIfNotEmpty(groups, "SUGARS", "Sugars & Sweeteners",
                "Different names—like glucose syrup, maltodextrin, honey, or jaggery—all contribute to free or added sugars. Checking this group together shows when a product relies on multiple sweetening ingredients.",
                buckets.get("SUGARS"));
        addGroupIfNotEmpty(groups, "FATS", "Fats & Oils",
                "Fat type matters alongside total fat grams. Hydrogenated, palm, or tropical fats tend to raise saturated fat; partially hydrogenated fats can also introduce trans fat.",
                buckets.get("FATS"));
        addGroupIfNotEmpty(groups, "FLOURS", "Flour & Starches",
                "Refined flours and starches provide structure and quick-digesting carbohydrates, usually with less fibre than whole-grain equivalents.",
                buckets.get("FLOURS"));
        addGroupIfNotEmpty(groups, "DAIRY", "Dairy Ingredients",
                "Milk solids, whey, casein, or butter contribute protein, calcium, lactose, and saturated fat—and are important allergens to flag for dairy-free or vegan shoppers.",
                buckets.get("DAIRY"));
        addGroupIfNotEmpty(groups, "FLAVOUR", "Cocoa, Spices & Flavourings",
                "These shape taste, aroma, and colour identity. Look at where they appear in the ingredient order to judge how dominant they actually are.",
                buckets.get("FLAVOUR"));
        addGroupIfNotEmpty(groups, "ADDITIVES", "Additives, Colours & Functional Agents",
                "Emulsifiers, colours, preservatives, acidity regulators, and glazing agents serve technological roles—decoded individually in the Additive Decoder below.",
                buckets.get("ADDITIVES"));
        addGroupIfNotEmpty(groups, "OTHER", "Other Ingredients",
                "Base whole foods, nuts, seeds, liquids, or specialty components declared on the package.",
                buckets.get("OTHER"));

        if (isBlank(summary)) {
            int sugarCount = buckets.get("SUGARS").size();
            if (sugarCount > 1) {
                summary = "This product declares " + sugarCount
                        + " separate sugar/sweetener ingredients. Manufacturers often use multiple sweeteners for texture, moisture, or sweetness—always read them together rather than assuming only 'sugar' counts.";
            } else if (sugarCount == 1) {
                summary = "Grouping ingredients by function helps you spot how sweeteners, fats, flours, dairy, and additives work together behind technical names.";
            } else {
                summary = "Ingredients are grouped below by nutritional and functional role so you can see patterns across unfamiliar names.";
            }
        }

        return HiddenIngredientsGuide.builder()
                .summary(summary)
                .groups(groups)
                .build();
    }

    private AdditiveEducationGuide buildAdditiveGuide(ProductInsights insights, JsonNode eduNode) {
        JsonNode adNode = getObj(eduNode, "additiveGuide");
        String overview = getText(adNode, "overview", 700);
        if (isBlank(overview)) {
            overview = DEFAULT_ADDITIVE_OVERVIEW;
        }

        Map<String, JsonNode> llmByCode = new HashMap<>();
        if (adNode != null && adNode.has("items") && adNode.get("items").isArray()) {
            for (JsonNode it : adNode.get("items")) {
                String c = getText(it, "code", 40);
                if (!isBlank(c)) {
                    llmByCode.put(normalizeAdditiveKey(c), it);
                }
            }
        }

        List<AdditiveExplanation> items = new ArrayList<>();
        List<AdditiveInsight> detected = insights.getAdditives() != null ? insights.getAdditives() : List.of();
        for (AdditiveInsight a : detected) {
            String code = a.getCode() != null ? a.getCode().trim() : "";
            String normKey = normalizeAdditiveKey(code);
            JsonNode llm = llmByCode.get(normKey);

            String insLabel = buildInsLabel(code);
            String functionalCat = inferFunctionalCategory(code, a.getNote(), a.getName());
            String llmCat = getText(llm, "functionalCategory", 80);
            if (!isBlank(llmCat)) functionalCat = llmCat;

            String plainPurpose = getText(llm, "plainEnglishPurpose", 380);
            if (isBlank(plainPurpose)) {
                plainPurpose = defaultAdditivePurpose(functionalCat, a.getName());
            }

            String roleInProduct = getText(llm, "roleInThisProduct", 320);
            if (isBlank(roleInProduct)) {
                roleInProduct = "Used as a " + functionalCat.toLowerCase(Locale.ROOT)
                        + " in this product's formulation (exact quantity is not declared on the pack).";
            }

            String regContext = getText(llm, "regulatoryAndSafetyContext", 520);
            if (isBlank(regContext)) {
                String src = !isBlank(a.getSource()) ? a.getSource() : "international food safety authorities";
                String concern = a.getConcern() != null ? a.getConcern().toUpperCase(Locale.ROOT) : "LOW";
                regContext = switch (concern) {
                    case "HIGH" -> (a.getNote() != null ? a.getNote() + " " : "")
                            + "Regulatory bodies (" + src + ") evaluate this additive within strict acceptable daily intake limits, "
                            + "and some regions require warning labels or have moved to restrict certain uses. Occasional small exposure differs from frequent high intake.";
                    case "MEDIUM" -> (a.getNote() != null ? a.getNote() + " " : "")
                            + "Assessed by " + src + ". Permitted under regulated limits, though some consumers prefer to limit frequent intake or monitor individual sensitivity.";
                    default -> (a.getNote() != null ? a.getNote() + " " : "")
                            + "Generally recognised as low concern within permitted levels according to " + src + ".";
                };
            }

            items.add(AdditiveExplanation.builder()
                    .code(code)
                    .insLabel(insLabel)
                    .name(a.getName() != null ? a.getName() : code)
                    .functionalCategory(functionalCat)
                    // Concern level and source remain grounded in deterministic catalog
                    .concernLevel(a.getConcern() != null ? a.getConcern().toUpperCase(Locale.ROOT) : "LOW")
                    .source(a.getSource())
                    .catalogNote(a.getNote())
                    .plainEnglishPurpose(plainPurpose)
                    .roleInThisProduct(roleInProduct)
                    .regulatoryAndSafetyContext(regContext)
                    .build());
        }

        return AdditiveEducationGuide.builder()
                .overview(overview)
                .items(items)
                .build();
    }

    private NutritionEducationGuide buildNutritionGuide(
            Product product,
            NormalizedNutrition norm,
            NutritionScore detScore,
            JsonNode eduNode,
            NutritionNormalizer normalizer) {

        JsonNode ngNode = getObj(eduNode, "nutritionGuide");
        Composition comp = product != null ? product.getComposition() : null;
        String servingDeclared = (comp != null && !isBlank(comp.getServingSize())) ? comp.getServingSize().trim() : null;
        Double servingGrams = (servingDeclared != null && normalizer != null) ? normalizer.parseServingGrams(servingDeclared) : null;
        boolean isLiquid = (norm != null && Boolean.TRUE.equals(norm.getIsLiquid()))
                || (detScore != null && Boolean.TRUE.equals(detScore.getIsLiquid()));

        String basisUsed = (norm != null && norm.getBasis() != null) ? norm.getBasis().name() : NutritionBasis.UNKNOWN.name();
        if ("PER_100G_ORIGINAL".equals(basisUsed)) basisUsed = "PER_100G";

        String servingLimitationNote = null;
        if (servingDeclared == null || servingGrams == null) {
            servingLimitationNote = "Serving size is not declared (or could not be parsed as grams/ml) on this label. "
                    + "Per-serving amounts cannot be calculated without inventing a serving size—use the per-100" + (isLiquid ? "ml" : "g") + " figures to compare products fairly.";
        } else if (isLiquid) {
            servingLimitationNote = "Per-100ml conversions assume approximately 1 ml ≈ 1 g mass.";
        }

        // Pull values safely from normalized per-100g (never hallucinate)
        Double energy = norm != null ? norm.getEnergyKcal() : null;
        Double totalFat = norm != null ? norm.getTotalFatG() : null;
        Double satFat = norm != null ? norm.getSaturatedFatG() : null;
        Double transFat = norm != null ? norm.getTransFatG() : null;
        Double carbs = norm != null ? norm.getCarbohydratesG() : null;
        Double totalSugar = norm != null ? norm.getTotalSugarG() : null;
        Double addedSugar = norm != null ? norm.getAddedSugarG() : null;
        Double fibre = norm != null ? norm.getFibreG() : null;
        Double protein = norm != null ? norm.getProteinG() : null;
        Double sodium = norm != null ? norm.getSodiumMg() : null;

        // If normalized basis is UNKNOWN, fall back to raw comp values ONLY if additionalNutrients declares basis per 100g
        if (norm == null || norm.getBasis() == NutritionBasis.UNKNOWN) {
            if (comp != null && comp.getAdditionalNutrients() != null
                    && "per 100g".equalsIgnoreCase(comp.getAdditionalNutrients().getOrDefault("basis", ""))) {
                energy = comp.getEnergyKcal();
                totalFat = comp.getTotalFatG();
                satFat = comp.getSaturatedFatG();
                transFat = comp.getTransFatG();
                carbs = comp.getCarbohydratesG();
                totalSugar = comp.getTotalSugarG();
                addedSugar = comp.getAddedSugarG();
                fibre = comp.getFibreG();
                protein = comp.getProteinG();
                sodium = comp.getSodiumMg();
                basisUsed = "PER_100G";
            }
        }

        Double sugarTsp100 = totalSugar != null ? round1(totalSugar / GRAMS_PER_TEASPOON_SUGAR) : null;
        Double sugarPerServing = scaleServing(totalSugar, servingGrams);
        Double sugarTspServing = sugarPerServing != null ? round1(sugarPerServing / GRAMS_PER_TEASPOON_SUGAR) : null;

        Map<String, String> llmInterps = new HashMap<>();
        if (ngNode != null && ngNode.has("nutrientInterpretations") && ngNode.get("nutrientInterpretations").isObject()) {
            ngNode.get("nutrientInterpretations").fields().forEachRemaining(entry -> {
                if (entry.getValue().isTextual() && !entry.getValue().asText().isBlank()) {
                    llmInterps.put(entry.getKey().toLowerCase(Locale.ROOT), truncate(entry.getValue().asText().trim(), 420));
                }
            });
        }

        List<NutrientExplanation> nutrients = new ArrayList<>();
        // Reference benchmarks: General adult 2,000 kcal reference intakes (WHO / ICMR-NIN / Codex / EU-UK RI)
        nutrients.add(buildNutrient("energy", "Energy (Calories)", "kcal", energy, servingGrams,
                2000.0, "2,000 kcal daily reference", "General adult reference diet (ICMR-NIN / Codex)",
                classifyEnergy(energy),
                "Energy measures the fuel your body gets from carbohydrates, fats, and protein.",
                "Calorie density matters because small portions of high-kcal foods add up quickly without always keeping you full.",
                llmInterps.get("energy")));

        nutrients.add(buildNutrient("totalFat", "Total Fat", "g", totalFat, servingGrams,
                65.0, "65 g daily reference", "General adult ~2,000 kcal reference intake (Codex/FSSAI context)",
                classifyTotalFat(totalFat, isLiquid),
                "Total fat combines saturated, unsaturated, and trans fats.",
                "Fats carry essential nutrients and add energy, so both the total amount and the type of fat matter.",
                llmInterps.get("totalfat")));

        nutrients.add(buildNutrient("saturatedFat", "Saturated Fat", "g", satFat, servingGrams,
                20.0, "20 g daily limit (<10% energy)", "WHO / ICMR-NIN general adult reference",
                classifyBand(satFat, isLiquid ? 0.75 : 1.5, isLiquid ? 2.5 : 5.0),
                "A fat type commonly found in dairy fat, palm oil, coconut oil, and hydrogenated fats.",
                "High regular intake of saturated fat is associated with elevated LDL cholesterol. Band thresholds follow UK FSA traffic-light guidance.",
                llmInterps.get("saturatedfat")));

        nutrients.add(buildNutrient("transFat", "Trans Fat", "g", transFat, servingGrams,
                2.0, "2 g/day upper limit (<1% energy)", "WHO recommendation; FSSAI restricts industrial TFA",
                transFat == null ? "MISSING" : (transFat > 0.5 ? "HIGH" : (transFat > 0.0 ? "MODERATE" : "LOW")),
                "A fat type formed naturally in small amounts or industrially via partial hydrogenation of oils.",
                "Public health agencies recommend keeping industrial trans fat intake as low as possible.",
                llmInterps.get("transfat")));

        nutrients.add(buildNutrient("carbohydrates", "Carbohydrates", "g", carbs, servingGrams,
                275.0, "275 g daily reference", "General adult ~2,000 kcal reference intake",
                "INFO",
                "Carbohydrates include starches, sugars, and dietary fibre.",
                "Total carbs alone don't tell the full story—always check how much of that number comes from sugars vs fibre.",
                llmInterps.get("carbohydrates")));

        nutrients.add(buildNutrient("totalSugars", "Total Sugars", "g", totalSugar, servingGrams,
                50.0, "50 g/day WHO free-sugar cap*", "WHO guideline (strict ideal <25 g/day for free sugars)",
                classifyBand(totalSugar, isLiquid ? 2.5 : 5.0, isLiquid ? 11.25 : 22.5),
                "Total sugars include both naturally occurring sugars (like lactose in milk or sugars in fruit) and added sugars.",
                "Note: *WHO's 50 g benchmark applies specifically to free/added sugars, not intrinsic sugars inside intact milk or whole fruit. Used here as an educational reference only.",
                llmInterps.get("totalsugars")));

        nutrients.add(buildNutrient("addedSugars", "Added Sugars", "g", addedSugar, servingGrams,
                50.0, "50 g/day upper cap (ideal <25 g)", "WHO free-sugars guideline / ICMR-NIN",
                addedSugar == null ? "MISSING" : classifyBand(addedSugar, isLiquid ? 2.5 : 5.0, isLiquid ? 11.25 : 22.5),
                "Sugars and syrups added during processing or manufacturing (not naturally locked inside whole fruits or plain milk).",
                "Checking 'Added Sugars' separates sweetened foods from naturally sweet whole foods. If not declared, inspect the ingredient list for sugar terms.",
                llmInterps.get("addedsugars")));

        nutrients.add(buildNutrient("fibre", "Dietary Fibre", "g", fibre, servingGrams,
                30.0, "30 g daily reference", "ICMR-NIN / general adult guideline",
                fibre == null ? "MISSING" : (fibre >= 6.0 ? "LOW" : (fibre >= 3.0 ? "MODERATE" : "INFO")),
                "The indigestible plant part of carbohydrates that supports digestion and slower sugar absorption.",
                "Higher fibre is generally positive: ≥3 g/100g is a 'source of fibre' and ≥6 g/100g is 'high in fibre' under common labelling standards.",
                llmInterps.get("fibre")));

        nutrients.add(buildNutrient("protein", "Protein", "g", protein, servingGrams,
                50.0, "50 g daily reference", "General adult ~2,000 kcal reference intake",
                protein == null ? "MISSING" : (protein >= 12.0 ? "LOW" : (protein >= 6.0 ? "MODERATE" : "INFO")),
                "Protein supplies amino acids needed for muscle, tissue, and enzyme maintenance.",
                "Protein helps with satiety and balances carbohydrate-heavy foods.",
                llmInterps.get("protein")));

        nutrients.add(buildNutrient("sodium", "Sodium", "mg", sodium, servingGrams,
                2000.0, "2,000 mg/day (~5 g salt)", "WHO adult guideline",
                classifyBand(sodium, 120.0, 600.0),
                "Sodium is the mineral component of table salt and many preservatives/flavour enhancers.",
                "Even sweet snacks can contain hidden sodium. Threshold bands: ≤120 mg low, >600 mg high per 100g/ml (UK FSA).",
                llmInterps.get("sodium")));

        String overview = getText(ngNode, "overview", 800);
        if (isBlank(overview)) {
            overview = buildFallbackNutritionOverview(energy, totalSugar, satFat, sodium, protein, fibre, isLiquid, sugarTsp100);
        }

        return NutritionEducationGuide.builder()
                .servingSizeDeclared(servingDeclared)
                .servingSizeGrams(servingGrams)
                .basisUsed(basisUsed)
                .isLiquid(isLiquid)
                .sugarTeaspoonsPer100g(sugarTsp100)
                .sugarTeaspoonsPerServing(sugarTspServing)
                .teaspoonAssumptionNote(DEFAULT_TEASPOON_NOTE)
                .servingLimitationNote(servingLimitationNote)
                .overview(overview)
                .nutrients(nutrients)
                .build();
    }

    private NovaEducationGuide buildNovaGuide(
            int novaClass,
            String novaReasoning,
            List<Ingredient> orderedIngredients,
            ProductInsights insights,
            JsonNode eduNode) {

        int safeClass = Math.max(1, Math.min(4, novaClass));
        JsonNode novaNode = getObj(eduNode, "novaGuide");

        String headline = getText(novaNode, "headlineReasoning", 500);
        if (isBlank(headline)) {
            headline = !isBlank(novaReasoning)
                    ? novaReasoning
                    : "Classified as NOVA " + safeClass + " based on the degree and purpose of industrial processing indicated by the ingredient list.";
        }

        List<String> supporting = new ArrayList<>();
        if (novaNode != null && novaNode.has("supportingIngredients") && novaNode.get("supportingIngredients").isArray()) {
            for (JsonNode s : novaNode.get("supportingIngredients")) {
                if (supporting.size() >= 8) break;
                if (s.isTextual() && !s.asText().isBlank()) {
                    supporting.add(truncate(s.asText().trim(), 160));
                }
            }
        }
        if (supporting.isEmpty()) {
            if (insights.getAdditives() != null) {
                for (AdditiveInsight a : insights.getAdditives().stream().limit(4).toList()) {
                    supporting.add(a.getName() + " (" + a.getCode() + ")");
                }
            }
            if (insights.getHiddenSugars() != null) {
                for (String hs : insights.getHiddenSugars().stream().limit(3).toList()) {
                    supporting.add(hs + " (refined/added sweetener)");
                }
            }
            if (supporting.isEmpty() && !orderedIngredients.isEmpty()) {
                orderedIngredients.stream().limit(3).map(Ingredient::getName).forEach(supporting::add);
            }
        }

        String whyItMatters = getText(novaNode, "whyItMatters", 500);
        if (isBlank(whyItMatters)) {
            whyItMatters = "NOVA groups foods by how heavily they are industrially processed—not just by individual nutrients. "
                    + "It helps you notice when a food relies mainly on refined extracts and cosmetic additives versus recognisable whole ingredients.";
        }

        String doesAndDoesNot = getText(novaNode, "whatNovaDoesAndDoesNotTellYou", 500);
        if (isBlank(doesAndDoesNot)) {
            doesAndDoesNot = "NOVA tells you about processing level and formulation style. It does NOT act as a personal medical risk score "
                    + "and does not replace checking actual calories, sugars, fats, sodium, fibre, and portion frequency.";
        }

        List<NovaGroupDefinition> groups = List.of(
                NovaGroupDefinition.builder()
                        .groupNumber(1)
                        .title("Unprocessed or Minimally Processed")
                        .shortDescription("Whole foods from nature with minimal cleaning, drying, freezing, or grinding—no added sugars, oils, or salt.")
                        .examples("Fresh fruit, vegetables, eggs, plain milk, rolled oats, lentils")
                        .currentProduct(safeClass == 1)
                        .build(),
                NovaGroupDefinition.builder()
                        .groupNumber(2)
                        .title("Processed Culinary Ingredients")
                        .shortDescription("Substances pressed, refined, or extracted from Group 1 foods, used in small amounts for cooking and seasoning.")
                        .examples("Vegetable oil, butter, sugar, salt, honey, vinegar")
                        .currentProduct(safeClass == 2)
                        .build(),
                NovaGroupDefinition.builder()
                        .groupNumber(3)
                        .title("Processed Foods")
                        .shortDescription("Recognisable whole foods combined with Group 2 staples (salt, sugar, oil) to preserve or improve taste.")
                        .examples("Fresh bread, cheese, salted roasted nuts, canned beans")
                        .currentProduct(safeClass == 3)
                        .build(),
                NovaGroupDefinition.builder()
                        .groupNumber(4)
                        .title("Ultra-Processed Foods")
                        .shortDescription("Industrial formulations built mainly from refined extracts, modified oils/sugars, and cosmetic additives (colours, emulsifiers, flavourings).")
                        .examples("Candy-coated chocolates, sodas, instant noodles, packaged chips, sweetened cereals")
                        .currentProduct(safeClass == 4)
                        .build()
        );

        return NovaEducationGuide.builder()
                .assignedClass(safeClass)
                .headlineReasoning(headline)
                .supportingIngredients(supporting)
                .whyItMatters(whyItMatters)
                .whatNovaDoesAndDoesNotTellYou(doesAndDoesNot)
                .groups(groups)
                .build();
    }

    private ScoreExplanationGuide buildScoreGuide(NutritionScore detScore, JsonNode eduNode) {
        JsonNode sgNode = getObj(eduNode, "scoreGuide");
        Integer score = detScore != null ? detScore.getScore() : null;
        String confidence = (detScore != null && detScore.getConfidence() != null) ? detScore.getConfidence().name() : "LOW";
        boolean isLiquid = detScore != null && Boolean.TRUE.equals(detScore.getIsLiquid());
        List<String> missing = (detScore != null && detScore.getMissingNutrients() != null)
                ? new ArrayList<>(detScore.getMissingNutrients())
                : new ArrayList<>();

        List<ScoreFactorItem> parsedFactors = new ArrayList<>();
        Integer baselinePoints = null;
        if (detScore != null && detScore.getContributingFactors() != null) {
            for (String raw : detScore.getContributingFactors()) {
                if (raw == null || raw.isBlank()) continue;
                ScoreFactorItem item = parseFactor(raw);
                if ("BASELINE".equals(item.getImpact()) && baselinePoints == null) {
                    Matcher bm = BASELINE_POINTS_PATTERN.matcher(raw);
                    if (bm.find()) {
                        baselinePoints = Integer.parseInt(bm.group(1));
                    }
                }
                parsedFactors.add(item);
            }
        }
        if (baselinePoints == null && score != null) {
            baselinePoints = 70;
        }

        String narrative = getText(sgNode, "narrative", 700);
        if (isBlank(narrative)) {
            if (score == null) {
                narrative = "A deterministic nutrition score could not be calculated because key nutrient values are missing or cannot be normalized to per-100g/ml.";
            } else {
                narrative = String.format(Locale.ROOT,
                        "This product scored %d/100 (%s confidence) using TrueLabel AI's deterministic per-100%s rules, starting from a 70-point baseline and adjusting for sugar, saturated fat, trans fat, sodium, energy density, fibre, protein, high-concern additives, and hidden sugars.",
                        score, confidence, isLiquid ? "ml" : "g");
            }
        }

        String methodologyNote = "Score is calculated deterministically from normalized per-100" + (isLiquid ? "ml" : "g")
                + " values using UK FSA/FSS-aligned traffic-light bands, starting at 70 pts and clamped to 0–100. "
                + "Limitations: extreme values can push the raw total below 0 (clamped to 0), it does not measure individual portion sizes, and it is an informational comparison tool—not a medical score.";

        return ScoreExplanationGuide.builder()
                .score(score)
                .confidence(confidence)
                .isLiquid(isLiquid)
                .baselinePoints(baselinePoints)
                .factors(parsedFactors)
                .missingNutrients(missing)
                .narrative(narrative)
                .methodologyNote(methodologyNote)
                .build();
    }

    private ShopperTakeawaysGuide buildTakeaways(
            Product product,
            List<String> redFlags,
            List<ClaimVerdict> claimVerdicts,
            NutritionScore detScore,
            JsonNode eduNode) {

        JsonNode tkNode = getObj(eduNode, "takeaways");

        List<String> important = readStringList(tkNode, "mostImportantFindings", 5, 260);
        if (important.isEmpty()) {
            if (detScore != null && detScore.getScore() != null) {
                important.add("Deterministic nutrition score: " + detScore.getScore() + "/100 (" + detScore.getConfidence() + " confidence).");
            }
            if (product != null && product.getIngredients() != null && !product.getIngredients().isEmpty()) {
                important.add("First ingredient by weight order: " + product.getIngredients().get(0).getName() + ".");
            }
        }

        List<String> watchOut = readStringList(tkNode, "whatToWatchOutFor", 6, 260);
        if (watchOut.isEmpty() && redFlags != null) {
            watchOut.addAll(redFlags.stream().limit(5).toList());
        }

        List<String> claimsToVerify = readStringList(tkNode, "claimsToVerifyFurther", 5, 240);
        if (claimsToVerify.isEmpty() && claimVerdicts != null) {
            for (ClaimVerdict cv : claimVerdicts) {
                if ("UNVERIFIABLE".equalsIgnoreCase(cv.getVerdict()) || "MISLEADING".equalsIgnoreCase(cv.getVerdict())) {
                    claimsToVerify.add("\"" + cv.getClaimText() + "\" — " + cv.getVerdict().toLowerCase(Locale.ROOT) + " from the label alone.");
                }
            }
        }

        List<String> compare = readStringList(tkNode, "whatToCompareWhenShopping", 5, 260);
        if (compare.isEmpty()) {
            compare.add("Compare sugar, saturated fat, and sodium per 100g across similar products rather than by serving size.");
            compare.add("Check the first 3 ingredients—aim for recognisable whole foods ahead of added sugars or refined fats.");
            compare.add("Look for higher dietary fibre and protein relative to total energy when comparing everyday staples.");
        }

        List<String> learned = readStringList(tkNode, "whatYouLearned", 5, 260);
        if (learned.isEmpty()) {
            learned.add("Ingredients are listed from heaviest to lightest at manufacture, though exact percentages aren't guaranteed.");
            learned.add("Different ingredient names (like liquid glucose or maltodextrin) can stack up into the same sugar category.");
            learned.add("INS/E-numbers identify specific approved additives by function—decode each individually instead of guessing.");
        }

        String finalAssessment = getText(tkNode, "finalAssessment", 700);
        if (isBlank(finalAssessment)) {
            finalAssessment = "Use this report as a calm, practical guide—not a strict ban list. "
                    + "Understanding what sits at the top of the ingredient list and how the numbers compare per 100g lets you decide how often this fits your own diet.";
        }

        return ShopperTakeawaysGuide.builder()
                .mostImportantFindings(important)
                .whatToWatchOutFor(watchOut)
                .claimsToVerifyFurther(claimsToVerify)
                .whatToCompareWhenShopping(compare)
                .whatYouLearned(learned)
                .finalAssessment(finalAssessment)
                .build();
    }

    // ---- Helper Methods ----

    private void addGroupIfNotEmpty(
            List<IngredientCategoryGroup> groups,
            String category,
            String label,
            String whyItMatters,
            List<GroupedIngredientItem> items) {
        if (items != null && !items.isEmpty()) {
            groups.add(IngredientCategoryGroup.builder()
                    .category(category)
                    .label(label)
                    .whyItMatters(whyItMatters)
                    .items(items)
                    .build());
        }
    }

    private ScoreFactorItem parseFactor(String raw) {
        String impact = "INFO";
        Integer delta = null;

        if (raw.toLowerCase(Locale.ROOT).startsWith("baseline score")) {
            impact = "BASELINE";
        } else if (raw.toLowerCase(Locale.ROOT).startsWith("data quality warning")) {
            impact = "WARNING";
        } else if (raw.toLowerCase(Locale.ROOT).contains("clamped")) {
            impact = "CLAMP";
        } else {
            Matcher m = SCORE_DELTA_PATTERN.matcher(raw);
            if (m.find()) {
                delta = Integer.parseInt(m.group(1));
                if (delta < 0) impact = "PENALTY";
                else if (delta > 0) impact = "BONUS";
            }
        }

        int colonIdx = raw.indexOf(':');
        String label = (colonIdx > 0 && colonIdx < 65) ? raw.substring(0, colonIdx).trim() : raw;
        return ScoreFactorItem.builder()
                .label(label)
                .pointsDelta(delta)
                .impact(impact)
                .detail(raw)
                .build();
    }

    private NutrientExplanation buildNutrient(
            String key,
            String label,
            String unit,
            Double valuePer100g,
            Double servingGrams,
            Double benchmarkValue,
            String benchmarkLabel,
            String benchmarkSource,
            String band,
            String whatItMeans,
            String whyItMatters,
            String llmInterpretation) {

        Double perServing = scaleServing(valuePer100g, servingGrams);
        Integer pct100 = (valuePer100g != null && benchmarkValue != null && benchmarkValue > 0)
                ? (int) Math.round((valuePer100g / benchmarkValue) * 100.0)
                : null;
        Integer pctServing = (perServing != null && benchmarkValue != null && benchmarkValue > 0)
                ? (int) Math.round((perServing / benchmarkValue) * 100.0)
                : null;

        String interp = !isBlank(llmInterpretation)
                ? llmInterpretation
                : defaultNutrientInterpretation(label, unit, valuePer100g, band, pct100);

        return NutrientExplanation.builder()
                .key(key)
                .label(label)
                .unit(unit)
                .valuePer100g(valuePer100g)
                .valuePerServing(perServing)
                .band(band)
                .benchmarkValue(benchmarkValue)
                .benchmarkLabel(benchmarkLabel)
                .benchmarkSource(benchmarkSource)
                .percentOfBenchmarkPer100g(pct100)
                .percentOfBenchmarkPerServing(pctServing)
                .whatItMeans(whatItMeans)
                .whyItMatters(whyItMatters)
                .productInterpretation(interp)
                .build();
    }

    private List<Ingredient> sortIngredientsByOrder(List<Ingredient> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        List<Ingredient> indexed = new ArrayList<>(raw);
        boolean hasAnyOrder = indexed.stream().anyMatch(i -> i != null && i.getOrderIndex() != null);
        if (hasAnyOrder) {
            indexed.sort(Comparator.comparingInt(i -> (i != null && i.getOrderIndex() != null) ? i.getOrderIndex() : Integer.MAX_VALUE));
        }
        return indexed;
    }

    private String categorizeIngredient(String name, ProductInsights insights, String allergenFlag, boolean isHiddenSugar) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (isHiddenSugar || lower.matches(".*\\b(sugar|glucose|fructose|sucrose|maltose|dextrose|syrup|honey|jaggery|gur|molasses|maltodextrin|sweetener|stevia|aspartame|sucralose)\\b.*")) {
            return "Sugars & Sweeteners";
        }
        if (isDetectedAdditive(lower, insights.getAdditives())
                || lower.matches(".*\\b(emulsifiers?|colou?rs?|preservatives?|glazing\\s+agent|stabili[sz]ers?|thickeners?|acidity\\s+regulator|raising\\s+agent|antioxidants?|anti-?caking|ins\\s*\\d{3}|e\\s*\\d{3})\\b.*")) {
            return "Additives & Colours";
        }
        if (lower.matches(".*\\b(oil|oils|fat|fats|shortening|margarine|hydrogenated|palm|palmolein|ghee|butterfat|cocoa\\s+butter|shea)\\b.*")) {
            return "Fats & Oils";
        }
        if (lower.matches(".*\\b(wheat|flour|maida|atta|starch|cornstarch|corn\\s+flour|rice\\s+flour|oat|oats|barley|semolina|rava|suji|millet|multigrain)\\b.*")) {
            return "Flour & Starches";
        }
        if ((allergenFlag != null && allergenFlag.equalsIgnoreCase("Milk"))
                || lower.matches(".*\\b(milk|milk\\s+solids|whey|casein|butter|cheese|cream|yogurt|curd|skimmed\\s+milk|lactose|butter\\s+oil)\\b.*")) {
            return "Dairy Ingredients";
        }
        if (lower.matches(".*\\b(cocoa|cacao|chocolate|vanilla|flavo?ur|spice|spices|cinnamon|cardamom|mint|coffee|tea|aroma)\\b.*")) {
            return "Cocoa & Flavourings";
        }
        if (lower.matches(".*\\b(almond|cashew|peanut|hazelnut|walnut|pistachio|sesame|flax|chia|nut|nuts|seed|seeds|fruit|berry|date|raisin|apple|banana)\\b.*")) {
            return "Whole Foods & Produce";
        }
        return "Other Functional Ingredients";
    }

    private boolean isDetectedAdditive(String ingLower, List<AdditiveInsight> additives) {
        if (additives == null || additives.isEmpty()) return false;
        for (AdditiveInsight a : additives) {
            if (a.getCode() != null && !a.getCode().isBlank()) {
                String c = a.getCode().toLowerCase(Locale.ROOT);
                if (ingLower.contains(c)) return true;
                Matcher m = CODE_DIGITS_PATTERN.matcher(c);
                if (m.find() && ingLower.matches(".*\\b" + Pattern.quote(m.group(1).toLowerCase(Locale.ROOT)) + "\\b.*")) {
                    return true;
                }
            }
            if (a.getName() != null && !a.getName().isBlank()) {
                String base = a.getName().toLowerCase(Locale.ROOT).replaceAll("\\(.*?\\)", "").trim();
                if (base.length() > 3 && ingLower.contains(base)) return true;
            }
        }
        return false;
    }

    private String matchAllergen(String name, List<String> allergens) {
        if (allergens == null || allergens.isEmpty()) return null;
        String lower = name.toLowerCase(Locale.ROOT);
        for (String a : allergens) {
            if (a == null || a.isBlank()) continue;
            String al = a.toLowerCase(Locale.ROOT);
            if (al.equals("milk") && (lower.contains("coconut milk") || lower.contains("almond milk") || lower.contains("oat milk") || lower.contains("soy milk"))) {
                continue;
            }
            if (al.equals("gluten") && (lower.contains("wheat") || lower.contains("barley") || lower.contains("rye") || lower.contains("malt"))) {
                return "Gluten";
            }
            if (lower.contains(al)) return a;
        }
        return null;
    }

    private boolean matchesTermList(String name, List<String> terms) {
        if (terms == null || terms.isEmpty()) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        for (String t : terms) {
            if (t != null && !t.isBlank() && lower.contains(t.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private String normalizeAdditiveKey(String code) {
        if (code == null) return "";
        String clean = code.trim().toLowerCase(Locale.ROOT);
        clean = clean.replaceFirst("^(ins|e)\\s*-?\\s*", "");
        return clean.replaceAll("[^a-z0-9]", "");
    }

    private String buildInsLabel(String code) {
        String key = normalizeAdditiveKey(code);
        if (key.isEmpty()) return code;
        String upper = key.toUpperCase(Locale.ROOT);
        return "INS " + upper + " / E" + upper;
    }

    private String inferFunctionalCategory(String code, String note, String name) {
        String combined = ((note != null ? note : "") + " " + (name != null ? name : "")).toLowerCase(Locale.ROOT);
        if (combined.contains("glazing")) return "Glazing Agent";
        if (combined.contains("emulsifier") || combined.contains("lecithin")) return "Emulsifier";
        if (combined.contains("stabiliser") || combined.contains("stabilizer") || combined.contains("thickener") || combined.contains("gum")) return "Stabiliser / Thickener";
        if (combined.contains("preservative")) return "Preservative";
        if (combined.contains("sweetener")) return "Sweetener";
        if (combined.contains("antioxidant")) return "Antioxidant";
        if (combined.contains("acidity regulator") || combined.contains("acid ")) return "Acidity Regulator";
        if (combined.contains("flavour enhancer")) return "Flavour Enhancer";
        if (combined.contains("anti-caking")) return "Anti-caking Agent";
        if (combined.contains("raising agent")) return "Raising Agent";
        if (combined.contains("colour") || combined.contains("color") || combined.contains("dye") || combined.contains("pigment")) return "Food Colour";

        String digits = normalizeAdditiveKey(code).replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            try {
                int num = Integer.parseInt(digits);
                if (num >= 100 && num < 200) return "Food Colour";
                if (num >= 200 && num < 300) return "Preservative";
                if (num >= 300 && num < 400) return "Antioxidant / Acidity Regulator";
                if (num >= 400 && num < 500) return "Emulsifier / Stabiliser";
                if (num >= 500 && num < 600) return "Acidity / Raising / Anti-caking Agent";
                if (num >= 600 && num < 700) return "Flavour Enhancer";
                if (num >= 900 && num < 1000) return "Glazing Agent / Sweetener";
            } catch (NumberFormatException ignored) {}
        }
        return "Food Additive";
    }

    private String defaultAdditivePurpose(String category, String name) {
        String n = name != null ? name : "This additive";
        return switch (category) {
            case "Food Colour" -> n + " adds, restores, or standardizes visual colour so the product looks uniform and appealing.";
            case "Emulsifier" -> n + " helps fat and water ingredients blend smoothly instead of separating.";
            case "Glazing Agent" -> n + " forms a thin protective sheen on the surface to keep pieces shiny and prevent sticking.";
            case "Preservative" -> n + " slows microbial spoilage to extend shelf life.";
            case "Antioxidant / Acidity Regulator", "Acidity Regulator" -> n + " balances acidity/pH or helps protect flavours and fats from oxidation.";
            case "Stabiliser / Thickener", "Emulsifier / Stabiliser" -> n + " maintains texture, viscosity, and consistency over shelf life.";
            case "Sweetener" -> n + " adds sweetness with fewer calories or lower sugar mass than table sugar.";
            default -> n + " performs a specific technological or sensory role in the packaged formulation.";
        };
    }

    private String defaultIngredientExplanation(String name, int position, String category, boolean hiddenSugar, String allergen) {
        if (hiddenSugar) {
            return name + " sits at position #" + position + " and acts as a disguised/added sugar ingredient alongside any plain sugar on the label.";
        }
        if (allergen != null) {
            return name + " is at position #" + position + " and introduces the " + allergen + " allergen into this product.";
        }
        return name + " appears at position #" + position + " in the ingredient list (" + category.toLowerCase(Locale.ROOT) + ").";
    }

    private String defaultIngredientFunction(String category) {
        return switch (category) {
            case "Sugars & Sweeteners" -> "Sweetness, bulk, texture, and browning";
            case "Fats & Oils" -> "Richness, mouthfeel, structure, and shelf stability";
            case "Flour & Starches" -> "Structure, binding, and bulk";
            case "Dairy Ingredients" -> "Creaminess, flavour, protein, and dairy solids";
            case "Cocoa & Flavourings" -> "Taste, aroma, and flavour identity";
            case "Additives & Colours" -> "Visual appeal, texture stability, or shelf-life function";
            case "Whole Foods & Produce" -> "Primary whole-food base, flavour, or texture";
            default -> "Supporting role in recipe balance";
        };
    }

    private String defaultNutritionalSignificance(String category, boolean hiddenSugar, String allergen) {
        if (hiddenSugar) return "Adds free sugars and quick-release calories without significant fibre or micronutrients.";
        if (allergen != null) return "Important allergen source (" + allergen + "); relevant for allergies and dietary exclusions.";
        return switch (category) {
            case "Sugars & Sweeteners" -> "Increases total sugars, carbohydrates, and energy density.";
            case "Fats & Oils" -> "Primary driver of calories and fat content (check saturated/trans fat balance).";
            case "Flour & Starches" -> "Contributes carbohydrates; refined versions are usually lower in fibre.";
            case "Dairy Ingredients" -> "Adds protein and minerals alongside lactose and dairy fat.";
            case "Additives & Colours" -> "Usually present in small technological quantities; check decoded additive notes below.";
            default -> "Contributes to overall recipe balance depending on exact quantity.";
        };
    }

    private String buildFallbackHeadline(String productName, NutritionScore detScore, int novaClass) {
        if (detScore != null && detScore.getScore() != null) {
            if (detScore.getScore() >= 70) {
                return productName + " scores " + detScore.getScore() + "/100 (NOVA " + novaClass + ") with a relatively balanced nutrition profile.";
            } else if (detScore.getScore() >= 40) {
                return productName + " scores " + detScore.getScore() + "/100 (NOVA " + novaClass + ") — worth reading the trade-offs before buying regularly.";
            } else {
                return productName + " scores " + detScore.getScore() + "/100 (NOVA " + novaClass + ") — a treat-style profile best understood by sugar, fat, and processing level.";
            }
        }
        return "Decoding the label of " + productName + " (NOVA " + novaClass + ") — what the ingredients and nutrition facts actually tell you.";
    }

    private String buildFallbackNutritionOverview(Double energy, Double sugar, Double satFat, Double sodium, Double protein, Double fibre, boolean isLiquid, Double sugarTsp) {
        String unit = isLiquid ? "100ml" : "100g";
        List<String> notes = new ArrayList<>();
        if (sugar != null) {
            String tsp = sugarTsp != null ? " (≈ " + sugarTsp + " tsp)" : "";
            notes.add(String.format(Locale.ROOT, "%.1fg sugar per %s%s", sugar, unit, tsp));
        }
        if (satFat != null) notes.add(String.format(Locale.ROOT, "%.1fg saturated fat", satFat));
        if (sodium != null) notes.add(String.format(Locale.ROOT, "%.0fmg sodium", sodium));
        if (protein != null && protein >= 6) notes.add(String.format(Locale.ROOT, "%.1fg protein", protein));
        if (fibre != null && fibre >= 3) notes.add(String.format(Locale.ROOT, "%.1fg fibre", fibre));
        if (notes.isEmpty()) {
            return "Review the declared nutrients per " + unit + " below. Missing values are marked honestly rather than guessed.";
        }
        return "Key figures per " + unit + " include " + String.join(", ", notes)
                + (energy != null ? String.format(Locale.ROOT, " (%.0f kcal).", energy) : ".");
    }

    private String defaultNutrientInterpretation(String label, String unit, Double val, String band, Integer pct100) {
        if (val == null) return "Not declared on this label scan.";
        String base = String.format(Locale.ROOT, "%s is %.1f %s per 100g/ml", label, val, unit);
        if (pct100 != null) {
            base += String.format(Locale.ROOT, " (~%d%% of the daily reference benchmark)", pct100);
        }
        if ("HIGH".equals(band)) return base + " — this falls in the high band for regular everyday foods.";
        if ("MODERATE".equals(band)) return base + " — this sits in the moderate band.";
        if ("LOW".equals(band)) return base + " — this sits in a favourable band.";
        return base + ".";
    }

    private String classifyBand(Double value, double medThreshold, double highThreshold) {
        if (value == null) return "MISSING";
        if (value > highThreshold) return "HIGH";
        if (value > medThreshold) return "MODERATE";
        return "LOW";
    }

    private String classifyEnergy(Double kcal) {
        if (kcal == null) return "MISSING";
        if (kcal > 450) return "HIGH";
        if (kcal > 300) return "MODERATE";
        return "LOW";
    }

    private String classifyTotalFat(Double fat, boolean isLiquid) {
        if (fat == null) return "MISSING";
        return classifyBand(fat, isLiquid ? 1.5 : 3.0, isLiquid ? 8.75 : 17.5);
    }

    private Double scaleServing(Double per100, Double servingGrams) {
        if (per100 == null || servingGrams == null || servingGrams <= 0) return null;
        return round1((per100 * servingGrams) / 100.0);
    }

    private Double round1(double val) {
        return BigDecimal.valueOf(val).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private JsonNode getObj(JsonNode parent, String field) {
        if (parent != null && parent.has(field) && parent.get(field).isObject()) {
            return parent.get(field);
        }
        return null;
    }

    private String getText(JsonNode node, String field, int maxLen) {
        if (node == null || !node.hasNonNull(field) || !node.get(field).isTextual()) {
            return null;
        }
        String text = node.get(field).asText().trim();
        return text.isEmpty() ? null : truncate(text, maxLen);
    }

    private List<String> readStringList(JsonNode node, String field, int maxItems, int maxChars) {
        List<String> out = new ArrayList<>();
        if (node == null || !node.has(field) || !node.get(field).isArray()) return out;
        for (JsonNode item : node.get(field)) {
            if (out.size() >= maxItems) break;
            if (item.isTextual() && !item.asText().isBlank()) {
                out.add(truncate(item.asText().trim(), maxChars));
            }
        }
        return out;
    }

    private String normalizeTone(String raw) {
        if (raw == null) return "INFO";
        String up = raw.toUpperCase(Locale.ROOT);
        if (up.equals("GOOD") || up.equals("POSITIVE")) return "GOOD";
        if (up.equals("WATCH") || up.equals("CAUTION") || up.equals("WARN")) return "WATCH";
        return "INFO";
    }

    private String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) return s;
        return s.substring(0, maxLen).trim() + "...";
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
