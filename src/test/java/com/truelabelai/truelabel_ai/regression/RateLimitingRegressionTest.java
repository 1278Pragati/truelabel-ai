package com.truelabelai.truelabel_ai.regression;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.RateLimitExceededException;
import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.ratelimit.CaffeineRateLimiter;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitProperties;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitResult;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitTier;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitTierResolver;
import com.truelabelai.truelabel_ai.ratelimit.RateLimiter;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitingFilter;
import com.truelabelai.truelabel_ai.repository.RefreshTokenRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.service.impl.AuthServiceImpl;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RateLimitingRegressionTest {

    private RateLimitProperties properties;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        properties = new RateLimitProperties();
        properties.setEnabled(true);
        // Expensive: 5 requests per minute
        properties.setExpensiveLimitPerMinute(5);
        properties.setExpensiveLimitPerDay(100);

        // Auth: 10 requests per minute
        properties.setAuthLimitPerMinute(10);

        // Default: 60 requests per minute
        properties.setDefaultLimitPerMinute(60);

        objectMapper = new ObjectMapper().findAndRegisterModules();
    }

    // -------------------------------------------------------------
    // 1. Expensive Tier Limit Exhaustion
    // -------------------------------------------------------------

    @Test
    @DisplayName("Expensive tier allows 5 requests then blocks 6th with 429 and Retry-After")
    void testExpensiveTierRateLimiting() throws Exception {
        CaffeineRateLimiter limiter = new CaffeineRateLimiter(properties);
        RateLimitTierResolver resolver = mock(RateLimitTierResolver.class);
        when(resolver.resolveTier(any())).thenReturn(RateLimitTier.EXPENSIVE);

        RateLimitingFilter filter = new RateLimitingFilter(limiter, resolver, properties, objectMapper);
        FilterChain chain = mock(FilterChain.class);

        // 5 successful requests for client IP 192.168.1.50
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/products/url");
            request.setRemoteAddr("192.168.1.50");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo(String.valueOf(4 - i));
        }

        // 6th request is throttled
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/products/url");
        request.setRemoteAddr("192.168.1.50");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isNotNull();
        assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
        assertThat(response.getContentAsString()).contains("RATE_LIMITED");

        // Verify chain was only invoked 5 times, NOT on 6th request
        verify(chain, times(5)).doFilter(any(), any());
    }

    // -------------------------------------------------------------
    // 2. Auth Tier Limit Exhaustion
    // -------------------------------------------------------------

    @Test
    @DisplayName("Auth tier allows 10 requests per IP then blocks with 429")
    void testAuthTierRateLimiting() throws Exception {
        CaffeineRateLimiter limiter = new CaffeineRateLimiter(properties);
        RateLimitTierResolver resolver = mock(RateLimitTierResolver.class);
        when(resolver.resolveTier(any())).thenReturn(RateLimitTier.AUTH);

        RateLimitingFilter filter = new RateLimitingFilter(limiter, resolver, properties, objectMapper);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.setRemoteAddr("10.20.30.40");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(200);
        }

        // 11th request blocked
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.20.30.40");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);
        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(10)).doFilter(any(), any());
    }

    // -------------------------------------------------------------
    // 3. Login-Per-Account Throttle (5 failed attempts -> lockout)
    // -------------------------------------------------------------

    @Test
    @DisplayName("Per-account login throttle triggers lockout after 5 consecutive failed attempts")
    void testLoginPerAccountThrottle() {
        UserRepository userRepository = mock(UserRepository.class);
        RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

        User user = User.builder()
                .id(1L)
                .email("victim@example.com")
                .passwordHash("$2a$12$hashedPassword")
                .role(Role.USER)
                .enabled(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("victim@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("WrongPassword", "$2a$12$hashedPassword")).thenReturn(false);
        when(passwordEncoder.matches("CorrectPassword", "$2a$12$hashedPassword")).thenReturn(true);

        AuthServiceImpl authService = new AuthServiceImpl(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                null,
                null,
                null,
                null,
                null
        );

        LoginRequest badReq = new LoginRequest("victim@example.com", "WrongPassword");

        // 5 failed login attempts
        for (int i = 1; i <= 5; i++) {
            assertThatThrownBy(() -> authService.login(badReq))
                    .isInstanceOf(UnauthorizedException.class)
                    .hasMessage("Invalid email or password");
        }

        // 6th attempt (even with correct password) must be rejected with RateLimitExceededException
        LoginRequest goodReq = new LoginRequest("victim@example.com", "CorrectPassword");
        assertThatThrownBy(() -> authService.login(goodReq))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Too many failed login attempts");

        // Different account is unaffected by this account's lockout
        when(userRepository.findByEmailIgnoreCase("other@example.com")).thenReturn(Optional.empty());
        LoginRequest otherReq = new LoginRequest("other@example.com", "WrongPassword");
        assertThatThrownBy(() -> authService.login(otherReq))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }

    // -------------------------------------------------------------
    // 4. Forged X-Forwarded-For does not bypass rate limits
    // -------------------------------------------------------------

    @Test
    @DisplayName("Forged X-Forwarded-For does not bypass rate limiting when trustProxy is false")
    void testForgedXffDoesNotBypassWhenTrustProxyFalse() throws Exception {
        properties.setTrustProxy(false);
        CaffeineRateLimiter limiter = new CaffeineRateLimiter(properties);
        RateLimitTierResolver resolver = mock(RateLimitTierResolver.class);
        when(resolver.resolveTier(any())).thenReturn(RateLimitTier.AUTH);

        RateLimitingFilter filter = new RateLimitingFilter(limiter, resolver, properties, objectMapper);
        FilterChain chain = mock(FilterChain.class);

        // Attacker sends 10 requests rotating X-Forwarded-For to pretend to be different IPs
        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.setRemoteAddr("198.51.100.99"); // Actual socket IP
            request.addHeader("X-Forwarded-For", "1.2.3." + i); // Forged header
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(200);
        }

        // 11th request with yet another forged header is still blocked
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("198.51.100.99");
        request.addHeader("X-Forwarded-For", "9.9.9.9");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);
        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(10)).doFilter(any(), any());
    }

    @Test
    @DisplayName("Forged client IP prepended to X-Forwarded-For does not bypass when trustedProxyHops is 1")
    void testForgedPrependedXffDoesNotBypass() throws Exception {
        properties.setTrustProxy(true);
        properties.setTrustedProxyHops(1);

        CaffeineRateLimiter limiter = new CaffeineRateLimiter(properties);
        RateLimitTierResolver resolver = mock(RateLimitTierResolver.class);
        when(resolver.resolveTier(any())).thenReturn(RateLimitTier.AUTH);

        RateLimitingFilter filter = new RateLimitingFilter(limiter, resolver, properties, objectMapper);
        FilterChain chain = mock(FilterChain.class);

        // Attacker connects via reverse proxy; XFF contains "forged-ip, real-client-ip"
        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.setRemoteAddr("10.0.0.1"); // Reverse proxy internal IP
            request.addHeader("X-Forwarded-For", "spoofed-" + i + ".com, 203.0.113.55");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(200);
        }

        // 11th request with spoofed prefix is blocked based on 203.0.113.55
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "spoofed-another.com, 203.0.113.55");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);
        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(10)).doFilter(any(), any());
    }
}
