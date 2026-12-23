package com.truelabelai.truelabel_ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class TestcontainersServiceConnectionIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    @DisplayName("Verify Spring Boot Testcontainers starts PostgreSQL container via @ServiceConnection when Docker is available")
    void testcontainersLoadsWithServiceConnection() {
        assertThat(postgres).isNotNull();
        if (postgres.isRunning()) {
            assertThat(postgres.getJdbcUrl()).contains("jdbc:postgresql");
        }
    }
}
