package com.truelabelai.truelabel_ai.ratelimit;

import java.time.Duration;

/**
 * Thread-safe in-memory token bucket implementation.
 */
public class TokenBucket implements Bucket {

    private final long capacity;
    private final double refillTokensPerNano;
    private double tokens;
    private long lastRefillNanos;

    public TokenBucket(long capacity, Duration refillPeriod) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Bucket capacity must be positive");
        }
        if (refillPeriod == null || refillPeriod.isZero() || refillPeriod.isNegative()) {
            throw new IllegalArgumentException("Bucket refill period must be positive");
        }
        this.capacity = capacity;
        this.tokens = capacity;
        this.refillTokensPerNano = (double) capacity / (double) refillPeriod.toNanos();
        this.lastRefillNanos = System.nanoTime();
    }

    @Override
    public synchronized RateLimitResult tryConsume() {
        refill();
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return RateLimitResult.allowed((long) Math.floor(tokens));
        } else {
            return RateLimitResult.denied(computeRetryAfterSeconds());
        }
    }

    public synchronized boolean hasAvailableToken() {
        refill();
        return tokens >= 1.0;
    }

    public synchronized long consumeAndGetRemaining() {
        tokens -= 1.0;
        return (long) Math.floor(tokens);
    }

    public synchronized long getRetryAfterSeconds() {
        refill();
        if (tokens >= 1.0) {
            return 0L;
        }
        return computeRetryAfterSeconds();
    }

    private void refill() {
        long now = System.nanoTime();
        long elapsed = now - lastRefillNanos;
        if (elapsed > 0) {
            tokens = Math.min((double) capacity, tokens + (elapsed * refillTokensPerNano));
            lastRefillNanos = now;
        }
    }

    private long computeRetryAfterSeconds() {
        double deficit = 1.0 - tokens;
        long nanosNeeded = (long) Math.ceil(deficit / refillTokensPerNano);
        return Math.max(1L, (long) Math.ceil(nanosNeeded / 1_000_000_000.0));
    }
}
