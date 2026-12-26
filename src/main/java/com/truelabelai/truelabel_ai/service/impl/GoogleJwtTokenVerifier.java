package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.service.GoogleTokenVerifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
public class GoogleJwtTokenVerifier implements GoogleTokenVerifier {

    private static final String DEFAULT_JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> VALID_ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");

    private final String clientId;
    private final String jwksUri;
    private volatile JwtDecoder jwtDecoder;

    @Autowired
    public GoogleJwtTokenVerifier(
            @Value("${google.oauth.client-id:}") String clientId,
            @Value("${google.oauth.jwks-uri:" + DEFAULT_JWKS_URI + "}") String jwksUri) {
        this.clientId = clientId != null ? clientId.trim() : "";
        this.jwksUri = (jwksUri != null && !jwksUri.isBlank()) ? jwksUri.trim() : DEFAULT_JWKS_URI;
    }

    /**
     * Package/test constructor allowing injection of a custom JwtDecoder without network calls.
     */
    public GoogleJwtTokenVerifier(String clientId, JwtDecoder jwtDecoder) {
        this.clientId = clientId != null ? clientId.trim() : "";
        this.jwksUri = DEFAULT_JWKS_URI;
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public boolean isEnabled() {
        return !clientId.isEmpty();
    }

    @Override
    public String getClientId() {
        return isEnabled() ? clientId : null;
    }

    @Override
    public GoogleUserInfo verify(String idToken) {
        if (!isEnabled()) {
            throw new ValidationFailedException("Google sign-in is not configured on this server.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new UnauthorizedException("Invalid Google ID token");
        }

        Jwt jwt;
        try {
            jwt = getOrCreateDecoder().decode(idToken.trim());
        } catch (JwtException ex) {
            log.warn("Rejected invalid Google ID token: {}", ex.getMessage());
            throw new UnauthorizedException("Invalid or expired Google ID token");
        }

        return extractAndValidateClaims(jwt);
    }

    public static OAuth2TokenValidator<Jwt> buildValidator(String expectedClientId) {
        OAuth2TokenValidator<Jwt> timestampValidator = new JwtTimestampValidator();
        OAuth2TokenValidator<Jwt> issuerValidator = jwt -> {
            String iss = jwt.getClaimAsString(JwtClaimNames.ISS);
            if (iss != null && VALID_ISSUERS.contains(iss)) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Invalid Google token issuer", null)
            );
        };
        OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD,
                aud -> aud != null && aud.contains(expectedClientId)
        );
        return new DelegatingOAuth2TokenValidator<>(timestampValidator, issuerValidator, audienceValidator);
    }

    private JwtDecoder getOrCreateDecoder() {
        JwtDecoder current = this.jwtDecoder;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (this.jwtDecoder == null) {
                NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(this.jwksUri).build();
                decoder.setJwtValidator(buildValidator(this.clientId));
                this.jwtDecoder = decoder;
            }
            return this.jwtDecoder;
        }
    }

    private GoogleUserInfo extractAndValidateClaims(Jwt jwt) {
        String sub = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        Boolean emailVerified = jwt.getClaim("email_verified");
        String name = jwt.getClaimAsString("name");

        if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
            throw new UnauthorizedException("Google ID token is missing required identity claims");
        }
        if (!Boolean.TRUE.equals(emailVerified)) {
            throw new UnauthorizedException("Google account email address is not verified");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String cleanName = (name != null && !name.isBlank()) ? name.trim() : null;
        if (cleanName != null && cleanName.length() > 100) {
            cleanName = cleanName.substring(0, 100);
        }

        return new GoogleUserInfo(sub.trim(), normalizedEmail, true, cleanName);
    }
}
