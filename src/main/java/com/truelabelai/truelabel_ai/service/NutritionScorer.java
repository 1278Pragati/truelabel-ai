package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.NormalizedNutrition;
import com.truelabelai.truelabel_ai.dto.response.NutritionScore;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.NutritionBasis;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic Nutrition Scoring Engine (0–100 scale).
 *
 * <h3>Scoring Formula & Methodology:</h3>
 * <p>
 * Evaluates standardized per-100g (solid foods) or per-100ml (liquid beverages) nutritional metrics
 * along with additive and sugar risks, using deterministic point assignments starting from a neutral baseline.
 * </p>
 *
 * <h4>1. Data Quality & Confidence:</h4>
 * <ul>
 *   <li>Evaluated across 6 core nutrients: <b>energy (kcal), total sugar, saturated fat, sodium, protein, fibre</b>.</li>
 *   <li><b>HIGH:</b> All 6 core nutrients are declared and normalized. Full scoring calculation.</li>
 *   <li><b>MEDIUM:</b> 4 or 5 core nutrients are declared. Score is calculated and flagged with a data quality warning.</li>
 *   <li><b>LOW:</b> &le; 3 core nutrients declared or basis is {@link NutritionBasis#UNKNOWN}.
 *       Returns {@code score = null} and explanatory factor {@code "Not enough nutrition data to score"}.</li>
 * </ul>
 *
 * <h4>2. Scoring Rules for Solid Foods (per 100g):</h4>
 * <ul>
 *   <li><b>Baseline:</b> Starts at 70 points.</li>
 *   <li><b>Total Sugar (UK FSA / FSS Food traffic-light bands):</b>
 *     <ul>
 *       <li>High (&gt; 22.5g / 100g): -15 pts</li>
 *       <li>Medium (&gt; 5.0g and &le; 22.5g / 100g): -5 pts</li>
 *       <li>Low (&le; 5.0g / 100g): 0 pts</li>
 *     </ul>
 *   </li>
 *   <li><b>Saturated Fat (UK FSA / FSS Food traffic-light bands):</b>
 *     <ul>
 *       <li>High (&gt; 5.0g / 100g): -12 pts</li>
 *       <li>Medium (&gt; 1.5g and &le; 5.0g / 100g): -4 pts</li>
 *       <li>Low (&le; 1.5g / 100g): 0 pts</li>
 *     </ul>
 *   </li>
 *   <li><b>Sodium (UK FSA / FSS Food traffic-light bands):</b>
 *     <ul>
 *       <li>High (&gt; 600 mg / 100g): -12 pts</li>
 *       <li>Medium (&gt; 120 mg and &le; 600 mg / 100g): -4 pts</li>
 *       <li>Low (&le; 120 mg / 100g): 0 pts</li>
 *     </ul>
 *   </li>
 * </ul>
 *
 * <h4>3. Scoring Rules for Liquid Beverages (per 100ml):</h4>
 * <ul>
 *   <li>Volume measurements (ml) use the standard mass approximation (1 ml &approx; 1 g), flagged as approximate in factors.</li>
 *   <li><b>Total Sugar (UK FSA / FSS Drink traffic-light bands):</b>
 *     <ul>
 *       <li>High (&gt; 11.25g / 100ml): -15 pts</li>
 *       <li>Medium (&gt; 2.5g and &le; 11.25g / 100ml): -5 pts</li>
 *       <li>Low (&le; 2.5g / 100ml): 0 pts</li>
 *     </ul>
 *   </li>
 *   <li><b>Saturated Fat (UK FSA / FSS Drink traffic-light bands):</b>
 *     <ul>
 *       <li>High (&gt; 2.5g / 100ml): -12 pts</li>
 *       <li>Medium (&gt; 0.75g and &le; 2.5g / 100ml): -4 pts</li>
 *       <li>Low (&le; 0.75g / 100ml): 0 pts</li>
 *     </ul>
 *   </li>
 *   <li><b>Sodium (UK FSA / FSS Drink traffic-light bands):</b>
 *     <ul>
 *       <li>High (&gt; 600 mg / 100ml): -12 pts</li>
 *       <li>Medium (&gt; 120 mg and &le; 600 mg / 100ml): -4 pts</li>
 *       <li>Low (&le; 120 mg / 100ml): 0 pts</li>
 *     </ul>
 *   </li>
 * </ul>
 *
 * <h4>4. General Modifiers (Solids &amp; Liquids):</h4>
 * <ul>
 *   <li><b>Trans Fat:</b> High (&gt; 0.5g / 100g or 100ml): -15 pts; Present (&gt; 0.0g and &le; 0.5g): -8 pts.</li>
 *   <li><b>Energy Density:</b> Very high (&gt; 450 kcal / 100g or 100ml): -8 pts; High (&gt; 350 kcal and &le; 450 kcal): -4 pts.</li>
 *   <li><b>Dietary Fibre (Bonus):</b> High (&ge; 6.0g / 100g or 100ml): +8 pts; Source (&ge; 3.0g and &lt; 6.0g): +4 pts.</li>
 *   <li><b>Protein (Bonus):</b> High (&ge; 12.0g / 100g or 100ml): +8 pts; Source (&ge; 6.0g and &lt; 12.0g): +4 pts.</li>
 *   <li><b>Additives Penalty:</b> -5 pts per high-risk additive (concern = HIGH).</li>
 *   <li><b>Hidden Sugars Penalty:</b> -3 pts per detected disguised added sugar term.</li>
 *   <li><b>Boundary:</b> Clamped strictly between 0 and 100.</li>
 * </ul>
 */
@Component
public class NutritionScorer {

    private static final Pattern LIQUID_UNIT_PATTERN = Pattern.compile(
            "(?i)(?:^|[^a-z])(\\d+(?:\\.\\d+)?)\\s*(?:ml|m\\.?l\\.?|millilit(?:er|re)s?|l|lit(?:er|re)s?|fl\\.?\\s*oz)\\b"
    );

    private static final Pattern BEVERAGE_CATEGORY_PATTERN = Pattern.compile(
            "(?i).*\\b(?:beverages?|drinks?|juices?|sodas?|soft\\s*drinks?|teas?|coffees?|waters?|smoothies?|milks?|syrups?|soups?)\\b.*"
    );

    public NutritionScore score(NormalizedNutrition nutrition, ProductInsights insights) {
        boolean liquid = (nutrition != null && Boolean.TRUE.equals(nutrition.getIsLiquid()));
        return calculateScore(nutrition, insights, liquid);
    }

    public NutritionScore score(NormalizedNutrition nutrition, ProductInsights insights, String servingSize, String category) {
        boolean liquid = (nutrition != null && Boolean.TRUE.equals(nutrition.getIsLiquid()))
                || determineIsLiquid(servingSize, category);
        return calculateScore(nutrition, insights, liquid);
    }

    public NutritionScore score(NormalizedNutrition nutrition, ProductInsights insights, boolean isLiquid) {
        return calculateScore(nutrition, insights, isLiquid);
    }

    public NutritionScore calculateScore(NormalizedNutrition nutrition, ProductInsights insights) {
        boolean liquid = (nutrition != null && Boolean.TRUE.equals(nutrition.getIsLiquid()));
        return calculateScore(nutrition, insights, liquid);
    }

    public NutritionScore calculateScore(NormalizedNutrition nutrition, ProductInsights insights, String servingSize, String category) {
        boolean liquid = (nutrition != null && Boolean.TRUE.equals(nutrition.getIsLiquid()))
                || determineIsLiquid(servingSize, category);
        return calculateScore(nutrition, insights, liquid);
    }

    public NutritionScore calculateScore(NormalizedNutrition nutrition, ProductInsights insights, boolean isLiquid) {
        // 1. Evaluate missing core nutrients (energy, sugar, sat fat, sodium, protein, fibre)
        List<String> missingNutrients = new ArrayList<>();
        if (nutrition == null || nutrition.getEnergyKcal() == null) missingNutrients.add("energy");
        if (nutrition == null || nutrition.getTotalSugarG() == null) missingNutrients.add("sugar");
        if (nutrition == null || nutrition.getSaturatedFatG() == null) missingNutrients.add("saturated fat");
        if (nutrition == null || nutrition.getSodiumMg() == null) missingNutrients.add("sodium");
        if (nutrition == null || nutrition.getProteinG() == null) missingNutrients.add("protein");
        if (nutrition == null || nutrition.getFibreG() == null) missingNutrients.add("fibre");

        // 2. Determine confidence level
        ConfidenceLevel confidence;
        if (nutrition == null || nutrition.getBasis() == null || nutrition.getBasis() == NutritionBasis.UNKNOWN) {
            confidence = ConfidenceLevel.LOW;
        } else {
            int knownCount = 6 - missingNutrients.size();
            if (knownCount == 6) {
                confidence = ConfidenceLevel.HIGH;
            } else if (knownCount >= 4) {
                confidence = ConfidenceLevel.MEDIUM;
            } else {
                confidence = ConfidenceLevel.LOW;
            }
        }

        // 3. When confidence is LOW, score must be null
        if (confidence == ConfidenceLevel.LOW) {
            List<String> factors = new ArrayList<>();
            if (nutrition != null && nutrition.getBasis() == NutritionBasis.UNKNOWN) {
                factors.add("Nutrition data cannot be normalized to 100g; score unavailable");
            }
            factors.add("Not enough nutrition data to score");
            return NutritionScore.builder()
                    .score(null)
                    .confidence(confidence)
                    .missingNutrients(missingNutrients)
                    .isLiquid(isLiquid)
                    .contributingFactors(factors)
                    .build();
        }

        // 4. Calculate score for HIGH or MEDIUM confidence (baseline 70 pts)
        int score = 70;
        List<String> factors = new ArrayList<>();
        factors.add("Baseline score: 70 pts");

        if (confidence == ConfidenceLevel.MEDIUM) {
            factors.add(String.format("Data quality warning: %d core nutrient(s) missing (%s); score is estimated with MEDIUM confidence",
                    missingNutrients.size(), String.join(", ", missingNutrients)));
        }

        String unit = isLiquid ? "100ml" : "100g";
        if (isLiquid) {
            factors.add("Liquid beverage: evaluated using per-100ml drink thresholds (approximate ml ≈ g mass conversion)");
        }

        // 1. Total Sugar (Food: >22.5g / >5g; Drink: >11.25g / >2.5g)
        Double sugar = nutrition.getTotalSugarG();
        if (sugar != null) {
            double highThreshold = isLiquid ? 11.25 : 22.5;
            double medThreshold = isLiquid ? 2.5 : 5.0;

            if (sugar > highThreshold) {
                score -= 15;
                factors.add(String.format(Locale.ROOT, "High sugar (%.1fg/%s > %.2fg): -15 pts", sugar, unit, highThreshold));
            } else if (sugar > medThreshold) {
                score -= 5;
                factors.add(String.format(Locale.ROOT, "Moderate sugar (%.1fg/%s > %.1fg): -5 pts", sugar, unit, medThreshold));
            } else {
                factors.add(String.format(Locale.ROOT, "Low sugar (%.1fg/%s <= %.1fg): 0 pts", sugar, unit, medThreshold));
            }
        }

        // 2. Saturated Fat (Food: >5g / >1.5g; Drink: >2.5g / >0.75g)
        Double satFat = nutrition.getSaturatedFatG();
        if (satFat != null) {
            double highThreshold = isLiquid ? 2.5 : 5.0;
            double medThreshold = isLiquid ? 0.75 : 1.5;

            if (satFat > highThreshold) {
                score -= 12;
                factors.add(String.format(Locale.ROOT, "High saturated fat (%.1fg/%s > %.2fg): -12 pts", satFat, unit, highThreshold));
            } else if (satFat > medThreshold) {
                score -= 4;
                factors.add(String.format(Locale.ROOT, "Moderate saturated fat (%.1fg/%s > %.2fg): -4 pts", satFat, unit, medThreshold));
            } else {
                factors.add(String.format(Locale.ROOT, "Low saturated fat (%.1fg/%s <= %.2fg): 0 pts", satFat, unit, medThreshold));
            }
        }

        // 3. Sodium (Food & Drink: >600mg / >120mg)
        Double sodium = nutrition.getSodiumMg();
        if (sodium != null) {
            if (sodium > 600.0) {
                score -= 12;
                factors.add(String.format(Locale.ROOT, "High sodium (%.1fmg/%s > 600mg): -12 pts", sodium, unit));
            } else if (sodium > 120.0) {
                score -= 4;
                factors.add(String.format(Locale.ROOT, "Moderate sodium (%.1fmg/%s > 120mg): -4 pts", sodium, unit));
            } else {
                factors.add(String.format(Locale.ROOT, "Low sodium (%.1fmg/%s <= 120mg): 0 pts", sodium, unit));
            }
        }

        // 4. Trans Fat
        Double transFat = nutrition.getTransFatG();
        if (transFat != null) {
            if (transFat > 0.5) {
                score -= 15;
                factors.add(String.format(Locale.ROOT, "High trans fat (%.1fg/%s > 0.5g): -15 pts", transFat, unit));
            } else if (transFat > 0.0) {
                score -= 8;
                factors.add(String.format(Locale.ROOT, "Trans fat detected (%.1fg/%s > 0g): -8 pts", transFat, unit));
            }
        }

        // 5. Energy Density
        Double energy = nutrition.getEnergyKcal();
        if (energy != null) {
            if (energy > 450.0) {
                score -= 8;
                factors.add(String.format(Locale.ROOT, "Very high energy density (%.0fkcal/%s > 450kcal): -8 pts", energy, unit));
            } else if (energy > 350.0) {
                score -= 4;
                factors.add(String.format(Locale.ROOT, "High energy density (%.0fkcal/%s > 350kcal): -4 pts", energy, unit));
            }
        }

        // 6. Fibre (Bonus)
        Double fibre = nutrition.getFibreG();
        if (fibre != null) {
            if (fibre >= 6.0) {
                score += 8;
                factors.add(String.format(Locale.ROOT, "High dietary fibre (%.1fg/%s >= 6.0g): +8 pts", fibre, unit));
            } else if (fibre >= 3.0) {
                score += 4;
                factors.add(String.format(Locale.ROOT, "Source of dietary fibre (%.1fg/%s >= 3.0g): +4 pts", fibre, unit));
            }
        }

        // 7. Protein (Bonus)
        Double protein = nutrition.getProteinG();
        if (protein != null) {
            if (protein >= 12.0) {
                score += 8;
                factors.add(String.format(Locale.ROOT, "High protein (%.1fg/%s >= 12.0g): +8 pts", protein, unit));
            } else if (protein >= 6.0) {
                score += 4;
                factors.add(String.format(Locale.ROOT, "Source of protein (%.1fg/%s >= 6.0g): +4 pts", protein, unit));
            }
        }

        // 8. High-Risk Additives
        if (insights != null && insights.getAdditives() != null) {
            long highRiskCount = insights.getAdditives().stream()
                    .filter(a -> "HIGH".equalsIgnoreCase(a.getConcern()))
                    .count();
            if (highRiskCount > 0) {
                int penalty = (int) (highRiskCount * 5);
                score -= penalty;
                factors.add(String.format(Locale.ROOT, "High-risk additives (%d detected): -%d pts", highRiskCount, penalty));
            }
        }

        // 9. Hidden Sugars
        if (insights != null && insights.getHiddenSugars() != null && !insights.getHiddenSugars().isEmpty()) {
            int hiddenCount = insights.getHiddenSugars().size();
            int penalty = hiddenCount * 3;
            score -= penalty;
            factors.add(String.format(Locale.ROOT, "Hidden sugars (%d detected): -%d pts", hiddenCount, penalty));
        }

        // 10. Clamp to 0-100
        int clampedScore = Math.max(0, Math.min(100, score));
        if (clampedScore != score) {
            factors.add(String.format(Locale.ROOT, "Score clamped to valid range: %d/100", clampedScore));
        }

        return NutritionScore.builder()
                .score(clampedScore)
                .confidence(confidence)
                .missingNutrients(missingNutrients)
                .isLiquid(isLiquid)
                .contributingFactors(factors)
                .build();
    }

    public static boolean determineIsLiquid(String servingSize, String category) {
        if (servingSize != null && !servingSize.isBlank()) {
            Matcher m = LIQUID_UNIT_PATTERN.matcher(servingSize);
            if (m.find()) {
                return true;
            }
        }
        if (category != null && !category.isBlank()) {
            return BEVERAGE_CATEGORY_PATTERN.matcher(category).matches();
        }
        return false;
    }
}
