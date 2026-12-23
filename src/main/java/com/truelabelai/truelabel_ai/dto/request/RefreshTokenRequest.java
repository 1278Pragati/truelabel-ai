package com.truelabelai.truelabel_ai.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Refresh token request payload")
public class RefreshTokenRequest {

    @Schema(description = "Valid refresh token (optional when sent via HttpOnly cookie)", example = "d94b159f-0922-45e3-8f0a-11756598379c")
    private String refreshToken;
}
