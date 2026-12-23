package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import com.truelabelai.truelabel_ai.dto.request.RefreshTokenRequest;
import com.truelabelai.truelabel_ai.dto.request.RegisterRequest;
import com.truelabelai.truelabel_ai.dto.response.AuthResponse;
import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.service.AuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@WithMockUser
@TestPropertySource(properties = {
        "app.auth.cookie-refresh=true"
})
class AuthCookieSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private AuthService authService;

    private final UserResponse sampleUser = UserResponse.builder()
            .id(1L)
            .email("test@example.com")
            .displayName("Test User")
            .role(Role.USER)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();

    private final AuthResponse sampleAuthResponse = AuthResponse.builder()
            .accessToken("jwt-access-token-123")
            .refreshToken("cookie-refresh-token-456")
            .tokenType("Bearer")
            .expiresIn(900L)
            .user(sampleUser)
            .build();

    @Test
    @DisplayName("When app.auth.cookie-refresh=true, login sets HttpOnly, Secure, SameSite=Strict cookie scoped to /api/v1/auth")
    void testLoginSetsRefreshCookieWithFlags() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenReturn(sampleAuthResponse);

        LoginRequest request = LoginRequest.builder()
                .email("test@example.com")
                .password("Password123")
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("truelabel_refresh_token=cookie-refresh-token-456"));
        assertTrue(setCookie.contains("Path=/api/v1/auth"));
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("Secure"));
        assertTrue(setCookie.contains("SameSite=Strict"));
    }

    @Test
    @DisplayName("When app.auth.cookie-refresh=true, register sets HttpOnly, Secure, SameSite=Strict cookie scoped to /api/v1/auth")
    void testRegisterSetsRefreshCookieWithFlags() throws Exception {
        when(authService.register(any(RegisterRequest.class))).thenReturn(sampleAuthResponse);

        RegisterRequest request = RegisterRequest.builder()
                .email("new@example.com")
                .password("Password123")
                .displayName("New User")
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("truelabel_refresh_token=cookie-refresh-token-456"));
        assertTrue(setCookie.contains("Path=/api/v1/auth"));
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("Secure"));
        assertTrue(setCookie.contains("SameSite=Strict"));
    }

    @Test
    @DisplayName("Cookie refresh without X-Requested-With header is rejected with 403 Forbidden")
    void testCookieRefreshWithoutHeaderReturns403() throws Exception {
        Cookie cookie = new Cookie("truelabel_refresh_token", "sample-cookie-token");

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        verify(authService, never()).refresh(any());
    }

    @Test
    @DisplayName("Cookie refresh with X-Requested-With header succeeds and rotates cookie")
    void testCookieRefreshWithHeaderSucceeds() throws Exception {
        when(authService.refresh(any(RefreshTokenRequest.class))).thenReturn(sampleAuthResponse);

        Cookie cookie = new Cookie("truelabel_refresh_token", "sample-cookie-token");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(cookie)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("truelabel_refresh_token=cookie-refresh-token-456"));
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("Secure"));
        assertTrue(setCookie.contains("SameSite=Strict"));
        assertTrue(setCookie.contains("Path=/api/v1/auth"));

        verify(authService, times(1)).refresh(any(RefreshTokenRequest.class));
    }

    @Test
    @DisplayName("JSON body refresh without cookie succeeds without requiring X-Requested-With header")
    void testJsonBodyRefreshDoesNotRequireHeader() throws Exception {
        when(authService.refresh(any(RefreshTokenRequest.class))).thenReturn(sampleAuthResponse);

        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken("body-token-789")
                .build();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(authService, times(1)).refresh(any(RefreshTokenRequest.class));
    }

    @Test
    @DisplayName("Cookie logout without X-Requested-With header is rejected with 403 Forbidden")
    void testCookieLogoutWithoutHeaderReturns403() throws Exception {
        Cookie cookie = new Cookie("truelabel_refresh_token", "sample-cookie-token");

        mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        verify(authService, never()).logout(any());
    }

    @Test
    @DisplayName("Cookie logout with X-Requested-With header expires the refresh cookie (Max-Age=0)")
    void testCookieLogoutWithHeaderExpiresCookie() throws Exception {
        doNothing().when(authService).logout(any(RefreshTokenRequest.class));

        Cookie cookie = new Cookie("truelabel_refresh_token", "sample-cookie-token");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(cookie)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("truelabel_refresh_token="));
        assertTrue(setCookie.contains("Max-Age=0"));
        assertTrue(setCookie.contains("Path=/api/v1/auth"));

        verify(authService, times(1)).logout(any(RefreshTokenRequest.class));
    }
}
