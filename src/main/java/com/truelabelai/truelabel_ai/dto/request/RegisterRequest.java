package com.truelabelai.truelabel_ai.dto.request;

import com.truelabelai.truelabel_ai.validator.ValidRegisterRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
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
@ValidRegisterRequest
@Schema(description = "User registration payload")
public class RegisterRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Size(max = 255, message = "Email cannot exceed 255 characters")
    @Schema(description = "User email address", example = "user@example.com")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(max = 72, message = "Password cannot exceed 72 characters")
    @Pattern(
            regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
            message = "Password must be at least 8 characters long and contain at least one letter and one digit"
    )
    @Schema(description = "Password (min 8 characters, at least 1 letter and 1 digit)", example = "Password123")
    private String password;

    @Size(max = 100, message = "Display name cannot exceed 100 characters")
    @Schema(description = "User display name", example = "Jane Doe")
    private String displayName;
}
