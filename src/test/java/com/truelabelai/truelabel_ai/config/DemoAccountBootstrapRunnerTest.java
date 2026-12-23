package com.truelabelai.truelabel_ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DemoAccountBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserScanRepository userScanRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    @DisplayName("Runner is gated behind app.demo.enabled=true")
    void testConditionalOnPropertyAnnotation() {
        ConditionalOnProperty annotation = DemoAccountBootstrapRunner.class.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(annotation);
        assertArrayEquals(new String[]{"app.demo.enabled"}, annotation.name());
        assertEquals("true", annotation.havingValue());
    }

    @Test
    @DisplayName("Creates demo user, seeds 5 golden products, and creates scan history entries")
    void testSeedsDemoUserProductsAndScans() {
        AtomicLong productIds = new AtomicLong(1);
        when(userRepository.findByEmailIgnoreCase(DemoAccountBootstrapRunner.DEMO_EMAIL))
                .thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
        when(productRepository.findByContentHash(anyString())).thenReturn(Optional.empty());
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(productIds.getAndIncrement());
            return p;
        });
        when(userScanRepository.findByUserIdOrderByScannedAtDesc(42L)).thenReturn(List.of());

        DemoAccountBootstrapRunner runner = new DemoAccountBootstrapRunner(
                userRepository, productRepository, userScanRepository, passwordEncoder, objectMapper
        );
        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();
        assertEquals(DemoAccountBootstrapRunner.DEMO_EMAIL, savedUser.getEmail());
        assertEquals(Role.USER, savedUser.getRole());
        assertTrue(Boolean.TRUE.equals(savedUser.getEmailVerified()));
        assertTrue(Boolean.TRUE.equals(savedUser.getEnabled()));
        assertTrue(passwordEncoder.matches(DemoAccountBootstrapRunner.DEMO_PASSWORD, savedUser.getPasswordHash()));

        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository, times(5)).save(productCaptor.capture());
        for (Product product : productCaptor.getAllValues()) {
            assertNotNull(product.getProductName());
            assertNotNull(product.getContentHash());
            assertEquals(InputType.IMAGE, product.getInputType());
            assertFalse(product.getIngredients().isEmpty());
        }

        verify(userScanRepository, times(5)).save(any(UserScan.class));
    }

    @Test
    @DisplayName("Second run is idempotent and does not duplicate user, products, or scans")
    void testIdempotentOnRepeatedRun() {
        User existingDemo = User.builder()
                .id(42L)
                .email(DemoAccountBootstrapRunner.DEMO_EMAIL)
                .passwordHash("hashed")
                .role(Role.USER)
                .build();
        Product existingProduct = Product.builder().id(1L).productName("Existing").build();
        UserScan existingScan = UserScan.builder().id(10L).user(existingDemo).product(existingProduct).build();

        when(userRepository.findByEmailIgnoreCase(DemoAccountBootstrapRunner.DEMO_EMAIL))
                .thenReturn(Optional.of(existingDemo));
        when(productRepository.findByContentHash(anyString()))
                .thenReturn(Optional.of(existingProduct));
        when(userScanRepository.findByUserIdOrderByScannedAtDesc(42L))
                .thenReturn(List.of(existingScan));

        DemoAccountBootstrapRunner runner = new DemoAccountBootstrapRunner(
                userRepository, productRepository, userScanRepository, passwordEncoder, objectMapper
        );
        runner.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
        verify(productRepository, never()).save(any());
        verify(userScanRepository, never()).save(any());
    }

    @Test
    @DisplayName("Packaged demo fixtures stay identical to golden test fixtures")
    void testDemoFixturesMatchGoldenFixtures() throws Exception {
        for (String fixture : DemoAccountBootstrapRunner.DEMO_FIXTURES) {
            Path demoPath = Path.of("src/main/resources/demo/products", fixture);
            Path goldenPath = Path.of("src/test/resources/golden/products", fixture);
            assertTrue(Files.exists(demoPath), "Missing demo fixture: " + demoPath);
            assertTrue(Files.exists(goldenPath), "Missing golden fixture: " + goldenPath);
            assertEquals(Files.readString(goldenPath), Files.readString(demoPath),
                    "Demo fixture drifted from golden fixture: " + fixture);
        }
    }
}
