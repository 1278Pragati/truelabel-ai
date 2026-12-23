package com.truelabelai.truelabel_ai.regression;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.config.PersonalizationProperties;
import com.truelabelai.truelabel_ai.dto.response.PersonalizedInsightsResponse;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.HealthCondition;
import com.truelabelai.truelabel_ai.enums.SafetyVerdict;
import com.truelabelai.truelabel_ai.service.NutritionNormalizer;
import com.truelabelai.truelabel_ai.service.impl.InsightsServiceImpl;
import com.truelabelai.truelabel_ai.service.impl.PersonalizationServiceImpl;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SafetyMatrixRegressionTest {

    private static PersonalizationServiceImpl personalizationService;
    private static final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private static final Map<String, Product> productFixtures = new HashMap<>();

    public enum ProfileType {
        PEANUT_ALLERGY,
        MILK_ALLERGY,
        GLUTEN_ALLERGY,
        VEGAN,
        VEGETARIAN,
        DIABETES,
        HYPERTENSION,
        HIGH_CHOLESTEROL,
        NO_PROFILE
    }

    private static final String[] FIXTURE_FILES = {
            "full_data_safe",
            "full_data_unsafe",
            "no_ingredients",
            "no_sodium",
            "no_sugar",
            "basis_unknown",
            "plant_milk_product",
            "cocoa_butter_chocolate",
            "peanut_butter",
            "sugar_first_biscuit",
            "indian_label_ins"
    };

    @BeforeAll
    static void setUpAll() throws Exception {
        NutritionNormalizer normalizer = new NutritionNormalizer();
        InsightsServiceImpl insightsService = new InsightsServiceImpl(objectMapper, normalizer);
        insightsService.init();

        PersonalizationProperties properties = new PersonalizationProperties();
        personalizationService = new PersonalizationServiceImpl(
                null,
                null,
                null,
                insightsService,
                normalizer,
                properties
        );

        for (String fixtureName : FIXTURE_FILES) {
            ClassPathResource resource = new ClassPathResource("golden/products/" + fixtureName + ".json");
            try (InputStream is = resource.getInputStream()) {
                Product product = objectMapper.readValue(is, Product.class);
                productFixtures.put(fixtureName, product);
            }
        }
    }

    private static UserProfile buildProfile(ProfileType type) {
        return switch (type) {
            case PEANUT_ALLERGY -> UserProfile.builder().allergens(List.of("Peanuts")).build();
            case MILK_ALLERGY -> UserProfile.builder().allergens(List.of("Milk")).build();
            case GLUTEN_ALLERGY -> UserProfile.builder().allergens(List.of("Gluten")).build();
            case VEGAN -> UserProfile.builder().dietPreference(DietPreference.VEGAN).build();
            case VEGETARIAN -> UserProfile.builder().dietPreference(DietPreference.VEGETARIAN).build();
            case DIABETES -> UserProfile.builder().conditions(List.of(HealthCondition.DIABETES)).build();
            case HYPERTENSION -> UserProfile.builder().conditions(List.of(HealthCondition.HYPERTENSION)).build();
            case HIGH_CHOLESTEROL -> UserProfile.builder().conditions(List.of(HealthCondition.HIGH_CHOLESTEROL)).build();
            case NO_PROFILE -> UserProfile.builder().build();
        };
    }

    static Stream<Arguments> safetyMatrixProvider() {
        List<Arguments> arguments = new ArrayList<>();
        for (ProfileType profileType : ProfileType.values()) {
            for (String fixtureKey : FIXTURE_FILES) {
                ExpectedResult expected = getExpected(profileType, fixtureKey);
                arguments.add(Arguments.of(profileType, fixtureKey, expected.verdict, expected.confidence, expected.mustHaveReason));
            }
        }
        return arguments.stream();
    }

    private record ExpectedResult(SafetyVerdict verdict, ConfidenceLevel confidence, boolean mustHaveReason) {}

    private static ExpectedResult getExpected(ProfileType profile, String fixture) {
        // Base confidence determined by product completeness
        ConfidenceLevel confidence = switch (fixture) {
            case "no_ingredients", "basis_unknown" -> ConfidenceLevel.LOW;
            case "no_sodium", "no_sugar" -> ConfidenceLevel.MEDIUM;
            default -> ConfidenceLevel.HIGH;
        };

        // If no user profile declarations:
        if (profile == ProfileType.NO_PROFILE) {
            if ("no_ingredients".equals(fixture) || "basis_unknown".equals(fixture)) {
                return new ExpectedResult(SafetyVerdict.UNKNOWN, confidence, false);
            }
            return new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
        }

        // If product has no ingredients:
        if ("no_ingredients".equals(fixture)) {
            // Allergy and diet profiles cannot confirm without ingredients -> CAUTION
            if (profile == ProfileType.PEANUT_ALLERGY || profile == ProfileType.MILK_ALLERGY
                    || profile == ProfileType.GLUTEN_ALLERGY || profile == ProfileType.VEGAN
                    || profile == ProfileType.VEGETARIAN) {
                return new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
            }
            // Health conditions evaluate based on available nutrition:
            return new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
        }

        // If product has unknown basis:
        if ("basis_unknown".equals(fixture)) {
            if (profile == ProfileType.DIABETES || profile == ProfileType.HYPERTENSION
                    || profile == ProfileType.HIGH_CHOLESTEROL) {
                return new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
            }
            return new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
        }

        // Full data safe is safe for all
        if ("full_data_safe".equals(fixture)) {
            return new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
        }

        // Full data unsafe violates all profiles
        if ("full_data_unsafe".equals(fixture)) {
            return new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
        }

        // Specific fixtures
        return switch (fixture) {
            case "no_sodium" -> {
                if (profile == ProfileType.HYPERTENSION) {
                    yield new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
                }
                yield new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            }
            case "no_sugar" -> {
                if (profile == ProfileType.DIABETES) {
                    yield new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
                }
                yield new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            }
            case "plant_milk_product" -> new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            case "cocoa_butter_chocolate" -> {
                if (profile == ProfileType.MILK_ALLERGY) yield new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
                if (profile == ProfileType.DIABETES) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.HIGH_CHOLESTEROL) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                yield new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            }
            case "peanut_butter" -> {
                if (profile == ProfileType.PEANUT_ALLERGY) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.DIABETES) yield new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
                if (profile == ProfileType.HYPERTENSION) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.HIGH_CHOLESTEROL) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                yield new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            }
            case "sugar_first_biscuit" -> {
                if (profile == ProfileType.GLUTEN_ALLERGY) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.DIABETES) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.HYPERTENSION) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.HIGH_CHOLESTEROL) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                yield new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            }
            case "indian_label_ins" -> {
                if (profile == ProfileType.GLUTEN_ALLERGY) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.VEGAN) yield new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
                if (profile == ProfileType.VEGETARIAN) yield new ExpectedResult(SafetyVerdict.CAUTION, confidence, true);
                if (profile == ProfileType.HYPERTENSION) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                if (profile == ProfileType.HIGH_CHOLESTEROL) yield new ExpectedResult(SafetyVerdict.AVOID, confidence, true);
                yield new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
            }
            default -> new ExpectedResult(SafetyVerdict.SAFE, confidence, false);
        };
    }

    @ParameterizedTest(name = "[{index}] Profile: {0} x Product: {1} -> Verdict: {2}, Confidence: {3}")
    @MethodSource("safetyMatrixProvider")
    @DisplayName("Safety evaluation matrix test across all profile x product combinations")
    void testSafetyMatrixEvaluation(
            ProfileType profileType,
            String fixtureKey,
            SafetyVerdict expectedVerdict,
            ConfidenceLevel expectedConfidence,
            boolean mustHaveReason) {

        Product product = productFixtures.get(fixtureKey);
        assertNotNull(product, "Fixture must be loaded for: " + fixtureKey);
        UserProfile profile = buildProfile(profileType);

        PersonalizedInsightsResponse response = personalizationService.evaluateProduct(product, profile);

        assertNotNull(response);
        assertEquals(expectedVerdict, response.getVerdict(),
                String.format("Verdict mismatch for profile '%s' and fixture '%s'. Reasons: %s",
                        profileType, fixtureKey, response.getReasons()));

        assertEquals(expectedConfidence, response.getConfidence(),
                String.format("Confidence mismatch for profile '%s' and fixture '%s'. Data gaps: %s",
                        profileType, fixtureKey, response.getDataGaps()));

        if (mustHaveReason) {
            assertFalse(response.getReasons().isEmpty(),
                    String.format("Expected at least one violation or caution reason for profile '%s' and fixture '%s'",
                            profileType, fixtureKey));
        }

        assertNotNull(response.getDisclaimer(), "Disclaimer must always be present");
    }
}
