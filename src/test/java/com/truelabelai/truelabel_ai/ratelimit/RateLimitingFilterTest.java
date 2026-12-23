package com.truelabelai.truelabel_ai.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RateLimitingFilterTest {

    private RateLimiter rateLimiter;
    private RateLimitTierResolver tierResolver;
    private RateLimitProperties properties;
    private ObjectMapper objectMapper;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        rateLimiter = mock(RateLimiter.class);
        tierResolver = mock(RateLimitTierResolver.class);
        properties = new RateLimitProperties();
        objectMapper = new ObjectMapper();
        filterChain = mock(FilterChain.class);

        when(tierResolver.resolveTier(any())).thenReturn(RateLimitTier.AUTH);
        when(rateLimiter.tryAcquire(any(), eq(RateLimitTier.AUTH)))
                .thenReturn(new RateLimitResult(true, 9, 0));
    }

    @Test
    @DisplayName("When trustProxy is false, extractClientIp ignores X-Forwarded-For and uses remoteAddr")
    void testTrustProxyFalseIgnoresXff() throws Exception {
        properties.setEnabled(true);
        properties.setTrustProxy(false);

        RateLimitingFilter filter = new RateLimitingFilter(rateLimiter, tierResolver, properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.195, 70.41.3.18");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimiter).tryAcquire("ip:10.0.0.1", RateLimitTier.AUTH);
    }

    @Test
    @DisplayName("When trustProxy is true and trustedProxyHops is 1, extracts rightmost XFF hop")
    void testTrustProxyTrueOneHop() throws Exception {
        properties.setEnabled(true);
        properties.setTrustProxy(true);
        properties.setTrustedProxyHops(1);

        RateLimitingFilter filter = new RateLimitingFilter(rateLimiter, tierResolver, properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "198.51.100.22, 203.0.113.195");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimiter).tryAcquire("ip:203.0.113.195", RateLimitTier.AUTH);
    }

    @Test
    @DisplayName("When trustProxy is true and trustedProxyHops is 2, extracts 2nd hop from right")
    void testTrustProxyTrueTwoHops() throws Exception {
        properties.setEnabled(true);
        properties.setTrustProxy(true);
        properties.setTrustedProxyHops(2);

        RateLimitingFilter filter = new RateLimitingFilter(rateLimiter, tierResolver, properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "198.51.100.22, 203.0.113.195, 10.0.0.2");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimiter).tryAcquire("ip:203.0.113.195", RateLimitTier.AUTH);
    }

    @Test
    @DisplayName("When X-Forwarded-For contains forged or malformed value, falls back to remoteAddr")
    void testMalformedXffFallsBackToRemoteAddr() throws Exception {
        properties.setEnabled(true);
        properties.setTrustProxy(true);
        properties.setTrustedProxyHops(1);

        RateLimitingFilter filter = new RateLimitingFilter(rateLimiter, tierResolver, properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("192.168.1.100");
        request.addHeader("X-Forwarded-For", "malicious_script<script>, not-an-ip");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimiter).tryAcquire("ip:192.168.1.100", RateLimitTier.AUTH);
    }

    @Test
    @DisplayName("When X-Forwarded-For has fewer hops than trustedProxyHops, falls back to remoteAddr")
    void testInsufficientHopsFallsBackToRemoteAddr() throws Exception {
        properties.setEnabled(true);
        properties.setTrustProxy(true);
        properties.setTrustedProxyHops(3);

        RateLimitingFilter filter = new RateLimitingFilter(rateLimiter, tierResolver, properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("192.168.1.100");
        request.addHeader("X-Forwarded-For", "203.0.113.195");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimiter).tryAcquire("ip:192.168.1.100", RateLimitTier.AUTH);
    }
}
