package com.truelabelai.truelabel_ai;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayMigrationIT extends BaseIT {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Scenario 9: Flyway migrations apply cleanly to an empty DB and Hibernate validation passes")
    void flywayMigrationsApplyCleanlyAndHibernateValidates() {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied).isNotEmpty();
        assertThat(applied.length).isGreaterThanOrEqualTo(9);

        for (MigrationInfo info : applied) {
            assertThat(info.getState())
                    .withFailMessage("Migration %s failed with state %s", info.getScript(), info.getState())
                    .isEqualTo(MigrationState.SUCCESS);
        }

        // Verify key tables exist in database schema
        Integer productTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'products' AND table_schema = 'public'",
                Integer.class
        );
        assertThat(productTableCount).isEqualTo(1);

        Integer scansTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'user_scans' AND table_schema = 'public'",
                Integer.class
        );
        assertThat(scansTableCount).isEqualTo(1);

        Integer profileTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'user_profiles' AND table_schema = 'public'",
                Integer.class
        );
        assertThat(profileTableCount).isEqualTo(1);

        Integer reportsTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'ai_reports' AND table_schema = 'public'",
                Integer.class
        );
        assertThat(reportsTableCount).isEqualTo(1);
    }
}
