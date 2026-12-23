package com.truelabelai.truelabel_ai.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class TokenVersionValidator implements OAuth2TokenValidator<Jwt> {

    private final UserRepository userRepository;

    public record UserTokenState(int tokenVersion, boolean enabled) {}

    private final Cache<Long, UserTokenState> tokenStateCache = Caffeine.newBuilder()
            .expireAfterWrite(30, TimeUnit.SECONDS)
            .maximumSize(50_000)
            .build();

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Missing subject in token", null));
        }

        Long userId;
        try {
            userId = Long.parseLong(sub);
        } catch (NumberFormatException e) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid user subject in token", null));
        }

        Object tvObj = jwt.getClaim("tv");
        if (tvObj == null) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Missing token version (tv) claim", null));
        }

        int tokenVersion;
        if (tvObj instanceof Number num) {
            tokenVersion = num.intValue();
        } else {
            try {
                tokenVersion = Integer.parseInt(tvObj.toString());
            } catch (NumberFormatException e) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid token version format", null));
            }
        }

        UserTokenState state = tokenStateCache.get(userId, id -> userRepository.findById(id)
                .map(user -> new UserTokenState(
                        user.getTokenVersion() != null ? user.getTokenVersion() : 0,
                        user.getEnabled() == null || user.getEnabled()
                ))
                .orElse(null));

        if (state == null) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "User not found", null));
        }

        if (!state.enabled()) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "User account is disabled", null));
        }

        if (tokenVersion != state.tokenVersion()) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token version mismatch (token has been revoked)", null));
        }

        return OAuth2TokenValidatorResult.success();
    }

    public void invalidate(Long userId) {
        if (userId != null) {
            tokenStateCache.invalidate(userId);
        }
    }

    public void clearCache() {
        tokenStateCache.invalidateAll();
    }
}
