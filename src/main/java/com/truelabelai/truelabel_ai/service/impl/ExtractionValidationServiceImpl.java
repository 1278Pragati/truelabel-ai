package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.dto.extraction.ExtractedClaimDto;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto;
import com.truelabelai.truelabel_ai.dto.extraction.ExtractedIngredientDto;
import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.exception.InvalidExtractionException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.ExtractionValidationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Slf4j
@Service
public class ExtractionValidationServiceImpl implements ExtractionValidationService {

    private static final Set<String> VALID_CLAIM_CATEGORIES = Set.of(
            "PROTEIN", "SUGAR", "FIBRE", "FAT", "GENERAL"
    );

    @Override
    public void validateExtraction(ProductExtractionDto extractionDto) {
        if (extractionDto == null) {
            throw new InvalidExtractionException("Extraction result is empty.");
        }

        boolean hasIngredients = extractionDto.ingredients() != null && !extractionDto.ingredients().isEmpty();
        boolean hasComposition = extractionDto.composition() != null && !isCompositionDtoEmpty(extractionDto.composition());

        validateProductName(extractionDto.productName(), hasIngredients || hasComposition);
        validateIngredientDtos(extractionDto.ingredients());
        validateCompositionDto(extractionDto.composition());
    }

    @Override
    public void validateDomainData(String productName, List<Ingredient> ingredients, List<Claim> claims, Composition composition) {
        boolean hasIngredients = ingredients != null && !ingredients.isEmpty();
        boolean hasComposition = composition != null && !isCompositionEmpty(composition);

        validateProductName(productName, hasIngredients || hasComposition);
        validateIngredients(ingredients);
        validateComposition(composition);
    }

