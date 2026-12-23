package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.config.AdminBootstrapRunner;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AdminBootstrapTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("AdminBootstrapRunner creates admin user if ADMIN_EMAIL and ADMIN_PASSWORD are provided")
    void testAdminBootstrapCreatesAdmin() {
        String adminEmail = "bootstrap-admin" + System.currentTimeMillis() + "@truelabel.ai";
        String adminPass = "AdminSecurePass99";

        AdminBootstrapRunner runner = new AdminBootstrapRunner(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(runner, "adminEmail", adminEmail);
        ReflectionTestUtils.setField(runner, "adminPassword", adminPass);

        runner.run(new DefaultApplicationArguments());

        User admin = userRepository.findByEmailIgnoreCase(adminEmail).orElse(null);
        assertNotNull(admin, "Admin user must be created");
        assertEquals(Role.ADMIN, admin.getRole(), "Role must be ADMIN");
        assertTrue(passwordEncoder.matches(adminPass, admin.getPasswordHash()), "Password must match hashed password");

        // Running a second time should not duplicate or throw error
        assertDoesNotThrow(() -> runner.run(new DefaultApplicationArguments()));
    }

    @Test
    @DisplayName("AdminBootstrapRunner refuses to bootstrap if password is shorter than 12 characters")
    void testAdminBootstrapRefusesShortPassword() {
        String adminEmail = "short-pass-admin" + System.currentTimeMillis() + "@truelabel.ai";
        String adminPass = "ShortPass1!"; // 11 characters

        AdminBootstrapRunner runner = new AdminBootstrapRunner(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(runner, "adminEmail", adminEmail);
        ReflectionTestUtils.setField(runner, "adminPassword", adminPass);

        runner.run(new DefaultApplicationArguments());

        User admin = userRepository.findByEmailIgnoreCase(adminEmail).orElse(null);
        assertNull(admin, "Admin user must not be created when password is under 12 characters");
    }

    @Test
    @DisplayName("AdminBootstrapRunner refuses to bootstrap if password equals the example placeholder")
    void testAdminBootstrapRefusesPlaceholderPassword() {
        String adminEmail = "placeholder-admin" + System.currentTimeMillis() + "@truelabel.ai";
        String adminPass = AdminBootstrapRunner.EXAMPLE_PLACEHOLDER;

        AdminBootstrapRunner runner = new AdminBootstrapRunner(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(runner, "adminEmail", adminEmail);
        ReflectionTestUtils.setField(runner, "adminPassword", adminPass);

        runner.run(new DefaultApplicationArguments());

        User admin = userRepository.findByEmailIgnoreCase(adminEmail).orElse(null);
        assertNull(admin, "Admin user must not be created when password equals example placeholder");
    }
}
