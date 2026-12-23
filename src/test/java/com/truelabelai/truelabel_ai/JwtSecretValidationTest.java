package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.config.JwtConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtSecretValidationTest {

    @Test
    @DisplayName("JwtConfig fails fast with IllegalStateException if secret is missing or under 32 bytes")
    void testJwtSecretValidationFailsFast() {
        JwtConfig config = new JwtConfig();

        // null secret
        ReflectionTestUtils.setField(config, "jwtSecret", null);
        assertThrows(IllegalStateException.class, config::validateJwtSecret);

        // empty secret
        ReflectionTestUtils.setField(config, "jwtSecret", "");
        assertThrows(IllegalStateException.class, config::validateJwtSecret);

        // secret under 32 bytes (e.g. 20 chars)
        ReflectionTestUtils.setField(config, "jwtSecret", "too-short-secret-20b");
        assertThrows(IllegalStateException.class, config::validateJwtSecret);

        // secret with exactly 31 bytes
        ReflectionTestUtils.setField(config, "jwtSecret", "1234567890123456789012345678901");
        assertThrows(IllegalStateException.class, config::validateJwtSecret);

        // secret with >= 32 bytes succeeds
        ReflectionTestUtils.setField(config, "jwtSecret", "12345678901234567890123456789012");
        assertDoesNotThrow(config::validateJwtSecret);
    }
}
