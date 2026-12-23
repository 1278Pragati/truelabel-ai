package com.truelabelai.truelabel_ai.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class RateLimitConfig {

    @Bean
    public RateLimitProperties rateLimitProperties() {
        return new RateLimitProperties();
    }

    @Bean
    public RateLimitTierResolver rateLimitTierResolver() {
        return new RateLimitTierResolver();
    }

    @Bean
    public RateLimiter rateLimiter(RateLimitProperties properties) {
        log.warn("Rate limiting and per-account login throttling use in-memory Caffeine caches (single-instance only; state is not shared across multiple replicas and resets on restart). Configure a Redis-backed implementation for multi-instance deployments.");
        return new CaffeineRateLimiter(properties);
    }

    @Bean
    public RateLimitingFilter rateLimitingFilter(
            RateLimiter rateLimiter,
            RateLimitTierResolver tierResolver,
            RateLimitProperties properties,
            ObjectMapper objectMapper) {
        return new RateLimitingFilter(rateLimiter, tierResolver, properties, objectMapper);
    }

    /**
     * Disables automatic servlet container registration for RateLimitingFilter
     * so that it executes exclusively within the Spring Security filter chain
     * after authentication has occurred.
     */
    @Bean
    public FilterRegistrationBean<RateLimitingFilter> rateLimitingFilterRegistration(RateLimitingFilter filter) {
        FilterRegistrationBean<RateLimitingFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
