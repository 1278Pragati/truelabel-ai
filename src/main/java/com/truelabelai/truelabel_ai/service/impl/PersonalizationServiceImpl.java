package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.config.PersonalizationProperties;
import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.dto.response.*;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.enums.*;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.InsightsService;
import com.truelabelai.truelabel_ai.service.NutritionNormalizer;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PersonalizationServiceImpl implements PersonalizationService {

    private static final String DISCLAIMER = "Informational only, not medical advice.";

    private final UserProfileRepository userProfileRepository;
    private final ProductRepository productRepository;
    private final CurrentUserProvider currentUserProvider;
    private final InsightsService insightsService;
    private final NutritionNormalizer nutritionNormalizer;
    private final PersonalizationProperties properties;

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getUserProfile() {
        Long currentUserId = currentUserProvider.getCurrentUserId();
        return userProfileRepository.findById(currentUserId)
                .map(this::mapToResponse)
                .orElseGet(this::buildDefaultResponse);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserProfile(UserProfileRequest request) {
        User user = currentUserProvider.getCurrentUser();
        List<String> canonicalAllergens = validateAndCanonicalizeAllergens(request.getAllergens());
        validateNumericThresholds(request);

        UserProfile profile = userProfileRepository.findById(user.getId())
                .orElseGet(() -> UserProfile.builder()
                        .user(user)
                        .userId(user.getId())
                        .build());

        profile.setAllergens(canonicalAllergens);
        profile.setDietPreference(request.getDietPreference() != null ? request.getDietPreference() : DietPreference.NONE);
        profile.setConditions(request.getConditions() != null ? new ArrayList<>(request.getConditions()) : new ArrayList<>());
        profile.setMaxSugarGPer100g(request.getMaxSugarGPer100g());
        profile.setMaxSodiumMgPer100g(request.getMaxSodiumMgPer100g());
        profile.setMaxSatFatGPer100g(request.getMaxSatFatGPer100g());
        profile.setUpdatedAt(LocalDateTime.now());

        UserProfile saved = userProfileRepository.save(profile);
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PersonalizedInsightsResponse getPersonalizedInsights(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));

        Long currentUserId = currentUserProvider.getCurrentUserId();
        UserProfile profile = userProfileRepository.findById(currentUserId)
                .orElseGet(() -> buildDefaultEntity(currentUserId));

        return evaluateProduct(product, profile);
    }

    @Override
    public PersonalizedInsightsResponse evaluateProduct(Product product, UserProfile profile) {
        if (profile == null) {
            profile = buildDefaultEntity(null);
        }

        NormalizedNutrition nutrition = nutritionNormalizer.normalize(product.getComposition());
        ProductInsights insights = insightsService.analyze(product);

        List<PersonalizedReason> reasons = new ArrayList<>();
        List<String> matchedAllergens = new ArrayList<>();
        List<String> mayContainMatches = new ArrayList<>();
        List<String> dietConflicts = new ArrayList<>();

        // 0. If user declared allergens or diet preference and product has no ingredients -> DATA_GAP CAUTION
        boolean hasAllergenInfo = (product.getIngredients() != null && !product.getIngredients().isEmpty())
                || (product.getDeclaredAllergens() != null && !product.getDeclaredAllergens().isEmpty())
                || (insights != null && insights.getAllergens() != null && !insights.getAllergens().isEmpty())
                || (insights != null && insights.getMayContainAllergens() != null && !insights.getMayContainAllergens().isEmpty());
        boolean hasIngredientsForDiet = (product.getIngredients() != null && !product.getIngredients().isEmpty())
                || (insights != null && insights.getDietTags() != null && !insights.getDietTags().isEmpty());

        boolean hasAllergens = profile.getAllergens() != null && !profile.getAllergens().isEmpty();
        boolean hasDiet = profile.getDietPreference() != null && profile.getDietPreference() != DietPreference.NONE;

        if (!hasAllergenInfo && hasAllergens) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Allergens could not be verified because the ingredient list is missing")
                    .build());
        }
        if (!hasIngredientsForDiet && hasDiet) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message(String.format("Ingredients list is missing; cannot verify %s diet suitability", profile.getDietPreference()))
                    .build());
        }

        // 1. Declared allergen matches the profile -> AVOID
        evaluateDeclaredAllergens(profile, insights, matchedAllergens, reasons);

        // 2. mayContain allergen matches -> CAUTION
        evaluateMayContainAllergens(profile, insights, matchedAllergens, mayContainMatches, reasons);

        // 3. Diet tag checks (false -> AVOID; null -> CAUTION)
        evaluateDietPreference(profile, insights, dietConflicts, reasons, !hasIngredientsForDiet, product);

        // 4. Medical conditions checks (DIABETES, HYPERTENSION, HIGH_CHOLESTEROL)
        evaluateConditions(profile, nutrition, insights, reasons);

        // 5. User-defined max_* thresholds -> CAUTION
        evaluateCustomThresholds(profile, nutrition, reasons);

        // 6. Verdict determination: worst severity across reasons
        SafetyVerdict verdict = determineVerdict(reasons, nutrition, product, profile);
        ConfidenceLevel confidence = computeConfidence(product, nutrition);
        List<String> dataGaps = collectDataGaps(reasons, product, nutrition);

        return PersonalizedInsightsResponse.builder()
                .verdict(verdict)
                .confidence(confidence)
                .dataGaps(dataGaps)
                .reasons(reasons)
                .matchedAllergens(matchedAllergens)
                .mayContainMatches(mayContainMatches)
                .dietConflicts(dietConflicts)
                .disclaimer(DISCLAIMER)
                .build();
    }

    private void evaluateDeclaredAllergens(UserProfile profile, ProductInsights insights,
                                           List<String> matchedAllergens, List<PersonalizedReason> reasons) {
        if (profile.getAllergens() == null || profile.getAllergens().isEmpty()
                || insights == null || insights.getAllergens() == null) {
            return;
        }

        for (String userAllergen : profile.getAllergens()) {
            for (String prodAllergen : insights.getAllergens()) {
                if (prodAllergen.equalsIgnoreCase(userAllergen)) {
                    if (!matchedAllergens.contains(prodAllergen)) {
                        matchedAllergens.add(prodAllergen);
                    }
                    reasons.add(PersonalizedReason.builder()
                            .type("ALLERGEN")
                            .severity("AVOID")
                            .message(String.format("Contains declared allergen '%s' (actual: present in ingredients, threshold: 0 %s)",
                                    prodAllergen, userAllergen))
                            .build());
                    break;
                }
            }
        }
    }

    private void evaluateMayContainAllergens(UserProfile profile, ProductInsights insights,
                                             List<String> matchedAllergens, List<String> mayContainMatches,
                                             List<PersonalizedReason> reasons) {
        if (profile.getAllergens() == null || profile.getAllergens().isEmpty()
                || insights == null || insights.getMayContainAllergens() == null) {
            return;
        }

        for (String userAllergen : profile.getAllergens()) {
            for (String traceAllergen : insights.getMayContainAllergens()) {
                if (traceAllergen.equalsIgnoreCase(userAllergen) && !matchedAllergens.contains(traceAllergen)) {
                    if (!mayContainMatches.contains(traceAllergen)) {
                        mayContainMatches.add(traceAllergen);
                    }
                    reasons.add(PersonalizedReason.builder()
                            .type("MAY_CONTAIN")
                            .severity("CAUTION")
                            .message(String.format("May contain trace allergen '%s' (actual: cross-contamination warning present, threshold: must be free of %s traces)",
                                    traceAllergen, userAllergen))
                            .build());
                    break;
                }
            }
        }
    }

    private void evaluateDietPreference(UserProfile profile, ProductInsights insights,
                                        List<String> dietConflicts, List<PersonalizedReason> reasons,
                                        boolean ingredientsEmpty, Product product) {
        DietPreference dietPref = profile.getDietPreference();
        if (dietPref == null || dietPref == DietPreference.NONE) {
            return;
        }

        String dietName = dietPref.name();

        if (dietPref == DietPreference.GLUTEN_FREE) {
            TagResult tag = insights != null ? insights.getTag(DietTag.GLUTEN_FREE.name()) : null;
            boolean hasGlutenFreeClaim = hasGlutenFreeClaim(product);
            boolean mayContainGluten = insights != null && insights.getMayContainAllergens() != null
                    && insights.getMayContainAllergens().contains("Gluten");

            if (mayContainGluten && hasGlutenFreeClaim) {
                reasons.add(PersonalizedReason.builder()
                        .type("DIET")
                        .severity("CAUTION")
                        .message("Product claims gluten-free but has cross-contamination warning (may contain gluten)")
                        .build());
            } else if (tag == null || tag.getValue() == null) {
                dietConflicts.add("GLUTEN_FREE");
                if (!ingredientsEmpty) {
                    reasons.add(PersonalizedReason.builder()
                            .type("DIET")
                            .severity("CAUTION")
                            .message("Insufficient data to confirm GLUTEN_FREE suitability (actual: unverified/null tag, threshold: GLUTEN_FREE required)")
                            .build());
                }
            } else if (Boolean.FALSE.equals(tag.getValue())) {
                dietConflicts.add("GLUTEN_FREE");
                String reasonClause = tag.getReason() != null ? ": " + tag.getReason() : "";
                reasons.add(PersonalizedReason.builder()
                        .type("DIET")
                        .severity("AVOID")
                        .message(String.format("Product violates GLUTEN_FREE diet requirement (actual: non-gluten-free%s, threshold: GLUTEN_FREE required)", reasonClause))
                        .build());
            }
            return;
        }

        if (dietPref == DietPreference.DAIRY_FREE) {
            TagResult tag = insights != null ? insights.getTag(DietTag.DAIRY_FREE.name()) : null;
            if (tag == null || tag.getValue() == null) {
                dietConflicts.add("DAIRY_FREE");
                if (!ingredientsEmpty) {
                    reasons.add(PersonalizedReason.builder()
                            .type("DIET")
                            .severity("CAUTION")
                            .message("Insufficient data to confirm DAIRY_FREE suitability (actual: unverified/null tag, threshold: DAIRY_FREE required)")
                            .build());
                }
            } else if (Boolean.FALSE.equals(tag.getValue())) {
                dietConflicts.add("DAIRY_FREE");
                String reasonClause = tag.getReason() != null ? ": " + tag.getReason() : "";
                reasons.add(PersonalizedReason.builder()
                        .type("DIET")
                        .severity("AVOID")
                        .message(String.format("Product violates DAIRY_FREE diet requirement (actual: non-dairy-free%s, threshold: DAIRY_FREE required)", reasonClause))
                        .build());
            }
            return;
        }

        if (dietPref == DietPreference.EGGETARIAN) {
            TagResult vegTag = insights != null ? insights.getTag(DietTag.VEGETARIAN.name()) : null;
            if (vegTag == null || vegTag.getValue() == null) {
                dietConflicts.add("EGGETARIAN");
                if (!ingredientsEmpty) {
                    reasons.add(PersonalizedReason.builder()
                            .type("DIET")
                            .severity("CAUTION")
                            .message("Insufficient data to confirm EGGETARIAN suitability (actual: unverified/null tag, threshold: EGGETARIAN required)")
                            .build());
                }
            } else if (Boolean.FALSE.equals(vegTag.getValue())) {
                String reason = vegTag.getReason() != null ? vegTag.getReason() : "";
                String items = reason.contains(":") ? reason.substring(reason.indexOf(':') + 1) : reason;
                boolean containsMeatOrFish = items.matches("(?i).*\\b(meat|chicken|beef|pork|mutton|lamb|fish|shrimp|prawn|crab|lobster|gelatin|cochineal|carmine|e120|lard|tallow)\\b.*");
                if (containsMeatOrFish) {
                    dietConflicts.add("EGGETARIAN");
                    reasons.add(PersonalizedReason.builder()
                            .type("DIET")
                            .severity("AVOID")
                            .message(String.format("Product violates EGGETARIAN diet requirement (actual: non-eggetarian: %s, threshold: EGGETARIAN required)", items.trim()))
                            .build());
                }
            }
            return;
        }

        TagResult tag = insights != null ? insights.getTag(dietName) : null;

        if (tag == null || tag.getValue() == null) {
            dietConflicts.add(dietName);
            if (!ingredientsEmpty) {
                reasons.add(PersonalizedReason.builder()
                        .type("DIET")
                        .severity("CAUTION")
                        .message(String.format("Insufficient data to confirm %s suitability (actual: unverified/null tag, threshold: %s required)",
                                dietName, dietName))
                        .build());
            }
        } else if (Boolean.FALSE.equals(tag.getValue())) {
            dietConflicts.add(dietName);
            String reasonClause = tag.getReason() != null ? ": " + tag.getReason() : "";
            reasons.add(PersonalizedReason.builder()
                    .type("DIET")
                    .severity("AVOID")
                    .message(String.format("Product violates %s diet requirement (actual: non-%s%s, threshold: %s required)",
                            dietName, dietName.toLowerCase(), reasonClause, dietName))
                    .build());
        }
    }

    private boolean hasGlutenFreeClaim(Product product) {
        if (product == null) {
            return false;
        }
        if (product.getClaims() != null) {
            for (var claim : product.getClaims()) {
                if (claim != null && claim.getText() != null
                        && claim.getText().matches("(?i).*\\bgluten[- ]free\\b.*")) {
                    return true;
                }
            }
        }
        if (product.getIngredients() != null) {
            for (var ing : product.getIngredients()) {
                if (ing != null && ing.getName() != null
                        && ing.getName().matches("(?i).*\\bgluten[- ]free\\b.*")) {
                    return true;
                }
            }
        }
        if (product.getProductName() != null && product.getProductName().matches("(?i).*\\bgluten[- ]free\\b.*")) {
            return true;
        }
        return false;
    }

    private void evaluateConditions(UserProfile profile, NormalizedNutrition nutrition,
                                    ProductInsights insights, List<PersonalizedReason> reasons) {
        if (profile.getConditions() == null || profile.getConditions().isEmpty()) {
            return;
        }

        for (HealthCondition condition : profile.getConditions()) {
            switch (condition) {
                case DIABETES -> evaluateDiabetes(nutrition, insights, reasons);
                case HYPERTENSION -> evaluateHypertension(nutrition, reasons);
                case HIGH_CHOLESTEROL -> evaluateHighCholesterol(nutrition, reasons);
            }
        }
    }

    private void evaluateDiabetes(NormalizedNutrition nutrition, ProductInsights insights, List<PersonalizedReason> reasons) {
        boolean isBasisUnknown = nutrition == null || nutrition.getBasis() == null || nutrition.getBasis() == NutritionBasis.UNKNOWN;
        Double sugar = (!isBasisUnknown && nutrition != null) ? nutrition.getTotalSugarG() : null;

        if (isBasisUnknown) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Nutrition basis is unknown; cannot verify sugar content for DIABETES evaluation")
                    .build());
        } else if (sugar == null) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Sugar data is missing for DIABETES evaluation")
                    .build());
        } else {
            double avoidSugar = properties.getDiabetes().getAvoidSugarG();
            double cautionSugar = properties.getDiabetes().getCautionSugarG();

            if (sugar > avoidSugar) {
                reasons.add(PersonalizedReason.builder()
                        .type("CONDITION")
                        .severity("AVOID")
                        .message(String.format("High sugar for DIABETES: %.1fg/100g (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                                sugar, sugar, avoidSugar))
                        .build());
            } else if (sugar > cautionSugar) {
                reasons.add(PersonalizedReason.builder()
                        .type("CONDITION")
                        .severity("CAUTION")
                        .message(String.format("Moderate sugar for DIABETES: %.1fg/100g (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                                sugar, sugar, cautionSugar))
                        .build());
            }
        }

        double avoidAddedSugar = properties.getDiabetes().getAvoidAddedSugarG();
        Double addedSugar = (!isBasisUnknown && nutrition != null) ? nutrition.getAddedSugarG() : null;
        if (addedSugar != null && addedSugar > avoidAddedSugar) {
            reasons.add(PersonalizedReason.builder()
                    .type("CONDITION")
                    .severity("AVOID")
                    .message(String.format("High added sugar for DIABETES: %.1fg/100g (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                            addedSugar, addedSugar, avoidAddedSugar))
                    .build());
        }

        List<String> sugarTerms = (insights != null && insights.getAddedSugarTerms() != null && !insights.getAddedSugarTerms().isEmpty())
                ? insights.getAddedSugarTerms()
                : (insights != null && insights.getHiddenSugars() != null ? insights.getHiddenSugars() : Collections.emptyList());
        if (sugarTerms != null && !sugarTerms.isEmpty()) {
            reasons.add(PersonalizedReason.builder()
                    .type("CONDITION")
                    .severity("CAUTION")
                    .message(String.format("Added or hidden sugars present for DIABETES: %s (actual: %d detected, threshold: 0 added sugars)",
                            String.join(", ", sugarTerms), sugarTerms.size()))
                    .build());
        }
    }

    private void evaluateHypertension(NormalizedNutrition nutrition, List<PersonalizedReason> reasons) {
        boolean isBasisUnknown = nutrition == null || nutrition.getBasis() == null || nutrition.getBasis() == NutritionBasis.UNKNOWN;
        Double sodium = (!isBasisUnknown && nutrition != null) ? nutrition.getSodiumMg() : null;

        if (isBasisUnknown) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Nutrition basis is unknown; cannot verify sodium content for HYPERTENSION evaluation")
                    .build());
            return;
        } else if (sodium == null) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Sodium data is missing for HYPERTENSION evaluation")
                    .build());
            return;
        }

        double avoidSodium = properties.getHypertension().getAvoidSodiumMg();
        double cautionSodium = properties.getHypertension().getCautionSodiumMg();

        if (sodium > avoidSodium) {
            reasons.add(PersonalizedReason.builder()
                    .type("CONDITION")
                    .severity("AVOID")
                    .message(String.format("High sodium for HYPERTENSION: %.1fmg/100g (actual: %.1fmg/100g, threshold: <= %.1fmg/100g)",
                                    sodium, sodium, avoidSodium))
                    .build());
        } else if (sodium > cautionSodium) {
            reasons.add(PersonalizedReason.builder()
                    .type("CONDITION")
                    .severity("CAUTION")
                    .message(String.format("Moderate sodium for HYPERTENSION: %.1fmg/100g (actual: %.1fmg/100g, threshold: <= %.1fmg/100g)",
                                    sodium, sodium, cautionSodium))
                    .build());
        }
    }

    private void evaluateHighCholesterol(NormalizedNutrition nutrition, List<PersonalizedReason> reasons) {
        boolean isBasisUnknown = nutrition == null || nutrition.getBasis() == null || nutrition.getBasis() == NutritionBasis.UNKNOWN;
        Double satFat = (!isBasisUnknown && nutrition != null) ? nutrition.getSaturatedFatG() : null;
        Double transFat = (!isBasisUnknown && nutrition != null) ? nutrition.getTransFatG() : null;

        if (isBasisUnknown) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Nutrition basis is unknown; cannot verify saturated fat content for HIGH_CHOLESTEROL evaluation")
                    .build());
        } else if (satFat == null) {
            reasons.add(PersonalizedReason.builder()
                    .type("DATA_GAP")
                    .severity("CAUTION")
                    .message("Saturated fat data is missing for HIGH_CHOLESTEROL evaluation")
                    .build());
        } else {
            double avoidSatFat = properties.getHighCholesterol().getAvoidSatFatG();
            double cautionSatFat = properties.getHighCholesterol().getCautionSatFatG();

            if (satFat > avoidSatFat) {
                reasons.add(PersonalizedReason.builder()
                        .type("CONDITION")
                        .severity("AVOID")
                        .message(String.format("High saturated fat for HIGH_CHOLESTEROL: %.1fg/100g (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                                satFat, satFat, avoidSatFat))
                        .build());
            } else if (satFat > cautionSatFat) {
                reasons.add(PersonalizedReason.builder()
                        .type("CONDITION")
                        .severity("CAUTION")
                        .message(String.format("Moderate saturated fat for HIGH_CHOLESTEROL: %.1fg/100g (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                                satFat, satFat, cautionSatFat))
                        .build());
            }
        }

        double cautionTransFat = properties.getHighCholesterol().getCautionTransFatG();
        if (transFat != null && transFat > cautionTransFat) {
            reasons.add(PersonalizedReason.builder()
                    .type("CONDITION")
                    .severity("CAUTION")
                    .message(String.format("Trans fat present for HIGH_CHOLESTEROL: %.2fg/100g (actual: %.2fg/100g, threshold: <= %.1fg/100g)",
                            transFat, transFat, cautionTransFat))
                    .build());
        }
    }

    private void evaluateCustomThresholds(UserProfile profile, NormalizedNutrition nutrition, List<PersonalizedReason> reasons) {
        boolean isBasisUnknown = nutrition == null || nutrition.getBasis() == null || nutrition.getBasis() == NutritionBasis.UNKNOWN;

        if (profile.getMaxSugarGPer100g() != null) {
            if (isBasisUnknown) {
                reasons.add(PersonalizedReason.builder()
                        .type("DATA_GAP")
                        .severity("CAUTION")
                        .message("Nutrition basis is unknown; cannot evaluate custom maximum sugar threshold")
                        .build());
            } else if (nutrition.getTotalSugarG() == null) {
                reasons.add(PersonalizedReason.builder()
                        .type("DATA_GAP")
                        .severity("CAUTION")
                        .message("Sugar data is missing for custom maximum threshold evaluation")
                        .build());
            } else {
                double actual = nutrition.getTotalSugarG();
                double threshold = profile.getMaxSugarGPer100g();
                if (actual > threshold) {
                    reasons.add(PersonalizedReason.builder()
                            .type("CUSTOM_THRESHOLD")
                            .severity("CAUTION")
                            .message(String.format("Sugar per 100g exceeds personal maximum (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                                    actual, threshold))
                            .build());
                }
            }
        }

        if (profile.getMaxSodiumMgPer100g() != null) {
            if (isBasisUnknown) {
                reasons.add(PersonalizedReason.builder()
                        .type("DATA_GAP")
                        .severity("CAUTION")
                        .message("Nutrition basis is unknown; cannot evaluate custom maximum sodium threshold")
                        .build());
            } else if (nutrition.getSodiumMg() == null) {
                reasons.add(PersonalizedReason.builder()
                        .type("DATA_GAP")
                        .severity("CAUTION")
                        .message("Sodium data is missing for custom maximum threshold evaluation")
                        .build());
            } else {
                double actual = nutrition.getSodiumMg();
                double threshold = profile.getMaxSodiumMgPer100g();
                if (actual > threshold) {
                    reasons.add(PersonalizedReason.builder()
                            .type("CUSTOM_THRESHOLD")
                            .severity("CAUTION")
                            .message(String.format("Sodium per 100g exceeds personal maximum (actual: %.1fmg/100g, threshold: <= %.1fmg/100g)",
                                    actual, threshold))
                            .build());
                }
            }
        }

        if (profile.getMaxSatFatGPer100g() != null) {
            if (isBasisUnknown) {
                reasons.add(PersonalizedReason.builder()
                        .type("DATA_GAP")
                        .severity("CAUTION")
                        .message("Nutrition basis is unknown; cannot evaluate custom maximum saturated fat threshold")
                        .build());
            } else if (nutrition.getSaturatedFatG() == null) {
                reasons.add(PersonalizedReason.builder()
                        .type("DATA_GAP")
                        .severity("CAUTION")
                        .message("Saturated fat data is missing for custom maximum threshold evaluation")
                        .build());
            } else {
                double actual = nutrition.getSaturatedFatG();
                double threshold = profile.getMaxSatFatGPer100g();
                if (actual > threshold) {
                    reasons.add(PersonalizedReason.builder()
                            .type("CUSTOM_THRESHOLD")
                            .severity("CAUTION")
                            .message(String.format("Saturated fat per 100g exceeds personal maximum (actual: %.1fg/100g, threshold: <= %.1fg/100g)",
                                    actual, threshold))
                            .build());
                }
            }
        }
    }

    private SafetyVerdict determineVerdict(List<PersonalizedReason> reasons, NormalizedNutrition nutrition, Product product, UserProfile profile) {
        boolean hasAvoid = reasons.stream().anyMatch(r -> "AVOID".equalsIgnoreCase(r.getSeverity()));
        if (hasAvoid) {
            return SafetyVerdict.AVOID;
        }

        boolean hasCaution = reasons.stream().anyMatch(r -> "CAUTION".equalsIgnoreCase(r.getSeverity()));
        if (hasCaution) {
            return SafetyVerdict.CAUTION;
        }

        boolean hasUserDeclarations = hasAnyUserDeclaration(profile);
        boolean basisUnknown = nutrition == null || nutrition.getBasis() == null || nutrition.getBasis() == NutritionBasis.UNKNOWN;
        boolean noIngredients = product.getIngredients() == null || product.getIngredients().isEmpty();

        if (!hasUserDeclarations && (basisUnknown || noIngredients)) {
            return SafetyVerdict.UNKNOWN;
        }

        return SafetyVerdict.SAFE;
    }

    private ConfidenceLevel computeConfidence(Product product, NormalizedNutrition nutrition) {
        boolean ingredientsMissing = product.getIngredients() == null || product.getIngredients().isEmpty();
        boolean basisUnknown = nutrition == null || nutrition.getBasis() == null
                || nutrition.getBasis() == NutritionBasis.UNKNOWN;

        if (ingredientsMissing || basisUnknown) {
            return ConfidenceLevel.LOW;
        }

        boolean someNutrientsMissing = nutrition.getEnergyKcal() == null
                || nutrition.getTotalSugarG() == null
                || nutrition.getSaturatedFatG() == null
                || nutrition.getSodiumMg() == null
                || nutrition.getProteinG() == null
                || nutrition.getCarbohydratesG() == null
                || nutrition.getTotalFatG() == null;

        if (someNutrientsMissing) {
            return ConfidenceLevel.MEDIUM;
        }

        return ConfidenceLevel.HIGH;
    }

    private List<String> collectDataGaps(List<PersonalizedReason> reasons, Product product, NormalizedNutrition nutrition) {
        List<String> dataGaps = new ArrayList<>();
        for (PersonalizedReason r : reasons) {
            if ("DATA_GAP".equalsIgnoreCase(r.getType()) && !dataGaps.contains(r.getMessage())) {
                dataGaps.add(r.getMessage());
            }
        }

        boolean ingredientsMissing = product.getIngredients() == null || product.getIngredients().isEmpty();
        boolean basisUnknown = nutrition == null || nutrition.getBasis() == null
                || nutrition.getBasis() == NutritionBasis.UNKNOWN;

        if (ingredientsMissing && dataGaps.stream().noneMatch(g -> g.toLowerCase().contains("ingredient"))) {
            dataGaps.add("Ingredients list is missing");
        }
        if (basisUnknown && dataGaps.stream().noneMatch(g -> g.toLowerCase().contains("basis"))) {
            dataGaps.add("Nutrition basis is unknown");
        }
        if (nutrition != null && !basisUnknown) {
            if (nutrition.getEnergyKcal() == null) dataGaps.add("Energy (kcal) data is missing");
            if (nutrition.getTotalSugarG() == null && dataGaps.stream().noneMatch(g -> g.toLowerCase().contains("sugar"))) {
                dataGaps.add("Sugar data is missing");
            }
            if (nutrition.getSaturatedFatG() == null && dataGaps.stream().noneMatch(g -> g.toLowerCase().contains("saturated fat"))) {
                dataGaps.add("Saturated fat data is missing");
            }
            if (nutrition.getSodiumMg() == null && dataGaps.stream().noneMatch(g -> g.toLowerCase().contains("sodium"))) {
                dataGaps.add("Sodium data is missing");
            }
            if (nutrition.getProteinG() == null) dataGaps.add("Protein data is missing");
            if (nutrition.getCarbohydratesG() == null) dataGaps.add("Carbohydrates data is missing");
            if (nutrition.getTotalFatG() == null && dataGaps.stream().noneMatch(g -> g.toLowerCase().contains("fat"))) {
                dataGaps.add("Total fat data is missing");
            }
        }

        return dataGaps;
    }

    private boolean hasAnyUserDeclaration(UserProfile profile) {
        if (profile == null) return false;
        boolean hasAllergens = profile.getAllergens() != null && !profile.getAllergens().isEmpty();
        boolean hasDiet = profile.getDietPreference() != null && profile.getDietPreference() != DietPreference.NONE;
        boolean hasConditions = profile.getConditions() != null && !profile.getConditions().isEmpty();
        boolean hasThresholds = profile.getMaxSugarGPer100g() != null
                || profile.getMaxSodiumMgPer100g() != null
                || profile.getMaxSatFatGPer100g() != null;
        return hasAllergens || hasDiet || hasConditions || hasThresholds;
    }

    private List<String> validateAndCanonicalizeAllergens(List<String> allergens) {
        if (allergens == null || allergens.isEmpty()) {
            return new ArrayList<>();
        }

        List<String> canonical = new ArrayList<>();
        for (String item : allergens) {
            if (item == null || item.trim().isBlank()) {
                continue;
            }
            if (!insightsService.isValidAllergenCategory(item)) {
                throw new ValidationFailedException(String.format(
                        "Unknown allergen category '%s'. Valid allergen categories are: %s",
                        item, insightsService.getAllergenCategories()
                ));
            }
            String canonicalName = insightsService.getCanonicalAllergenCategory(item);
            if (!canonical.contains(canonicalName)) {
                canonical.add(canonicalName);
            }
        }
        return canonical;
    }

    private void validateNumericThresholds(UserProfileRequest request) {
        if (request.getMaxSugarGPer100g() != null && request.getMaxSugarGPer100g() < 0) {
            throw new ValidationFailedException("Maximum sugar per 100g must be non-negative");
        }
        if (request.getMaxSodiumMgPer100g() != null && request.getMaxSodiumMgPer100g() < 0) {
            throw new ValidationFailedException("Maximum sodium per 100g must be non-negative");
        }
        if (request.getMaxSatFatGPer100g() != null && request.getMaxSatFatGPer100g() < 0) {
            throw new ValidationFailedException("Maximum saturated fat per 100g must be non-negative");
        }
    }

    private UserProfileResponse mapToResponse(UserProfile profile) {
        return UserProfileResponse.builder()
                .allergens(profile.getAllergens() != null ? profile.getAllergens() : new ArrayList<>())
                .dietPreference(profile.getDietPreference() != null ? profile.getDietPreference() : DietPreference.NONE)
                .conditions(profile.getConditions() != null ? profile.getConditions() : new ArrayList<>())
                .maxSugarGPer100g(profile.getMaxSugarGPer100g())
                .maxSodiumMgPer100g(profile.getMaxSodiumMgPer100g())
                .maxSatFatGPer100g(profile.getMaxSatFatGPer100g())
                .updatedAt(profile.getUpdatedAt())
                .build();
    }

    private UserProfileResponse buildDefaultResponse() {
        return UserProfileResponse.builder()
                .allergens(new ArrayList<>())
                .dietPreference(DietPreference.NONE)
                .conditions(new ArrayList<>())
                .maxSugarGPer100g(null)
                .maxSodiumMgPer100g(null)
                .maxSatFatGPer100g(null)
                .updatedAt(null)
                .build();
    }

    private UserProfile buildDefaultEntity(Long userId) {
        return UserProfile.builder()
                .userId(userId)
                .allergens(new ArrayList<>())
                .dietPreference(DietPreference.NONE)
                .conditions(new ArrayList<>())
                .maxSugarGPer100g(null)
                .maxSodiumMgPer100g(null)
                .maxSatFatGPer100g(null)
                .build();
    }
}
