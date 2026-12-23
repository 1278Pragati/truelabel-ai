package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.*;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.enums.AlternativeSource;
import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import com.truelabelai.truelabel_ai.enums.SafetyVerdict;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.impl.AlternativesServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AlternativesServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private NutritionNormalizer nutritionNormalizer;

    @Mock
    private NutritionScorer nutritionScorer;

    @Mock
    private InsightsService insightsService;

    @Mock
    private BarcodeLookupService barcodeLookupService;

    @Mock
    private PersonalizationService personalizationService;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private UserProfileRepository userProfileRepository;

    @Mock
    private RestClient restClient;

    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersUriSpec requestHeadersUriSpec;

    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersSpec requestHeadersSpec;

    @Mock
    private RestClient.ResponseSpec responseSpec;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private AlternativesServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AlternativesServiceImpl(
                productRepository,
                nutritionNormalizer,
                nutritionScorer,
                insightsService,
                barcodeLookupService,
                personalizationService,
                currentUserProvider,
                userProfileRepository,
                restClient,
                objectMapper
        );
        ReflectionTestUtils.setField(service, "contactEmail", "test@truelabel.ai");
    }

    private Product createCompleteProduct(Long id, String name, String category, String serving) {
        double offset = (id != null) ? id.doubleValue() : 0.0;
        return Product.builder()
                .id(id)
                .productName(name)
                .category(category)
                .ingredients(List.of(Ingredient.builder().name("Sample Ingredient " + id).build()))
                .composition(Composition.builder()
                        .servingSize(serving != null ? serving : ("serving_" + id))
                        .energyKcal(100.0 + offset)
                        .totalSugarG(5.0 + offset)
                        .totalFatG(2.0 + offset)
                        .saturatedFatG(0.5 + offset)
                        .sodiumMg(100.0 + offset)
                        .proteinG(5.0 + offset)
                        .carbohydratesG(15.0 + offset)
                        .build())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("Validation fails when limit < 1 or limit > 10")
    void testLimitValidation() {
        assertThrows(ValidationFailedException.class, () -> service.getAlternatives(1L, 0));
        assertThrows(ValidationFailedException.class, () -> service.getAlternatives(1L, 11));
    }

    @Test
    @DisplayName("Product not found throws ResourceNotFoundException")
    void testProductNotFound() {
        when(productRepository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getAlternatives(999L, 5));
    }

    @Test
    @DisplayName("Product with null or blank category returns 200 with empty alternatives and message")
    void testNoCategoryReturnsEmptyList() {
        Product p = Product.builder().id(1L).productName("Uncategorized Food").category(null).build();
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);
        assertNotNull(res);
        assertEquals(1L, res.getOriginalProductId());
        assertNull(res.getCategory());
        assertTrue(res.getAlternatives().isEmpty());
        assertEquals(0, res.getFilteredOutCount());
        assertEquals("Product has no category assigned. Cannot suggest alternatives.", res.getMessage());
    }

    @Test
    @DisplayName("Local candidates scored and filtered: only candidates with score >= originalScore + 5 are returned")
    void testLocalAlternativesFilteringAndSorting() {
        Product original = createCompleteProduct(1L, "Sugary Granola", "breakfast cereals", "10g");
        Product candLower = createCompleteProduct(2L, "Slightly Better Granola", "breakfast cereals", "20g");
        Product candBetter = createCompleteProduct(3L, "Healthy Muesli", "breakfast cereals", "30g");
        Product candBest = createCompleteProduct(4L, "Pure Rolled Oats", "breakfast cereals", "40g");

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("breakfast cereal"), eq(1L), any(Pageable.class)))
                .thenReturn(List.of(candLower, candBetter, candBest));

        NormalizedNutrition origNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(24.0)
                .fibreG(3.0)
                .build();
        NormalizedNutrition lowerNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(22.0)
                .fibreG(3.5)
                .build();
        NormalizedNutrition betterNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(10.0)
                .fibreG(6.0)
                .build();
        NormalizedNutrition bestNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(1.0)
                .fibreG(10.0)
                .build();

        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(nutritionNormalizer.normalize(candLower.getComposition())).thenReturn(lowerNorm);
        when(nutritionNormalizer.normalize(candBetter.getComposition())).thenReturn(betterNorm);
        when(nutritionNormalizer.normalize(candBest.getComposition())).thenReturn(bestNorm);

        ProductInsights emptyInsights = ProductInsights.builder().build();
        when(insightsService.analyze(any())).thenReturn(emptyInsights);

        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(NutritionScore.builder().score(50).confidence(ConfidenceLevel.HIGH).build());
        when(nutritionScorer.score(eq(lowerNorm), any())).thenReturn(NutritionScore.builder().score(53).confidence(ConfidenceLevel.HIGH).build()); // diff +3 < +5 -> excluded
        when(nutritionScorer.score(eq(betterNorm), any())).thenReturn(NutritionScore.builder().score(70).confidence(ConfidenceLevel.HIGH).build()); // diff +20 -> included
        when(nutritionScorer.score(eq(bestNorm), any())).thenReturn(NutritionScore.builder().score(88).confidence(ConfidenceLevel.HIGH).build());   // diff +38 -> included

        when(personalizationService.evaluateProduct(any(), any())).thenReturn(PersonalizedInsightsResponse.builder().verdict(SafetyVerdict.SAFE).build());

        // Local candidates yield 2 (which is < limit 5), so it will call OFF; let OFF return empty
        setUpMockRestClient("{\"products\": []}");

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);

        assertNotNull(res);
        assertEquals(2, res.getAlternatives().size());
        assertEquals(0, res.getFilteredOutCount());

        // Sorted descending by score: 88 first, then 70
        ProductAlternativeItem first = res.getAlternatives().get(0);
        assertEquals(4L, first.getId());
        assertEquals("Pure Rolled Oats", first.getProductName());
        assertEquals(88, first.getNutritionScore());
        assertEquals(38, first.getScoreDifference());
        assertEquals(AlternativeSource.LOCAL_CATALOG, first.getSource());

        ProductAlternativeItem second = res.getAlternatives().get(1);
        assertEquals(3L, second.getId());
        assertEquals("Healthy Muesli", second.getProductName());
        assertEquals(70, second.getNutritionScore());
        assertEquals(20, second.getScoreDifference());
    }

    @Test
    @DisplayName("Personalization filter: candidate with verdict AVOID is filtered out and filteredOutCount incremented")
    void testPersonalizedVerdictAvoidFiltersCandidateAndIncrementsCount() {
        Product original = createCompleteProduct(1L, "Regular Peanut Butter", "peanut butter", "30g");
        Product peanutCand = createCompleteProduct(2L, "High Protein Peanut Butter", "peanut butter", "30g");

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("peanut butter"), eq(1L), any(Pageable.class)))
                .thenReturn(List.of(peanutCand));

        NormalizedNutrition origNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(25.0)
                .build();
        NormalizedNutrition candNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(5.0)
                .build();

        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(nutritionNormalizer.normalize(peanutCand.getComposition())).thenReturn(candNorm);
        when(insightsService.analyze(any())).thenReturn(ProductInsights.builder().build());

        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(NutritionScore.builder().score(50).confidence(ConfidenceLevel.HIGH).build());
        when(nutritionScorer.score(eq(candNorm), any())).thenReturn(NutritionScore.builder().score(75).confidence(ConfidenceLevel.HIGH).build());

        // User is allergic to Peanuts, so verdict is AVOID
        when(personalizationService.evaluateProduct(eq(peanutCand), any()))
                .thenReturn(PersonalizedInsightsResponse.builder().verdict(SafetyVerdict.AVOID).build());

        setUpMockRestClient("{\"products\": []}");

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);

        assertNotNull(res);
        assertTrue(res.getAlternatives().isEmpty(), "Candidate with AVOID verdict must be excluded");
        assertEquals(1, res.getFilteredOutCount());
        assertEquals("All potential alternatives were filtered out based on your dietary and health preferences.", res.getMessage());
    }

    @Test
    @DisplayName("Generates reasons accurately from real numbers: sugar reduction and fibre increase")
    void testReasonsGeneration() {
        Product original = createCompleteProduct(1L, "Standard Cookies", "biscuits", "10g");
        Product cand = createCompleteProduct(2L, "Oat Biscuits", "biscuits", "20g");

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("biscuit"), eq(1L), any(Pageable.class)))
                .thenReturn(List.of(cand));

        NormalizedNutrition origNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(30.0)
                .saturatedFatG(8.0)
                .sodiumMg(400.0)
                .energyKcal(480.0)
                .fibreG(1.5)
                .proteinG(4.0)
                .build();

        NormalizedNutrition candNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(17.4) // 42% reduction
                .saturatedFatG(3.0) // 63% reduction
                .sodiumMg(150.0) // 250mg less
                .energyKcal(400.0) // 80 kcal fewer
                .fibreG(3.6) // 2.1g more fibre
                .proteinG(6.0) // 2g more protein
                .build();

        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(nutritionNormalizer.normalize(cand.getComposition())).thenReturn(candNorm);
        when(insightsService.analyze(any())).thenReturn(ProductInsights.builder().build());

        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(NutritionScore.builder().score(50).confidence(ConfidenceLevel.HIGH).build());
        when(nutritionScorer.score(eq(candNorm), any())).thenReturn(NutritionScore.builder().score(75).confidence(ConfidenceLevel.HIGH).build());

        when(personalizationService.evaluateProduct(any(), any()))
                .thenReturn(PersonalizedInsightsResponse.builder().verdict(SafetyVerdict.SAFE).build());

        setUpMockRestClient("{\"products\": []}");

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);

        assertEquals(1, res.getAlternatives().size());
        ProductAlternativeItem item = res.getAlternatives().get(0);

        List<String> reasons = item.getReasons();
        assertTrue(reasons.contains("42% less sugar per 100g"), "Expected '42% less sugar per 100g' in " + reasons);
        assertTrue(reasons.contains("2.1g more fibre per 100g"), "Expected '2.1g more fibre per 100g' in " + reasons);
        assertTrue(reasons.contains("63% less saturated fat per 100g"), "Expected sat fat reduction in " + reasons);
        assertTrue(reasons.contains("63% less sodium per 100g"), "Expected sodium reduction in " + reasons);
        assertTrue(reasons.contains("80 kcal fewer calories per 100g"), "Expected calorie reduction in " + reasons);
        assertTrue(reasons.contains("2g more protein per 100g"), "Expected protein increase in " + reasons);
    }

    @Test
    @DisplayName("Candidate with PARTIAL data completeness is skipped")
    void testPartialDataCompletenessCandidateSkipped() {
        Product original = createCompleteProduct(1L, "Good Cereal", "cereal", "30g");
        // Candidate missing composition values -> PARTIAL
        Product incompleteCand = Product.builder()
                .id(2L)
                .productName("Incomplete Cereal")
                .category("cereal")
                .ingredients(List.of(Ingredient.builder().name("Corn").build()))
                .composition(null)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("cereal"), eq(1L), any(Pageable.class)))
                .thenReturn(List.of(incompleteCand));

        NormalizedNutrition origNorm = NormalizedNutrition.builder().basis(NutritionBasis.PER_100G_ORIGINAL).build();
        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(insightsService.analyze(original)).thenReturn(ProductInsights.builder().build());
        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(NutritionScore.builder().score(50).build());

        setUpMockRestClient("{\"products\": []}");

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);
        assertTrue(res.getAlternatives().isEmpty(), "Candidate with incomplete data must not be returned");
    }

    @Test
    @DisplayName("Score caching keyed by product id + updatedAt reuses cached score")
    void testScoreCachingReusesCachedScore() {
        Product original = createCompleteProduct(1L, "Cereal 1", "cereal", "30g");
        Product cand = createCompleteProduct(2L, "Better Cereal", "cereal", "30g");

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("cereal"), eq(1L), any(Pageable.class)))
                .thenReturn(List.of(cand));

        NormalizedNutrition origNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(25.0)
                .build();
        NormalizedNutrition candNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(5.0)
                .build();

        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(nutritionNormalizer.normalize(cand.getComposition())).thenReturn(candNorm);
        when(insightsService.analyze(any())).thenReturn(ProductInsights.builder().build());

        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(NutritionScore.builder().score(50).confidence(ConfidenceLevel.HIGH).build());
        when(nutritionScorer.score(eq(candNorm), any())).thenReturn(NutritionScore.builder().score(70).confidence(ConfidenceLevel.HIGH).build());
        when(personalizationService.evaluateProduct(any(), any()))
                .thenReturn(PersonalizedInsightsResponse.builder().verdict(SafetyVerdict.SAFE).build());

        setUpMockRestClient("{\"products\": []}");

        // Call 1
        service.getAlternatives(1L, 5);
        // Call 2
        service.getAlternatives(1L, 5);

        // NutritionScorer.score should be called exactly once per product because of score caching
        verify(nutritionScorer, times(1)).score(eq(origNorm), any());
        verify(nutritionScorer, times(1)).score(eq(candNorm), any());
    }

    @Test
    @DisplayName("When local results < limit, Open Food Facts search API v2 is queried with normalized category")
    void testOpenFoodFactsSearchFallbackWithNormalizedCategory() {
        Product original = createCompleteProduct(1L, "Plain White Bread", "breads", "10g");

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("bread"), eq(1L), any(Pageable.class)))
                .thenReturn(Collections.emptyList());

        NormalizedNutrition origNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(5.0)
                .fibreG(1.0)
                .build();
        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(insightsService.analyze(original)).thenReturn(ProductInsights.builder().build());
        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(NutritionScore.builder().score(55).confidence(ConfidenceLevel.HIGH).build());

        String offJson = """
                {
                  "count": 1,
                  "products": [
                    {
                      "code": "222222222222",
                      "product_name": "Organic Whole Grain Rye Bread",
                      "nutriments": {
                        "sugars_100g": 1.5,
                        "fiber_100g": 8.0
                      }
                    }
                  ]
                }
                """;
        setUpMockRestClient(offJson);

        Product offMapped = createCompleteProduct(null, "Organic Whole Grain Rye Bread", "bread", "20g");
        offMapped.setBarcode("222222222222");

        when(barcodeLookupService.mapToProduct(eq("222222222222"), any())).thenReturn(offMapped);

        NormalizedNutrition offNorm = NormalizedNutrition.builder()
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .totalSugarG(1.5)
                .fibreG(8.0)
                .build();
        when(nutritionNormalizer.normalize(offMapped.getComposition())).thenReturn(offNorm);
        when(insightsService.analyze(offMapped)).thenReturn(ProductInsights.builder().build());
        when(nutritionScorer.score(eq(offNorm), any())).thenReturn(NutritionScore.builder().score(82).confidence(ConfidenceLevel.HIGH).build());
        when(personalizationService.evaluateProduct(any(), any()))
                .thenReturn(PersonalizedInsightsResponse.builder().verdict(SafetyVerdict.SAFE).build());

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);

        assertEquals(1, res.getAlternatives().size());
        ProductAlternativeItem item = res.getAlternatives().get(0);
        assertNull(item.getId(), "Transient OFF item must have null id");
        assertEquals("222222222222", item.getBarcode());
        assertEquals("Organic Whole Grain Rye Bread", item.getProductName());
        assertEquals(AlternativeSource.OPEN_FOOD_FACTS, item.getSource());
        assertEquals(82, item.getNutritionScore());
        assertEquals(27, item.getScoreDifference());

        // Verify OFF URL was called with normalized category "bread"
        verify(requestHeadersUriSpec).uri(anyString(), eq("bread"));
    }

    @Test
    @DisplayName("Open Food Facts search failure fails soft and caches negative result for 10 minutes")
    void testOpenFoodFactsNegativeCaching() {
        Product original = createCompleteProduct(1L, "Original Chips", "potato chips", "30g");

        when(productRepository.findById(1L)).thenReturn(Optional.of(original));
        when(productRepository.findByCategoryNormalizedAndIdNot(eq("potato chip"), eq(1L), any(Pageable.class)))
                .thenReturn(Collections.emptyList());

        NormalizedNutrition origNorm = NormalizedNutrition.builder().basis(NutritionBasis.PER_100G_ORIGINAL).build();
        when(nutritionNormalizer.normalize(any())).thenReturn(origNorm);
        when(insightsService.analyze(any())).thenReturn(ProductInsights.builder().build());
        when(nutritionScorer.score(any(), any())).thenReturn(NutritionScore.builder().score(45).build());

        // Simulate network failure contacting OFF on first try
        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenThrow(new ResourceAccessException("OFF Timeout"));

        ProductAlternativesResponse res1 = assertDoesNotThrow(() -> service.getAlternatives(1L, 5));
        assertNotNull(res1);
        assertTrue(res1.getAlternatives().isEmpty());

        // Second call should hit the negative cache and NOT call restClient again
        ProductAlternativesResponse res2 = assertDoesNotThrow(() -> service.getAlternatives(1L, 5));
        assertNotNull(res2);
        assertTrue(res2.getAlternatives().isEmpty());

        verify(restClient, times(1)).get();
    }

    @Test
    @DisplayName("Alternatives: excludes candidates with MEDIUM or LOW confidence even if score is high")
    void testAlternativesExcludesCandidateWithMediumOrLowConfidence() {
        Product original = Product.builder()
                .id(1L)
                .productName("Original Snack")
                .category("Snacks")
                .categoryNormalized("snack")
                .composition(Composition.builder().servingSize("50g").build())
                .build();
        when(productRepository.findById(1L)).thenReturn(Optional.of(original));

        Product candidateMedium = Product.builder()
                .id(2L)
                .productName("Medium Conf Snack")
                .category("Snacks")
                .categoryNormalized("snack")
                .ingredients(List.of(Ingredient.builder().name("Oats").build()))
                .composition(Composition.builder()
                        .servingSize("50g")
                        .energyKcal(150.0)
                        .totalSugarG(2.0)
                        .saturatedFatG(0.5)
                        .sodiumMg(50.0)
                        .proteinG(5.0)
                        .carbohydratesG(20.0)
                        .totalFatG(2.0)
                        .build())
                .build();

        when(productRepository.findByCategoryNormalizedAndIdNot(eq("snack"), eq(1L), any(Pageable.class)))
                .thenReturn(List.of(candidateMedium));

        NormalizedNutrition origNorm = NormalizedNutrition.builder()
                .energyKcal(200.0)
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .build();
        NormalizedNutrition candNorm = NormalizedNutrition.builder()
                .energyKcal(150.0)
                .basis(NutritionBasis.PER_100G_ORIGINAL)
                .build();
        when(nutritionNormalizer.normalize(original.getComposition())).thenReturn(origNorm);
        when(nutritionNormalizer.normalize(candidateMedium.getComposition())).thenReturn(candNorm);
        when(insightsService.analyze(any())).thenReturn(ProductInsights.builder().build());

        // Original score = 50 (HIGH confidence)
        when(nutritionScorer.score(eq(origNorm), any())).thenReturn(
                NutritionScore.builder().score(50).confidence(ConfidenceLevel.HIGH).build());

        // Candidate score = 80 (+30 pts), BUT confidence is MEDIUM
        when(nutritionScorer.score(eq(candNorm), any())).thenReturn(
                NutritionScore.builder().score(80).confidence(ConfidenceLevel.MEDIUM).build());

        setUpMockRestClient("{\"products\": []}");

        ProductAlternativesResponse res = service.getAlternatives(1L, 5);

        assertNotNull(res);
        assertTrue(res.getAlternatives().isEmpty(),
                "Candidate with MEDIUM confidence must be excluded from alternatives");
    }

    @SuppressWarnings("unchecked")
    private void setUpMockRestClient(String responseJson) {
        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(responseJson);
    }
}
