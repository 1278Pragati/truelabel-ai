package com.truelabelai.truelabel_ai.ratelimit;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;

@Getter
@Setter
public class RateLimitProperties {

    @Value("${app.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${app.rate-limit.trust-proxy:false}")
    private boolean trustProxy;

    @Value("${app.rate-limit.trusted-proxy-hops:1}")
    private int trustedProxyHops = 1;

    @Value("${app.rate-limit.expensive.limit-per-minute:10}")
    private int expensiveLimitPerMinute;

    @Value("${app.rate-limit.expensive.limit-per-day:100}")
    private int expensiveLimitPerDay;

    @Value("${app.rate-limit.auth.limit-per-minute:10}")
    private int authLimitPerMinute;

    @Value("${app.rate-limit.default.limit-per-minute:120}")
    private int defaultLimitPerMinute;
}