    @Override
    public String normalizeClaimCategory(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank()) {
            return "GENERAL";
        }
        String normalized = rawCategory.trim().toUpperCase();
        return VALID_CLAIM_CATEGORIES.contains(normalized) ? normalized : "GENERAL";
    }

    private void validateProductName(String productName, boolean hasData) {
        boolean isBlankOrUnknown = productName == null
                || productName.trim().isBlank()
                || "Unknown Product".equalsIgnoreCase(productName.trim());

        if (isBlankOrUnknown) {
            if (hasData) {
                // Product name is optional when ingredients or composition are present
                return;
            }
            if (productName == null || productName.trim().isBlank()) {
                throw new InvalidExtractionException("Product name is missing or blank.");
            }
            throw new InvalidExtractionException("Product name could not be recognized or parsed.");
        }
    }

    private boolean isCompositionDtoEmpty(ExtractedCompositionDto c) {
        if (c == null) return true;
        return c.energyKcal() == null && c.proteinG() == null && c.carbohydratesG() == null
                && c.totalSugarG() == null && c.totalFatG() == null && c.sodiumMg() == null
                && (c.servingSize() == null || c.servingSize().isBlank())
                && (c.additionalNutrients() == null || c.additionalNutrients().isEmpty());
    }

    private boolean isCompositionEmpty(Composition c) {
        if (c == null) return true;
        return c.getEnergyKcal() == null && c.getProteinG() == null && c.getCarbohydratesG() == null
                && c.getTotalSugarG() == null && c.getTotalFatG() == null && c.getSodiumMg() == null
                && (c.getServingSize() == null || c.getServingSize().isBlank())
                && (c.getAdditionalNutrients() == null || c.getAdditionalNutrients().isEmpty());
    }

    private void validateIngredientDtos(List<ExtractedIngredientDto> ingredients) {
        if (ingredients == null || ingredients.isEmpty()) {
            return;
        }

        double totalPercentage = 0.0;
        for (ExtractedIngredientDto ing : ingredients) {
            if (ing.percentage() != null) {
                double pct = ing.percentage();
                if (pct < 0.0 || pct > 100.0) {
                    throw new InvalidExtractionException(String.format(
                            "Ingredient '%s' has invalid percentage: %.2f%% (must be between 0.0 and 100.0%%)",
                            ing.name() != null ? ing.name() : "unnamed", pct
                    ));
                }
                totalPercentage += pct;
            }
        }

        if (totalPercentage > 100.0001) {
            throw new InvalidExtractionException(String.format(
                    "Total sum of ingredient percentages exceeds 100.0%% (sum = %.2f%%)", totalPercentage
            ));
        }
    }

    private void validateIngredients(List<Ingredient> ingredients) {
        if (ingredients == null || ingredients.isEmpty()) {
            return;
        }

        double totalPercentage = 0.0;
        for (Ingredient ing : ingredients) {
            if (ing.getPercentage() != null) {
                double pct = ing.getPercentage();
                if (pct < 0.0 || pct > 100.0) {
                    throw new InvalidExtractionException(String.format(
                            "Ingredient '%s' has invalid percentage: %.2f%% (must be between 0.0 and 100.0%%)",
                            ing.getName() != null ? ing.getName() : "unnamed", pct
                    ));
                }
                totalPercentage += pct;
            }
        }

        if (totalPercentage > 100.0001) {
            throw new InvalidExtractionException(String.format(
                    "Total sum of ingredient percentages exceeds 100.0%% (sum = %.2f%%)", totalPercentage
            ));
        }
    }

    private void validateCompositionDto(ExtractedCompositionDto comp) {
        if (comp == null) {
            return;
        }

        checkNonNegative("Energy (kcal)", comp.energyKcal());
        checkNonNegative("Protein (g)", comp.proteinG());
        checkNonNegative("Carbohydrates (g)", comp.carbohydratesG());
        checkNonNegative("Total Sugar (g)", comp.totalSugarG());
        checkNonNegative("Added Sugar (g)", comp.addedSugarG());
        checkNonNegative("Total Fat (g)", comp.totalFatG());
        checkNonNegative("Saturated Fat (g)", comp.saturatedFatG());
        checkNonNegative("Trans Fat (g)", comp.transFatG());
        checkNonNegative("Fibre (g)", comp.fibreG());
        checkNonNegative("Sodium (mg)", comp.sodiumMg());

        if (comp.addedSugarG() != null && comp.totalSugarG() != null) {
            if (comp.addedSugarG() > comp.totalSugarG()) {
                throw new InvalidExtractionException(String.format(
                        "Added sugar (%.2fg) cannot exceed total sugar (%.2fg)",
                        comp.addedSugarG(), comp.totalSugarG()
                ));
            }
        }
    }

    private void validateComposition(Composition comp) {
        if (comp == null) {
            return;
        }

        checkNonNegative("Energy (kcal)", comp.getEnergyKcal());
        checkNonNegative("Protein (g)", comp.getProteinG());
        checkNonNegative("Carbohydrates (g)", comp.getCarbohydratesG());
        checkNonNegative("Total Sugar (g)", comp.getTotalSugarG());
        checkNonNegative("Added Sugar (g)", comp.getAddedSugarG());
        checkNonNegative("Total Fat (g)", comp.getTotalFatG());
        checkNonNegative("Saturated Fat (g)", comp.getSaturatedFatG());
        checkNonNegative("Trans Fat (g)", comp.getTransFatG());
        checkNonNegative("Fibre (g)", comp.getFibreG());
        checkNonNegative("Sodium (mg)", comp.getSodiumMg());

        if (comp.getAddedSugarG() != null && comp.getTotalSugarG() != null) {
            if (comp.getAddedSugarG() > comp.getTotalSugarG()) {
                throw new InvalidExtractionException(String.format(
                        "Added sugar (%.2fg) cannot exceed total sugar (%.2fg)",
                        comp.getAddedSugarG(), comp.getTotalSugarG()
                ));
            }
        }
    }

    private void checkNonNegative(String fieldName, Double value) {
        if (value != null && value < 0.0) {
            throw new InvalidExtractionException(String.format("%s cannot be negative (encountered %.2f)", fieldName, value));
        }
    }
}
