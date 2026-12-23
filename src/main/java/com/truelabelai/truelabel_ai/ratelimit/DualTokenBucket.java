package com.truelabelai.truelabel_ai.ratelimit;

import java.time.Duration;

/**
 * Composite token bucket enforcing both a short-term (e.g. per-minute)
 * and a long-term (e.g. per-day) limit simultaneously.
 */
public class DualTokenBucket implements Bucket {

    private final TokenBucket minuteBucket;
    private final TokenBucket dayBucket;

    public DualTokenBucket(long minuteCapacity, Duration minutePeriod, long dayCapacity, Duration dayPeriod) {
        this.minuteBucket = new TokenBucket(minuteCapacity, minutePeriod);
        this.dayBucket = new TokenBucket(dayCapacity, dayPeriod);
    }

    @Override
    public synchronized RateLimitResult tryConsume() {
        boolean minHas = minuteBucket.hasAvailableToken();
        boolean dayHas = dayBucket.hasAvailableToken();

        if (minHas && dayHas) {
            long minRemaining = minuteBucket.consumeAndGetRemaining();
            long dayRemaining = dayBucket.consumeAndGetRemaining();
            return RateLimitResult.allowed(Math.min(minRemaining, dayRemaining));
        } else {
            long minRetry = minuteBucket.getRetryAfterSeconds();
            long dayRetry = dayBucket.getRetryAfterSeconds();
            return RateLimitResult.denied(Math.max(minRetry, dayRetry));
        }
    }
}
