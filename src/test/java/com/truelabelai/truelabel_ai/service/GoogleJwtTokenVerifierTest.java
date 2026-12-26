package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.service.impl.GoogleJwtTokenVerifier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleJwtTokenVerifierTest {

    private static final String CLIENT_ID = "123456-test.apps.googleusercontent.com";

    private Jwt buildJwt(Map<String, Object> claims) {
        Instant now = Instant.now();
        return new Jwt(
                "mock-id-token",
                now,
                now.plusSeconds(3600),
                Map.of("alg", "RS256"),
                claims
        );
    }

    @Test
    @DisplayName("isEnabled is false when client ID is blank")
    void testDisabledWhenBlankClientId() {
        GoogleJwtTokenVerifier verifier = new GoogleJwtTokenVerifier("   ", mock(JwtDecoder.class));
        assertFalse(verifier.isEnabled());
        assertNull(verifier.getClientId());
        assertThrows(ValidationFailedException.class, () -> verifier.verify("some-token"));
    }

    @Test
    @DisplayName("verify returns GoogleUserInfo for valid verified token")
    void testVerifyValidToken() {
        JwtDecoder decoder = mock(JwtDecoder.class);
        Jwt jwt = buildJwt(Map.of(
                "sub", "google-sub-123",
                "email", "Alice@Example.com",
                "email_verified", true,
                "name", "  Alice Reader  ",
                "iss", "https://accounts.google.com",
                "aud", List.of(CLIENT_ID)
        ));
        when(decoder.decode("valid-token")).thenReturn(jwt);

        GoogleJwtTokenVerifier verifier = new GoogleJwtTokenVerifier(CLIENT_ID, decoder);
        GoogleTokenVerifier.GoogleUserInfo info = verifier.verify("valid-token");

        assertEquals("google-sub-123", info.sub());
        assertEquals("alice@example.com", info.email());
        assertTrue(info.emailVerified());
        assertEquals("Alice Reader", info.displayName());
    }

    @Test
    @DisplayName("verify truncates display name longer than 100 chars")
    void testVerifyTruncatesLongName() {
        JwtDecoder decoder = mock(JwtDecoder.class);
        String longName = "A".repeat(150);
        Jwt jwt = buildJwt(Map.of(
                "sub", "sub-1",
                "email", "long@example.com",
                "email_verified", true,
                "name", longName
        ));
        when(decoder.decode("token")).thenReturn(jwt);

        GoogleJwtTokenVerifier verifier = new GoogleJwtTokenVerifier(CLIENT_ID, decoder);
        assertEquals(100, verifier.verify("token").displayName().length());
    }

    @Test
    @DisplayName("verify rejects token when email_verified is false")
    void testRejectsUnverifiedEmail() {
        JwtDecoder decoder = mock(JwtDecoder.class);
        Jwt jwt = buildJwt(Map.of(
                "sub", "sub-1",
                "email", "unverified@example.com",
                "email_verified", false
        ));
        when(decoder.decode("token")).thenReturn(jwt);

        GoogleJwtTokenVerifier verifier = new GoogleJwtTokenVerifier(CLIENT_ID, decoder);
        assertThrows(UnauthorizedException.class, () -> verifier.verify("token"));
    }

    @Test
    @DisplayName("verify rejects token when decoder throws JwtException")
    void testRejectsInvalidSignatureOrExpired() {
        JwtDecoder decoder = mock(JwtDecoder.class);
        when(decoder.decode("bad-token")).thenThrow(new BadJwtException("Invalid signature"));

        GoogleJwtTokenVerifier verifier = new GoogleJwtTokenVerifier(CLIENT_ID, decoder);
        assertThrows(UnauthorizedException.class, () -> verifier.verify("bad-token"));
    }

    @Test
    @DisplayName("buildValidator accepts both Google issuer forms and rejects wrong issuer/audience")
    void testBuildValidator() {
        var validator = GoogleJwtTokenVerifier.buildValidator(CLIENT_ID);

        Jwt validHttpsIss = buildJwt(Map.of("iss", "https://accounts.google.com", "aud", List.of(CLIENT_ID)));
        assertFalse(validator.validate(validHttpsIss).hasErrors());

        Jwt validBareIss = buildJwt(Map.of("iss", "accounts.google.com", "aud", List.of(CLIENT_ID)));
        assertFalse(validator.validate(validBareIss).hasErrors());

        Jwt badIss = buildJwt(Map.of("iss", "https://evil.example.com", "aud", List.of(CLIENT_ID)));
        assertTrue(validator.validate(badIss).hasErrors());

        Jwt badAud = buildJwt(Map.of("iss", "https://accounts.google.com", "aud", List.of("other-client")));
        assertTrue(validator.validate(badAud).hasErrors());
    }
}
