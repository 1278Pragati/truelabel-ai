package com.truelabelai.truelabel_ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.RefreshTokenRequest;
import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.entity.RefreshToken;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.repository.RefreshTokenRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private com.truelabelai.truelabel_ai.config.TokenVersionValidator tokenVersionValidator;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("POST /api/v1/auth/register creates user and returns 201 with JWT and refresh token")
    void testRegisterSuccess() throws Exception {
        String email = "alice" + System.currentTimeMillis() + "@example.com";
        RegisterRequest request = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .displayName("Alice Doe")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.refreshToken").isString())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value(email.toLowerCase()))
                .andExpect(jsonPath("$.user.displayName").value("Alice Doe"))
                .andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/register with duplicate email returns 409 Conflict")
    void testRegisterDuplicateEmailReturns409() throws Exception {
        String email = "bob" + System.currentTimeMillis() + "@example.com";
        RegisterRequest request = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .displayName("Bob Smith")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        // Duplicate registration attempt with different casing
        RegisterRequest duplicate = RegisterRequest.builder()
                .email(email.toUpperCase())
                .password("Password123")
                .displayName("Bob Duplicate")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/register with weak password or invalid email returns 400 Bad Request")
    void testRegisterValidationFailureReturns400() throws Exception {
        RegisterRequest invalidEmail = RegisterRequest.builder()
                .email("not-an-email")
                .password("Password123")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidEmail)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists());

        RegisterRequest weakPassword = RegisterRequest.builder()
                .email("valid@example.com")
                .password("short1") // less than 8 chars
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(weakPassword)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    @DisplayName("POST /api/v1/auth/login with valid credentials returns 200 and tokens")
    void testLoginSuccess() throws Exception {
        String email = "charlie" + System.currentTimeMillis() + "@example.com";
        RegisterRequest registerRequest = RegisterRequest.builder()
                .email(email)
                .password("Secret1234")
                .displayName("Charlie")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated());

        LoginRequest loginRequest = LoginRequest.builder()
                .email(email)
                .password("Secret1234")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.refreshToken").isString())
                .andExpect(jsonPath("$.user.email").value(email.toLowerCase()));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login returns generic 401 whether email exists or not")
    void testLoginFailureGeneric401() throws Exception {
        // Non-existent email
        LoginRequest nonExistent = LoginRequest.builder()
                .email("nonexistent" + System.currentTimeMillis() + "@example.com")
                .password("Password123")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nonExistent)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        // Existing email with wrong password
        String email = "dan" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("CorrectPass1")
                .build();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest wrongPass = LoginRequest.builder()
                .email(email)
                .password("WrongPass2")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/refresh rotates refresh token and issues new tokens")
    void testRefreshTokenRotationSuccess() throws Exception {
        String email = "eve" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .build();

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String initialRefreshToken = regNode.get("refreshToken").asText();

        // Perform refresh rotation
        RefreshTokenRequest refreshReq = RefreshTokenRequest.builder()
                .refreshToken(initialRefreshToken)
                .build();

        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.refreshToken").isString())
                .andReturn();

        JsonNode refreshNode = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String rotatedRefreshToken = refreshNode.get("refreshToken").asText();
        assertNotEquals(initialRefreshToken, rotatedRefreshToken, "Refresh token must rotate upon renewal");

        // Old refresh token must now be revoked -> reuse attempt returns 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Refresh token has been revoked"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/refresh with expired token returns 401 Unauthorized")
    void testExpiredRefreshTokenReturns401() throws Exception {
        String email = "frank" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .build();

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String rawRefreshToken = regNode.get("refreshToken").asText();

        // Expire the token in the database
        String tokenHash = sha256(rawRefreshToken);
        RefreshToken token = refreshTokenRepository.findByTokenHash(tokenHash).orElseThrow();
        token.setExpiresAt(LocalDateTime.now().minusDays(1));
        refreshTokenRepository.save(token);

        RefreshTokenRequest req = RefreshTokenRequest.builder().refreshToken(rawRefreshToken).build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Refresh token has expired"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/logout revokes the refresh token")
    void testLogoutRevokesRefreshToken() throws Exception {
        String email = "grace" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .build();

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String rawRefreshToken = regNode.get("refreshToken").asText();
        String accessToken = regNode.get("accessToken").asText();

        RefreshTokenRequest logoutReq = RefreshTokenRequest.builder().refreshToken(rawRefreshToken).build();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully"));

        // Verify token is revoked in DB
        String tokenHash = sha256(rawRefreshToken);
        RefreshToken token = refreshTokenRepository.findByTokenHash(tokenHash).orElseThrow();
        assertTrue(token.isRevoked(), "Refresh token should be revoked after logout");

        // Attempting to refresh with the revoked token returns 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Refresh token has been revoked"));
    }

    @Test
    @DisplayName("GET /api/v1/users/me returns authenticated user details; unauthenticated or invalid returns 401")
    void testUsersMeEndpoint() throws Exception {
        // Unauthenticated request -> 401
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        // Invalid JWT token -> 401
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Authenticated request with user
        String email = "helen" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .displayName("Helen Troy")
                .build();

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String accessToken = regNode.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email.toLowerCase()))
                .andExpect(jsonPath("$.displayName").value("Helen Troy"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("USER role hitting ADMIN-only endpoints (PATCH & DELETE /api/v1/products/{id}) returns 403 Forbidden")
    void testUserRoleForbiddenOnAdminEndpoints() throws Exception {
        var userJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));

        // PATCH /api/v1/products/{id} -> 403 Forbidden
        mockMvc.perform(patch("/api/v1/products/9999")
                        .with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\": \"New Name\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied: insufficient permissions"));

        // DELETE /api/v1/products/{id} -> 403 Forbidden
        mockMvc.perform(delete("/api/v1/products/9999")
                        .with(userJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied: insufficient permissions"));

        // ADMIN role hitting the endpoint passes authorization (returns 404 because product 9999 doesn't exist)
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        mockMvc.perform(delete("/api/v1/products/9999")
                        .with(adminJwt))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Per-account failed login throttle: 5 failures within 15 mins returns 429 with RATE_LIMITED and Retry-After")
    void testPerAccountFailedLoginThrottle() throws Exception {
        String email = "throttle" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest wrongPass = LoginRequest.builder()
                .email(email)
                .password("WrongPassword999")
                .build();

        // 5 consecutive failed login attempts return 401
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(wrongPass)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }

        // 6th attempt is throttled and returns 429
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value("Too many failed login attempts. Please try again later."))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/login"));
    }

    @Test
    @DisplayName("Per-account login throttle protects non-existent emails without revealing account existence")
    void testFailedLoginThrottleNonExistentEmail() throws Exception {
        String nonExistentEmail = "ghost" + System.currentTimeMillis() + "@example.com";
        LoginRequest req = LoginRequest.builder()
                .email(nonExistentEmail)
                .password("SomePassword123")
                .build();

        // 5 attempts return 401
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt returns 429 identically
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("Refresh token reuse detection: presenting revoked token revokes ALL refresh tokens of that user")
    void testRefreshTokenReuseDetectionRevokesAllUserTokens() throws Exception {
        String email = "reuse" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .build();

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String tokenA = regNode.get("refreshToken").asText();

        // Login a second time to create token B (active session)
        LoginRequest loginReq = LoginRequest.builder().email(email).password("Password123").build();
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();
        String tokenB = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("refreshToken").asText();

        // Refresh token A -> rotates to token A2; token A is now revoked
        RefreshTokenRequest refreshReqA = RefreshTokenRequest.builder().refreshToken(tokenA).build();
        MvcResult rotateResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReqA)))
                .andExpect(status().isOk())
                .andReturn();
        String tokenA2 = objectMapper.readTree(rotateResult.getResponse().getContentAsString()).get("refreshToken").asText();

        // Now present revoked token A AGAIN (reuse attack simulation)
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReqA)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Refresh token has been revoked"));

        // Reuse detection must have revoked ALL tokens for that user (both token B and token A2)
        RefreshTokenRequest refreshReqB = RefreshTokenRequest.builder().refreshToken(tokenB).build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReqB)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Refresh token has been revoked"));

        RefreshTokenRequest refreshReqA2 = RefreshTokenRequest.builder().refreshToken(tokenA2).build();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReqA2)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Refresh token has been revoked"));
    }

    @Test
    @DisplayName("RefreshTokenRepository scheduled cleanup deletes expired (>1d) or revoked (>7d) tokens")
    void testRefreshTokenScheduledCleanupRepository() throws Exception {
        String email = "cleanup" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("Password123")
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();

        // 1. Expired 2 days ago -> should be deleted
        RefreshToken expiredToken = RefreshToken.builder()
                .user(user)
                .tokenHash(sha256("expired-token-" + System.currentTimeMillis()))
                .expiresAt(LocalDateTime.now().minusDays(2))
                .revoked(false)
                .build();
        refreshTokenRepository.save(expiredToken);

        // 2. Revoked with createdAt 8 days ago -> should be deleted
        RefreshToken revokedOldToken = RefreshToken.builder()
                .user(user)
                .tokenHash(sha256("revoked-old-token-" + System.currentTimeMillis()))
                .expiresAt(LocalDateTime.now().plusDays(5))
                .revoked(true)
                .build();
        refreshTokenRepository.save(revokedOldToken);
        jdbcTemplate.update("UPDATE refresh_tokens SET created_at = ? WHERE token_hash = ?",
                LocalDateTime.now().minusDays(8), revokedOldToken.getTokenHash());

        // 3. Revoked with createdAt 2 days ago -> should NOT be deleted (< 7 days)
        RefreshToken revokedRecentToken = RefreshToken.builder()
                .user(user)
                .tokenHash(sha256("revoked-recent-token-" + System.currentTimeMillis()))
                .expiresAt(LocalDateTime.now().plusDays(5))
                .revoked(true)
                .build();
        refreshTokenRepository.save(revokedRecentToken);
        jdbcTemplate.update("UPDATE refresh_tokens SET created_at = ? WHERE token_hash = ?",
                LocalDateTime.now().minusDays(2), revokedRecentToken.getTokenHash());

        LocalDateTime expiredThreshold = LocalDateTime.now().minusDays(1);
        LocalDateTime revokedThreshold = LocalDateTime.now().minusDays(7);

        int deleted = refreshTokenRepository.deleteExpiredOrRevokedBefore(expiredThreshold, revokedThreshold);
        assertTrue(deleted >= 2, "At least 2 tokens should be cleaned up");

        assertTrue(refreshTokenRepository.findByTokenHash(expiredToken.getTokenHash()).isEmpty());
        assertTrue(refreshTokenRepository.findByTokenHash(revokedOldToken.getTokenHash()).isEmpty());
        assertTrue(refreshTokenRepository.findByTokenHash(revokedRecentToken.getTokenHash()).isPresent());
    }

    @Test
    @DisplayName("JWT validation: tokens with wrong issuer or wrong/missing audience are rejected with 401")
    void testJwtIssuerAndAudienceValidation() throws Exception {
        Instant now = Instant.now();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        // 1. Wrong issuer ("untrusted-issuer")
        JwtClaimsSet wrongIssuerClaims = JwtClaimsSet.builder()
                .issuer("untrusted-issuer")
                .audience(List.of("truelabel-api"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .subject("1")
                .build();
        String wrongIssuerToken = jwtEncoder.encode(JwtEncoderParameters.from(header, wrongIssuerClaims)).getTokenValue();

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());

        // 2. Wrong audience ("other-api")
        JwtClaimsSet wrongAudienceClaims = JwtClaimsSet.builder()
                .issuer("truelabel-ai")
                .audience(List.of("other-api"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .subject("1")
                .build();
        String wrongAudienceToken = jwtEncoder.encode(JwtEncoderParameters.from(header, wrongAudienceClaims)).getTokenValue();

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + wrongAudienceToken))
                .andExpect(status().isUnauthorized());

        // 3. Missing audience
        JwtClaimsSet noAudienceClaims = JwtClaimsSet.builder()
                .issuer("truelabel-ai")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .subject("1")
                .build();
        String noAudienceToken = jwtEncoder.encode(JwtEncoderParameters.from(header, noAudienceClaims)).getTokenValue();

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + noAudienceToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Password policy: rejects passwords > 72 bytes, common passwords, and password matching email")
    void testPasswordPolicyValidation() throws Exception {
        String email = "policy" + System.currentTimeMillis() + "@example.com";

        // 1. Password exceeding 72 bytes
        String tooLongPassword = "A1" + "a".repeat(72); // 74 chars
        RegisterRequest reqTooLong = RegisterRequest.builder()
                .email(email)
                .password(tooLongPassword)
                .build();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqTooLong)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        // 2. Common password from top list (e.g. "password1", "welcome1", "admin123")
        RegisterRequest reqCommon = RegisterRequest.builder()
                .email(email)
                .password("password1")
                .build();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqCommon)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        // 3. Password matching email or email username
        RegisterRequest reqEmailMatch = RegisterRequest.builder()
                .email("testuser1@example.com")
                .password("testuser1@example.com")
                .build();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqEmailMatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    @DisplayName("JWT Token Version (tv): rejects token on tv mismatch or token version increment")
    void testTokenVersionValidationAndRevocation() throws Exception {
        String email = "tvuser" + System.currentTimeMillis() + "@example.com";
        RegisterRequest register = RegisterRequest.builder()
                .email(email)
                .password("SecurePass123!")
                .build();

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String accessToken = regNode.get("accessToken").asText();

        // Initial token works
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // Increment token version in DB (simulating password change, role change, or account disable)
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        jdbcTemplate.update("UPDATE users SET token_version = token_version + 1 WHERE id = ?", user.getId());
        tokenVersionValidator.invalidate(user.getId());

        // Once token version is incremented, old token must be rejected with 401
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Logging: registration and login do not log raw email or tokens")
    void testNoRawEmailOrTokenInLogs() throws Exception {
        ch.qos.logback.classic.Logger rootLogger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> listAppender = new ch.qos.logback.core.read.ListAppender<>();
        listAppender.start();
        rootLogger.addAppender(listAppender);

        String secretEmail = "secret_agent_" + System.currentTimeMillis() + "@example.com";
        String password = "SecretPass123!";

        try {
            MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(RegisterRequest.builder()
                                    .email(secretEmail)
                                    .password(password)
                                    .build())))
                    .andExpect(status().isCreated())
                    .andReturn();

            JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
            String refreshToken = regNode.get("refreshToken").asText();

            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                    .email(secretEmail)
                                    .password(password)
                                    .build())))
                    .andExpect(status().isOk());

            // Check captured logs
            for (ch.qos.logback.classic.spi.ILoggingEvent event : listAppender.list) {
                String formatted = event.getFormattedMessage();
                assertTrue(!formatted.contains(secretEmail), "Log message must not contain raw email: " + formatted);
                assertTrue(!formatted.contains(refreshToken), "Log message must not contain raw token: " + formatted);
            }
        } finally {
            rootLogger.detachAppender(listAppender);
        }
    }

    private String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
