package com.truelabelai.truelabel_ai.controller;

import com.truelabelai.truelabel_ai.dto.request.ForgotPasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.GoogleLoginRequest;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.RefreshTokenRequest;
import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.dto.request.ResetPasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.VerifyEmailRequest;
import com.truelabelai.truelabel_ai.dto.response.AuthProvidersResponse;
import com.truelabelai.truelabel_ai.dto.response.AuthResponse;
import com.truelabelai.truelabel_ai.dto.response.ErrorResponse;
import com.truelabelai.truelabel_ai.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping({"/api/v1/auth", "/auth"})
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Endpoints for user registration, authentication, token rotation, and session logout")
public class AuthController {

    public static final String REFRESH_COOKIE_NAME = "truelabel_refresh_token";
    private static final Duration REFRESH_COOKIE_MAX_AGE = Duration.ofDays(7);

    private final AuthService authService;

    @Value("${app.auth.cookie-refresh:true}")
    private boolean cookieRefresh;

    @Value("${app.auth.cookie-secure:true}")
    private boolean cookieSecure;

    @Value("${app.auth.local-enabled:false}")
    private boolean localAuthEnabled;

    private void requireLocalAuthEnabled() {
        if (!localAuthEnabled) {
            throw new AccessDeniedException("Email and password authentication is disabled. Please sign in with Google.");
        }
    }

    private ResponseCookie createRefreshCookie(String token) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(REFRESH_COOKIE_MAX_AGE)
                .build();
    }

    private ResponseCookie createDeleteRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(0)
                .build();
    }

    @Operation(
            summary = "Register user account",
            description = "Creates a new user account with USER role and returns JWT access and refresh tokens."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User successfully registered",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation error on registration fields",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Email address already registered",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        requireLocalAuthEnabled();
        AuthResponse response = authService.register(request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.CREATED);
        if (cookieRefresh && response.getRefreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, createRefreshCookie(response.getRefreshToken()).toString());
        }
        return builder.body(response);
    }

    @Operation(
            summary = "Authenticate user",
            description = "Authenticates user credentials and returns a 15-minute access token and a 7-day refresh token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Successfully authenticated",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing or invalid request payload",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid email or password",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        requireLocalAuthEnabled();
        AuthResponse response = authService.login(request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (cookieRefresh && response.getRefreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, createRefreshCookie(response.getRefreshToken()).toString());
        }
        return builder.body(response);
    }

    @Operation(
            summary = "Get enabled authentication providers",
            description = "Returns public configuration indicating whether Google OAuth Sign-In is enabled and its public Web Client ID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authentication providers returned",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AuthProvidersResponse.class)))
    })
    @GetMapping("/providers")
    public ResponseEntity<AuthProvidersResponse> getProviders() {
        return ResponseEntity.ok(authService.getAuthProviders());
    }

    @Operation(
            summary = "Authenticate or register with Google OAuth",
            description = "Verifies a Google Identity Services ID token, links or creates the user account, and returns a 15-minute access token and 7-day refresh token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Successfully authenticated with Google",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing token or Google Sign-In not configured",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid, expired, or unverified Google ID token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "An unverified local account already exists with the same email",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/google")
    public ResponseEntity<AuthResponse> googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        AuthResponse response = authService.loginWithGoogle(request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (cookieRefresh && response.getRefreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, createRefreshCookie(response.getRefreshToken()).toString());
        }
        return builder.body(response);
    }

    @Operation(
            summary = "Rotate refresh token",
            description = "Validates the current refresh token, marks it revoked, and returns a new access token and rotated refresh token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tokens successfully rotated",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing or blank refresh token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Refresh token expired, revoked, or invalid",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest httpRequest) {
        String token = null;
        boolean fromCookie = false;

        if (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank()) {
            token = request.getRefreshToken().trim();
        } else if (httpRequest.getCookies() != null) {
            for (Cookie cookie : httpRequest.getCookies()) {
                if (REFRESH_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    token = cookie.getValue().trim();
                    fromCookie = true;
                    break;
                }
            }
        }

        if (fromCookie) {
            String xRequestedWith = httpRequest.getHeader("X-Requested-With");
            if (xRequestedWith == null || xRequestedWith.isBlank()) {
                throw new AccessDeniedException("CSRF protection: X-Requested-With header is required");
            }
        }

        if (token == null || token.isBlank()) {
            throw new ValidationFailedException("Refresh token is required");
        }

        AuthResponse response = authService.refresh(new RefreshTokenRequest(token));
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if ((cookieRefresh || fromCookie) && response.getRefreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, createRefreshCookie(response.getRefreshToken()).toString());
        }
        return builder.body(response);
    }

    @Operation(
            summary = "Revoke refresh token and log out",
            description = "Revokes the active refresh token, preventing further token renewals."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Successfully logged out"),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest httpRequest) {
        String token = null;
        boolean fromCookie = false;

        if (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank()) {
            token = request.getRefreshToken().trim();
        } else if (httpRequest.getCookies() != null) {
            for (Cookie cookie : httpRequest.getCookies()) {
                if (REFRESH_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    token = cookie.getValue().trim();
                    fromCookie = true;
                    break;
                }
            }
        }

        if (fromCookie) {
            String xRequestedWith = httpRequest.getHeader("X-Requested-With");
            if (xRequestedWith == null || xRequestedWith.isBlank()) {
                throw new AccessDeniedException("CSRF protection: X-Requested-With header is required");
            }
        }

        if (token != null && !token.isBlank()) {
            authService.logout(new RefreshTokenRequest(token));
        }

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (cookieRefresh || fromCookie) {
            builder.header(HttpHeaders.SET_COOKIE, createDeleteRefreshCookie().toString());
        }
        return builder.body(Map.of("message", "Logged out successfully"));
    }

    @Operation(
            summary = "Request password reset",
            description = "Triggers a single-use 30-minute password reset token dispatch. Always returns 202 Accepted regardless of whether the email exists to prevent enumeration."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Password reset request accepted"),
            @ApiResponse(responseCode = "400", description = "Invalid email format",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        requireLocalAuthEnabled();
        authService.forgotPassword(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(Map.of("message", "If your email is registered, you will receive a password reset link shortly."));
    }

    @Operation(
            summary = "Reset password using token",
            description = "Resets user password using a valid, single-use, 30-minute token. Enforces password complexity policy and revokes active sessions."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password successfully reset"),
            @ApiResponse(responseCode = "400", description = "Invalid/expired token or password violates complexity policy",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        requireLocalAuthEnabled();
        authService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", "Password has been successfully reset."));
    }

    @Operation(
            summary = "Verify email address",
            description = "Marks user email as verified using a single-use verification token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Email successfully verified"),
            @ApiResponse(responseCode = "400", description = "Invalid or expired verification token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, String>> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        authService.verifyEmail(request);
        return ResponseEntity.ok(Map.of("message", "Email verified successfully."));
    }

    @Operation(
            summary = "Resend email verification link",
            description = "Sends a fresh single-use email verification link to the authenticated user if not yet verified."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Verification email sent or email already verified"),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, String>> resendVerification() {
        boolean sent = authService.resendVerification();
        String message = sent ? "Verification email sent." : "Email is already verified.";
        return ResponseEntity.ok(Map.of("message", message));
    }
}
