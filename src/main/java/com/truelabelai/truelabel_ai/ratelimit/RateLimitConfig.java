package com.truelabelai.truelabel_ai.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
