package com.truelabelai.truelabel_ai.service;

/**
 * Verifies Google Identity Services OpenID Connect ID tokens and extracts identity claims.
 */
public interface GoogleTokenVerifier {

    record GoogleUserInfo(String sub, String email, boolean emailVerified, String displayName) {}

    /**
     * Returns true when Google OAuth is configured with a non-blank client ID.
     */
    boolean isEnabled();

    /**
     * Returns the configured public Google OAuth Web Client ID, or null when disabled.
     */
    String getClientId();

    /**
     * Verifies the signature, issuer, audience, expiry, and email verification status of a Google ID token.
     */
    GoogleUserInfo verify(String idToken);
}
