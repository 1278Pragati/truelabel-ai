package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.config.TokenVersionValidator;
import com.truelabelai.truelabel_ai.dto.response.ScanResponse;
import com.truelabelai.truelabel_ai.dto.response.UserDataExportResponse;
import com.truelabelai.truelabel_ai.dto.response.UserProfileResponse;
import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.repository.ProductAuditRepository;
import com.truelabelai.truelabel_ai.repository.RefreshTokenRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import com.truelabelai.truelabel_ai.service.UserService;
import com.truelabelai.truelabel_ai.validator.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final CurrentUserProvider currentUserProvider;
    private final UserRepository userRepository;
    private final TokenVersionValidator tokenVersionValidator;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ProductAuditRepository productAuditRepository;
    private final PersonalizationService personalizationService;
    private final UserScanRepository userScanRepository;

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUserProfile() {
        User user = currentUserProvider.getCurrentUser();
        return toUserResponse(user);
    }

    @Override
    @Transactional
    public void incrementTokenVersion(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.incrementTokenVersion();
        userRepository.save(user);
        tokenVersionValidator.invalidate(userId);
    }

    @Override
    @Transactional
    public void updateRole(Long userId, Role newRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.setRole(newRole);
        user.incrementTokenVersion();
        userRepository.save(user);
        tokenVersionValidator.invalidate(userId);
    }

    @Override
    @Transactional
    public void setEnabled(Long userId, boolean enabled) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.setEnabled(enabled);
        user.incrementTokenVersion();
        userRepository.save(user);
        tokenVersionValidator.invalidate(userId);
    }

    @Override
    @Transactional
    public void changePassword(Long userId, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.incrementTokenVersion();
        userRepository.save(user);
        tokenVersionValidator.invalidate(userId);
    }

    @Override
    @Transactional
    public void deleteCurrentUser(String password) {
        User user = currentUserProvider.getCurrentUser();
        if (user.getPasswordHash() == null) {
            if (password == null || !"DELETE".equals(password.trim())) {
                throw new UnauthorizedException("Please type DELETE to confirm account deletion");
            }
        } else if (password == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid password provided for account deletion");
        }

        // Anonymize product_audit.user_id
        productAuditRepository.anonymizeUserId(user.getId());

        // Invalidate token version in cache & revoke refresh tokens
        tokenVersionValidator.invalidate(user.getId());
        refreshTokenRepository.revokeAllByUserId(user.getId());

        // Delete user (database cascade handles user_profiles, user_scans, refresh_tokens, reset/verification tokens)
        userRepository.delete(user);
        log.info("Permanently deleted account and cascaded data for user id: {}", user.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public UserDataExportResponse exportCurrentUserData() {
        User user = currentUserProvider.getCurrentUser();
        UserResponse accountResponse = toUserResponse(user);
        UserProfileResponse profileResponse = personalizationService.getUserProfile();

        List<ScanResponse> scans = userScanRepository.findByUserIdOrderByScannedAtDesc(user.getId()).stream()
                .map(scan -> ScanResponse.builder()
                        .scanId(scan.getId())
                        .productId(scan.getProduct() != null ? scan.getProduct().getId() : null)
                        .productName(scan.getProduct() != null ? scan.getProduct().getProductName() : null)
                        .barcode(scan.getProduct() != null ? scan.getProduct().getBarcode() : null)
                        .source(scan.getSource())
                        .scannedAt(scan.getScannedAt())
                        .build())
                .toList();

        return UserDataExportResponse.builder()
                .account(accountResponse)
                .profile(profileResponse)
                .scans(scans)
                .build();
    }

    @Override
    @Transactional
    public void changeCurrentUserPassword(String currentPassword, String newPassword) {
        User user = currentUserProvider.getCurrentUser();
        if (user.getPasswordHash() == null) {
            throw new com.truelabelai.truelabel_ai.exception.ValidationFailedException(
                    "This account uses Google Sign-In and does not have a password yet. Use 'Forgot password' to set one.");
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new UnauthorizedException("Current password is incorrect");
        }

        PasswordPolicyValidator.validatePasswordPolicy(newPassword, user.getEmail());

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.incrementTokenVersion();
        userRepository.save(user);

        tokenVersionValidator.invalidate(user.getId());
        refreshTokenRepository.revokeAllByUserId(user.getId());
        log.info("Changed password, incremented token_version, and revoked tokens for user id: {}", user.getId());
    }

    public static UserResponse toUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .role(user.getRole())
                .emailVerified(Boolean.TRUE.equals(user.getEmailVerified()))
                .authProvider(user.getAuthProvider() != null ? user.getAuthProvider() : "LOCAL")
                .hasPassword(user.getPasswordHash() != null)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
