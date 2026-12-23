package com.truelabelai.truelabel_ai.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitTierResolverTest {

    private final RateLimitTierResolver resolver = new RateLimitTierResolver();

    @Test
    @DisplayName("Should bypass Actuator, Swagger, and OpenAPI endpoints")
    void shouldBypassDocumentationAndActuatorEndpoints() {
        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/swagger-ui/index.html");
        MockHttpServletRequest req3 = new MockHttpServletRequest("GET", "/v3/api-docs");

        assertNull(resolver.resolveTier(req1));
        assertNull(resolver.resolveTier(req2));
        assertNull(resolver.resolveTier(req3));
    }

    @Test
    @DisplayName("Should resolve AUTH tier for auth endpoints")
    void shouldResolveAuthTier() {
        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/v1/auth/register");
        MockHttpServletRequest req3 = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");

        assertEquals(RateLimitTier.AUTH, resolver.resolveTier(req1));
        assertEquals(RateLimitTier.AUTH, resolver.resolveTier(req2));
        assertEquals(RateLimitTier.AUTH, resolver.resolveTier(req3));
    }

    @Test
    @DisplayName("Should resolve EXPENSIVE tier for image upload, barcode, report generation, url ingestion, and alternatives")
    void shouldResolveExpensiveTierForPostOnly() {
        MockHttpServletRequest reqUpload = new MockHttpServletRequest("POST", "/api/v1/products/upload-image");
        MockHttpServletRequest reqBarcode = new MockHttpServletRequest("POST", "/api/v1/products/barcode/12345678");
        MockHttpServletRequest reqReport = new MockHttpServletRequest("POST", "/api/v1/products/1/report");
        MockHttpServletRequest reqUrl = new MockHttpServletRequest("POST", "/api/v1/products/url");
        MockHttpServletRequest reqAlternatives = new MockHttpServletRequest("GET", "/api/v1/products/1/alternatives");

        assertEquals(RateLimitTier.EXPENSIVE, resolver.resolveTier(reqUpload));
        assertEquals(RateLimitTier.EXPENSIVE, resolver.resolveTier(reqBarcode));
        assertEquals(RateLimitTier.EXPENSIVE, resolver.resolveTier(reqReport));
        assertEquals(RateLimitTier.EXPENSIVE, resolver.resolveTier(reqUrl));
        assertEquals(RateLimitTier.EXPENSIVE, resolver.resolveTier(reqAlternatives));
    }

    @Test
    @DisplayName("Should resolve DEFAULT tier for GET report or catalog endpoints")
    void shouldResolveDefaultTierForNonExpensiveOperations() {
        MockHttpServletRequest reqGetProducts = new MockHttpServletRequest("GET", "/api/v1/products");
        MockHttpServletRequest reqGetReport = new MockHttpServletRequest("GET", "/api/v1/products/1/report");
        MockHttpServletRequest reqPatch = new MockHttpServletRequest("PATCH", "/api/v1/products/1");
        MockHttpServletRequest reqUsersMe = new MockHttpServletRequest("GET", "/api/v1/users/me");

        assertEquals(RateLimitTier.DEFAULT, resolver.resolveTier(reqGetProducts));
        assertEquals(RateLimitTier.DEFAULT, resolver.resolveTier(reqGetReport));
        assertEquals(RateLimitTier.DEFAULT, resolver.resolveTier(reqPatch));
        assertEquals(RateLimitTier.DEFAULT, resolver.resolveTier(reqUsersMe));
    }
}
