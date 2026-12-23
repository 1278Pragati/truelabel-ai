package com.truelabelai.truelabel_ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class BaseIT {

    protected static final PostgreSQLContainer<?> postgres;

    static {
        PostgreSQLContainer<?> container = null;
        try {
            if (DockerClientFactory.instance().isDockerAvailable()) {
                container = new PostgreSQLContainer<>("postgres:16-alpine");
                container.start();
            }
        } catch (Throwable ignored) {
            container = null;
        }
        postgres = container;
    }

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        if (postgres != null && postgres.isRunning()) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        } else {
            registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:5432/truelabel_test_db");
            registry.add("spring.datasource.username", () -> "postgres");
            registry.add("spring.datasource.password", () -> "postgres");
        }
        registry.add("gemini.api.key", () -> "test-key-mocked");
        registry.add("jwt.secret", () -> "a".repeat(64));
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected ProductRepository productRepository;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected UserScanRepository userScanRepository;

    @Autowired
    protected AiReportRepository aiReportRepository;

    @Autowired
    protected UserProfileRepository userProfileRepository;

    @MockitoBean
    protected GeminiApiClient geminiApiClient;

    @Autowired
    protected org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;

    protected User createTestUser(String email, Role role) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash("dummy-hash")
                .displayName("Test User")
                .role(role)
                .build());
    }

    protected String createJwtToken(User user) {
        java.time.Instant now = java.time.Instant.now();
        org.springframework.security.oauth2.jwt.JwtClaimsSet claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                .issuer("truelabel-ai")
                .audience(java.util.List.of("truelabel-api"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .claim("displayName", user.getDisplayName() != null ? user.getDisplayName() : "")
                .claim("tv", user.getTokenVersion() != null ? user.getTokenVersion() : 0)
                .build();
        org.springframework.security.oauth2.jwt.JwsHeader header = org.springframework.security.oauth2.jwt.JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
        return jwtEncoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    protected String createAdminToken() {
        return createJwtToken(createTestUser("admin" + System.nanoTime() + "@truelabel.ai", Role.ADMIN));
    }

    protected String createUserToken() {
        return createJwtToken(createTestUser("user" + System.nanoTime() + "@truelabel.ai", Role.USER));
    }

    @AfterEach
    void cleanUpDatabase() {
        // Clear relational data in reverse-dependency order
        userScanRepository.deleteAll();
        aiReportRepository.deleteAll();
        userProfileRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }
}
