package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.config.TokenVersionValidator;
import com.truelabelai.truelabel_ai.dto.request.ForgotPasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.ResetPasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.VerifyEmailRequest;
import com.truelabelai.truelabel_ai.entity.EmailVerificationToken;
import com.truelabelai.truelabel_ai.entity.PasswordResetToken;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.repository.EmailVerificationTokenRepository;
import com.truelabelai.truelabel_ai.repository.PasswordResetTokenRepository;
import com.truelabelai.truelabel_ai.repository.RefreshTokenRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Mock
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Mock
    private MailSender mailSender;

    @Mock
    private TokenVersionValidator tokenVersionValidator;

    @Mock
    private CurrentUserProvider currentUserProvider;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtEncoder,
                passwordResetTokenRepository,
                emailVerificationTokenRepository,
                mailSender,
                tokenVersionValidator,
                currentUserProvider
        );
    }

    @Test
    @DisplayName("login: when user does not exist, runs passwordEncoder.matches against dummy hash for constant-time path")
    void testConstantTimeDummyHashOnMissingUser() {
        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.matches(eq("TestPassword123"), any())).thenReturn(false);

        LoginRequest request = LoginRequest.builder()
                .email("missing@example.com")
                .password("TestPassword123")
                .build();

        assertThrows(UnauthorizedException.class, () -> authService.login(request));

        verify(passwordEncoder, times(1)).matches(eq("TestPassword123"), eq("$2a$10$wJtOQc1b7e6Hk9/6gL0hXe7A5YyJb9z0P1r0e3u5w4l1m9n8o7p6q"));
    }

    @Test
    @DisplayName("forgotPassword: when user exists, saves reset token and dispatches email")
    void testForgotPasswordExistingUser() {
        User user = User.builder()
                .id(1L)
                .email("test@example.com")
                .passwordHash("hashed")
                .role(Role.USER)
                .build();
        when(userRepository.findByEmailIgnoreCase("test@example.com")).thenReturn(Optional.of(user));

        ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                .email("test@example.com")
                .build();

        assertDoesNotThrow(() -> authService.forgotPassword(request));

        verify(passwordResetTokenRepository, times(1)).save(any(PasswordResetToken.class));
        verify(mailSender, times(1)).sendPasswordResetEmail(eq("test@example.com"), anyString());
    }

    @Test
    @DisplayName("forgotPassword: when user does not exist, returns quietly without error and without dispatching email")
    void testForgotPasswordMissingUser() {
        when(userRepository.findByEmailIgnoreCase("nonexistent@example.com")).thenReturn(Optional.empty());

        ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                .email("nonexistent@example.com")
                .build();

        assertDoesNotThrow(() -> authService.forgotPassword(request));

        verify(passwordResetTokenRepository, never()).save(any());
        verify(mailSender, never()).sendPasswordResetEmail(anyString(), anyString());
    }

    @Test
    @DisplayName("resetPassword: when token is valid and unexpired, updates password, increments token version, and revokes tokens")
    void testResetPasswordSuccess() {
        User user = User.builder()
                .id(1L)
                .email("user@example.com")
                .passwordHash("oldhash")
                .role(Role.USER)
                .tokenVersion(0)
                .build();

        PasswordResetToken token = PasswordResetToken.builder()
                .id(10L)
                .user(user)
                .tokenHash("somehash")
                .expiresAt(LocalDateTime.now().plusMinutes(20))
                .used(false)
                .build();

        when(passwordResetTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(token));
        when(passwordEncoder.encode("ValidNewPass123!")).thenReturn("newhash");

        ResetPasswordRequest request = ResetPasswordRequest.builder()
                .token("raw-token")
                .newPassword("ValidNewPass123!")
                .build();

        authService.resetPassword(request);

        assertTrue(token.isUsed());
        assertEquals("newhash", user.getPasswordHash());
        assertEquals(1, user.getTokenVersion());
        verify(userRepository).save(user);
        verify(tokenVersionValidator).invalidate(1L);
        verify(refreshTokenRepository).revokeAllByUserId(1L);
    }

    @Test
    @DisplayName("resetPassword: when token is expired or used, throws ValidationFailedException")
    void testResetPasswordExpiredOrUsed() {
        PasswordResetToken usedToken = PasswordResetToken.builder()
                .id(10L)
                .user(User.builder().id(1L).email("user@example.com").build())
                .tokenHash("somehash")
                .expiresAt(LocalDateTime.now().plusMinutes(20))
                .used(true)
                .build();

        when(passwordResetTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(usedToken));

        ResetPasswordRequest request = ResetPasswordRequest.builder()
                .token("raw-token")
                .newPassword("ValidNewPass123!")
                .build();

        assertThrows(ValidationFailedException.class, () -> authService.resetPassword(request));
    }

    @Test
    @DisplayName("verifyEmail: when token is valid, sets user email_verified to true")
    void testVerifyEmailSuccess() {
        User user = User.builder()
                .id(1L)
                .email("user@example.com")
                .emailVerified(false)
                .build();

        EmailVerificationToken token = EmailVerificationToken.builder()
                .id(5L)
                .user(user)
                .tokenHash("hash")
                .expiresAt(LocalDateTime.now().plusHours(1))
                .used(false)
                .build();

        when(emailVerificationTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(token));

        VerifyEmailRequest request = VerifyEmailRequest.builder()
                .token("raw-token")
                .build();

        authService.verifyEmail(request);

        assertTrue(token.isUsed());
        assertTrue(user.getEmailVerified());
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("resendVerification: deletes old tokens, saves new token, and sends verification email when unverified")
    void testResendVerificationUnverified() {
        User user = User.builder()
                .id(7L)
                .email("unverified@example.com")
                .emailVerified(false)
                .build();
        when(currentUserProvider.getCurrentUser()).thenReturn(user);

        boolean sent = authService.resendVerification();

        assertTrue(sent);
        verify(emailVerificationTokenRepository).deleteByUserId(7L);
        verify(emailVerificationTokenRepository).save(any(EmailVerificationToken.class));
        verify(mailSender).sendVerificationEmail(eq("unverified@example.com"), anyString());
    }

    @Test
    @DisplayName("resendVerification: returns false and does not send email when already verified")
    void testResendVerificationAlreadyVerified() {
        User user = User.builder()
                .id(8L)
                .email("verified@example.com")
                .emailVerified(true)
                .build();
        when(currentUserProvider.getCurrentUser()).thenReturn(user);

        boolean sent = authService.resendVerification();

        assertFalse(sent);
        verify(emailVerificationTokenRepository, never()).deleteByUserId(anyLong());
        verify(mailSender, never()).sendVerificationEmail(anyString(), anyString());
    }

    @Test
    @DisplayName("cleanupExpiredOrRevokedTokens: purges refresh, password reset, and email verification tokens")
    void testCleanupExpiredOrRevokedTokens() {
        when(refreshTokenRepository.deleteExpiredOrRevokedBefore(any(), any())).thenReturn(3);
        when(passwordResetTokenRepository.deleteExpiredOrUsedBefore(any())).thenReturn(2);
        when(emailVerificationTokenRepository.deleteExpiredOrUsedBefore(any())).thenReturn(4);

        authService.cleanupExpiredOrRevokedTokens();

        verify(refreshTokenRepository).deleteExpiredOrRevokedBefore(any(), any());
        verify(passwordResetTokenRepository).deleteExpiredOrUsedBefore(any());
        verify(emailVerificationTokenRepository).deleteExpiredOrUsedBefore(any());
    }
}
