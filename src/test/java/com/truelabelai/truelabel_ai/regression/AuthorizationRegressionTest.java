package com.truelabelai.truelabel_ai.regression;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.config.CustomAccessDeniedHandler;
import com.truelabelai.truelabel_ai.config.CustomAuthenticationEntryPoint;
import com.truelabelai.truelabel_ai.config.SecurityConfig;
import com.truelabelai.truelabel_ai.controller.ProductController;
import com.truelabelai.truelabel_ai.controller.UserController;
import com.truelabelai.truelabel_ai.dto.request.ChangePasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.DeleteAccountRequest;
import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.dto.response.ProductResponse;
import com.truelabelai.truelabel_ai.dto.response.UserDataExportResponse;
import com.truelabelai.truelabel_ai.dto.response.UserProfileResponse;
import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitingFilter;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import com.truelabelai.truelabel_ai.service.ProductService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import com.truelabelai.truelabel_ai.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

@WebMvcTest(controllers = {UserController.class, ProductController.class})
@Import({SecurityConfig.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, AuthorizationRegressionTest.TestConfig.class})
class AuthorizationRegressionTest {

    @TestConfiguration
    static class TestConfig {
        @Bean
        public ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        public JwtDecoder jwtDecoder() {
            return mock(JwtDecoder.class);
        }

        @Bean
        public RateLimitingFilter rateLimitingFilter(ObjectMapper objectMapper) {
            com.truelabelai.truelabel_ai.ratelimit.RateLimitProperties props = new com.truelabelai.truelabel_ai.ratelimit.RateLimitProperties();
            props.setEnabled(false);
            return new RateLimitingFilter(
                    mock(com.truelabelai.truelabel_ai.ratelimit.RateLimiter.class),
                    mock(com.truelabelai.truelabel_ai.ratelimit.RateLimitTierResolver.class),
                    props,
                    objectMapper
            );
        }
    }

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ScanHistoryService scanHistoryService;

    @MockitoBean
    private PersonalizationService personalizationService;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private com.truelabelai.truelabel_ai.service.ProductComparisonService productComparisonService;

    @MockitoBean
    private com.truelabelai.truelabel_ai.service.AlternativesService alternativesService;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @ParameterizedTest(name = "Unauthenticated GET {0} must return 401")
    @ValueSource(strings = {
            "/api/v1/users/me",
            "/api/v1/users/me/profile",
            "/api/v1/users/me/export",
            "/api/v1/users/me/scans",
            "/api/v1/products/1",
            "/api/v1/products/1/insights",
            "/api/v1/products/1/alternatives"
    })
    @DisplayName("Every protected GET endpoint returns 401 Unauthorized without token")
    void testGetEndpointsReturn401WithoutToken(String endpoint) throws Exception {
        mockMvc.perform(get(endpoint))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Unauthenticated PUT /api/v1/users/me returns 401")
    void testUpdateUserReturns401WithoutToken() throws Exception {
        mockMvc.perform(put("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Unauthenticated PUT /api/v1/users/me/profile returns 401")
    void testUpdateProfileReturns401WithoutToken() throws Exception {
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allergens\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Unauthenticated DELETE /api/v1/users/me/scans/1 returns 401")
    void testDeleteScanReturns401WithoutToken() throws Exception {
        mockMvc.perform(delete("/api/v1/users/me/scans/1")
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Unauthenticated DELETE /api/v1/users/me returns 401")
    void testDeleteAccountReturns401WithoutToken() throws Exception {
        DeleteAccountRequest req = new DeleteAccountRequest("Password123!");
        mockMvc.perform(delete("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Unauthenticated POST /api/v1/users/me/password returns 401")
    void testChangePasswordReturns401WithoutToken() throws Exception {
        ChangePasswordRequest req = new ChangePasswordRequest("OldPass123!", "NewPass123!");
        mockMvc.perform(post("/api/v1/users/me/password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("ADMIN-only PATCH /api/v1/products/{id} returns 403 Forbidden for USER role")
    void testPatchProductForbiddenForUserRole() throws Exception {
        ProductUpdateRequest patch = ProductUpdateRequest.builder().productName("Updated Name").build();
        mockMvc.perform(patch("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patch)))
                .andExpect(status().isForbidden());

        verify(productService, never()).updateProduct(any(), any());
    }

    @Test
    @DisplayName("ADMIN-only DELETE /api/v1/products/{id} returns 403 Forbidden for USER role")
    void testDeleteProductForbiddenForUserRole() throws Exception {
        mockMvc.perform(delete("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verify(productService, never()).deleteProduct(any());
    }

    @Test
    @DisplayName("ADMIN-only PATCH /api/v1/products/{id} succeeds for ADMIN role")
    void testPatchProductAllowedForAdminRole() throws Exception {
        ProductUpdateRequest patch = ProductUpdateRequest.builder().productName("Updated Name").build();
        when(productService.updateProduct(eq(1L), any())).thenReturn(ProductResponse.builder().id(1L).build());

        mockMvc.perform(patch("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patch)))
                .andExpect(status().isOk());

        verify(productService, times(1)).updateProduct(eq(1L), any());
    }

    @Test
    @DisplayName("ADMIN-only DELETE /api/v1/products/{id} succeeds for ADMIN role")
    void testDeleteProductAllowedForAdminRole() throws Exception {
        doNothing().when(productService).deleteProduct(1L);

        mockMvc.perform(delete("/api/v1/products/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .with(csrf()))
                .andExpect(status().isNoContent());

        verify(productService, times(1)).deleteProduct(1L);
    }

    @Test
    @DisplayName("User cannot delete another user's scan record (returns 404, never deletes)")
    void testUserCannotDeleteAnotherUsersScan() throws Exception {
        // Scan 999 belongs to user B; service verifies ownership and throws 404
        doThrow(new ResourceNotFoundException("Scan not found with id: 999"))
                .when(scanHistoryService).deleteScan(999L);

        mockMvc.perform(delete("/api/v1/users/me/scans/999")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        verify(scanHistoryService, times(1)).deleteScan(999L);
    }

    @Test
    @DisplayName("User export only returns authenticated user's own data")
    void testUserExportOnlyReturnsOwnData() throws Exception {
        UserDataExportResponse export = UserDataExportResponse.builder()
                .account(UserResponse.builder().id(1L).email("userA@example.com").build())
                .profile(UserProfileResponse.builder().build())
                .build();

        when(userService.exportCurrentUserData()).thenReturn(export);

        mockMvc.perform(get("/api/v1/users/me/export")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());

        verify(userService, times(1)).exportCurrentUserData();
    }
}
