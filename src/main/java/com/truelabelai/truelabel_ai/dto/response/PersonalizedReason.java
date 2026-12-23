package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Individual safety verdict reason indicating actual value and evaluation threshold")
public class PersonalizedReason {

    @Schema(description = "Category of the personalized rule triggered (ALLERGEN, MAY_CONTAIN, DIET, CONDITION, CUSTOM_THRESHOLD, DATA_GAP)", example = "ALLERGEN")
    private String type;

    @Schema(description = "Severity level of the violation (AVOID, CAUTION)", example = "AVOID")
    private String severity;

    @Schema(description = "Detailed explanation detailing the actual value and the threshold", example = "Contains declared allergen: Peanuts (actual: present in ingredients, threshold: 0 Peanuts)")
    private String message;
}
