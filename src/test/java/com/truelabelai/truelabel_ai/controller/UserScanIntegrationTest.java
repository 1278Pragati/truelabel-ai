package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserScanIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserScanRepository userScanRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private GeminiApiClient geminiApiClient;

    private User user1;
    private User user2;
    private User admin;

    private final String mockOcrJson = """
            {
              "productName": "Berry Granola Crisp",
              "ingredients": [
                {
                  "name": "Rolled Oats",
                  "percentage": 70.0
                },
                {
                  "name": "Dried Berries",
                  "percentage": 15.0
                }
              ],
              "claims": [],
              "composition": {
                "energyKcal": 400.0,
                "proteinG": 8.0,
                "fatG": 12.0,
                "carbohydratesG": 65.0,
                "sugarsG": 14.0,
                "fiberG": 6.0,
                "sodiumMg": 80.0
              }
            }
            """;

    @BeforeEach
    void setUp() {
        userScanRepository.deleteAll();

        String suffix = UUID.randomUUID().toString().substring(0, 8);

        user1 = userRepository.save(User.builder()
                .email("user1_" + suffix + "@example.com")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .displayName("User One")
                .role(Role.USER)
                .build());

        user2 = userRepository.save(User.builder()
                .email("user2_" + suffix + "@example.com")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .displayName("User Two")
                .role(Role.USER)
                .build());

        admin = userRepository.save(User.builder()
                .email("admin_" + suffix + "@example.com")
                .passwordHash(passwordEncoder.encode("AdminPass123!"))
                .displayName("Admin")
                .role(Role.ADMIN)
                .build());
    }

    @Test
    @DisplayName("Scans recorded on both new (201) and deduplicated (200) image uploads, repeat scans create new rows")
    void testRecordingOnNewAndDeduplicatedScans() throws Exception {
        String uniqueName = "Berry Crisp " + UUID.randomUUID();
        String dynamicOcrJson = mockOcrJson.replace("Berry Granola Crisp", uniqueName);

        when(geminiApiClient.generateContentWithVision(anyString(), anyString(), any()))
                .thenReturn(dynamicOcrJson);

        MockMultipartFile image = new MockMultipartFile(
                "image", "label.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'}
        );

        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        // 1. Initial upload creates product (201 Created) and records scan
        mockMvc.perform(multipart("/api/v1/products/upload-image").file(image).with(user1Jwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());

        assertEquals(1, userScanRepository.count());

        // 2. Duplicate upload returns existing product (200 OK) and records repeat scan
        mockMvc.perform(multipart("/api/v1/products/upload-image").file(image).with(user1Jwt))
                .andExpect(status().isOk());

        assertEquals(2, userScanRepository.count());

        // 3. Verify user's scan history endpoint returns both scans newest first
        mockMvc.perform(get("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].productName").value(uniqueName))
                .andExpect(jsonPath("$.content[0].source").value("IMAGE"))
                .andExpect(jsonPath("$.content[1].productName").value(uniqueName));
    }

    @Test
    @DisplayName("Pagination and ordering: newest first with size capped at 100")
    void testPaginationAndOrdering() throws Exception {
        Product p = productRepository.save(Product.builder()
                .productName("Sample Snack")
                .inputType(InputType.IMAGE)
                .build());

        // Create 3 scans spaced out in time
        userScanRepository.save(UserScan.builder()
                .user(user1)
                .product(p)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now().minusMinutes(30))
                .build());

        userScanRepository.save(UserScan.builder()
                .user(user1)
                .product(p)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now().minusMinutes(10))
                .build());

        UserScan newestScan = userScanRepository.save(UserScan.builder()
                .user(user1)
                .product(p)
                .source(InputType.BARCODE)
                .scannedAt(LocalDateTime.now())
                .build());

        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));

        // Page 0, Size 1 -> returns newest first
        mockMvc.perform(get("/api/v1/users/me/scans")
                        .param("page", "0")
                        .param("size", "1")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].scanId").value(newestScan.getId()))
                .andExpect(jsonPath("$.content[0].source").value("BARCODE"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));

        // Size 150 is capped at 100
        mockMvc.perform(get("/api/v1/users/me/scans")
                        .param("size", "150")
                        .with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    @DisplayName("Isolation between users: User cannot see or delete another user's scan")
    void testUserIsolationAndDeletingOtherUserScanReturns404() throws Exception {
        Product p1 = productRepository.save(Product.builder()
                .productName("User 1 Product")
                .inputType(InputType.IMAGE)
                .build());

        Product p2 = productRepository.save(Product.builder()
                .productName("User 2 Product")
                .inputType(InputType.BARCODE)
                .build());

        UserScan scan1 = userScanRepository.save(UserScan.builder()
                .user(user1)
                .product(p1)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now())
                .build());

        UserScan scan2 = userScanRepository.save(UserScan.builder()
                .user(user2)
                .product(p2)
                .source(InputType.BARCODE)
                .scannedAt(LocalDateTime.now())
                .build());

        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));
        var user2Jwt = jwt().jwt(j -> j.subject(user2.getId().toString()));

        // User 1 only sees scan1
        mockMvc.perform(get("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].scanId").value(scan1.getId()))
                .andExpect(jsonPath("$.content[0].productName").value("User 1 Product"));

        // User 2 only sees scan2
        mockMvc.perform(get("/api/v1/users/me/scans").with(user2Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].scanId").value(scan2.getId()))
                .andExpect(jsonPath("$.content[0].productName").value("User 2 Product"));

        // User 1 attempts to delete User 2's scan -> 404 (does not reveal existence)
        mockMvc.perform(delete("/api/v1/users/me/scans/" + scan2.getId()).with(user1Jwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Scan 2 is still intact
        assertEquals(2, userScanRepository.count());

        // User 1 deletes their own scan -> 204 No Content
        mockMvc.perform(delete("/api/v1/users/me/scans/" + scan1.getId()).with(user1Jwt))
                .andExpect(status().isNoContent());

        // User 1 now has 0 scans
        mockMvc.perform(get("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    @DisplayName("DELETE /api/v1/users/me/scans clears only current user's scan history")
    void testClearScanHistory() throws Exception {
        Product p = productRepository.save(Product.builder()
                .productName("Common Product")
                .inputType(InputType.IMAGE)
                .build());

        userScanRepository.save(UserScan.builder()
                .user(user1)
                .product(p)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now())
                .build());

        userScanRepository.save(UserScan.builder()
                .user(user2)
                .product(p)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now())
                .build());

        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));
        var user2Jwt = jwt().jwt(j -> j.subject(user2.getId().toString()));

        // User 1 clears their history -> 204
        mockMvc.perform(delete("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isNoContent());

        // User 1 history is empty
        mockMvc.perform(get("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // User 2 history is unaffected
        mockMvc.perform(get("/api/v1/users/me/scans").with(user2Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("Deleting a product cascades to delete its scan history records")
    void testCascadeOnProductDelete() throws Exception {
        Product product = productRepository.save(Product.builder()
                .productName("Product To Delete")
                .inputType(InputType.IMAGE)
                .build());

        UserScan scan = userScanRepository.save(UserScan.builder()
                .user(user1)
                .product(product)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now())
                .build());

        var user1Jwt = jwt().jwt(j -> j.subject(user1.getId().toString()));
        var adminJwt = jwt().jwt(j -> j.subject(admin.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        // User 1 has 1 scan
        mockMvc.perform(get("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Admin deletes product -> 204 No Content
        mockMvc.perform(delete("/api/v1/products/" + product.getId()).with(adminJwt))
                .andExpect(status().isNoContent());

        // User 1 now has 0 scans (cascaded delete)
        mockMvc.perform(get("/api/v1/users/me/scans").with(user1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
