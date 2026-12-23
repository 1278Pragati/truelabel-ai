package com.truelabelai.truelabel_ai.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.rate-limit.enabled=true",
        "app.rate-limit.trust-proxy=false",
        "app.rate-limit.expensive.limit-per-minute=10",
        "app.rate-limit.expensive.limit-per-day=100",
        "app.rate-limit.auth.limit-per-minute=10",
        "app.rate-limit.default.limit-per-minute=120",
        "cors.allowed-origins=http://localhost:5173,http://localhost:3000"
})
class RateLimitingAndCorsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CaffeineRateLimiter caffeineRateLimiter;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RateLimitProperties rateLimitProperties;

    @BeforeEach
    void setUp() {
        caffeineRateLimiter.clear();
    }

    @Test
    @DisplayName("AUTH tier bucket exhaustion returns 429 with Retry-After and RATE_LIMITED error code")
    void testAuthTierExhaustionReturns429() throws Exception {
        String loginBody = objectMapper.writeValueAsString(Map.of(
                "email", "rate-limit-test@example.com",
                "password", "Password123"
        ));

        // Consume all 10 tokens for AUTH tier from IP 192.168.1.50
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("192.168.1.50");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody))
                    .andExpect(header().exists("X-RateLimit-Remaining"));
        }

        // 11th request must be rejected with 429
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("192.168.1.50");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value(containsString("Rate limit exceeded")))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/login"));
    }

    @Test
    @DisplayName("EXPENSIVE tier isolates rate limits per authenticated user")
    void testSeparateBucketsPerUser() throws Exception {
        // User 101 exhausts their 10 tokens for EXPENSIVE report generation
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/products/999999/report")
                            .with(jwt().jwt(j -> j.subject("101"))))
                    .andExpect(header().exists("X-RateLimit-Remaining"));
        }

        // 11th request from User 101 returns 429
        mockMvc.perform(post("/api/v1/products/999999/report")
                        .with(jwt().jwt(j -> j.subject("101"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));

        // User 102 should NOT be blocked by User 101's exhaustion
        mockMvc.perform(post("/api/v1/products/999999/report")
                        .with(jwt().jwt(j -> j.subject("102"))))
                .andExpect(status().isNotFound()) // Product 999999 not found -> reached controller logic!
                .andExpect(header().string("X-RateLimit-Remaining", "9"));
    }

    @Test
    @DisplayName("Tier mapping: DEFAULT tier uses 120/min limit and does not exhaust at 10")
    void testTierMappingDefaultTierAllowsMoreThanTenRequests() throws Exception {
        for (int i = 0; i < 15; i++) {
            mockMvc.perform(get("/api/v1/products")
                            .with(jwt().jwt(j -> j.subject("201"))))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("X-RateLimit-Remaining"));
        }
    }

    @Test
    @DisplayName("CORS preflight request from allowed origin returns 200 with appropriate CORS headers")
    void testCorsPreflightAllowedOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/products")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("POST")))
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("Retry-After")))
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("X-RateLimit-Remaining")));
    }

    @Test
    @DisplayName("CORS preflight for PUT /api/v1/users/me/profile returns 200 with PUT in allowed methods")
    void testCorsPreflightPutUserProfile() throws Exception {
        mockMvc.perform(options("/api/v1/users/me/profile")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type, Accept"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("PUT")));
    }

    @Test
    @DisplayName("CORS preflight request from untrusted origin is rejected with 403 Forbidden")
    void testCorsPreflightDisallowedOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/products")
                        .header("Origin", "http://untrusted-attacker.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("X-Forwarded-For spoofing prevention: extracts IP trustedProxyHops from right, falling back to remoteAddr on malformed")
    void testXForwardedForTrustedHopsAndFallback() throws Exception {
        boolean origTrust = rateLimitProperties.isTrustProxy();
        int origHops = rateLimitProperties.getTrustedProxyHops();
        try {
            rateLimitProperties.setTrustProxy(true);
            rateLimitProperties.setTrustedProxyHops(1);

            String loginBody = objectMapper.writeValueAsString(Map.of(
                    "email", "spoof-test@example.com",
                    "password", "Password123"
            ));

            // Exhaust all 10 tokens for 198.51.100.10 via X-Forwarded-For where client forged 203.0.113.195
            for (int i = 0; i < 10; i++) {
                mockMvc.perform(post("/api/v1/auth/login")
                                .header("X-Forwarded-For", "203.0.113.195, 198.51.100.10")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loginBody))
                        .andExpect(header().exists("X-RateLimit-Remaining"));
            }

            // 11th request with the same trusted proxy hop IP 198.51.100.10 is rate limited
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "different.forged.ip, 198.51.100.10")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));

            // Request with malformed X-Forwarded-For falls back to remoteAddr (which still has tokens)
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "invalid-ip-string")
                            .with(req -> {
                                req.setRemoteAddr("192.0.2.77");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody))
                    .andExpect(header().exists("X-RateLimit-Remaining"));

        } finally {
            rateLimitProperties.setTrustProxy(origTrust);
            rateLimitProperties.setTrustedProxyHops(origHops);
        }
    }
}
