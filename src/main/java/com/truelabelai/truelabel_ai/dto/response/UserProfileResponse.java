package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.HealthCondition;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "User dietary profile and personal nutritional limits")
public class UserProfileResponse {

    @Builder.Default
    @Schema(description = "List of declared allergen categories matching allergens.json keys", example = "[\"Peanuts\", \"Gluten\"]")
    private List<String> allergens = new ArrayList<>();

    @Builder.Default
    @Schema(description = "Dietary preference (NONE, VEGETARIAN, VEGAN)", example = "VEGETARIAN")
    private DietPreference dietPreference = DietPreference.NONE;

    @Builder.Default
    @Schema(description = "Medical health conditions (DIABETES, HYPERTENSION, HIGH_CHOLESTEROL)", example = "[\"DIABETES\"]")
    private List<HealthCondition> conditions = new ArrayList<>();

    @Schema(description = "User-defined maximum acceptable sugar in grams per 100g", example = "10.0")
    private Double maxSugarGPer100g;

    @Schema(description = "User-defined maximum acceptable sodium in milligrams per 100g", example = "400.0")
    private Double maxSodiumMgPer100g;

    @Schema(description = "User-defined maximum acceptable saturated fat in grams per 100g", example = "3.0")
    private Double maxSatFatGPer100g;

    @Schema(description = "Timestamp when the profile was last updated")
    private LocalDateTime updatedAt;
}
