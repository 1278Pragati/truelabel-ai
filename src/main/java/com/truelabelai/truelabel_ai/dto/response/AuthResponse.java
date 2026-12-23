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
@Schema(description = "Authentication response containing JWT tokens and user profile")
public class AuthResponse {

    @Schema(description = "JWT Access Token (valid for 15 minutes)")
    private String accessToken;

    @Schema(description = "Refresh Token (valid for 7 days)")
    private String refreshToken;

    @Schema(description = "Token type", example = "Bearer")
    @Builder.Default
    private String tokenType = "Bearer";

    @Schema(description = "Access token expiry in seconds", example = "900")
    @Builder.Default
    private long expiresIn = 900;

    @Schema(description = "User details")
    private UserResponse user;
}
