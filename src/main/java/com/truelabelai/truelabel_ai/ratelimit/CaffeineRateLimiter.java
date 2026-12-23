package com.truelabelai.truelabel_ai.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;

import java.time.Duration;

@RequiredArgsConstructor
public class CaffeineRateLimiter implements RateLimiter {

    private final RateLimitProperties properties;

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(25))
            .maximumSize(100_000)
            .build();

    @Override
    public RateLimitResult tryAcquire(String key, RateLimitTier tier) {
        String cacheKey = tier.name() + ":" + key;
        Bucket bucket = buckets.get(cacheKey, k -> createBucketForTier(tier));
        return bucket.tryConsume();
    }

    @Override
    public RateLimitResult tryAcquire(String key, int limit, Duration window) {
        if (!properties.isEnabled()) {
            return RateLimitResult.allowed(1);
        }
        String cacheKey = "CUSTOM:" + key;
        Bucket bucket = buckets.get(cacheKey, k -> new TokenBucket(limit, window));
        return bucket.tryConsume();
    }

    private Bucket createBucketForTier(RateLimitTier tier) {
        return switch (tier) {
            case EXPENSIVE -> new DualTokenBucket(
                    properties.getExpensiveLimitPerMinute(), Duration.ofMinutes(1),
                    properties.getExpensiveLimitPerDay(), Duration.ofDays(1)
            );
            case AUTH -> new TokenBucket(
                    properties.getAuthLimitPerMinute(), Duration.ofMinutes(1)
            );
            case DEFAULT -> new TokenBucket(
                    properties.getDefaultLimitPerMinute(), Duration.ofMinutes(1)
            );
        };
    }

    public void clear() {
        buckets.invalidateAll();
    }
}
