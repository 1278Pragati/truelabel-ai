package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.ConfidenceLevel;
import com.truelabelai.truelabel_ai.enums.SafetyVerdict;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Personalized food safety verdict and evaluation details evaluated against user health profile")
public class PersonalizedInsightsResponse {

    @Schema(description = "Overall safety verdict (SAFE, CAUTION, AVOID, UNKNOWN)", example = "AVOID")
    private SafetyVerdict verdict;

    @Schema(description = "Evaluation confidence level based on data completeness (HIGH, MEDIUM, LOW)", example = "HIGH")
    private ConfidenceLevel confidence;

    @Builder.Default
    @Schema(description = "List of identified data gaps affecting personalized evaluation", example = "[\"Ingredients list is missing\"]")
    private List<String> dataGaps = new ArrayList<>();

    @Builder.Default
    @Schema(description = "Itemized list of safety reasons including actual values and violated thresholds")
    private List<PersonalizedReason> reasons = new ArrayList<>();

    @Builder.Default
    @Schema(description = "List of declared product allergens matching the user profile", example = "[\"Peanuts\"]")
    private List<String> matchedAllergens = new ArrayList<>();

    @Builder.Default
    @Schema(description = "List of potential trace allergens from 'may contain' statements matching the user profile", example = "[\"Tree Nuts\"]")
    private List<String> mayContainMatches = new ArrayList<>();

    @Builder.Default
    @Schema(description = "List of dietary preferences in conflict with this product", example = "[\"VEGAN\"]")
    private List<String> dietConflicts = new ArrayList<>();

    @Builder.Default
    @Schema(description = "Regulatory medical disclaimer", example = "Informational only, not medical advice.")
    private String disclaimer = "Informational only, not medical advice.";
}
