package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.truelabelai.truelabel_ai.dto.response.*;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.enums.AlternativeSource;
import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.SafetyVerdict;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.*;
import com.truelabelai.truelabel_ai.util.CategoryNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class AlternativesServiceImpl implements AlternativesService {

    private final ProductRepository productRepository;
    private final NutritionNormalizer nutritionNormalizer;
    private final NutritionScorer nutritionScorer;
    private final InsightsService insightsService;
    private final BarcodeLookupService barcodeLookupService;
    private final PersonalizationService personalizationService;
    private final CurrentUserProvider currentUserProvider;
    private final UserProfileRepository userProfileRepository;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Value("${openfoodfacts.contact:support@truelabel.ai}")
    private String contactEmail;

    private static final String OFF_SEARCH_URL = "https://world.openfoodfacts.org/api/v2/search?categories_tags_en={category}&fields=code,product_name,product_name_en,ingredients_text,ingredients_text_en,nutriments,labels_tags,traces_tags,allergens_tags,categories_tags,nova_group,nutriscore_grade&page_size=20&json=true";

    private final Cache<String, List<Product>> offCandidatesCache = Caffeine.newBuilder()
            .expireAfterWrite(1, TimeUnit.HOURS)
            .maximumSize(500)
            .build();

    private final Cache<String, Boolean> offNegativeCache = Caffeine.newBuilder()
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .maximumSize(1000)
            .build();

    private record CachedProductEvaluation(Integer score, NormalizedNutrition normalizedNutrition, ProductInsights insights, ConfidenceLevel confidence) {}

    private final Cache<String, CachedProductEvaluation> scoreCache = Caffeine.newBuilder()
            .expireAfterWrite(1, TimeUnit.HOURS)
            .maximumSize(5000)
            .build();

    public AlternativesServiceImpl(
            ProductRepository productRepository,
            NutritionNormalizer nutritionNormalizer,
            NutritionScorer nutritionScorer,
            InsightsService insightsService,
            BarcodeLookupService barcodeLookupService,
            PersonalizationService personalizationService,
            CurrentUserProvider currentUserProvider,
            UserProfileRepository userProfileRepository,
            @Qualifier("offRestClient") RestClient restClient,
            ObjectMapper objectMapper) {
        this.productRepository = productRepository;
        this.nutritionNormalizer = nutritionNormalizer;
        this.nutritionScorer = nutritionScorer;
        this.insightsService = insightsService;
        this.barcodeLookupService = barcodeLookupService;
        this.personalizationService = personalizationService;
        this.currentUserProvider = currentUserProvider;
        this.userProfileRepository = userProfileRepository;
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public ProductAlternativesResponse getAlternatives(Long productId, Integer limit) {
        int effectiveLimit = (limit != null) ? limit : 5;
        if (effectiveLimit < 1 || effectiveLimit > 10) {
            throw new ValidationFailedException("Limit must be between 1 and 10");
        }

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));

        String rawCategory = product.getCategory();
        String normalizedCategory = CategoryNormalizer.normalize(rawCategory);
        if (normalizedCategory == null) {
            return ProductAlternativesResponse.builder()
                    .originalProductId(productId)
                    .category(null)
                    .originalNutritionScore(null)
                    .alternatives(Collections.emptyList())
                    .filteredOutCount(0)
                    .message("Product has no category assigned. Cannot suggest alternatives.")
                    .build();
        }

        CachedProductEvaluation origEval = evaluateProductScore(product);
        Integer origScore = origEval.score();

        if (origScore == null) {
            return ProductAlternativesResponse.builder()
                    .originalProductId(productId)
                    .category(rawCategory)
                    .originalNutritionScore(null)
                    .alternatives(Collections.emptyList())
                    .filteredOutCount(0)
                    .message("Product nutritional composition cannot be normalized for comparison.")
                    .build();
        }

        NormalizedNutrition origNormalized = origEval.normalizedNutrition();
        List<ProductAlternativeItem> alternatives = new ArrayList<>();
        Set<String> seenBarcodes = new HashSet<>();
        if (product.getBarcode() != null && !product.getBarcode().isBlank()) {
            seenBarcodes.add(product.getBarcode().trim());
        }

        UserProfile userProfile = resolveCurrentUserProfile();
        int filteredOutCount = 0;

        // 1. Local catalog candidates with matching normalized category (limited to 200 most recent complete records)
        Pageable candidatePage = PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "createdAt"));
        List<Product> localCandidates = productRepository.findByCategoryNormalizedAndIdNot(normalizedCategory, productId, candidatePage);
        for (Product candidate : localCandidates) {
            if (candidate.getBarcode() != null && !candidate.getBarcode().isBlank()) {
                seenBarcodes.add(candidate.getBarcode().trim());
            }

            // Require COMPLETE data completeness for candidate alternatives
            if (!DataCompleteness.isComplete(candidate)) {
                continue;
            }

            CachedProductEvaluation candEval = evaluateProductScore(candidate);
            Integer candScore = candEval.score();
            NormalizedNutrition candNorm = candEval.normalizedNutrition();

            if (candScore != null && candEval.confidence() == ConfidenceLevel.HIGH && candScore >= origScore + 5) {
                // Personalization filter: exclude candidate if verdict is AVOID for user
                PersonalizedInsightsResponse personalized = personalizationService.evaluateProduct(candidate, userProfile);
                if (personalized != null && personalized.getVerdict() == SafetyVerdict.AVOID) {
                    filteredOutCount++;
                    continue;
                }

                List<String> reasons = buildReasons(origNormalized, candNorm, origScore, candScore);
                alternatives.add(ProductAlternativeItem.builder()
                        .id(candidate.getId())
                        .productName(candidate.getProductName())
                        .barcode(candidate.getBarcode())
                        .source(AlternativeSource.LOCAL_CATALOG)
                        .nutritionScore(candScore)
                        .scoreDifference(candScore - origScore)
                        .reasons(reasons)
                        .normalizedNutrition(candNorm)
                        .build());
            }
        }

        alternatives.sort(Comparator.comparing(ProductAlternativeItem::getNutritionScore).reversed());

        // 2. If fewer than limit, query Open Food Facts search API v2
        if (alternatives.size() < effectiveLimit) {
            List<Product> offCandidates = getOffCandidates(normalizedCategory);
            for (Product offProduct : offCandidates) {
                if (offProduct.getBarcode() != null && seenBarcodes.contains(offProduct.getBarcode().trim())) {
                    continue;
                }

                // Require COMPLETE data completeness for OFF candidate alternatives
                if (!DataCompleteness.isComplete(offProduct)) {
                    continue;
                }

                CachedProductEvaluation candEval = evaluateProductScore(offProduct);
                Integer candScore = candEval.score();
                NormalizedNutrition candNorm = candEval.normalizedNutrition();

                if (candScore != null && candEval.confidence() == ConfidenceLevel.HIGH && candScore >= origScore + 5) {
                    // Personalization filter: exclude candidate if verdict is AVOID for user
                    PersonalizedInsightsResponse personalized = personalizationService.evaluateProduct(offProduct, userProfile);
                    if (personalized != null && personalized.getVerdict() == SafetyVerdict.AVOID) {
                        filteredOutCount++;
                        continue;
                    }

                    if (offProduct.getBarcode() != null && !offProduct.getBarcode().isBlank()) {
                        seenBarcodes.add(offProduct.getBarcode().trim());
                    }
                    List<String> reasons = buildReasons(origNormalized, candNorm, origScore, candScore);
                    alternatives.add(ProductAlternativeItem.builder()
                            .id(null)
                            .productName(offProduct.getProductName())
                            .barcode(offProduct.getBarcode())
                            .source(AlternativeSource.OPEN_FOOD_FACTS)
                            .nutritionScore(candScore)
                            .scoreDifference(candScore - origScore)
                            .reasons(reasons)
                            .normalizedNutrition(candNorm)
                            .build());
                }
            }

            alternatives.sort(Comparator.comparing(ProductAlternativeItem::getNutritionScore).reversed());
        }

        if (alternatives.size() > effectiveLimit) {
            alternatives = new ArrayList<>(alternatives.subList(0, effectiveLimit));
        }

        String message = null;
        if (alternatives.isEmpty()) {
            if (filteredOutCount > 0) {
                message = "All potential alternatives were filtered out based on your dietary and health preferences.";
            } else {
                message = "No healthier alternatives found for this product.";
            }
        }

        return ProductAlternativesResponse.builder()
                .originalProductId(productId)
                .category(rawCategory)
                .originalNutritionScore(origScore)
                .alternatives(alternatives)
                .filteredOutCount(filteredOutCount)
                .message(message)
                .build();
    }

    private CachedProductEvaluation evaluateProductScore(Product product) {
        String cacheKey = null;
        if (product.getId() != null) {
            String updated = (product.getUpdatedAt() != null) ? product.getUpdatedAt().toString()
                    : ((product.getCreatedAt() != null) ? product.getCreatedAt().toString() : "none");
            cacheKey = product.getId() + ":" + updated;
            CachedProductEvaluation cached = scoreCache.getIfPresent(cacheKey);
            if (cached != null) {
                return cached;
            }
        }

        NormalizedNutrition norm = nutritionNormalizer.normalize(product.getComposition());
        if (norm != null && (norm.getIsLiquid() == null || !norm.getIsLiquid())) {
            String servingSize = product.getComposition() != null ? product.getComposition().getServingSize() : null;
            if (NutritionScorer.determineIsLiquid(servingSize, product.getCategory())) {
                norm.setIsLiquid(true);
            }
        }
        ProductInsights insights = insightsService.analyze(product);
        NutritionScore scoreRes = nutritionScorer.score(norm, insights);
        Integer score = (scoreRes != null) ? scoreRes.getScore() : null;
        ConfidenceLevel confidence = (scoreRes != null) ? scoreRes.getConfidence() : null;

        CachedProductEvaluation eval = new CachedProductEvaluation(score, norm, insights, confidence);
        if (cacheKey != null) {
            scoreCache.put(cacheKey, eval);
        }
        return eval;
    }

    private UserProfile resolveCurrentUserProfile() {
        if (currentUserProvider == null || userProfileRepository == null) {
            return null;
        }
        try {
            return currentUserProvider.getOptionalCurrentUser()
                    .flatMap(u -> userProfileRepository.findById(u.getId()))
                    .orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    private List<Product> getOffCandidates(String normalizedCategory) {
        if (offNegativeCache.getIfPresent(normalizedCategory) != null) {
            return Collections.emptyList();
        }

        List<Product> cached = offCandidatesCache.getIfPresent(normalizedCategory);
        if (cached != null) {
            return cached;
        }

        List<Product> fetched = new ArrayList<>();
        try {
            String userAgent = "TrueLabelAI/0.1 (" + contactEmail + ")";
            String responseBody = restClient.get()
                    .uri(OFF_SEARCH_URL, normalizedCategory)
                    .header("User-Agent", userAgent)
                    .retrieve()
                    .body(String.class);

            if (responseBody != null && !responseBody.isBlank()) {
                JsonNode rootNode = objectMapper.readTree(responseBody);
                JsonNode productsNode = rootNode.get("products");
                if (productsNode != null && productsNode.isArray()) {
                    for (JsonNode prodNode : productsNode) {
                        String code = prodNode.hasNonNull("code") ? prodNode.get("code").asText().trim() : null;
                        Product p = barcodeLookupService.mapToProduct(code, prodNode);
                        if (p != null) {
                            fetched.add(p);
                        }
                    }
                }
            }

            if (fetched.isEmpty()) {
                offNegativeCache.put(normalizedCategory, Boolean.TRUE);
            } else {
                offCandidatesCache.put(normalizedCategory, fetched);
            }
        } catch (Exception e) {
            log.warn("Failed to fetch alternatives from Open Food Facts for category '{}': {}", normalizedCategory, e.getMessage());
            offNegativeCache.put(normalizedCategory, Boolean.TRUE);
            return Collections.emptyList();
        }

        return fetched;
    }

    private List<String> buildReasons(NormalizedNutrition orig, NormalizedNutrition cand, int origScore, int candScore) {
        List<String> reasons = new ArrayList<>();
        boolean isLiquid = (orig != null && Boolean.TRUE.equals(orig.getIsLiquid()))
                || (cand != null && Boolean.TRUE.equals(cand.getIsLiquid()));
        String basisUnit = isLiquid ? "100ml" : "100g";

        // Sugar comparison
        if (orig != null && cand != null && orig.getTotalSugarG() != null && cand.getTotalSugarG() != null
                && orig.getTotalSugarG() > cand.getTotalSugarG()) {
            double origSugar = orig.getTotalSugarG();
            double candSugar = cand.getTotalSugarG();
            double diff = origSugar - candSugar;
            if (origSugar > 0) {
                long pct = Math.round((diff / origSugar) * 100.0);
                if (pct >= 10) {
                    reasons.add(pct + "% less sugar per " + basisUnit);
                } else if (diff >= 0.5) {
                    reasons.add(formatAmount(diff) + "g less sugar per " + basisUnit);
                }
            } else if (diff >= 0.5) {
                reasons.add(formatAmount(diff) + "g less sugar per " + basisUnit);
            }
        }

        // Fibre comparison
        if (cand != null && cand.getFibreG() != null) {
            double origFibre = (orig != null && orig.getFibreG() != null) ? orig.getFibreG() : 0.0;
            double diff = cand.getFibreG() - origFibre;
            if (diff >= 0.5) {
                reasons.add(formatAmount(diff) + "g more fibre per " + basisUnit);
            }
        }

        // Saturated fat comparison
        if (orig != null && cand != null && orig.getSaturatedFatG() != null && cand.getSaturatedFatG() != null
                && orig.getSaturatedFatG() > cand.getSaturatedFatG()) {
            double origSat = orig.getSaturatedFatG();
            double candSat = cand.getSaturatedFatG();
            double diff = origSat - candSat;
            if (origSat > 0) {
                long pct = Math.round((diff / origSat) * 100.0);
                if (pct >= 20) {
                    reasons.add(pct + "% less saturated fat per " + basisUnit);
                } else if (diff >= 0.5) {
                    reasons.add(formatAmount(diff) + "g less saturated fat per " + basisUnit);
                }
            } else if (diff >= 0.5) {
                reasons.add(formatAmount(diff) + "g less saturated fat per " + basisUnit);
            }
        }

        // Sodium comparison
        if (orig != null && cand != null && orig.getSodiumMg() != null && cand.getSodiumMg() != null
                && orig.getSodiumMg() > cand.getSodiumMg()) {
            double origSod = orig.getSodiumMg();
            double candSod = cand.getSodiumMg();
            double diff = origSod - candSod;
            if (origSod > 0) {
                long pct = Math.round((diff / origSod) * 100.0);
                if (pct >= 20) {
                    reasons.add(pct + "% less sodium per " + basisUnit);
                } else if (diff >= 50.0) {
                    reasons.add(Math.round(diff) + "mg less sodium per " + basisUnit);
                }
            } else if (diff >= 50.0) {
                reasons.add(Math.round(diff) + "mg less sodium per " + basisUnit);
            }
        }

        // Calories comparison
        if (orig != null && cand != null && orig.getEnergyKcal() != null && cand.getEnergyKcal() != null
                && orig.getEnergyKcal() > cand.getEnergyKcal()) {
            double diff = orig.getEnergyKcal() - cand.getEnergyKcal();
            if (diff >= 30.0) {
                reasons.add(Math.round(diff) + " kcal fewer calories per " + basisUnit);
            }
        }

        // Protein comparison
        if (cand != null && cand.getProteinG() != null) {
            double origProt = (orig != null && orig.getProteinG() != null) ? orig.getProteinG() : 0.0;
            double diff = cand.getProteinG() - origProt;
            if (diff >= 1.0) {
                reasons.add(formatAmount(diff) + "g more protein per " + basisUnit);
            }
        }

        if (reasons.isEmpty()) {
            reasons.add("Higher overall nutritional quality (+" + (candScore - origScore) + " points)");
        }

        return reasons;
    }

    private String formatAmount(double val) {
        if (Math.abs(val - Math.round(val)) < 0.05) {
            return String.valueOf(Math.round(val));
        }
        return String.format(Locale.ROOT, "%.1f", val);
    }
}
