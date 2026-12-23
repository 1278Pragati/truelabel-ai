package com.truelabelai.truelabel_ai.dto.request;

import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.HealthCondition;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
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
@Schema(description = "Request payload for updating user health and dietary profile")
public class UserProfileRequest {

    @Builder.Default
    @Schema(description = "List of declared allergen categories matching allergens.json keys (e.g. Gluten, Peanuts, Milk)", example = "[\"Peanuts\", \"Gluten\"]")
    private List<String> allergens = new ArrayList<>();

    @Builder.Default
    @Schema(description = "Dietary preference (NONE, VEGETARIAN, VEGAN)", example = "VEGETARIAN")
    private DietPreference dietPreference = DietPreference.NONE;

    @Builder.Default
    @Schema(description = "Medical health conditions (DIABETES, HYPERTENSION, HIGH_CHOLESTEROL)", example = "[\"DIABETES\", \"HYPERTENSION\"]")
    private List<HealthCondition> conditions = new ArrayList<>();

    @DecimalMin(value = "0.0", message = "Maximum sugar per 100g must be non-negative")
    @Schema(description = "User-defined maximum acceptable sugar in grams per 100g", example = "10.0")
    private Double maxSugarGPer100g;

    @DecimalMin(value = "0.0", message = "Maximum sodium per 100g must be non-negative")
    @Schema(description = "User-defined maximum acceptable sodium in milligrams per 100g", example = "400.0")
    private Double maxSodiumMgPer100g;

    @DecimalMin(value = "0.0", message = "Maximum saturated fat per 100g must be non-negative")
    @Schema(description = "User-defined maximum acceptable saturated fat in grams per 100g", example = "3.0")
    private Double maxSatFatGPer100g;
}
