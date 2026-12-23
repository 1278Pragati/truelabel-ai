package com.truelabelai.truelabel_ai.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Password change request")
public class ChangePasswordRequest {

    @NotBlank(message = "Current password is required")
    @Schema(description = "Current password", example = "OldPassword123")
    private String currentPassword;

    @NotBlank(message = "New password is required")
    @Size(max = 72, message = "New password cannot exceed 72 characters")
    @Pattern(
            regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
            message = "New password must be at least 8 characters long and contain at least one letter and one digit"
    )
    @Schema(description = "New password (min 8 chars, at least 1 letter and 1 digit)", example = "NewSecret456")
    private String newPassword;
}
