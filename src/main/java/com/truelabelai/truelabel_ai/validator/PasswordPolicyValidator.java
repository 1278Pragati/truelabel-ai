package com.truelabelai.truelabel_ai.validator;

import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@Slf4j
public class PasswordPolicyValidator implements ConstraintValidator<ValidRegisterRequest, RegisterRequest> {

    public static final int MAX_PASSWORD_BYTES = 72;
    private static final Set<String> COMMON_PASSWORDS = new HashSet<>();

    static {
        try {
            ClassPathResource resource = new ClassPathResource("data/common-passwords.txt");
            if (resource.exists()) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String trimmed = line.trim();
                        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                            COMMON_PASSWORDS.add(trimmed.toLowerCase(Locale.ROOT));
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to load common-passwords.txt", e);
        }
    }

    public static void validatePasswordPolicy(String password, String email) {
        if (password == null || password.isBlank()) {
            throw new ValidationFailedException("Password is required");
        }
        if (password.length() < 8 || !password.matches("^(?=.*[A-Za-z])(?=.*\\d).+$")) {
            throw new ValidationFailedException("Password must be at least 8 characters long and contain at least one letter and one digit");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ValidationFailedException("Password cannot exceed 72 bytes");
        }
        String lowerPassword = password.toLowerCase(Locale.ROOT);
        if (email != null && !email.isBlank()) {
            String lowerEmail = email.trim().toLowerCase(Locale.ROOT);
            if (lowerPassword.equals(lowerEmail)) {
                throw new ValidationFailedException("Password cannot be identical to email");
            }
            int atIndex = lowerEmail.indexOf('@');
            if (atIndex > 0) {
                String localPart = lowerEmail.substring(0, atIndex);
                if (lowerPassword.equals(localPart)) {
                    throw new ValidationFailedException("Password cannot be identical to email username");
                }
            }
        }
        if (COMMON_PASSWORDS.contains(lowerPassword)) {
            throw new ValidationFailedException("Password is too common and easily guessed");
        }
    }

    @Override
    public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getPassword() == null) {
            return true;
        }

        String password = request.getPassword();
        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase(Locale.ROOT) : "";

        // 1. Max 72 bytes for BCrypt
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            addViolation(context, "Password cannot exceed 72 bytes");
            return false;
        }

        // 2. Reject password == email or local-part
        String lowerPassword = password.toLowerCase(Locale.ROOT);
        if (!email.isEmpty()) {
            if (lowerPassword.equals(email)) {
                addViolation(context, "Password cannot be identical to email");
                return false;
            }
            int atIndex = email.indexOf('@');
            if (atIndex > 0) {
                String localPart = email.substring(0, atIndex);
                if (lowerPassword.equals(localPart)) {
                    addViolation(context, "Password cannot be identical to email username");
                    return false;
                }
            }
        }

        // 3. Reject common passwords
        if (COMMON_PASSWORDS.contains(lowerPassword)) {
            addViolation(context, "Password is too common and easily guessed");
            return false;
        }

        return true;
    }

    private void addViolation(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode("password")
                .addConstraintViolation();
    }
}
