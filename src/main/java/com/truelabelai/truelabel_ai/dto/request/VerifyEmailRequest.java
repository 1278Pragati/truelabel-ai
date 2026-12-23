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
@Schema(description = "Email verification request payload")
public class VerifyEmailRequest {

    @NotBlank(message = "Verification token is required")
    @Schema(description = "One-time verification token", example = "550e8400-e29b-41d4-a716-446655440000")
    private String token;
}
