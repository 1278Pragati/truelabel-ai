package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.request.ForgotPasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.ResetPasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.VerifyEmailRequest;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@WithMockUser
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private AuthService authService;

    @Test
    @DisplayName("POST /api/v1/auth/forgot-password returns 202 Accepted")
    void testForgotPasswordReturns202() throws Exception {
        doNothing().when(authService).forgotPassword(any(ForgotPasswordRequest.class));

        ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                .email("user@example.com")
                .build();

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If your email is registered, you will receive a password reset link shortly."));

        verify(authService, times(1)).forgotPassword(any(ForgotPasswordRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/forgot-password with invalid email returns 400")
    void testForgotPasswordInvalidEmailReturns400() throws Exception {
        ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                .email("not-an-email")
                .build();

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verify(authService, never()).forgotPassword(any());
    }

    @Test
    @DisplayName("POST /api/v1/auth/reset-password with valid token and password returns 200")
    void testResetPasswordSuccess() throws Exception {
        doNothing().when(authService).resetPassword(any(ResetPasswordRequest.class));

        ResetPasswordRequest request = ResetPasswordRequest.builder()
                .token("valid-reset-token-123")
                .newPassword("SecureNewPass123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password has been successfully reset."));

        verify(authService, times(1)).resetPassword(any(ResetPasswordRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/reset-password when token invalid or expired returns 400")
    void testResetPasswordInvalidTokenReturns400() throws Exception {
        doThrow(new ValidationFailedException("Invalid or expired password reset token"))
                .when(authService).resetPassword(any(ResetPasswordRequest.class));

        ResetPasswordRequest request = ResetPasswordRequest.builder()
                .token("expired-token")
                .newPassword("SecureNewPass123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid or expired password reset token"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/verify-email returns 200 on success")
    void testVerifyEmailApiV1Success() throws Exception {
        doNothing().when(authService).verifyEmail(any(VerifyEmailRequest.class));

        VerifyEmailRequest request = VerifyEmailRequest.builder()
                .token("valid-verify-token")
                .build();

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email verified successfully."));

        verify(authService, times(1)).verifyEmail(any(VerifyEmailRequest.class));
    }

    @Test
    @DisplayName("POST /auth/verify-email returns 200 on success")
    void testVerifyEmailLegacyPathSuccess() throws Exception {
        doNothing().when(authService).verifyEmail(any(VerifyEmailRequest.class));

        VerifyEmailRequest request = VerifyEmailRequest.builder()
                .token("valid-verify-token")
                .build();

        mockMvc.perform(post("/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email verified successfully."));

        verify(authService, times(1)).verifyEmail(any(VerifyEmailRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/resend-verification returns 200 when verification email dispatched")
    void testResendVerificationSent() throws Exception {
        when(authService.resendVerification()).thenReturn(true);

        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Verification email sent."));

        verify(authService, times(1)).resendVerification();
    }

    @Test
    @DisplayName("POST /api/v1/auth/resend-verification returns already verified message when verified")
    void testResendVerificationAlreadyVerified() throws Exception {
        when(authService.resendVerification()).thenReturn(false);

        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email is already verified."));
    }
}
