package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.TagResult;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.DietTag;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import com.truelabelai.truelabel_ai.model.AdditiveFlag;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.InsightsService;
import com.truelabelai.truelabel_ai.service.NutritionNormalizer;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class InsightsServiceImpl implements InsightsService {

    private final ObjectMapper objectMapper;
    private final NutritionNormalizer nutritionNormalizer;

    @Autowired
    public InsightsServiceImpl(ObjectMapper objectMapper, NutritionNormalizer nutritionNormalizer) {
        this.objectMapper = objectMapper;
        this.nutritionNormalizer = nutritionNormalizer;
    }

    public InsightsServiceImpl(ObjectMapper objectMapper) {
        this(objectMapper, new NutritionNormalizer());
    }

    private List<AdditiveInsight> additivesCatalog = new ArrayList<>();
    private Map<String, AdditiveInsight> additivesByNormalizedCode = new HashMap<>();
    private Map<String, List<String>> allergensMap = new LinkedHashMap<>();
    private List<String> dietExclusions = new ArrayList<>();
    private List<Map.Entry<Pattern, String>> precompiledExclusionPatterns = new ArrayList<>();
    private Map<String, AdditiveFlag> additiveFlagsByNormalizedCode = new HashMap<>();
    private final Map<String, Pattern> wordPatternCache = new ConcurrentHashMap<>();

    private static final Pattern E_NUMBER_PATTERN = Pattern.compile("(?i)\\bE\\s*-?\\s*(\\d{3,4}[a-z]?(?:\\s*\\([ivx]+\\))?)\\b");
    private static final Pattern INS_NUMBER_PATTERN = Pattern.compile("(?i)\\bINS\\s*(\\d{3,4}[a-z]?(?:\\s*\\([ivx]+\\))?)\\b");

    private static final Pattern FUNCTIONAL_CLASS_PATTERN = Pattern.compile(
            "(?i)\\b(?:acidity\\s+regulators?|regulators?|emulsifiers?|preservatives?|colou?rs?|antioxidants?|" +
            "stabili[sz]ers?|thickeners?|flavo?ur\\s+enhancers?|raising\\s+agents?|sweeteners?|" +
            "anti-?caking(?:\\s+agents?)?|gelling\\s+agents?|humectants?|glazing\\s+agents?|acids?)\\b[\\s:-]*"
    );

    private static final Pattern ADDITIVE_CODE_OR_NUM_PATTERN = Pattern.compile(
            "(?i)\\b(?:INS\\s*|E\\s*)?(\\d{3,4}[a-z]?(?:\\s*\\([ivx]+\\))?)(?!\\s*(?:%|g|gm|gms|kg|ml|l|cal|kcal)\\b)"
    );

    private static final Pattern INS_OR_E_CHAIN_PATTERN = Pattern.compile(
            "(?i)\\b(?:INS|E)\\s*(\\d{3,4}[a-z]?(?:\\s*\\([ivx]+\\))?)((?:\\s*(?:,|&|/|\\band\\b)\\s*(?:(?:INS|E)\\s*)?\\d{3,4}[a-z]?(?:\\s*\\([ivx]+\\))?)+)"
    );

    private static final Pattern MAY_CONTAIN_PATTERN = Pattern.compile(
            "(?i)(?:allergen\\s+advice\\s*:?\\s*)?\\bmay\\s+contain\\b\\s*(?:traces\\s+of\\s*:?|traces:?|:)?\\s*([^\\r\\n.;]+)"
    );

    private static final Pattern CONTAINS_PATTERN = Pattern.compile(
            "(?i)(?:allergen\\s+advice\\s*:?\\s*)?\\bcontains\\b\\s*:?\\s*([^\\r\\n.;]+)"
    );

    private static final Pattern GLUTEN_FREE_CLAIM_PATTERN = Pattern.compile(
            "(?i)\\bgluten[- ]free(?:\\s+certified)?(?:\\s*oats?)?\\b"
    );

    private static final Pattern PLANT_BUTTER_OR_MILK_COMPOUND_PATTERN = Pattern.compile(
            "(?i)\\b(almond|cashew|peanut|hazelnut|walnut|pistachio|pecan|macadamia|sunflower|sesame|soy|soya|oat|rice|coconut|cocoa|cacao|shea|mango|kokum|seed|nut)\\b(?:\\s+(?:flour|meal|powder|roasted|raw|organic|natural|unsweetened|sweetened))?(?:\\s*(?:&|and|/|,)\\s*(?:\\b(?:flour|meal|powder)\\b\\s*)?)*\\b(butter|milk|cream)s?\\b"
    );

    private static final List<String> PLAIN_SUGAR_TERMS = List.of(
            "sugar",
            "cane sugar",
            "brown sugar",
            "icing sugar",
            "powdered sugar",
            "raw sugar",
            "palm sugar",
            "coconut sugar",
            "gur",
            "khandsari",
            "mishri",
            "white sugar",
            "beet sugar",
            "demerara sugar",
            "muscovado",
            "turbinado",
            "castor sugar",
            "caster sugar",
            "jaggery powder"
    );

    private static final List<String> HIDDEN_SUGAR_TERMS = List.of(
            "maltodextrin",
            "dextrose",
            "invert syrup",
            "invert sugar",
            "jaggery",
            "liquid glucose",
            "glucose syrup",
            "corn syrup",
            "high fructose corn syrup",
            "fructose",
            "maltose",
            "sucrose",
            "cane juice",
            "evaporated cane juice",
            "brown rice syrup",
            "agave nectar",
            "agave syrup",
            "maple syrup",
            "molasses",
            "barley malt",
            "malt extract",
            "caramel syrup",
            "honey",
            "dextrin",
            "treacle",
            "golden syrup"
    );

    private static final List<String> NON_VEGAN_KEYWORDS = List.of(
            "milk", "dairy", "butter", "ghee", "paneer", "cheese", "cream", "curd", "dahi",
            "whey", "casein", "caseinate", "lactose", "makkhan", "khoya", "mawa", "malai",
            "egg", "eggs", "meat", "chicken", "beef", "pork", "mutton", "lamb", "fish",
            "shrimp", "prawn", "crab", "lobster", "gelatin", "honey", "cochineal", "carmine",
            "e120", "shellac", "e904", "lard", "tallow"
    );

    private static final List<String> NON_VEGETARIAN_KEYWORDS = List.of(
            "meat", "chicken", "beef", "pork", "mutton", "lamb", "fish", "shrimp", "prawn",
            "crab", "lobster", "gelatin", "cochineal", "carmine", "e120", "lard", "tallow",
            "egg", "eggs", "anda", "ande"
    );

    @PostConstruct
    public void init() {
        loadAdditives();
        loadAllergens();
        loadDietExclusions();
        loadAdditiveFlags();
        precompileWordPatterns();
    }

    private void precompileWordPatterns() {
        HIDDEN_SUGAR_TERMS.forEach(this::getOrCompileWordPattern);
        PLAIN_SUGAR_TERMS.forEach(this::getOrCompileWordPattern);
        NON_VEGAN_KEYWORDS.forEach(this::getOrCompileWordPattern);
        NON_VEGETARIAN_KEYWORDS.forEach(this::getOrCompileWordPattern);

        if (allergensMap != null) {
            allergensMap.forEach((category, keywords) -> {
                getOrCompileWordPattern(category);
                if (keywords != null) {
                    keywords.forEach(this::getOrCompileWordPattern);
                }
            });
        }

        if (additivesCatalog != null) {
            for (AdditiveInsight additive : additivesCatalog) {
                if (additive.getCode() != null) {
                    getOrCompileWordPattern(additive.getCode());
                }
                if (additive.getName() != null) {
                    String baseName = additive.getName().replaceAll("\\(.*?\\)", "").trim();
                    if (!baseName.isBlank()) {
                        getOrCompileWordPattern(baseName);
                    }
                }
                if (additive.getAliases() != null) {
                    for (String alias : additive.getAliases()) {
                        if (alias != null && !alias.isBlank()) {
                            getOrCompileWordPattern(alias);
                        }
                    }
                }
            }
        }

        if (additiveFlagsByNormalizedCode != null) {
            for (Map.Entry<String, AdditiveFlag> entry : additiveFlagsByNormalizedCode.entrySet()) {
                String code = entry.getKey();
                getOrCompileWordPattern(code);
                String digits = code.replaceAll("[^0-9]", "");
                if (!digits.isEmpty()) {
                    getOrCompileWordPattern("ins " + digits);
                    getOrCompileWordPattern("ins" + digits);
                }
                if (entry.getValue().getUnlessContains() != null) {
                    getOrCompileWordPattern(entry.getValue().getUnlessContains());
                }
            }
        }
    }

    public void loadDietExclusions() {
        try {
            ClassPathResource resource = new ClassPathResource("data/diet-exclusions.json");
            try (InputStream is = resource.getInputStream()) {
                List<String> list;
                try {
                    list = objectMapper.readValue(is, new TypeReference<List<String>>() {});
                } catch (Exception e) {
                    Map<String, List<String>> wrapper = objectMapper.readValue(is, new TypeReference<Map<String, List<String>>>() {});
                    list = wrapper.values().iterator().next();
                }
                if (list == null || list.isEmpty()) {
                    throw new IllegalStateException("diet-exclusions.json is empty or invalid");
                }
                this.dietExclusions = list;
                this.precompiledExclusionPatterns = new ArrayList<>();
                for (String phrase : list) {
                    if (phrase != null && !phrase.isBlank()) {
                        String[] words = phrase.trim().split("\\s+");
                        String regex = "(?i)\\b" + Arrays.stream(words).map(Pattern::quote).collect(Collectors.joining("\\s+")) + "\\b";
                        String replacement = "plant_" + phrase.trim().toLowerCase().replaceAll("[\\s-]+", "_");
                        this.precompiledExclusionPatterns.add(Map.entry(Pattern.compile(regex), replacement));
                        getOrCompileWordPattern(phrase);
                    }
                }
                log.info("Successfully loaded {} diet exclusions", dietExclusions.size());
            }
        } catch (Exception e) {
            log.error("Failed to load diet-exclusions.json: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to initialize diet exclusions data at startup", e);
        }
    }

    public void loadAdditiveFlags() {
        try {
            ClassPathResource resource = new ClassPathResource("data/additive-flags.json");
            try (InputStream is = resource.getInputStream()) {
                Map<String, AdditiveFlag> map = objectMapper.readValue(is, new TypeReference<Map<String, AdditiveFlag>>() {});
                if (map == null || map.isEmpty()) {
                    throw new IllegalStateException("additive-flags.json is empty or invalid");
                }
                this.additiveFlagsByNormalizedCode = map.entrySet().stream()
                        .collect(Collectors.toMap(
                                e -> normalizeCode(e.getKey()),
                                Map.Entry::getValue,
                                (existing, replacing) -> existing
                        ));
                log.info("Successfully loaded {} additive flags", additiveFlagsByNormalizedCode.size());
            }
        } catch (Exception e) {
            log.error("Failed to load additive-flags.json: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to initialize additive flags data at startup", e);
        }
    }

    public void loadAdditives() {
        try {
            ClassPathResource resource = new ClassPathResource("data/additives.json");
            try (InputStream is = resource.getInputStream()) {
                List<AdditiveInsight> list = objectMapper.readValue(is, new TypeReference<>() {});
                if (list == null || list.isEmpty()) {
                    throw new IllegalStateException("additives.json is empty or invalid");
                }
                this.additivesCatalog = list;
                this.additivesByNormalizedCode = list.stream()
                        .collect(Collectors.toMap(
                                a -> normalizeCode(a.getCode()),
                                a -> a,
                                (existing, replacing) -> existing
                        ));
                log.info("Successfully loaded {} food additives from catalog", additivesCatalog.size());
            }
        } catch (Exception e) {
            log.error("Failed to load additives.json: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to initialize additives data at startup", e);
        }
    }

    public void loadAllergens() {
        try {
            ClassPathResource resource = new ClassPathResource("data/allergens.json");
            try (InputStream is = resource.getInputStream()) {
                Map<String, List<String>> map = objectMapper.readValue(is, new TypeReference<>() {});
                if (map == null || map.isEmpty()) {
                    throw new IllegalStateException("allergens.json is empty or invalid");
                }
                this.allergensMap = map;
                log.info("Successfully loaded {} major allergen categories", allergensMap.size());
            }
        } catch (Exception e) {
            log.error("Failed to load allergens.json: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to initialize allergens data at startup", e);
        }
    }

    @Override
    public Set<String> getAllergenCategories() {
        return allergensMap != null ? Collections.unmodifiableSet(allergensMap.keySet()) : Collections.emptySet();
    }

    @Override
    public boolean isValidAllergenCategory(String category) {
        if (category == null || allergensMap == null) {
            return false;
        }
        String trimmed = category.trim();
        for (String key : allergensMap.keySet()) {
            if (key.equalsIgnoreCase(trimmed)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String getCanonicalAllergenCategory(String category) {
        if (category == null || allergensMap == null) {
            return null;
        }
        String trimmed = category.trim();
        for (String key : allergensMap.keySet()) {
            if (key.equalsIgnoreCase(trimmed)) {
                return key;
            }
        }
        return null;
    }

    @Override
    public ProductInsights analyze(Product product) {
        if (product == null) {
            return new ProductInsights();
        }

        List<Ingredient> ingredients = product.getIngredients();
        boolean hasIngredients = ingredients != null && !ingredients.isEmpty();

        String combinedIngredientsText = "";
        if (hasIngredients) {
            combinedIngredientsText = ingredients.stream()
                    .map(Ingredient::getName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(", "))
                    .toLowerCase();
        }

        // 1. Separate May Contain and Contains clauses from ingredients text
        List<String> clauseMayContainList = new ArrayList<>();
        List<String> clauseContainsList = new ArrayList<>();

        Matcher mayMatcher = MAY_CONTAIN_PATTERN.matcher(combinedIngredientsText);
        StringBuffer sbWithoutMay = new StringBuffer();
        while (mayMatcher.find()) {
            clauseMayContainList.add(mayMatcher.group(1));
            mayMatcher.appendReplacement(sbWithoutMay, "");
        }
        mayMatcher.appendTail(sbWithoutMay);
        String ingredientsWithoutMayContain = sbWithoutMay.toString();

        Matcher containsMatcher = CONTAINS_PATTERN.matcher(ingredientsWithoutMayContain);
        StringBuffer sbWithoutContains = new StringBuffer();
        while (containsMatcher.find()) {
            clauseContainsList.add(containsMatcher.group(1));
            containsMatcher.appendReplacement(sbWithoutContains, "");
        }
        containsMatcher.appendTail(sbWithoutContains);
        String cleanIngredientsText = sbWithoutContains.toString();

        // 2. Detect Allergens from clean ingredients text
        List<String> detectedAllergens = detectAllergens(cleanIngredientsText, hasIngredients);

        // Add allergens parsed from "Contains ..." clauses
        for (String clause : clauseContainsList) {
            List<String> fromClause = detectAllergens(clause, true);
            for (String a : fromClause) {
                if (!detectedAllergens.contains(a)) {
                    detectedAllergens.add(a);
                }
            }
        }

        // Merge declared allergens (e.g. from Open Food Facts allergens_tags) as authoritative contains allergens
        List<String> declaredAllergens = canonicaliseDeclaredAllergens(product.getDeclaredAllergens());
        for (String declared : declaredAllergens) {
            if (!detectedAllergens.contains(declared)) {
                detectedAllergens.add(declared);
            }
        }

        // 3. Normalise mayContain entries and parsed "May contain" clauses
        List<String> allMayContainRaw = new ArrayList<>();
        if (product.getMayContain() != null) {
            allMayContainRaw.addAll(product.getMayContain());
        }
        allMayContainRaw.addAll(clauseMayContainList);
        List<String> detectedMayContainAllergens = detectMayContainAllergens(allMayContainRaw);

        // 4. Detect Additives
        List<AdditiveInsight> detectedAdditives = detectAdditives(combinedIngredientsText, hasIngredients);

        // 5. Additive-derived Allergens and Diet Flags
        List<String> additiveNonVegan = new ArrayList<>();
        List<String> maybeNonVeganAdditives = new ArrayList<>();
        List<String> additiveNonVeg = new ArrayList<>();
        List<String> maybeNonVegAdditives = new ArrayList<>();

        evaluateAdditiveFlags(
                combinedIngredientsText, detectedAdditives, detectedAllergens,
                additiveNonVegan, maybeNonVeganAdditives, additiveNonVeg, maybeNonVegAdditives
        );

        // 6. Detect Hidden Sugars (disguised/syrup sugars)
        List<String> detectedHiddenSugars = detectHiddenSugars(combinedIngredientsText, hasIngredients);

        // 7. Detect Plain Sugars and Combined Added Sugar Terms (plain + disguised)
        List<String> detectedPlainSugars = detectPlainSugars(combinedIngredientsText, hasIngredients);
        List<String> detectedAddedSugarTerms = new ArrayList<>(detectedPlainSugars);
        for (String hs : detectedHiddenSugars) {
            if (!detectedAddedSugarTerms.contains(hs)) {
                detectedAddedSugarTerms.add(hs);
            }
        }

        // 8. Calculate Diet Tags
        Map<String, TagResult> dietTags = evaluateDietTags(
                product, cleanIngredientsText, hasIngredients, detectedAllergens, detectedMayContainAllergens,
                detectedAddedSugarTerms,
                additiveNonVegan, maybeNonVeganAdditives, additiveNonVeg, maybeNonVegAdditives
        );

        return ProductInsights.builder()
                .allergens(detectedAllergens)
                .mayContainAllergens(detectedMayContainAllergens)
                .dietTags(dietTags)
                .additives(detectedAdditives)
                .hiddenSugars(detectedHiddenSugars)
                .addedSugarTerms(detectedAddedSugarTerms)
                .build();
    }

    private void evaluateAdditiveFlags(
            String text,
            List<AdditiveInsight> detectedAdditives,
            List<String> detectedAllergens,
            List<String> additiveNonVegan,
            List<String> maybeNonVeganAdditives,
            List<String> additiveNonVeg,
            List<String> maybeNonVegAdditives) {

        for (Map.Entry<String, AdditiveFlag> entry : additiveFlagsByNormalizedCode.entrySet()) {
            String normCode = entry.getKey();
            AdditiveFlag flag = entry.getValue();

            String digits = normCode.replaceAll("[^0-9]", "");
            boolean present = detectedAdditives.stream().anyMatch(a -> normalizeCode(a.getCode()).equals(normCode))
                    || containsWord(text, normCode)
                    || (!digits.isEmpty() && containsWord(text, "ins " + digits))
                    || (!digits.isEmpty() && containsWord(text, "ins" + digits));

            if (present) {
                if (flag.getAllergen() != null) {
                    boolean skip = flag.getUnlessContains() != null && containsWord(text, flag.getUnlessContains());
                    if (!skip && !detectedAllergens.contains(flag.getAllergen())) {
                        detectedAllergens.add(flag.getAllergen());
                    }
                }
                String displayCode = normCode.toUpperCase();
                if (flag.isNonVeganTrue()) {
                    if (!additiveNonVegan.contains(displayCode)) {
                        additiveNonVegan.add(displayCode);
                    }
                } else if (flag.isNonVeganMaybe()) {
                    if (!maybeNonVeganAdditives.contains(displayCode)) {
                        maybeNonVeganAdditives.add(displayCode);
                    }
                }

                if (flag.isNonVegetarianTrue()) {
                    if (!additiveNonVeg.contains(displayCode)) {
                        additiveNonVeg.add(displayCode);
                    }
                } else if (flag.isNonVegetarianMaybe()) {
                    if (!maybeNonVegAdditives.contains(displayCode)) {
                        maybeNonVegAdditives.add(displayCode);
                    }
                }
            }
        }
    }

    private String neutralizePlantBasedPhrases(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String result = text;
        for (Map.Entry<Pattern, String> entry : precompiledExclusionPatterns) {
            result = entry.getKey().matcher(result).replaceAll(entry.getValue());
        }
        result = PLANT_BUTTER_OR_MILK_COMPOUND_PATTERN.matcher(result).replaceAll("plant_$1_$2");
        result = GLUTEN_FREE_CLAIM_PATTERN.matcher(result).replaceAll("plant_gluten_free");
        return result;
    }

    public List<String> canonicaliseDeclaredAllergens(List<String> declaredAllergens) {
        if (declaredAllergens == null || declaredAllergens.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        for (String tag : declaredAllergens) {
            String canonical = mapDeclaredTagToCanonical(tag);
            if (canonical != null && !result.contains(canonical)) {
                result.add(canonical);
            }
        }
        return result;
    }

    public String mapDeclaredTagToCanonical(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        String cleaned = tag.trim().toLowerCase();
        // Remove language prefix if present, e.g. "en:", "fr:"
        if (cleaned.contains(":")) {
            cleaned = cleaned.substring(cleaned.indexOf(':') + 1).trim();
        }
        cleaned = cleaned.replace('-', ' ').replace('_', ' ').trim();

        String directCanonical = switch (cleaned) {
            case "milk", "dairy" -> "Milk";
            case "nuts", "tree nuts", "tree nut", "nut" -> "Tree Nuts";
            case "soybeans", "soybean", "soy", "soya" -> "Soybeans";
            case "gluten", "wheat" -> "Gluten";
            case "peanuts", "peanut", "groundnuts", "groundnut" -> "Peanuts";
            case "eggs", "egg" -> "Eggs";
            case "fish", "fishes" -> "Fish";
            case "crustaceans", "crustacean" -> "Crustaceans";
            case "celery", "celeriac" -> "Celery";
            case "mustard", "mustard seeds", "mustard seed" -> "Mustard";
            case "sesame", "sesame seeds", "sesame seed" -> "Sesame";
            case "sulphites", "sulphite", "sulfites", "sulfite",
                 "sulphur dioxide and sulphites", "sulfur dioxide and sulfites",
                 "sulphur dioxide", "sulfur dioxide" -> "Sulphites";
            case "lupin", "lupine" -> "Lupin";
            case "molluscs", "mollusc", "mollusks", "mollusk" -> "Molluscs";
            default -> null;
        };

        if (directCanonical != null) {
            String found = getCanonicalAllergenCategory(directCanonical);
            return found != null ? found : directCanonical;
        }

        // Try direct canonical match
        String canonical = getCanonicalAllergenCategory(cleaned);
        if (canonical != null) {
            return canonical;
        }

        // Try searching in allergensMap keywords
        if (allergensMap != null) {
            for (Map.Entry<String, List<String>> entry : allergensMap.entrySet()) {
                if (entry.getValue() != null && entry.getValue().contains(cleaned)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    private List<String> detectMayContainAllergens(List<String> mayContain) {
        if (mayContain == null || mayContain.isEmpty()) {
            return new ArrayList<>();
        }
        String combinedMayContainText = mayContain.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "))
                .toLowerCase();
        return detectAllergens(combinedMayContainText, !combinedMayContainText.isBlank());
    }

    private List<String> detectAllergens(String text, boolean hasIngredients) {
        if (!hasIngredients || text.isBlank()) {
            return new ArrayList<>();
        }

        String neutralizedText = neutralizePlantBasedPhrases(text);
        List<String> detected = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : allergensMap.entrySet()) {
            String allergenName = entry.getKey();
            List<String> keywords = entry.getValue();

            // Dairy, Egg, Meat, and Gluten keyword searches run on neutralizedText to avoid false positives
            boolean useNeutralized = "Milk".equalsIgnoreCase(allergenName)
                    || "Eggs".equalsIgnoreCase(allergenName)
                    || "Fish".equalsIgnoreCase(allergenName)
                    || "Crustaceans".equalsIgnoreCase(allergenName)
                    || "Molluscs".equalsIgnoreCase(allergenName)
                    || "Gluten".equalsIgnoreCase(allergenName);
            String searchSource = useNeutralized ? neutralizedText : text;

            boolean matched = false;
            if (containsWord(searchSource, allergenName.toLowerCase())) {
                matched = true;
            } else {
                for (String kw : keywords) {
                    if (containsWord(searchSource, kw.toLowerCase())) {
                        matched = true;
                        break;
                    }
                }
            }
            if (matched) {
                detected.add(allergenName);
            }
        }
        return detected;
    }

    private AdditiveInsight findAdditiveByCodeOrNumber(String numberOrCode) {
        if (numberOrCode == null || numberOrCode.isBlank()) {
            return null;
        }
        String clean = numberOrCode.trim().toLowerCase();
        if (clean.startsWith("ins")) {
            clean = clean.substring(3).trim();
        } else if (clean.startsWith("e")) {
            clean = clean.substring(1).trim();
        }
        clean = clean.replaceAll("[^a-z0-9]", "");
        if (clean.isEmpty()) {
            return null;
        }

        // 1. Direct "e" + clean, e.g. "330" -> "e330", "150d" -> "e150d"
        AdditiveInsight direct = additivesByNormalizedCode.get("e" + clean);
        if (direct != null) {
            return direct;
        }

        // 2. If it has a suffix letter or roman numeral, try without suffix: "331i" -> "e331"
        String digitsOnly = clean.replaceAll("[a-z]+$", "");
        if (!digitsOnly.isEmpty() && !digitsOnly.equals(clean)) {
            AdditiveInsight byDigits = additivesByNormalizedCode.get("e" + digitsOnly);
            if (byDigits != null) {
                return byDigits;
            }
        }

        // 3. Check aliases across catalog (in case INS number is listed in aliases)
        String insKey = "ins " + clean;
        for (AdditiveInsight additive : additivesCatalog) {
            if (additive.getAliases() != null) {
                for (String alias : additive.getAliases()) {
                    if (alias != null && alias.equalsIgnoreCase(insKey)) {
                        return additive;
                    }
                }
            }
        }

        return null;
    }

    private String extractBalancedParentheses(String text, int openParenIdx) {
        char openChar = text.charAt(openParenIdx);
        char closeChar = openChar == '(' ? ')' : ']';
        int depth = 1;
        int i = openParenIdx + 1;
        while (i < text.length() && depth > 0) {
            char c = text.charAt(i);
            if (c == openChar) {
                depth++;
            } else if (c == closeChar) {
                depth--;
            }
            i++;
        }
        if (depth == 0) {
            return text.substring(openParenIdx + 1, i - 1);
        }
        return null;
    }

    private void parseAdditiveTokens(String content, Map<String, AdditiveInsight> matched) {
        if (content == null || content.isBlank()) {
            return;
        }
        String[] tokens = content.split("(?i)\\s*(?:,|&|/|\\band\\b)\\s*");
        for (String rawToken : tokens) {
            String token = rawToken.trim();
            if (token.isEmpty()) {
                continue;
            }
            // Reject quantities such as (25%), 10g, 50ml, etc.
            if (token.matches(".*(?:%|\\b\\d+\\s*(?:g|gm|gms|kg|ml|l|mg|cal|kcal)\\b).*")) {
                continue;
            }

            Matcher numMatcher = ADDITIVE_CODE_OR_NUM_PATTERN.matcher(token);
            if (numMatcher.find()) {
                AdditiveInsight insight = findAdditiveByCodeOrNumber(numMatcher.group(1));
                if (insight != null) {
                    matched.put(insight.getCode(), insight);
                }
            } else {
                AdditiveInsight insight = findAdditiveByCodeOrNumber(token);
                if (insight != null) {
                    matched.put(insight.getCode(), insight);
                }
            }
        }
    }

    private List<AdditiveInsight> detectAdditives(String text, boolean hasIngredients) {
        if (!hasIngredients || text == null || text.isBlank()) {
            return new ArrayList<>();
        }

        Map<String, AdditiveInsight> matched = new LinkedHashMap<>();

        // 1. Functional-class parenthesized lists:
        // e.g. "Acidity Regulators (INS 330, 331)", "Emulsifiers (471, 322)", "Raising agents (500(ii), 503(ii))"
        Matcher catMatcher = FUNCTIONAL_CLASS_PATTERN.matcher(text);
        while (catMatcher.find()) {
            int afterMatch = catMatcher.end();
            if (afterMatch < text.length() && (text.charAt(afterMatch) == '(' || text.charAt(afterMatch) == '[')) {
                String inside = extractBalancedParentheses(text, afterMatch);
                if (inside != null && !inside.isBlank()) {
                    parseAdditiveTokens(inside, matched);
                }
            }
        }

        // 2. Chained INS or E number lists: e.g. "INS 330, 331", "E330, E331", "Colour (INS 102 & 110)"
        Matcher chainMatcher = INS_OR_E_CHAIN_PATTERN.matcher(text);
        while (chainMatcher.find()) {
            parseAdditiveTokens(chainMatcher.group(0), matched);
        }

        // 3. Match standalone regex: E\d{3}[a-z]?(\([ivx]+\))?
        Matcher eMatcher = E_NUMBER_PATTERN.matcher(text);
        while (eMatcher.find()) {
            AdditiveInsight insight = findAdditiveByCodeOrNumber(eMatcher.group(1));
            if (insight != null) {
                matched.put(insight.getCode(), insight);
            }
        }

        // 4. Match standalone regex: INS\s*\d{3}[a-z]?(\([ivx]+\))?
        Matcher insMatcher = INS_NUMBER_PATTERN.matcher(text);
        while (insMatcher.find()) {
            AdditiveInsight insight = findAdditiveByCodeOrNumber(insMatcher.group(1));
            if (insight != null) {
                matched.put(insight.getCode(), insight);
            }
        }

        // 5. Match by additive name and code in catalog
        for (AdditiveInsight additive : additivesCatalog) {
            if (matched.containsKey(additive.getCode())) {
                continue;
            }
            String codeNorm = additive.getCode().toLowerCase();
            if (containsWord(text, codeNorm)) {
                matched.put(additive.getCode(), additive);
                continue;
            }

            // check name (e.g., "tartrazine", "sodium benzoate")
            String name = additive.getName().toLowerCase();
            String baseName = name.replaceAll("\\(.*?\\)", "").trim();
            if (!baseName.isBlank() && containsWord(text, baseName)) {
                matched.put(additive.getCode(), additive);
                continue;
            }

            // check aliases (e.g., "MSG", "monosodium glutamate", "ajinomoto", INS numbers)
            if (additive.getAliases() != null) {
                for (String alias : additive.getAliases()) {
                    if (alias != null && !alias.isBlank() && containsWord(text, alias.toLowerCase())) {
                        matched.put(additive.getCode(), additive);
                        break;
                    }
                }
            }
        }

        return new ArrayList<>(matched.values());
    }

    private List<String> detectHiddenSugars(String text, boolean hasIngredients) {
        if (!hasIngredients || text == null || text.isBlank()) {
            return new ArrayList<>();
        }

        List<String> detected = new ArrayList<>();
        for (String sugarTerm : HIDDEN_SUGAR_TERMS) {
            if (containsWord(text, sugarTerm)) {
                detected.add(sugarTerm);
            }
        }
        return detected;
    }

    private List<String> detectPlainSugars(String text, boolean hasIngredients) {
        if (!hasIngredients || text == null || text.isBlank()) {
            return new ArrayList<>();
        }

        List<String> detected = new ArrayList<>();
        for (String sugarTerm : PLAIN_SUGAR_TERMS) {
            if (containsWord(text, sugarTerm)) {
                detected.add(sugarTerm);
            }
        }
        return detected;
    }

    private Map<String, TagResult> evaluateDietTags(
            Product product,
            String text,
            boolean hasIngredients,
            List<String> allergens,
            List<String> mayContainAllergens,
            List<String> addedSugars,
            List<String> additiveNonVegan,
            List<String> maybeNonVeganAdditives,
            List<String> additiveNonVeg,
            List<String> maybeNonVegAdditives) {

        Map<String, TagResult> tags = new LinkedHashMap<>();
        Composition comp = product.getComposition();
        String neutralizedText = neutralizePlantBasedPhrases(text);

        // 1. GLUTEN_FREE
        if (allergens.contains("Gluten")) {
            tags.put(DietTag.GLUTEN_FREE.name(), new TagResult(false, "Contains gluten-containing ingredients"));
        } else if (mayContainAllergens.contains("Gluten")) {
            tags.put(DietTag.GLUTEN_FREE.name(), new TagResult(false, "May contain traces of gluten (cross-contamination risk)"));
        } else if (!hasIngredients) {
            tags.put(DietTag.GLUTEN_FREE.name(), new TagResult(null, "insufficient data"));
        } else {
            tags.put(DietTag.GLUTEN_FREE.name(), new TagResult(true, "No gluten-containing ingredients detected"));
        }

        // 2. DAIRY_FREE
        if (allergens.contains("Milk")) {
            tags.put(DietTag.DAIRY_FREE.name(), new TagResult(false, "Contains milk or dairy ingredients"));
        } else if (!hasIngredients) {
            tags.put(DietTag.DAIRY_FREE.name(), new TagResult(null, "insufficient data"));
        } else {
            tags.put(DietTag.DAIRY_FREE.name(), new TagResult(true, "No dairy ingredients detected"));
        }

        // 3. VEGAN
        List<String> foundNonVegan = new ArrayList<>();
        if (hasIngredients) {
            for (String kw : NON_VEGAN_KEYWORDS) {
                if (containsWord(neutralizedText, kw)) {
                    foundNonVegan.add(kw);
                }
            }
        }
        if (allergens.contains("Milk") && !foundNonVegan.contains("milk")) {
            foundNonVegan.add("milk");
        }
        if (allergens.contains("Eggs") && !foundNonVegan.contains("eggs")) {
            foundNonVegan.add("eggs");
        }
        if (allergens.contains("Fish") && !foundNonVegan.contains("fish")) {
            foundNonVegan.add("fish");
        }
        if (allergens.contains("Crustaceans") && !foundNonVegan.contains("crustaceans")) {
            foundNonVegan.add("crustaceans");
        }
        if (allergens.contains("Molluscs") && !foundNonVegan.contains("molluscs")) {
            foundNonVegan.add("molluscs");
        }
        for (String add : additiveNonVegan) {
            if (!foundNonVegan.contains(add)) {
                foundNonVegan.add(add);
            }
        }

        if (!foundNonVegan.isEmpty()) {
            tags.put(DietTag.VEGAN.name(), new TagResult(false, "Contains animal-derived ingredients: " + String.join(", ", foundNonVegan)));
        } else if (!maybeNonVeganAdditives.isEmpty()) {
            tags.put(DietTag.VEGAN.name(), new TagResult(null, "Additive(s) " + String.join(", ", maybeNonVeganAdditives) + " may be derived from animal or plant sources (unverified)"));
        } else if (!hasIngredients) {
            tags.put(DietTag.VEGAN.name(), new TagResult(null, "insufficient data"));
        } else {
            tags.put(DietTag.VEGAN.name(), new TagResult(true, "No animal-derived ingredients detected"));
        }

        // 4. VEGETARIAN
        List<String> foundNonVeg = new ArrayList<>();
        if (hasIngredients) {
            for (String kw : NON_VEGETARIAN_KEYWORDS) {
                if (containsWord(neutralizedText, kw)) {
                    foundNonVeg.add(kw);
                }
            }
        }
        if (allergens.contains("Fish") && !foundNonVeg.contains("fish")) {
            foundNonVeg.add("fish");
        }
        if (allergens.contains("Crustaceans") && !foundNonVeg.contains("crustaceans")) {
            foundNonVeg.add("crustaceans");
        }
        if (allergens.contains("Molluscs") && !foundNonVeg.contains("molluscs")) {
            foundNonVeg.add("molluscs");
        }
        if (allergens.contains("Eggs") && !foundNonVeg.contains("eggs")) {
            foundNonVeg.add("eggs");
        }
        for (String add : additiveNonVeg) {
            if (!foundNonVeg.contains(add)) {
                foundNonVeg.add(add);
            }
        }

        if (!foundNonVeg.isEmpty()) {
            tags.put(DietTag.VEGETARIAN.name(), new TagResult(false, "Contains meat, seafood, egg, or slaughter by-products: " + String.join(", ", foundNonVeg)));
        } else if (!maybeNonVegAdditives.isEmpty()) {
            tags.put(DietTag.VEGETARIAN.name(), new TagResult(null, "Additive(s) " + String.join(", ", maybeNonVegAdditives) + " may be derived from animal sources (unverified)"));
        } else if (!hasIngredients) {
            tags.put(DietTag.VEGETARIAN.name(), new TagResult(null, "insufficient data"));
        } else {
            tags.put(DietTag.VEGETARIAN.name(), new TagResult(true, "No meat or seafood ingredients detected"));
        }

        // 4. KETO: normalized net carbs (carbohydratesG - fibreG) <= 10g per 100g
        NormalizedNutrition norm = (comp != null && nutritionNormalizer != null)
                ? nutritionNormalizer.normalize(comp) : null;

        if (norm == null || norm.getBasis() == NutritionBasis.UNKNOWN || norm.getCarbohydratesG() == null) {
            tags.put(DietTag.KETO.name(), new TagResult(null, "insufficient data"));
        } else {
            double carbs = norm.getCarbohydratesG();
            double fibre = norm.getFibreG() != null ? norm.getFibreG() : 0.0;
            double netCarbs = carbs - fibre;
            if (netCarbs <= 10.0) {
                tags.put(DietTag.KETO.name(), new TagResult(true, String.format("Net carbohydrates (%.1fg) <= 10g per 100g", netCarbs)));
            } else {
                tags.put(DietTag.KETO.name(), new TagResult(false, String.format("Net carbohydrates (%.1fg) > 10g per 100g", netCarbs)));
            }
        }

        // 5. DIABETIC_FRIENDLY (User-facing label: "Low added sugar")
        if (comp == null || !hasIngredients) {
            tags.put(DietTag.DIABETIC_FRIENDLY.name(), new TagResult(null, "insufficient data"));
        } else {
            Double addedSugar = comp.getAddedSugarG();
            if (addedSugar != null && addedSugar > 2.0) {
                tags.put(DietTag.DIABETIC_FRIENDLY.name(), new TagResult(false, String.format("Added sugar (%.1fg) exceeds 2g per serving", addedSugar)));
            } else if (!addedSugars.isEmpty()) {
                tags.put(DietTag.DIABETIC_FRIENDLY.name(), new TagResult(false, "Contains added sugar ingredients: " + String.join(", ", addedSugars)));
            } else {
                tags.put(DietTag.DIABETIC_FRIENDLY.name(), new TagResult(true, "Low added sugar (<= 2g per serving) and no added or disguised sugar ingredients detected"));
            }
        }

        return tags;
    }

    private Pattern getOrCompileWordPattern(String word) {
        return wordPatternCache.computeIfAbsent(word.toLowerCase().trim(),
                w -> Pattern.compile("(?i)\\b" + Pattern.quote(w) + "\\b"));
    }

    private boolean containsWord(String source, String word) {
        if (source == null || word == null || source.isBlank() || word.isBlank()) {
            return false;
        }
        return getOrCompileWordPattern(word).matcher(source).find();
    }

    private String normalizeCode(String code) {
        if (code == null) return "";
        return code.trim().toLowerCase().replaceAll("[^a-z0-9]", "");
    }
}
