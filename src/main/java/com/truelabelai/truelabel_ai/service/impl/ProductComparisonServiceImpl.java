package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.*;
import com.truelabelai.truelabel_ai.entity.AiReport;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.service.InsightsService;
import com.truelabelai.truelabel_ai.service.NutritionNormalizer;
import com.truelabelai.truelabel_ai.service.NutritionScorer;
import com.truelabelai.truelabel_ai.service.ProductComparisonService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductComparisonServiceImpl implements ProductComparisonService {

    private final ProductRepository productRepository;
    private final AiReportRepository aiReportRepository;
    private final NutritionNormalizer nutritionNormalizer;
    private final NutritionScorer nutritionScorer;
    private final InsightsService insightsService;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public ProductComparisonResponse compareProducts(List<Long> ids) {
        validateIds(ids);

        List<ProductComparisonItem> items = new ArrayList<>();
        for (Long id : ids) {
            Product product = productRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
            items.add(buildComparisonItem(product));
        }

        Map<String, List<Long>> winners = computeWinners(items);
        List<Long> overallRanking = computeOverallRanking(items);

        return ProductComparisonResponse.builder()
                .products(items)
                .winners(winners)
                .overallRanking(overallRanking)
                .build();
    }

    private void validateIds(List<Long> ids) {
        if (ids == null || ids.size() < 2 || ids.size() > 4) {
            throw new ValidationFailedException("Comparison requires between 2 and 4 product IDs");
        }
        Set<Long> uniqueIds = new HashSet<>(ids);
        if (uniqueIds.size() != ids.size()) {
            throw new ValidationFailedException("Comparison requires distinct product IDs; duplicate found");
        }
        for (Long id : ids) {
            if (id == null) {
                throw new ValidationFailedException("Product ID cannot be null");
            }
        }
    }

    private ProductComparisonItem buildComparisonItem(Product product) {
        NormalizedNutrition normalized = nutritionNormalizer.normalize(product.getComposition());
        PerServingNutrition perServing = mapPerServing(product.getComposition());
        ProductInsights insights = insightsService.analyze(product);
        String servingSize = product.getComposition() != null ? product.getComposition().getServingSize() : null;
        NutritionScore nutritionScore = nutritionScorer.score(normalized, insights, servingSize, product.getCategory());

        Integer novaClass = null;
        Integer healthScore = null;
        Optional<AiReport> reportOpt = aiReportRepository.findByProductId(product.getId());
        if (reportOpt.isPresent()) {
            try {
                JsonNode root = objectMapper.readTree(reportOpt.get().getReport());
                if (root.hasNonNull("novaClass")) {
                    novaClass = root.get("novaClass").asInt();
                }
                if (root.hasNonNull("healthScore")) {
                    healthScore = root.get("healthScore").asInt();
                }
            } catch (Exception e) {
                log.warn("Failed to parse cached AI report for product id {}: {}", product.getId(), e.getMessage());
            }
        }

        return ProductComparisonItem.builder()
                .id(product.getId())
                .name(product.getProductName())
                .barcode(product.getBarcode())
                .normalizedNutrition(normalized)
                .perServingNutrition(perServing)
                .nutritionScore(nutritionScore)
                .allergens(insights != null && insights.getAllergens() != null ? insights.getAllergens() : new ArrayList<>())
                .additiveCount(insights != null && insights.getAdditives() != null ? insights.getAdditives().size() : 0)
                .hiddenSugars(insights != null && insights.getHiddenSugars() != null ? insights.getHiddenSugars() : new ArrayList<>())
                .addedSugarTerms(insights != null && insights.getAddedSugarTerms() != null ? insights.getAddedSugarTerms() : new ArrayList<>())
                .novaClass(novaClass)
                .healthScore(healthScore)
                .build();
    }

    private PerServingNutrition mapPerServing(Composition c) {
        if (c == null) {
            return null;
        }
        return PerServingNutrition.builder()
                .servingSize(c.getServingSize())
                .servingsPerPackage(c.getServingsPerPackage())
                .energyKcal(c.getEnergyKcal())
                .proteinG(c.getProteinG())
                .carbohydratesG(c.getCarbohydratesG())
                .totalSugarG(c.getTotalSugarG())
                .addedSugarG(c.getAddedSugarG())
                .totalFatG(c.getTotalFatG())
                .saturatedFatG(c.getSaturatedFatG())
                .transFatG(c.getTransFatG())
                .fibreG(c.getFibreG())
                .sodiumMg(c.getSodiumMg())
                .build();
    }

    private Map<String, List<Long>> computeWinners(List<ProductComparisonItem> items) {
        Map<String, List<Long>> winners = new LinkedHashMap<>();

        // Lowest wins
        List<Long> energyWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getEnergyKcal), false);
        List<Long> sugarWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getTotalSugarG), false);
        List<Long> satFatWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getSaturatedFatG), false);
        List<Long> transFatWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getTransFatG), false);
        List<Long> sodiumWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getSodiumMg), false);

        // Highest wins
        List<Long> proteinWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getProteinG), true);
        List<Long> fibreWinners = findWinners(items, item -> extractNutrient(item, NormalizedNutrition::getFibreG), true);

        winners.put("energy", energyWinners);
        winners.put("sugar", sugarWinners);
        winners.put("satFat", satFatWinners);
        winners.put("saturatedFat", satFatWinners);
        winners.put("transFat", transFatWinners);
        winners.put("sodium", sodiumWinners);
        winners.put("protein", proteinWinners);
        winners.put("fibre", fibreWinners);

        return winners;
    }

    private Double extractNutrient(ProductComparisonItem item, Function<NormalizedNutrition, Double> getter) {
        if (item.getNormalizedNutrition() == null) {
            return null;
        }
        return getter.apply(item.getNormalizedNutrition());
    }

    private List<Long> findWinners(List<ProductComparisonItem> items, Function<ProductComparisonItem, Double> extractor, boolean highestWins) {
        List<Map.Entry<Long, Double>> validEntries = new ArrayList<>();
        for (ProductComparisonItem item : items) {
            Double val = extractor.apply(item);
            if (val != null) {
                validEntries.add(new AbstractMap.SimpleEntry<>(item.getId(), val));
            }
        }

        if (validEntries.isEmpty()) {
            return Collections.emptyList();
        }

        double targetValue;
        if (highestWins) {
            targetValue = validEntries.stream().mapToDouble(Map.Entry::getValue).max().orElse(Double.NaN);
        } else {
            targetValue = validEntries.stream().mapToDouble(Map.Entry::getValue).min().orElse(Double.NaN);
        }

        List<Long> winnerIds = new ArrayList<>();
        for (Map.Entry<Long, Double> entry : validEntries) {
            if (Math.abs(entry.getValue() - targetValue) < 1e-4) {
                winnerIds.add(entry.getKey());
            }
        }
        return winnerIds;
    }

    private List<Long> computeOverallRanking(List<ProductComparisonItem> items) {
        return items.stream()
                .sorted((a, b) -> {
                    Integer scoreA = a.getNutritionScore() != null ? a.getNutritionScore().getScore() : null;
                    Integer scoreB = b.getNutritionScore() != null ? b.getNutritionScore().getScore() : null;

                    if (scoreA == null && scoreB == null) {
                        return a.getId().compareTo(b.getId());
                    }
                    if (scoreA == null) {
                        return 1;
                    }
                    if (scoreB == null) {
                        return -1;
                    }
                    int cmp = scoreB.compareTo(scoreA); // descending
                    if (cmp != 0) {
                        return cmp;
                    }
                    return a.getId().compareTo(b.getId());
                })
                .map(ProductComparisonItem::getId)
                .toList();
    }
}
