package com.truelabelai.truelabel_ai.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RequiredArgsConstructor
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final RateLimitTierResolver tierResolver;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // Skip rate limiting if disabled globally or if request is CORS preflight
        if (!properties.isEnabled() || CorsUtils.isPreFlightRequest(request) || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitTier tier = tierResolver.resolveTier(request);
        if (tier == null) {
            // Bypass tier (actuator, swagger, etc.)
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = extractClientIp(request);
        String key;

        if (tier == RateLimitTier.AUTH) {
            // AUTH endpoints are strictly rate limited per IP
            key = "ip:" + clientIp;
        } else {
            // EXPENSIVE and DEFAULT tiers prefer authenticated user ID, falling back to IP
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String userId = extractUserId(authentication);
            if (userId != null) {
                key = "user:" + userId;
            } else {
                key = "ip:" + clientIp;
            }
        }

        RateLimitResult result = rateLimiter.tryAcquire(key, tier);

        if (result.allowed()) {
            response.setHeader("X-RateLimit-Remaining", String.valueOf(result.remainingTokens()));
            filterChain.doFilter(request, response);
        } else {
            log.warn("Rate limit exceeded for key='{}', tier='{}', path='{}'", key, tier, request.getRequestURI());
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(result.retryAfterSeconds()));
            response.setHeader("X-RateLimit-Remaining", "0");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            Map<String, Object> error = new HashMap<>();
            error.put("timestamp", LocalDateTime.now());
            error.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
            error.put("error", HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase());
            error.put("message", "Rate limit exceeded. Please try again later.");
            error.put("errorCode", "RATE_LIMITED");
            error.put("path", request.getRequestURI());

            objectMapper.writeValue(response.getOutputStream(), error);
        }
    }

    private static final java.util.regex.Pattern IPV4_PATTERN =
            java.util.regex.Pattern.compile("^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.){3}(25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)$");

    private static final java.util.regex.Pattern IPV6_PATTERN =
            java.util.regex.Pattern.compile("^[0-9a-fA-F:]+$");

    private String extractClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        String fallback = (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "unknown";

        if (properties.isTrustProxy()) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] parts = xff.split(",");
                int hops = properties.getTrustedProxyHops();
                if (hops > 0 && parts.length >= hops) {
                    int targetIndex = parts.length - hops;
                    String candidateIp = parts[targetIndex].trim();
                    if (!candidateIp.isBlank() && isValidIp(candidateIp)) {
                        return candidateIp;
                    }
                }
            }
        }
        return fallback;
    }

    private boolean isValidIp(String ip) {
        if (ip == null || ip.isBlank() || ip.length() > 45) {
            return false;
        }
        if (IPV4_PATTERN.matcher(ip).matches()) {
            return true;
        }
        if (ip.contains(":") && IPV6_PATTERN.matcher(ip).matches()) {
            try {
                java.net.InetAddress addr = java.net.InetAddress.getByName(ip);
                return addr instanceof java.net.Inet6Address;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    private String extractUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        String name = authentication.getName();
        if (name != null && !name.equalsIgnoreCase("anonymousUser") && !name.isBlank()) {
            return name;
        }
        return null;
    }
}
