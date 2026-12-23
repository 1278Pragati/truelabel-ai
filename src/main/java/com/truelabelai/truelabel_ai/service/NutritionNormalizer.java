package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import com.truelabelai.truelabel_ai.model.Composition;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Normalizes product nutritional composition to standard per-100g values.
 * <p>
 * Evaluates declared serving size strings (e.g. "30g", "30 g", "250ml", "1 cup (240ml)",
 * "2 biscuits (20g)") and converts macronutrients and micronutrients to per-100g equivalents.
 * Note: Volume measurements (ml) are approximated as water-equivalent mass (1 ml ≈ 1 g).
 * </p>
 */
@Component
public class NutritionNormalizer {

    private static final Pattern PAREN_PATTERN = Pattern.compile("\\(([^)]+)\\)");
    private static final Pattern WEIGHT_PATTERN = Pattern.compile("(?i)(\\d+(?:\\.\\d+)?)\\s*(?:g|gm|gms|gram|grams|ml|m\\.?l\\.?|milliliter|millilitres|milliliters)\\b");
    private static final Pattern LIQUID_UNIT_PATTERN = Pattern.compile("(?i)(?:^|[^a-z])(\\d+(?:\\.\\d+)?)\\s*(?:ml|m\\.?l\\.?|millilit(?:er|re)s?|l|lit(?:er|re)s?|fl\\.?\\s*oz)\\b");

    /**
     * Determines whether a serving size string represents a liquid beverage (measured in ml, l, etc.).
     */
    public boolean isLiquid(String servingSize) {
        if (servingSize == null || servingSize.isBlank()) {
            return false;
        }
        return LIQUID_UNIT_PATTERN.matcher(servingSize).find();
    }

    /**
     * Converts a Composition model into standardized per-100g values.
     *
     * @param composition the raw product nutritional composition
     * @return NormalizedNutrition with calculated per-100g values and basis metadata
     */
    public NormalizedNutrition normalize(Composition composition) {
        if (composition == null) {
            return emptyUnknown();
        }

        boolean isLiquid = isLiquid(composition.getServingSize());

        // 1. If basis is already per 100g, copy directly
        if (composition.getAdditionalNutrients() != null) {
            String basis = composition.getAdditionalNutrients().get("basis");
            if (basis != null && "per 100g".equalsIgnoreCase(basis.trim())) {
                return NormalizedNutrition.builder()
                        .energyKcal(round(composition.getEnergyKcal()))
                        .proteinG(round(composition.getProteinG()))
                        .carbohydratesG(round(composition.getCarbohydratesG()))
                        .totalSugarG(round(composition.getTotalSugarG()))
                        .addedSugarG(round(composition.getAddedSugarG()))
                        .totalFatG(round(composition.getTotalFatG()))
                        .saturatedFatG(round(composition.getSaturatedFatG()))
                        .transFatG(round(composition.getTransFatG()))
                        .fibreG(round(composition.getFibreG()))
                        .sodiumMg(round(composition.getSodiumMg()))
                        .basis(NutritionBasis.PER_100G_ORIGINAL)
                        .isLiquid(isLiquid)
                        .build();
            }
        }

        // 2. Parse serving grams from servingSize string
        Double grams = parseServingGrams(composition.getServingSize());
        if (grams == null || grams <= 0.0) {
            return emptyUnknown();
        }

        double factor = 100.0 / grams;

        return NormalizedNutrition.builder()
                .energyKcal(scale(composition.getEnergyKcal(), factor))
                .proteinG(scale(composition.getProteinG(), factor))
                .carbohydratesG(scale(composition.getCarbohydratesG(), factor))
                .totalSugarG(scale(composition.getTotalSugarG(), factor))
                .addedSugarG(scale(composition.getAddedSugarG(), factor))
                .totalFatG(scale(composition.getTotalFatG(), factor))
                .saturatedFatG(scale(composition.getSaturatedFatG(), factor))
                .transFatG(scale(composition.getTransFatG(), factor))
                .fibreG(scale(composition.getFibreG(), factor))
                .sodiumMg(scale(composition.getSodiumMg(), factor))
                .basis(NutritionBasis.CONVERTED_FROM_SERVING)
                .isLiquid(isLiquid)
                .build();
    }

    /**
     * Extracts numerical serving weight/volume in grams from serving size text.
     * Note: Fluid volume (ml) is treated as grams under the standard approximation (1ml ≈ 1g).
     *
     * @param servingSize raw declared serving size text
     * @return serving mass in grams, or null if unparseable or missing unit
     */
    public Double parseServingGrams(String servingSize) {
        if (servingSize == null || servingSize.isBlank()) {
            return null;
        }

        String trimmed = servingSize.trim();

        // Check inside parentheses first, e.g. "1 cup (240ml)", "2 biscuits (20g)"
        Matcher parenMatcher = PAREN_PATTERN.matcher(trimmed);
        while (parenMatcher.find()) {
            String inside = parenMatcher.group(1);
            Matcher m = WEIGHT_PATTERN.matcher(inside);
            if (m.find()) {
                try {
                    return Double.parseDouble(m.group(1));
                } catch (NumberFormatException ignored) {}
            }
        }

        // Search the main string for number + unit
        Matcher matcher = WEIGHT_PATTERN.matcher(trimmed);
        if (matcher.find()) {
            try {
                return Double.parseDouble(matcher.group(1));
            } catch (NumberFormatException ignored) {}
        }

        return null;
    }

    private NormalizedNutrition emptyUnknown() {
        return NormalizedNutrition.builder()
                .basis(NutritionBasis.UNKNOWN)
                .build();
    }

    private Double scale(Double value, double factor) {
        if (value == null) return null;
        return round(value * factor);
    }

    private Double round(Double value) {
        if (value == null) return null;
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
