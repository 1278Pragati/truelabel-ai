package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Slf4j
@Component
public class ProductValidator {

    private static final Set<String> VALID_CLAIM_CATEGORIES = Set.of(
            "PROTEIN", "SUGAR", "FIBRE", "FAT", "GENERAL"
    );

    /**
     * Validates merged product domain data. Throws ValidationFailedException on constraint violation.
     */
    public void validate(List<Ingredient> ingredients, List<Claim> claims, Composition composition) {
        validateIngredients(ingredients);
        validateClaims(claims);
        validateComposition(composition);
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
                    throw new ValidationFailedException(String.format(
                            "Ingredient '%s' has invalid percentage: %.2f%% (must be between 0.0 and 100.0%%)",
                            ing.getName() != null ? ing.getName() : "unnamed", pct
                    ));
                }
                totalPercentage += pct;
            }
        }

        if (totalPercentage > 100.0001) {
            throw new ValidationFailedException(String.format(
                    "Total sum of ingredient percentages exceeds 100.0%% (sum = %.2f%%)", totalPercentage
            ));
        }
    }

    private void validateClaims(List<Claim> claims) {
        if (claims == null || claims.isEmpty()) {
            return;
        }
        for (Claim claim : claims) {
            if (claim.getCategory() != null && !claim.getCategory().isBlank()) {
                String normalized = claim.getCategory().trim().toUpperCase();
                if (!VALID_CLAIM_CATEGORIES.contains(normalized)) {
                    throw new ValidationFailedException(
                            "Invalid claim category: '" + claim.getCategory() + "'. Must be one of: " + VALID_CLAIM_CATEGORIES
                    );
                }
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
                throw new ValidationFailedException(String.format(
                        "Added sugar (%.2fg) cannot exceed total sugar (%.2fg)",
                        comp.getAddedSugarG(), comp.getTotalSugarG()
                ));
            }
        }
    }

    private void checkNonNegative(String fieldName, Double value) {
        if (value != null && value < 0.0) {
            throw new ValidationFailedException(
                    String.format("%s cannot be negative (encountered %.2f)", fieldName, value)
            );
        }
    }
}
