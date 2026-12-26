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
@Schema(description = "Public authentication providers configuration")
public class AuthProvidersResponse {

    @Schema(description = "Whether Google OAuth Sign-In is enabled on the backend", example = "true")
    private boolean googleEnabled;

    @Schema(description = "Google OAuth Web Client ID (public identifier), or null if disabled", example = "1234567890-abc.apps.googleusercontent.com")
    private String googleClientId;
}
