package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.config.PersonalizationProperties;
import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.dto.response.*;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.enums.*;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.impl.PersonalizationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PersonalizationServiceTest {

    @Mock
    private UserProfileRepository userProfileRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private InsightsService insightsService;

    @Mock
    private NutritionNormalizer nutritionNormalizer;

    private PersonalizationProperties properties;
    private PersonalizationServiceImpl personalizationService;

    private User testUser;

    @BeforeEach
    void setUp() {
        properties = new PersonalizationProperties();
        personalizationService = new PersonalizationServiceImpl(
                userProfileRepository,
                productRepository,
                currentUserProvider,
                insightsService,
                nutritionNormalizer,
                properties
        );

        testUser = User.builder()
                .id(1L)
                .email("user@example.com")
                .role(Role.USER)
                .build();
    }

    @Test
    @DisplayName("GET profile returns defaults when user has no stored profile")
    void testGetProfileDefaults() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);
        when(userProfileRepository.findById(1L)).thenReturn(Optional.empty());

        UserProfileResponse response = personalizationService.getUserProfile();

        assertNotNull(response);
        assertTrue(response.getAllergens().isEmpty());
        assertEquals(DietPreference.NONE, response.getDietPreference());
        assertTrue(response.getConditions().isEmpty());
        assertNull(response.getMaxSugarGPer100g());
        assertNull(response.getMaxSodiumMgPer100g());
        assertNull(response.getMaxSatFatGPer100g());
        assertNull(response.getUpdatedAt());
    }

    @Test
    @DisplayName("PUT profile rejects unknown allergen category with 400 ValidationFailedException")
    void testUpdateProfileRejectsUnknownAllergen() {
        when(currentUserProvider.getCurrentUser()).thenReturn(testUser);
        when(insightsService.isValidAllergenCategory("InvalidAllergen")).thenReturn(false);
        when(insightsService.getAllergenCategories()).thenReturn(Set.of("Gluten", "Peanuts"));

        UserProfileRequest request = UserProfileRequest.builder()
                .allergens(List.of("InvalidAllergen"))
                .build();

        assertThrows(ValidationFailedException.class, () -> personalizationService.updateUserProfile(request));
    }

    @Test
    @DisplayName("PUT profile rejects negative max nutrient thresholds with 400 ValidationFailedException")
    void testUpdateProfileRejectsNegativeThresholds() {
        when(currentUserProvider.getCurrentUser()).thenReturn(testUser);

        UserProfileRequest request = UserProfileRequest.builder()
                .maxSugarGPer100g(-1.0)
                .build();

        assertThrows(ValidationFailedException.class, () -> personalizationService.updateUserProfile(request));
    }

    @Test
    @DisplayName("Rule 1: Declared allergen matches user profile -> AVOID")
    void testDeclaredAllergenMatchesAvoid() {
        Product product = Product.builder().id(100L).productName("Peanut Butter").build();
        when(productRepository.findById(100L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .allergens(List.of("Peanuts"))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        ProductInsights insights = ProductInsights.builder()
                .allergens(List.of("Peanuts"))
                .build();
        when(insightsService.analyze(product)).thenReturn(insights);
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder().basis(NutritionBasis.PER_100G_ORIGINAL).build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(100L);

        assertEquals(SafetyVerdict.AVOID, response.getVerdict());
        assertEquals(1, response.getMatchedAllergens().size());
        assertEquals("Peanuts", response.getMatchedAllergens().get(0));
        assertEquals(1, response.getReasons().size());
        assertEquals("ALLERGEN", response.getReasons().get(0).getType());
        assertEquals("AVOID", response.getReasons().get(0).getSeverity());
        assertTrue(response.getReasons().get(0).getMessage().contains("actual:"));
        assertTrue(response.getReasons().get(0).getMessage().contains("threshold:"));
    }

    @Test
    @DisplayName("Rule 2: mayContain trace allergen matches user profile -> CAUTION")
    void testMayContainAllergenMatchesCaution() {
        Product product = Product.builder().id(101L).productName("Oat Cookie").build();
        when(productRepository.findById(101L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .allergens(List.of("Tree Nuts"))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        ProductInsights insights = ProductInsights.builder()
                .allergens(new ArrayList<>())
                .mayContainAllergens(List.of("Tree Nuts"))
                .build();
        when(insightsService.analyze(product)).thenReturn(insights);
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder().basis(NutritionBasis.PER_100G_ORIGINAL).build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(101L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(1, response.getMayContainMatches().size());
        assertEquals("Tree Nuts", response.getMayContainMatches().get(0));
        assertEquals("MAY_CONTAIN", response.getReasons().get(0).getType());
        assertEquals("CAUTION", response.getReasons().get(0).getSeverity());
    }

    @Test
    @DisplayName("Rule 3: Diet tag false -> AVOID; Diet tag null -> CAUTION")
    void testDietTagChecks() {
        Product product = Product.builder().id(102L).productName("Soup").build();
        when(productRepository.findById(102L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder().basis(NutritionBasis.PER_100G_ORIGINAL).build());

        // Test Diet tag FALSE -> AVOID
        UserProfile profileVegan = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.VEGAN)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profileVegan));

        Map<String, TagResult> dietTagsFalse = Map.of(
                "VEGAN", TagResult.builder().value(false).reason("Contains whey").build()
        );
        ProductInsights insightsFalse = ProductInsights.builder().dietTags(dietTagsFalse).build();
        when(insightsService.analyze(product)).thenReturn(insightsFalse);

        PersonalizedInsightsResponse responseFalse = personalizationService.getPersonalizedInsights(102L);
        assertEquals(SafetyVerdict.AVOID, responseFalse.getVerdict());
        assertTrue(responseFalse.getDietConflicts().contains("VEGAN"));

        // Test Diet tag NULL (insufficient data) -> CAUTION
        ProductInsights insightsNull = ProductInsights.builder().dietTags(new HashMap<>()).build();
        when(insightsService.analyze(product)).thenReturn(insightsNull);

        PersonalizedInsightsResponse responseNull = personalizationService.getPersonalizedInsights(102L);
        assertEquals(SafetyVerdict.CAUTION, responseNull.getVerdict());
        assertTrue(responseNull.getDietConflicts().contains("VEGAN"));
    }

    @Test
    @DisplayName("Rule 4: DIABETES - sugar thresholds and hidden sugars")
    void testDiabetesRules() {
        Product product = Product.builder().id(103L).productName("Snack").build();
        when(productRepository.findById(103L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        // Sugar > 22.5g -> AVOID
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(25.0)
                .build());
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());

        PersonalizedInsightsResponse avoidResp = personalizationService.getPersonalizedInsights(103L);
        assertEquals(SafetyVerdict.AVOID, avoidResp.getVerdict());

        // Sugar > 5g and <= 22.5g -> CAUTION
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(10.0)
                .build());
        PersonalizedInsightsResponse cautionResp = personalizationService.getPersonalizedInsights(103L);
        assertEquals(SafetyVerdict.CAUTION, cautionResp.getVerdict());

        // Sugar low (3.0g), but hidden sugars present -> CAUTION
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(3.0)
                .build());
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .hiddenSugars(List.of("maltodextrin"))
                .build());
        PersonalizedInsightsResponse hiddenResp = personalizationService.getPersonalizedInsights(103L);
        assertEquals(SafetyVerdict.CAUTION, hiddenResp.getVerdict());
    }

    @Test
    @DisplayName("Rule 4: HYPERTENSION - sodium thresholds")
    void testHypertensionRules() {
        Product product = Product.builder().id(104L).productName("Chips").build();
        when(productRepository.findById(104L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.HYPERTENSION))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());

        // Sodium > 600mg -> AVOID
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .sodiumMg(750.0)
                .build());
        assertEquals(SafetyVerdict.AVOID, personalizationService.getPersonalizedInsights(104L).getVerdict());

        // Sodium > 300mg and <= 600mg -> CAUTION
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .sodiumMg(450.0)
                .build());
        assertEquals(SafetyVerdict.CAUTION, personalizationService.getPersonalizedInsights(104L).getVerdict());
    }

    @Test
    @DisplayName("Rule 4: HIGH_CHOLESTEROL - saturated and trans fat thresholds")
    void testHighCholesterolRules() {
        Product product = Product.builder().id(105L).productName("Pastry").build();
        when(productRepository.findById(105L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.HIGH_CHOLESTEROL))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());

        // Saturated fat > 5g -> AVOID
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .saturatedFatG(6.0)
                .build());
        assertEquals(SafetyVerdict.AVOID, personalizationService.getPersonalizedInsights(105L).getVerdict());

        // Saturated fat > 1.5g -> CAUTION
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .saturatedFatG(2.5)
                .build());
        assertEquals(SafetyVerdict.CAUTION, personalizationService.getPersonalizedInsights(105L).getVerdict());

        // Low saturated fat (1.0g), but trans fat > 0 -> CAUTION
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .saturatedFatG(1.0)
                .transFatG(0.2)
                .build());
        assertEquals(SafetyVerdict.CAUTION, personalizationService.getPersonalizedInsights(105L).getVerdict());
    }

    @Test
    @DisplayName("Rule 5: User-defined max thresholds produce CAUTION when exceeded")
    void testCustomThresholds() {
        Product product = Product.builder().id(106L).productName("Energy Bar").build();
        when(productRepository.findById(106L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .maxSugarGPer100g(8.0)
                .maxSodiumMgPer100g(200.0)
                .maxSatFatGPer100g(2.0)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());

        // Sugar 10g > 8g max -> CAUTION
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(10.0)
                .sodiumMg(100.0)
                .saturatedFatG(1.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(106L);
        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(1, response.getReasons().size());
        assertEquals("CUSTOM_THRESHOLD", response.getReasons().get(0).getType());
        assertEquals("CAUTION", response.getReasons().get(0).getSeverity());
    }

    @Test
    @DisplayName("Severity Precedence: AVOID takes precedence over CAUTION")
    void testSeverityPrecedenceAvoidOverCaution() {
        Product product = Product.builder().id(107L).productName("Mixed Snack").build();
        when(productRepository.findById(107L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        // User has Peanuts (declared in product -> AVOID) and DIABETES with moderate sugar (10g -> CAUTION)
        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .allergens(List.of("Peanuts"))
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        ProductInsights insights = ProductInsights.builder()
                .allergens(List.of("Peanuts"))
                .build();
        when(insightsService.analyze(product)).thenReturn(insights);

        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(10.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(107L);
        assertEquals(SafetyVerdict.AVOID, response.getVerdict());
        assertEquals(2, response.getReasons().size());
    }

    @Test
    @DisplayName("No reasons: returns SAFE when data is present; returns UNKNOWN when basis UNKNOWN and no allergen/diet info")
    void testNoReasonsSafeVsUnknown() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);
        when(userProfileRepository.findById(1L)).thenReturn(Optional.empty());

        // Case A: Normal product with ingredients -> SAFE
        Product normalProduct = Product.builder()
                .id(108L)
                .ingredients(List.of(Ingredient.builder().name("Apples").build()))
                .build();
        when(productRepository.findById(108L)).thenReturn(Optional.of(normalProduct));
        when(insightsService.analyze(normalProduct)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder().basis(NutritionBasis.PER_100G_ORIGINAL).build());

        PersonalizedInsightsResponse safeResp = personalizationService.getPersonalizedInsights(108L);
        assertEquals(SafetyVerdict.SAFE, safeResp.getVerdict());
        assertTrue(safeResp.getReasons().isEmpty());

        // Case B: Product with UNKNOWN basis and no ingredients -> UNKNOWN
        Product unknownProduct = Product.builder()
                .id(109L)
                .ingredients(new ArrayList<>())
                .build();
        when(productRepository.findById(109L)).thenReturn(Optional.of(unknownProduct));
        when(insightsService.analyze(unknownProduct)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder().basis(NutritionBasis.UNKNOWN).build());

        PersonalizedInsightsResponse unknownResp = personalizationService.getPersonalizedInsights(109L);
        assertEquals(SafetyVerdict.UNKNOWN, unknownResp.getVerdict());
    }

    @Test
    @DisplayName("Bug A: User with declared allergens gets DATA_GAP and CAUTION when product has no ingredients")
    void testAllergicUserWithNoIngredientsReturnsDataGapCaution() {
        Product product = Product.builder().id(201L).productName("Mystery Powder").ingredients(Collections.emptyList()).build();
        when(productRepository.findById(201L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .allergens(List.of("Peanuts"))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(100.0)
                .totalSugarG(2.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(201L);

        assertNotEquals(SafetyVerdict.SAFE, response.getVerdict());
        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(1, response.getReasons().size());
        assertEquals("DATA_GAP", response.getReasons().get(0).getType());
        assertEquals("CAUTION", response.getReasons().get(0).getSeverity());
        assertTrue(response.getReasons().get(0).getMessage().toLowerCase().contains("ingredient"));
        assertTrue(response.getReasons().get(0).getMessage().toLowerCase().contains("allergen"));
    }

    @Test
    @DisplayName("Bug B: Diabetic user gets DATA_GAP when sugar is null or basis UNKNOWN")
    void testDiabeticUserWithNullSugarReturnsDataGap() {
        Product product = Product.builder().id(202L).productName("Unlabelled Bar")
                .ingredients(List.of(Ingredient.builder().name("Oats").build())).build();
        when(productRepository.findById(202L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(202L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && "CAUTION".equals(r.getSeverity())
                && r.getMessage().toLowerCase().contains("sugar")));
    }

    @Test
    @DisplayName("Bug B: Hypertension user gets DATA_GAP when sodium is null or basis UNKNOWN")
    void testHypertensionUserWithNullSodiumReturnsDataGap() {
        Product product = Product.builder().id(203L).productName("Crisps")
                .ingredients(List.of(Ingredient.builder().name("Potatoes").build())).build();
        when(productRepository.findById(203L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.HYPERTENSION))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .sodiumMg(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(203L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && "CAUTION".equals(r.getSeverity())
                && r.getMessage().toLowerCase().contains("sodium")));
    }

    @Test
    @DisplayName("Bug B: High cholesterol user gets DATA_GAP when saturated fat is null or basis UNKNOWN")
    void testHighCholesterolUserWithNullSatFatReturnsDataGap() {
        Product product = Product.builder().id(204L).productName("Pastry")
                .ingredients(List.of(Ingredient.builder().name("Flour").build())).build();
        when(productRepository.findById(204L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.HIGH_CHOLESTEROL))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .saturatedFatG(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(204L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && "CAUTION".equals(r.getSeverity())
                && r.getMessage().toLowerCase().contains("saturated fat")));
    }

    @Test
    @DisplayName("Bug C: Custom threshold user gets DATA_GAP when required nutrient is null")
    void testCustomThresholdWithNullNutrientReturnsDataGap() {
        Product product = Product.builder().id(205L).productName("Drink")
                .ingredients(List.of(Ingredient.builder().name("Water").build())).build();
        when(productRepository.findById(205L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .maxSugarGPer100g(5.0)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(205L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && "CAUTION".equals(r.getSeverity())
                && r.getMessage().toLowerCase().contains("sugar")));
    }

    @Test
    @DisplayName("Cover: vegan user + no ingredients -> DATA_GAP, CAUTION, and LOW confidence")
    void testVeganUserWithNoIngredientsReturnsDataGapCaution() {
        Product product = Product.builder().id(301L).productName("Mystery Tofu").ingredients(Collections.emptyList()).build();
        when(productRepository.findById(301L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.VEGAN)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(100.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(301L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(ConfidenceLevel.LOW, response.getConfidence());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && r.getMessage().toLowerCase().contains("vegan")));
        assertFalse(response.getDataGaps().isEmpty());
    }

    @Test
    @DisplayName("Cover: diabetic user + null sugar -> DATA_GAP, CAUTION, and MEDIUM confidence")
    void testDiabeticUserWithNullSugarReturnsDataGapAndMediumConfidence() {
        Product product = Product.builder().id(302L).productName("Oat Bar")
                .ingredients(List.of(Ingredient.builder().name("Oats").build())).build();
        when(productRepository.findById(302L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(200.0)
                .proteinG(5.0)
                .carbohydratesG(30.0)
                .totalFatG(4.0)
                .saturatedFatG(1.0)
                .sodiumMg(50.0)
                .totalSugarG(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(302L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(ConfidenceLevel.MEDIUM, response.getConfidence());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && r.getMessage().toLowerCase().contains("sugar")));
        assertTrue(response.getDataGaps().stream().anyMatch(g -> g.toLowerCase().contains("sugar")));
    }

    @Test
    @DisplayName("Cover: hypertension user + null sodium -> DATA_GAP, CAUTION, and MEDIUM confidence")
    void testHypertensionUserWithNullSodiumReturnsDataGapAndMediumConfidence() {
        Product product = Product.builder().id(303L).productName("Chips")
                .ingredients(List.of(Ingredient.builder().name("Potatoes").build())).build();
        when(productRepository.findById(303L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.HYPERTENSION))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(150.0)
                .proteinG(2.0)
                .carbohydratesG(20.0)
                .totalSugarG(1.0)
                .totalFatG(8.0)
                .saturatedFatG(1.0)
                .sodiumMg(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(303L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(ConfidenceLevel.MEDIUM, response.getConfidence());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && r.getMessage().toLowerCase().contains("sodium")));
    }

    @Test
    @DisplayName("Cover: cholesterol user + null sat fat -> DATA_GAP, CAUTION, and MEDIUM confidence")
    void testCholesterolUserWithNullSatFatReturnsDataGapAndMediumConfidence() {
        Product product = Product.builder().id(304L).productName("Pastry")
                .ingredients(List.of(Ingredient.builder().name("Wheat").build())).build();
        when(productRepository.findById(304L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.HIGH_CHOLESTEROL))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(250.0)
                .proteinG(4.0)
                .carbohydratesG(30.0)
                .totalSugarG(5.0)
                .totalFatG(10.0)
                .saturatedFatG(null)
                .sodiumMg(100.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(304L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(ConfidenceLevel.MEDIUM, response.getConfidence());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && r.getMessage().toLowerCase().contains("saturated fat")));
    }

    @Test
    @DisplayName("Cover: custom threshold + null -> DATA_GAP, CAUTION, and MEDIUM confidence")
    void testCustomThresholdWithNullNutrientReturnsDataGapAndMediumConfidence() {
        Product product = Product.builder().id(305L).productName("Juice")
                .ingredients(List.of(Ingredient.builder().name("Apple Juice").build())).build();
        when(productRepository.findById(305L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .maxSugarGPer100g(8.0)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(80.0)
                .proteinG(1.0)
                .carbohydratesG(15.0)
                .totalFatG(0.0)
                .saturatedFatG(0.0)
                .sodiumMg(5.0)
                .totalSugarG(null)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(305L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(ConfidenceLevel.MEDIUM, response.getConfidence());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && r.getMessage().toLowerCase().contains("sugar")));
    }

    @Test
    @DisplayName("Cover: basis UNKNOWN -> DATA_GAP and LOW confidence")
    void testBasisUnknownReturnsDataGapAndLowConfidence() {
        Product product = Product.builder().id(306L).productName("Unspecified Basis Snack")
                .ingredients(List.of(Ingredient.builder().name("Corn").build())).build();
        when(productRepository.findById(306L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .conditions(List.of(HealthCondition.DIABETES))
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder().build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.UNKNOWN)
                .totalSugarG(2.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(306L);

        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertEquals(ConfidenceLevel.LOW, response.getConfidence());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DATA_GAP".equals(r.getType())
                && (r.getMessage().toLowerCase().contains("basis") || r.getMessage().toLowerCase().contains("unknown"))));
    }

    @Test
    @DisplayName("Cover: fully-known safe product -> SAFE and HIGH confidence")
    void testFullyKnownSafeProductReturnsSafeAndHighConfidence() {
        Product product = Product.builder().id(307L).productName("Wholesome Bowl")
                .ingredients(List.of(Ingredient.builder().name("Brown Rice").build(), Ingredient.builder().name("Broccoli").build()))
                .build();
        when(productRepository.findById(307L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.VEGAN)
                .conditions(List.of(HealthCondition.DIABETES, HealthCondition.HYPERTENSION, HealthCondition.HIGH_CHOLESTEROL))
                .maxSugarGPer100g(10.0)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .dietTags(Map.of("VEGAN", TagResult.builder().value(true).build()))
                .build());
        when(nutritionNormalizer.normalize(any())).thenReturn(NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .energyKcal(120.0)
                .proteinG(4.0)
                .carbohydratesG(22.0)
                .totalSugarG(1.0)
                .totalFatG(2.0)
                .saturatedFatG(0.3)
                .sodiumMg(45.0)
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(307L);

        assertEquals(SafetyVerdict.SAFE, response.getVerdict());
        assertEquals(ConfidenceLevel.HIGH, response.getConfidence());
        assertTrue(response.getReasons().isEmpty());
        assertTrue(response.getDataGaps().isEmpty());
    }

    @Test
    @DisplayName("DietPreference GLUTEN_FREE: violates when Gluten-Free tag is false -> AVOID")
    void testGlutenFreeDietPreferenceAvoidOnGluten() {
        Product product = Product.builder().id(401L).productName("Wheat Bread")
                .ingredients(List.of(Ingredient.builder().name("Wheat flour").build()))
                .build();
        when(productRepository.findById(401L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.GLUTEN_FREE)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .allergens(List.of("Gluten"))
                .dietTags(Map.of("GLUTEN_FREE", TagResult.builder().value(false).reason("Contains gluten").build()))
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(401L);
        assertEquals(SafetyVerdict.AVOID, response.getVerdict());
        assertTrue(response.getDietConflicts().contains("GLUTEN_FREE"));
    }

    @Test
    @DisplayName("DietPreference GLUTEN_FREE: product claims gluten-free but has may-contain gluten -> CAUTION")
    void testGlutenFreeClaimWithMayContainGlutenReducesToCaution() {
        Product product = Product.builder().id(402L).productName("Certified Gluten-Free Oats")
                .ingredients(List.of(Ingredient.builder().name("Gluten-Free Oats").build()))
                .build();
        when(productRepository.findById(402L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.GLUTEN_FREE)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .allergens(List.of())
                .mayContainAllergens(List.of("Gluten"))
                .dietTags(Map.of("GLUTEN_FREE", TagResult.builder().value(false).reason("May contain traces of gluten").build()))
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(402L);
        assertEquals(SafetyVerdict.CAUTION, response.getVerdict());
        assertTrue(response.getReasons().stream().anyMatch(r -> "DIET".equals(r.getType()) && "CAUTION".equals(r.getSeverity())
                && r.getMessage().contains("cross-contamination warning")));
    }

    @Test
    @DisplayName("DietPreference DAIRY_FREE: violates when Dairy-Free tag is false -> AVOID")
    void testDairyFreeDietPreferenceAvoidOnMilk() {
        Product product = Product.builder().id(403L).productName("Butter Cookie")
                .ingredients(List.of(Ingredient.builder().name("Butter").build()))
                .build();
        when(productRepository.findById(403L)).thenReturn(Optional.of(product));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.DAIRY_FREE)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .allergens(List.of("Milk"))
                .dietTags(Map.of("DAIRY_FREE", TagResult.builder().value(false).reason("Contains milk").build()))
                .build());

        PersonalizedInsightsResponse response = personalizationService.getPersonalizedInsights(403L);
        assertEquals(SafetyVerdict.AVOID, response.getVerdict());
        assertTrue(response.getDietConflicts().contains("DAIRY_FREE"));
    }

    @Test
    @DisplayName("DietPreference EGGETARIAN: allows eggs, avoids meat and poultry")
    void testEggetarianAllowsEggsAndAvoidsMeat() {
        // 1. Egg product -> does NOT avoid
        Product eggProduct = Product.builder().id(404L).productName("Boiled Egg")
                .ingredients(List.of(Ingredient.builder().name("Egg").build()))
                .build();
        when(productRepository.findById(404L)).thenReturn(Optional.of(eggProduct));
        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);

        UserProfile profile = UserProfile.builder()
                .userId(1L)
                .dietPreference(DietPreference.EGGETARIAN)
                .build();
        when(userProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(insightsService.analyze(eggProduct)).thenReturn(ProductInsights.builder()
                .allergens(List.of("Eggs"))
                .dietTags(Map.of("VEGETARIAN", TagResult.builder().value(false).reason("Contains meat, seafood, egg, or slaughter by-products: eggs").build()))
                .build());

        PersonalizedInsightsResponse eggResponse = personalizationService.getPersonalizedInsights(404L);
        assertFalse(eggResponse.getDietConflicts().contains("EGGETARIAN"));
        assertNotEquals(SafetyVerdict.AVOID, eggResponse.getVerdict());

        // 2. Chicken product -> AVOID
        Product chickenProduct = Product.builder().id(405L).productName("Chicken Soup")
                .ingredients(List.of(Ingredient.builder().name("Chicken broth").build()))
                .build();
        when(productRepository.findById(405L)).thenReturn(Optional.of(chickenProduct));
        when(insightsService.analyze(chickenProduct)).thenReturn(ProductInsights.builder()
                .dietTags(Map.of("VEGETARIAN", TagResult.builder().value(false).reason("Contains meat or slaughter by-products: chicken").build()))
                .build());

        PersonalizedInsightsResponse chickenResponse = personalizationService.getPersonalizedInsights(405L);
        assertTrue(chickenResponse.getDietConflicts().contains("EGGETARIAN"));
        assertEquals(SafetyVerdict.AVOID, chickenResponse.getVerdict());
    }
}
