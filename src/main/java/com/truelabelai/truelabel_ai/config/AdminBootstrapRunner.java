package com.truelabelai.truelabel_ai.config;

import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrapRunner implements ApplicationRunner {

    public static final String EXAMPLE_PLACEHOLDER = "CHANGE_ME_ADMIN_PASSWORD_PLACEHOLDER";
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${admin.email:${ADMIN_EMAIL:}}")
    private String adminEmail;

    @Value("${admin.password:${ADMIN_PASSWORD:}}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminEmail != null && !adminEmail.trim().isEmpty() &&
                adminPassword != null && !adminPassword.trim().isEmpty()) {
            String trimmedEmail = adminEmail.trim();
            String trimmedPassword = adminPassword.trim();

            if (trimmedPassword.length() < MIN_PASSWORD_LENGTH ||
                    trimmedPassword.equals(EXAMPLE_PLACEHOLDER) ||
                    trimmedPassword.equals("AdminSecurePass123!")) {
                log.warn("Refusing to bootstrap administrator account '{}': password must be at least {} characters and must not match the example placeholder",
                        trimmedEmail, MIN_PASSWORD_LENGTH);
                return;
            }

            if (!userRepository.existsByEmailIgnoreCase(trimmedEmail)) {
                User admin = User.builder()
                        .email(trimmedEmail)
                        .passwordHash(passwordEncoder.encode(trimmedPassword))
                        .displayName("Admin")
                        .role(Role.ADMIN)
                        .build();
                userRepository.save(admin);
                log.warn("Bootstrapped initial administrator account with email: {}", trimmedEmail);
            }
        }
    }
}
