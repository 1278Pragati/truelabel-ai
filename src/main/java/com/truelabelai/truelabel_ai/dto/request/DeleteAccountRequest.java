package com.truelabelai.truelabel_ai.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Account deletion request requiring current password confirmation")
public class DeleteAccountRequest {

    @NotBlank(message = "Password confirmation is required")
    @Schema(description = "Current password to confirm deletion", example = "Password123")
    private String password;
}
