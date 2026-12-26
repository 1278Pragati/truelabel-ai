package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "User account details")
public class UserResponse {

    @Schema(description = "Unique user ID", example = "1")
    private Long id;

    @Schema(description = "User email address", example = "user@example.com")
    private String email;

    @Schema(description = "User display name", example = "Jane Doe")
    private String displayName;

    @Schema(description = "Assigned user role", example = "USER")
    private Role role;

    @Schema(description = "Whether the user's email address has been verified", example = "true")
    private Boolean emailVerified;

    @Schema(description = "Primary authentication provider (LOCAL or GOOGLE)", example = "LOCAL")
    private String authProvider;

    @Schema(description = "Whether the account currently has a local password set", example = "true")
    private Boolean hasPassword;

    @Schema(description = "Timestamp when the user account was created", example = "2026-10-25T19:50:00")
    private LocalDateTime createdAt;

    @Schema(description = "Timestamp when the user account was last updated", example = "2026-10-25T19:50:00")
    private LocalDateTime updatedAt;
}
