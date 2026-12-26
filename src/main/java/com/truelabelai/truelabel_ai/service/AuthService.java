package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.request.GoogleLoginRequest;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.RefreshTokenRequest;
import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.dto.response.AuthProvidersResponse;
import com.truelabelai.truelabel_ai.dto.response.AuthResponse;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse loginWithGoogle(GoogleLoginRequest request);

    AuthProvidersResponse getAuthProviders();

    AuthResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);

    void forgotPassword(com.truelabelai.truelabel_ai.dto.request.ForgotPasswordRequest request);

    void resetPassword(com.truelabelai.truelabel_ai.dto.request.ResetPasswordRequest request);

    void verifyEmail(com.truelabelai.truelabel_ai.dto.request.VerifyEmailRequest request);

    boolean resendVerification();
}
