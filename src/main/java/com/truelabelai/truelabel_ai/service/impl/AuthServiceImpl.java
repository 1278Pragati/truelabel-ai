package com.truelabelai.truelabel_ai.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.truelabelai.truelabel_ai.dto.request.GoogleLoginRequest;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.RefreshTokenRequest;
import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.dto.response.AuthProvidersResponse;
import com.truelabelai.truelabel_ai.dto.response.AuthResponse;
import com.truelabelai.truelabel_ai.entity.RefreshToken;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.ConflictException;
import com.truelabelai.truelabel_ai.exception.RateLimitExceededException;
import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.repository.EmailVerificationTokenRepository;
import com.truelabelai.truelabel_ai.repository.PasswordResetTokenRepository;
import com.truelabelai.truelabel_ai.repository.RefreshTokenRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.service.AuthService;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.GoogleTokenVerifier;
import com.truelabelai.truelabel_ai.service.MailSender;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final long ACCESS_TOKEN_EXPIRATION_MINUTES = 15;
    private static final long REFRESH_TOKEN_EXPIRATION_DAYS = 7;
    private static final int MAX_FAILED_LOGIN_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION_MINUTES = 15;
    private static final String DUMMY_BCRYPT_HASH = "$2a$10$wJtOQc1b7e6Hk9/6gL0hXe7A5YyJb9z0P1r0e3u5w4l1m9n8o7p6q";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final MailSender mailSender;
    private final com.truelabelai.truelabel_ai.config.TokenVersionValidator tokenVersionValidator;
    private final CurrentUserProvider currentUserProvider;
    private final GoogleTokenVerifier googleTokenVerifier;

    @Autowired
    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            MailSender mailSender,
            com.truelabelai.truelabel_ai.config.TokenVersionValidator tokenVersionValidator,
            @Autowired(required = false) CurrentUserProvider currentUserProvider,
            @Autowired(required = false) GoogleTokenVerifier googleTokenVerifier) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.mailSender = mailSender;
        this.tokenVersionValidator = tokenVersionValidator;
        this.currentUserProvider = currentUserProvider;
        this.googleTokenVerifier = googleTokenVerifier;
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            MailSender mailSender,
            com.truelabelai.truelabel_ai.config.TokenVersionValidator tokenVersionValidator,
            CurrentUserProvider currentUserProvider) {
        this(userRepository, refreshTokenRepository, passwordEncoder, jwtEncoder,
                passwordResetTokenRepository, emailVerificationTokenRepository,
                mailSender, tokenVersionValidator, currentUserProvider, null);
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            MailSender mailSender,
            com.truelabelai.truelabel_ai.config.TokenVersionValidator tokenVersionValidator) {
        this(userRepository, refreshTokenRepository, passwordEncoder, jwtEncoder,
                passwordResetTokenRepository, emailVerificationTokenRepository,
                mailSender, tokenVersionValidator, null, null);
    }

    private record FailureTracker(int attempts, Instant windowStart) {}

    private final Cache<String, FailureTracker> loginFailureCache = Caffeine.newBuilder()
            .expireAfterWrite(LOCKOUT_DURATION_MINUTES, TimeUnit.MINUTES)
            .maximumSize(50_000)
            .build();

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("User already exists with email: " + request.getEmail());
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .displayName(request.getDisplayName() != null ? request.getDisplayName().trim() : null)
                .role(Role.USER)
                .build();

        User savedUser = userRepository.save(user);
        log.info("Registered new user with id: {}", savedUser.getId());

        String rawVerificationToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();
        com.truelabelai.truelabel_ai.entity.EmailVerificationToken verificationToken = com.truelabelai.truelabel_ai.entity.EmailVerificationToken.builder()
                .user(savedUser)
                .tokenHash(hashToken(rawVerificationToken))
                .expiresAt(LocalDateTime.now().plusDays(1))
                .used(false)
                .build();
        emailVerificationTokenRepository.save(verificationToken);
        mailSender.sendVerificationEmail(savedUser.getEmail(), rawVerificationToken);

        String accessToken = generateAccessToken(savedUser);
        String rawRefreshToken = createAndSaveRefreshToken(savedUser);

        return buildAuthResponse(savedUser, accessToken, rawRefreshToken);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String rawEmail = request.getEmail() != null ? request.getEmail().trim() : "";
        String normalizedEmail = rawEmail.toLowerCase(Locale.ROOT);

        // Check per-account failed-login throttle (does not reveal whether email exists)
        FailureTracker tracker = loginFailureCache.getIfPresent(normalizedEmail);
        if (tracker != null && tracker.attempts() >= MAX_FAILED_LOGIN_ATTEMPTS) {
            long elapsedSeconds = Duration.between(tracker.windowStart(), Instant.now()).toSeconds();
            long retryAfter = Math.max(1, (LOCKOUT_DURATION_MINUTES * 60) - elapsedSeconds);
            log.warn("Login throttle active for account (attempts: {})", tracker.attempts());
            throw new RateLimitExceededException("Too many failed login attempts. Please try again later.", "RATE_LIMITED", (int) retryAfter);
        }

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);

        boolean passwordMatches = false;
        if (user != null && user.getPasswordHash() != null) {
            passwordMatches = passwordEncoder.matches(request.getPassword(), user.getPasswordHash());
        } else {
            // Constant-time path: always run BCrypt even when user is missing or OAuth-only
            passwordEncoder.matches(request.getPassword() != null ? request.getPassword() : "", DUMMY_BCRYPT_HASH);
        }

        if (user == null || !passwordMatches) {
            // Track failure per account in-memory
            loginFailureCache.asMap().compute(normalizedEmail, (k, v) -> {
                Instant now = Instant.now();
                if (v == null) {
                    return new FailureTracker(1, now);
                } else {
                    return new FailureTracker(v.attempts() + 1, v.windowStart());
                }
            });
            throw new UnauthorizedException("Invalid email or password");
        }

        // Reset failure counter on successful login
        loginFailureCache.invalidate(normalizedEmail);

        String accessToken = generateAccessToken(user);
        String rawRefreshToken = createAndSaveRefreshToken(user);

        return buildAuthResponse(user, accessToken, rawRefreshToken);
    }

    @Override
    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        if (googleTokenVerifier == null || !googleTokenVerifier.isEnabled()) {
            throw new com.truelabelai.truelabel_ai.exception.ValidationFailedException("Google sign-in is not configured on this server.");
        }

        GoogleTokenVerifier.GoogleUserInfo googleUser = googleTokenVerifier.verify(request.getIdToken());

        User user = userRepository.findByGoogleSub(googleUser.sub()).orElse(null);

        if (user == null) {
            User existingByEmail = userRepository.findByEmailIgnoreCase(googleUser.email()).orElse(null);
            if (existingByEmail != null) {
                if (existingByEmail.getGoogleSub() != null && !existingByEmail.getGoogleSub().equals(googleUser.sub())) {
                    throw new UnauthorizedException("This email is linked to a different Google account.");
                }
                if (!Boolean.TRUE.equals(existingByEmail.getEmailVerified())) {
                    throw new ConflictException(
                            "An unverified account already exists with this email. Please sign in with your password and verify your email first, or use Forgot password.");
                }
                existingByEmail.setGoogleSub(googleUser.sub());
                user = userRepository.save(existingByEmail);
                log.info("Linked Google account to existing verified user id: {}", user.getId());
            } else {
                User newUser = User.builder()
                        .email(googleUser.email())
                        .passwordHash(null)
                        .googleSub(googleUser.sub())
                        .authProvider("GOOGLE")
                        .displayName(googleUser.displayName())
                        .role(Role.USER)
                        .emailVerified(true)
                        .enabled(true)
                        .build();
                user = userRepository.save(newUser);
                log.info("Registered new Google OAuth user with id: {}", user.getId());
            }
        }

        if (Boolean.FALSE.equals(user.getEnabled())) {
            throw new UnauthorizedException("This account has been disabled.");
        }

        loginFailureCache.invalidate(user.getEmail().toLowerCase(Locale.ROOT));

        String accessToken = generateAccessToken(user);
        String rawRefreshToken = createAndSaveRefreshToken(user);

        return buildAuthResponse(user, accessToken, rawRefreshToken);
    }

    @Override
    public AuthProvidersResponse getAuthProviders() {
        boolean googleEnabled = googleTokenVerifier != null && googleTokenVerifier.isEnabled();
        return AuthProvidersResponse.builder()
                .googleEnabled(googleEnabled)
                .googleClientId(googleEnabled ? googleTokenVerifier.getClientId() : null)
                .build();
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = hashToken(request.getRefreshToken().trim());

        // Pessimistic write lock ensures atomic rotation and serializes concurrent refresh attempts
        RefreshToken refreshToken = refreshTokenRepository.findByTokenHashWithLock(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (refreshToken.isRevoked()) {
            // Reuse detection: revoking all refresh tokens for this user
            log.warn("Revoked refresh token presented again for user id: {}! Revoking ALL refresh tokens.", refreshToken.getUser().getId());
            refreshTokenRepository.revokeAllByUserId(refreshToken.getUser().getId());
            throw new UnauthorizedException("Refresh token has been revoked");
        }

        if (refreshToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new UnauthorizedException("Refresh token has expired");
        }

        // Rotate token: revoke old token and issue new
        refreshToken.setRevoked(true);
        refreshTokenRepository.save(refreshToken);

        User user = refreshToken.getUser();
        String newAccessToken = generateAccessToken(user);
        String newRawRefreshToken = createAndSaveRefreshToken(user);

        return buildAuthResponse(user, newAccessToken, newRawRefreshToken);
    }

    @Override
    @Transactional
    public void logout(RefreshTokenRequest request) {
        if (request.getRefreshToken() != null && !request.getRefreshToken().isBlank()) {
            String tokenHash = hashToken(request.getRefreshToken().trim());
            refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
                if (!token.isRevoked()) {
                    token.setRevoked(true);
                    refreshTokenRepository.save(token);
                    log.info("Revoked refresh token for user id: {}", token.getUser().getId());
                }
            });
        }
    }

    @Override
    @Transactional
    public void forgotPassword(com.truelabelai.truelabel_ai.dto.request.ForgotPasswordRequest request) {
        String normalizedEmail = request.getEmail() != null ? request.getEmail().trim().toLowerCase(Locale.ROOT) : "";
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);

        if (user != null) {
            String rawResetToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();
            String tokenHash = hashToken(rawResetToken);

            com.truelabelai.truelabel_ai.entity.PasswordResetToken resetToken = com.truelabelai.truelabel_ai.entity.PasswordResetToken.builder()
                    .user(user)
                    .tokenHash(tokenHash)
                    .expiresAt(LocalDateTime.now().plusMinutes(30))
                    .used(false)
                    .build();

            passwordResetTokenRepository.save(resetToken);
            mailSender.sendPasswordResetEmail(user.getEmail(), rawResetToken);
            log.info("Dispatched password reset token for user id: {}", user.getId());
        } else {
            log.info("Forgot password requested for non-existent email; returning uniform response");
        }
    }

    @Override
    @Transactional
    public void resetPassword(com.truelabelai.truelabel_ai.dto.request.ResetPasswordRequest request) {
        String tokenHash = hashToken(request.getToken().trim());
        com.truelabelai.truelabel_ai.entity.PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new com.truelabelai.truelabel_ai.exception.ValidationFailedException("Invalid or expired password reset token"));

        if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new com.truelabelai.truelabel_ai.exception.ValidationFailedException("Invalid or expired password reset token");
        }

        User user = resetToken.getUser();
        com.truelabelai.truelabel_ai.validator.PasswordPolicyValidator.validatePasswordPolicy(request.getNewPassword(), user.getEmail());

        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.incrementTokenVersion();
        userRepository.save(user);

        tokenVersionValidator.invalidate(user.getId());
        refreshTokenRepository.revokeAllByUserId(user.getId());
        log.info("Successfully reset password and revoked tokens for user id: {}", user.getId());
    }

    @Override
    @Transactional
    public void verifyEmail(com.truelabelai.truelabel_ai.dto.request.VerifyEmailRequest request) {
        String tokenHash = hashToken(request.getToken().trim());
        com.truelabelai.truelabel_ai.entity.EmailVerificationToken token = emailVerificationTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new com.truelabelai.truelabel_ai.exception.ValidationFailedException("Invalid or expired email verification token"));

        if (token.isUsed() || token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new com.truelabelai.truelabel_ai.exception.ValidationFailedException("Invalid or expired email verification token");
        }

        token.setUsed(true);
        emailVerificationTokenRepository.save(token);

        User user = token.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);
        log.info("Email verified successfully for user id: {}", user.getId());
    }

    @Override
    @Transactional
    public boolean resendVerification() {
        if (currentUserProvider == null) {
            throw new IllegalStateException("CurrentUserProvider is required to resend email verification");
        }
        User user = currentUserProvider.getCurrentUser();
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            return false;
        }

        emailVerificationTokenRepository.deleteByUserId(user.getId());

        String rawVerificationToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();
        com.truelabelai.truelabel_ai.entity.EmailVerificationToken verificationToken =
                com.truelabelai.truelabel_ai.entity.EmailVerificationToken.builder()
                        .user(user)
                        .tokenHash(hashToken(rawVerificationToken))
                        .expiresAt(LocalDateTime.now().plusDays(1))
                        .used(false)
                        .build();
        emailVerificationTokenRepository.save(verificationToken);
        mailSender.sendVerificationEmail(user.getEmail(), rawVerificationToken);
        log.info("Dispatched new verification email for user id: {}", user.getId());
        return true;
    }

    @Scheduled(cron = "${app.refresh-token.cleanup-cron:0 0 3 * * ?}")
    @Transactional
    public void cleanupExpiredOrRevokedTokens() {
        LocalDateTime expiredThreshold = LocalDateTime.now().minusDays(1);
        LocalDateTime revokedThreshold = LocalDateTime.now().minusDays(7);
        int deletedRefresh = refreshTokenRepository.deleteExpiredOrRevokedBefore(expiredThreshold, revokedThreshold);
        int deletedReset = passwordResetTokenRepository.deleteExpiredOrUsedBefore(expiredThreshold);
        int deletedVerify = emailVerificationTokenRepository.deleteExpiredOrUsedBefore(expiredThreshold);
        log.info("Daily token cleanup executed: purged {} refresh, {} reset, and {} verification tokens",
                deletedRefresh, deletedReset, deletedVerify);
    }

    private String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ACCESS_TOKEN_EXPIRATION_MINUTES, ChronoUnit.MINUTES);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer("truelabel-ai")
                .audience(List.of("truelabel-api"))
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .claim("displayName", user.getDisplayName() != null ? user.getDisplayName() : "")
                .claim("tv", user.getTokenVersion() != null ? user.getTokenVersion() : 0)
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String createAndSaveRefreshToken(User user) {
        String rawToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();
        String tokenHash = hashToken(rawToken);

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .expiresAt(LocalDateTime.now().plusDays(REFRESH_TOKEN_EXPIRATION_DAYS))
                .revoked(false)
                .build();

        refreshTokenRepository.save(refreshToken);
        return rawToken;
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                hexString.append(String.format("%02x", b));
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    private AuthResponse buildAuthResponse(User user, String accessToken, String refreshToken) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(ACCESS_TOKEN_EXPIRATION_MINUTES * 60)
                .user(UserServiceImpl.toUserResponse(user))
                .build();
    }
}
