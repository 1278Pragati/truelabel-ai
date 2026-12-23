package com.truelabelai.truelabel_ai.ratelimit;

public interface Bucket {
    RateLimitResult tryConsume();
}
