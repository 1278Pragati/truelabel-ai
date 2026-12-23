package com.truelabelai.truelabel_ai.ratelimit;

public record RateLimitResult(
        boolean allowed,
        long remainingTokens,
        long retryAfterSeconds
) {
    public static RateLimitResult allowed(long remainingTokens) {
        return new RateLimitResult(true, Math.max(0, remainingTokens), 0);
    }

    public static RateLimitResult denied(long retryAfterSeconds) {
        return new RateLimitResult(false, 0, Math.max(1, retryAfterSeconds));
    }
}
