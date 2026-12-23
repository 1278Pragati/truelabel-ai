package com.truelabelai.truelabel_ai.config;

import com.truelabelai.truelabel_ai.ratelimit.RateLimitingFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class SecurityConfigUnitTest {

    @Test
    @DisplayName("corsConfigurationSource configures allowCredentials=true, explicit origins, and X-Requested-With header")
    void testCorsConfigurationSource() {
        CustomAuthenticationEntryPoint entryPoint = mock(CustomAuthenticationEntryPoint.class);
        CustomAccessDeniedHandler deniedHandler = mock(CustomAccessDeniedHandler.class);
        RateLimitingFilter filter = mock(RateLimitingFilter.class);

        SecurityConfig config = new SecurityConfig(entryPoint, deniedHandler, filter);
        ReflectionTestUtils.setField(config, "allowedOrigins", "http://localhost:4200,http://localhost:3000");

        UrlBasedCorsConfigurationSource source = (UrlBasedCorsConfigurationSource) config.corsConfigurationSource();
        CorsConfiguration cors = source.getCorsConfigurations().get("/**");

        assertNotNull(cors);
        assertTrue(Boolean.TRUE.equals(cors.getAllowCredentials()), "CORS allowCredentials must be true");
        assertEquals(List.of("http://localhost:4200", "http://localhost:3000"), cors.getAllowedOrigins());
        assertTrue(cors.getAllowedHeaders().contains("X-Requested-With"), "CORS allowedHeaders must contain X-Requested-With");
        assertTrue(cors.getAllowedHeaders().contains("Authorization"));
        assertTrue(cors.getExposedHeaders().contains("Set-Cookie"));
    }
}
