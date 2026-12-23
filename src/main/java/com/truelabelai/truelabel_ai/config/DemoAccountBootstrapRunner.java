package com.truelabelai.truelabel_ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.util.ContentHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Seeds a read-ready demo account ({@value #DEMO_EMAIL}) and sample golden products
 * with scan history entries so the History and Compare views have data out of the box.
 * Disabled by default; enable only by setting {@code DEMO_MODE=true} ({@code app.demo.enabled=true}).
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoAccountBootstrapRunner implements ApplicationRunner {

    public static final String DEMO_EMAIL = "demo@truelabel.app";
    public static final String DEMO_PASSWORD = "DemoUser2026!";

    // Copies of fixtures from src/test/resources/golden/products/ packaged under src/main/resources/demo/products/
    public static final List<String> DEMO_FIXTURES = List.of(
            "full_data_safe.json",
            "full_data_unsafe.json",
            "indian_label_ins.json",
            "plant_milk_product.json",
            "cocoa_butter_chocolate.json"
    );

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final UserScanRepository userScanRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        log.warn("DEMO_MODE is enabled: ensuring demo account '{}' and sample catalog products are seeded. Do not enable in production unless intentional.",
                DEMO_EMAIL);

        User demoUser = userRepository.findByEmailIgnoreCase(DEMO_EMAIL)
                .orElseGet(() -> {
                    User user = User.builder()
                            .email(DEMO_EMAIL)
                            .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                            .displayName("Demo User")
                            .role(Role.USER)
                            .enabled(true)
                            .emailVerified(true)
                            .build();
                    User saved = userRepository.save(user);
                    log.info("Created demo user account (id={})", saved.getId());
                    return saved;
                });

        List<Product> seededProducts = new ArrayList<>();
        for (String fixture : DEMO_FIXTURES) {
            Product loaded = loadProductFixture(fixture);
            if (loaded == null) {
                continue;
            }
            Product product = productRepository.findByContentHash(loaded.getContentHash())
                    .orElseGet(() -> {
                        Product saved = productRepository.save(loaded);
                        log.info("Seeded demo product '{}' (id={})", saved.getProductName(), saved.getId());
                        return saved;
                    });
            seededProducts.add(product);
        }

        if (demoUser.getId() != null
                && userScanRepository.findByUserIdOrderByScannedAtDesc(demoUser.getId()).isEmpty()
                && !seededProducts.isEmpty()) {
            LocalDateTime baseTime = LocalDateTime.now().minusMinutes(seededProducts.size() * 5L);
            for (int i = 0; i < seededProducts.size(); i++) {
                UserScan scan = UserScan.builder()
                        .user(demoUser)
                        .product(seededProducts.get(i))
                        .source(InputType.IMAGE)
                        .scannedAt(baseTime.plusMinutes(i * 5L))
                        .build();
                userScanRepository.save(scan);
            }
            log.info("Seeded {} demo scan history entries for demo user (id={})", seededProducts.size(), demoUser.getId());
        }
    }

    private Product loadProductFixture(String fixtureName) {
        ClassPathResource resource = new ClassPathResource("demo/products/" + fixtureName);
        if (!resource.exists()) {
            log.warn("Demo product fixture not found on classpath: demo/products/{}", fixtureName);
            return null;
        }
        try (InputStream is = resource.getInputStream()) {
            Product product = objectMapper.readValue(is, Product.class);
            if (product.getIngredients() != null) {
                for (int i = 0; i < product.getIngredients().size(); i++) {
                    Ingredient ing = product.getIngredients().get(i);
                    if (ing != null && ing.getOrderIndex() == null) {
                        ing.setOrderIndex(i + 1);
                    }
                }
            }
            product.setInputType(InputType.IMAGE);
            product.setContentHash(ContentHasher.hash(
                    product.getProductName(),
                    product.getIngredients(),
                    product.getComposition()
            ));
            product.updateCategoryNormalized();
            return product;
        } catch (IOException e) {
            log.error("Failed to load demo product fixture {}: {}", fixtureName, e.getMessage(), e);
            return null;
        }
    }
}
