package com.truelabelai.truelabel_ai.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.AntPathMatcher;

public class RateLimitTierResolver {

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public RateLimitTier resolveTier(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        // Bypass paths (Actuator, Swagger UI, OpenAPI documentation)
        if (pathMatcher.match("/actuator/**", path) ||
                pathMatcher.match("/swagger-ui/**", path) ||
                pathMatcher.match("/swagger-ui.html", path) ||
                pathMatcher.match("/v3/api-docs/**", path)) {
            return null;
        }

        // AUTH tier: 10/min per IP
        if (pathMatcher.match("/api/v1/auth/**", path) || pathMatcher.match("/auth/**", path)) {
            return RateLimitTier.AUTH;
        }

        // EXPENSIVE tier: 10/min and 100/day per user (POST operations consuming OCR, external OFF, or Gemini AI, and GET alternatives)
        if ("POST".equalsIgnoreCase(method)) {
            if (pathMatcher.match("/api/v1/products/upload-image", path) || pathMatcher.match("/products/upload-image", path) ||
                    pathMatcher.match("/api/v1/products/*/label-images", path) || pathMatcher.match("/products/*/label-images", path) ||
                    pathMatcher.match("/api/v1/products/barcode/**", path) || pathMatcher.match("/products/barcode/**", path) ||
                    pathMatcher.match("/api/v1/products/*/report", path) || pathMatcher.match("/products/*/report", path) ||
                    pathMatcher.match("/api/v1/products/*/chat", path) || pathMatcher.match("/products/*/chat", path) ||
                    pathMatcher.match("/api/v1/products/url/**", path) || pathMatcher.match("/products/url/**", path) ||
                    pathMatcher.match("/api/v1/products/url", path) || pathMatcher.match("/products/url", path)) {
                return RateLimitTier.EXPENSIVE;
            }
        } else if ("GET".equalsIgnoreCase(method)) {
            if (pathMatcher.match("/api/v1/products/*/alternatives", path) || pathMatcher.match("/products/*/alternatives", path)) {
                return RateLimitTier.EXPENSIVE;
            }
        }

        // DEFAULT tier: 120/min per user
        return RateLimitTier.DEFAULT;
    }
}
