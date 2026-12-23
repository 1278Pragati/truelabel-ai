package com.truelabelai.truelabel_ai.ratelimit;

/**
 * Strategy interface for rate limiting incoming requests.
 * Implementations can be in-memory (e.g. Caffeine token bucket) or distributed (e.g. Redis).
 */
public interface RateLimiter {

    /**
     * Attempts to acquire a single token for the given client key and tier.
     *
     * @param key  unique rate limiting key (e.g. "user:123" or "ip:192.168.1.1")
     * @param tier the rate limiting tier
     * @return the result indicating whether the request is allowed, remaining tokens, and retry-after in seconds
     */
    RateLimitResult tryAcquire(String key, RateLimitTier tier);

    /**
     * Attempts to acquire a single token for a custom key, limit, and window duration.
     *
     * @param key    unique key for rate limiting
     * @param limit  bucket capacity
     * @param window refill duration window
     * @return the result indicating whether allowed
     */
    default RateLimitResult tryAcquire(String key, int limit, java.time.Duration window) {
        return tryAcquire(key, RateLimitTier.DEFAULT);
    }
}
