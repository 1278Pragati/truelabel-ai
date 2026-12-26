package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.config.TokenVersionValidator;
import com.truelabelai.truelabel_ai.dto.response.UserDataExportResponse;
import com.truelabelai.truelabel_ai.dto.response.UserProfileResponse;
import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.repository.ProductAuditRepository;
import com.truelabelai.truelabel_ai.repository.RefreshTokenRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TokenVersionValidator tokenVersionValidator;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private ProductAuditRepository productAuditRepository;

    @Mock
    private PersonalizationService personalizationService;

    @Mock
    private UserScanRepository userScanRepository;

    private UserServiceImpl userService;

    private User currentUser;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(
                currentUserProvider,
                userRepository,
                tokenVersionValidator,
                passwordEncoder,
                refreshTokenRepository,
                productAuditRepository,
                personalizationService,
                userScanRepository
        );

        currentUser = User.builder()
                .id(42L)
                .email("user42@example.com")
                .passwordHash("$2a$10$hashedcurrentpass")
                .displayName("Douglas Adams")
                .role(Role.USER)
                .tokenVersion(0)
                .emailVerified(true)
                .createdAt(LocalDateTime.now().minusDays(10))
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("deleteCurrentUser: with valid password anonymizes audit, revokes tokens, deletes user")
    void testDeleteCurrentUserSuccess() {
        when(currentUserProvider.getCurrentUser()).thenReturn(currentUser);
        when(passwordEncoder.matches("CorrectPass123!", "$2a$10$hashedcurrentpass")).thenReturn(true);

        userService.deleteCurrentUser("CorrectPass123!");

        // Anonymize product_audit for this user
        verify(productAuditRepository, times(1)).anonymizeUserId(42L);

        // Revoke tokens and invalidate token_version cache
        verify(tokenVersionValidator, times(1)).invalidate(42L);
        verify(refreshTokenRepository, times(1)).revokeAllByUserId(42L);

        // Delete user
        verify(userRepository, times(1)).delete(currentUser);
    }

    @Test
    @DisplayName("deleteCurrentUser: with invalid password throws UnauthorizedException and never deletes user")
    void testDeleteCurrentUserWrongPassword() {
        when(currentUserProvider.getCurrentUser()).thenReturn(currentUser);
        when(passwordEncoder.matches("WrongPass123!", "$2a$10$hashedcurrentpass")).thenReturn(false);

        assertThrows(UnauthorizedException.class, () -> userService.deleteCurrentUser("WrongPass123!"));

        verify(productAuditRepository, never()).anonymizeUserId(anyLong());
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong());
        verify(userRepository, never()).delete(any());
    }

    @Test
    @DisplayName("exportCurrentUserData: returns account, profile, and only this user's scans (no password hash)")
    void testExportCurrentUserData() {
        when(currentUserProvider.getCurrentUser()).thenReturn(currentUser);

        UserProfileResponse profileResponse = UserProfileResponse.builder()
                .allergens(List.of("GLUTEN"))
                .dietPreference(DietPreference.VEGAN)
                .conditions(List.of())
                .build();
        when(personalizationService.getUserProfile()).thenReturn(profileResponse);

        Product product = Product.builder()
                .id(99L)
                .productName("Organic Oats")
                .barcode("0123456789")
                .build();

        UserScan scan = UserScan.builder()
                .id(101L)
                .user(currentUser)
                .product(product)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now())
                .build();
        when(userScanRepository.findByUserIdOrderByScannedAtDesc(42L)).thenReturn(List.of(scan));

        UserDataExportResponse export = userService.exportCurrentUserData();

        assertNotNull(export);
        assertEquals(42L, export.getAccount().getId());
        assertEquals("user42@example.com", export.getAccount().getEmail());
        assertEquals(DietPreference.VEGAN, export.getProfile().getDietPreference());
        assertEquals(1, export.getScans().size());
        assertEquals(99L, export.getScans().get(0).getProductId());
        assertEquals("Organic Oats", export.getScans().get(0).getProductName());

        // Verifies userScanRepository was queried with 42L only, ensuring isolation from other users
        verify(userScanRepository, times(1)).findByUserIdOrderByScannedAtDesc(42L);
    }

    @Test
    @DisplayName("changeCurrentUserPassword: with valid current and new password updates password, increments token version, revokes refresh tokens")
    void testChangeCurrentUserPasswordSuccess() {
        when(currentUserProvider.getCurrentUser()).thenReturn(currentUser);
        when(passwordEncoder.matches("OldPass123!", "$2a$10$hashedcurrentpass")).thenReturn(true);
        when(passwordEncoder.encode("NewSecretPass456!")).thenReturn("$2a$10$newhashedpass");

        userService.changeCurrentUserPassword("OldPass123!", "NewSecretPass456!");

        assertEquals("$2a$10$newhashedpass", currentUser.getPasswordHash());
        assertEquals(1, currentUser.getTokenVersion());

        verify(userRepository, times(1)).save(currentUser);
        verify(tokenVersionValidator, times(1)).invalidate(42L);
        verify(refreshTokenRepository, times(1)).revokeAllByUserId(42L);
    }

    @Test
    @DisplayName("changeCurrentUserPassword: with wrong current password throws UnauthorizedException")
    void testChangeCurrentUserPasswordWrongCurrentPassword() {
        when(currentUserProvider.getCurrentUser()).thenReturn(currentUser);
        when(passwordEncoder.matches("WrongPass123!", "$2a$10$hashedcurrentpass")).thenReturn(false);

        assertThrows(UnauthorizedException.class,
                () -> userService.changeCurrentUserPassword("WrongPass123!", "NewSecretPass456!"));

        verify(userRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong());
    }

    @Test
    @DisplayName("changeCurrentUserPassword: with weak new password violating policy throws ValidationFailedException")
    void testChangeCurrentUserPasswordWeakNewPassword() {
        when(currentUserProvider.getCurrentUser()).thenReturn(currentUser);
        when(passwordEncoder.matches("OldPass123!", "$2a$10$hashedcurrentpass")).thenReturn(true);

        assertThrows(ValidationFailedException.class,
                () -> userService.changeCurrentUserPassword("OldPass123!", "short"));

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("deleteCurrentUser: Google-only user confirms deletion by typing DELETE")
    void testDeleteGoogleOnlyUserRequiresDeleteConfirmation() {
        User googleUser = User.builder()
                .id(77L)
                .email("google77@gmail.com")
                .passwordHash(null)
                .authProvider("GOOGLE")
                .role(Role.USER)
                .build();
        when(currentUserProvider.getCurrentUser()).thenReturn(googleUser);

        assertThrows(UnauthorizedException.class, () -> userService.deleteCurrentUser("wrong"));
        verify(userRepository, never()).delete(any());

        userService.deleteCurrentUser("DELETE");
        verify(productAuditRepository).anonymizeUserId(77L);
        verify(refreshTokenRepository).revokeAllByUserId(77L);
        verify(userRepository).delete(googleUser);
    }

    @Test
    @DisplayName("changeCurrentUserPassword: Google-only user receives ValidationFailedException")
    void testChangePasswordRejectsGoogleOnlyUser() {
        User googleUser = User.builder()
                .id(78L)
                .email("google78@gmail.com")
                .passwordHash(null)
                .authProvider("GOOGLE")
                .role(Role.USER)
                .build();
        when(currentUserProvider.getCurrentUser()).thenReturn(googleUser);

        assertThrows(ValidationFailedException.class,
                () -> userService.changeCurrentUserPassword("OldPass123!", "NewSecret456!"));
        verify(userRepository, never()).save(any());
    }
}
