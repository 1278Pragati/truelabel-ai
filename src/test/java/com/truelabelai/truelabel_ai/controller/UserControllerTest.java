package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.request.ChangePasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.DeleteAccountRequest;
import com.truelabelai.truelabel_ai.dto.response.ScanResponse;
import com.truelabelai.truelabel_ai.dto.response.UserDataExportResponse;
import com.truelabelai.truelabel_ai.dto.response.UserProfileResponse;
import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.UnauthorizedException;
import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import com.truelabelai.truelabel_ai.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@WithMockUser(roles = "USER")
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ScanHistoryService scanHistoryService;

    @MockitoBean
    private PersonalizationService personalizationService;

    @Test
    @DisplayName("DELETE /api/v1/users/me with valid password returns 204")
    void testDeleteAccountSuccess() throws Exception {
        doNothing().when(userService).deleteCurrentUser("Password123!");

        DeleteAccountRequest request = DeleteAccountRequest.builder()
                .password("Password123!")
                .build();

        mockMvc.perform(delete("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        verify(userService, times(1)).deleteCurrentUser("Password123!");
    }

    @Test
    @DisplayName("DELETE /api/v1/users/me with incorrect password returns 401")
    void testDeleteAccountIncorrectPasswordReturns401() throws Exception {
        doThrow(new UnauthorizedException("Invalid password provided for account deletion"))
                .when(userService).deleteCurrentUser("WrongPass123!");

        DeleteAccountRequest request = DeleteAccountRequest.builder()
                .password("WrongPass123!")
                .build();

        mockMvc.perform(delete("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid password provided for account deletion"));
    }

    @Test
    @DisplayName("DELETE /api/v1/users/me with blank password returns 400")
    void testDeleteAccountBlankPasswordReturns400() throws Exception {
        DeleteAccountRequest request = DeleteAccountRequest.builder()
                .password("")
                .build();

        mockMvc.perform(delete("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verify(userService, never()).deleteCurrentUser(anyString());
    }

    @Test
    @DisplayName("GET /api/v1/users/me/export returns personal data without password hash")
    void testExportUserDataSuccess() throws Exception {
        UserDataExportResponse exportResponse = UserDataExportResponse.builder()
                .account(UserResponse.builder()
                        .id(1L)
                        .email("user@example.com")
                        .displayName("Jane Doe")
                        .role(Role.USER)
                        .emailVerified(true)
                        .createdAt(LocalDateTime.now())
                        .updatedAt(LocalDateTime.now())
                        .build())
                .profile(UserProfileResponse.builder()
                        .allergens(List.of("PEANUTS"))
                        .dietPreference(DietPreference.VEGAN)
                        .conditions(List.of())
                        .build())
                .scans(List.of(
                        ScanResponse.builder()
                                .scanId(101L)
                                .productId(5L)
                                .productName("Granola Bar")
                                .source(InputType.BARCODE)
                                .scannedAt(LocalDateTime.now())
                                .build()
                ))
                .build();

        when(userService.exportCurrentUserData()).thenReturn(exportResponse);

        mockMvc.perform(get("/api/v1/users/me/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.email").value("user@example.com"))
                .andExpect(jsonPath("$.account.displayName").value("Jane Doe"))
                .andExpect(jsonPath("$.account.emailVerified").value(true))
                .andExpect(jsonPath("$.account.password").doesNotExist())
                .andExpect(jsonPath("$.account.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.profile.dietPreference").value("VEGAN"))
                .andExpect(jsonPath("$.profile.allergens[0]").value("PEANUTS"))
                .andExpect(jsonPath("$.scans", hasSize(1)))
                .andExpect(jsonPath("$.scans[0].productName").value("Granola Bar"));
    }

    @Test
    @DisplayName("POST /api/v1/users/me/password with valid passwords returns 200")
    void testChangePasswordSuccess() throws Exception {
        doNothing().when(userService).changeCurrentUserPassword("CurrentPass123!", "BrandNewPass456!");

        ChangePasswordRequest request = ChangePasswordRequest.builder()
                .currentPassword("CurrentPass123!")
                .newPassword("BrandNewPass456!")
                .build();

        mockMvc.perform(post("/api/v1/users/me/password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password changed successfully"));

        verify(userService, times(1)).changeCurrentUserPassword("CurrentPass123!", "BrandNewPass456!");
    }

    @Test
    @DisplayName("POST /api/v1/users/me/password with incorrect current password returns 401")
    void testChangePasswordWrongCurrentPasswordReturns401() throws Exception {
        doThrow(new UnauthorizedException("Current password is incorrect"))
                .when(userService).changeCurrentUserPassword("WrongPass123!", "BrandNewPass456!");

        ChangePasswordRequest request = ChangePasswordRequest.builder()
                .currentPassword("WrongPass123!")
                .newPassword("BrandNewPass456!")
                .build();

        mockMvc.perform(post("/api/v1/users/me/password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));
    }

    @Test
    @DisplayName("POST /api/v1/users/me/password with invalid new password returns 400")
    void testChangePasswordWeakNewPasswordReturns400() throws Exception {
        ChangePasswordRequest request = ChangePasswordRequest.builder()
                .currentPassword("CurrentPass123!")
                .newPassword("short")
                .build();

        mockMvc.perform(post("/api/v1/users/me/password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verify(userService, never()).changeCurrentUserPassword(anyString(), anyString());
    }
}
