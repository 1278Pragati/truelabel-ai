package com.truelabelai.truelabel_ai.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class TokenBucketTest {

    @Test
    @DisplayName("Should consume tokens until bucket is exhausted and then deny with retry-after")
    void testTokenConsumptionAndExhaustion() {
        TokenBucket bucket = new TokenBucket(3, Duration.ofMinutes(1));

        RateLimitResult r1 = bucket.tryConsume();
        assertTrue(r1.allowed());
        assertEquals(2, r1.remainingTokens());

        RateLimitResult r2 = bucket.tryConsume();
        assertTrue(r2.allowed());
        assertEquals(1, r2.remainingTokens());

        RateLimitResult r3 = bucket.tryConsume();
        assertTrue(r3.allowed());
        assertEquals(0, r3.remainingTokens());

        // 4th consumption must fail
        RateLimitResult r4 = bucket.tryConsume();
        assertFalse(r4.allowed());
        assertEquals(0, r4.remainingTokens());
        assertTrue(r4.retryAfterSeconds() >= 1);
    }

    @Test
    @DisplayName("DualTokenBucket should deny when either minute or daily bucket is exhausted")
    void testDualTokenBucketEnforcesBothLimits() {
        // Minute limit: 2, Day limit: 5
        DualTokenBucket bucket = new DualTokenBucket(2, Duration.ofMinutes(1), 5, Duration.ofDays(1));

        RateLimitResult r1 = bucket.tryConsume();
        assertTrue(r1.allowed());
        assertEquals(1, r1.remainingTokens()); // min(1, 4)

        RateLimitResult r2 = bucket.tryConsume();
        assertTrue(r2.allowed());
        assertEquals(0, r2.remainingTokens()); // min(0, 3)

        // 3rd attempt exceeds minute capacity (2) even though daily capacity (5) remains
        RateLimitResult r3 = bucket.tryConsume();
        assertFalse(r3.allowed());
        assertTrue(r3.retryAfterSeconds() >= 1);
    }
}
