package com.roomscanner.cp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** The seed data (#30): the app starts in dev mode on an empty PostgreSQL, so Flyway loads db/seed/core. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class SeedDataTest {

    // Table -> number of rows in the seed-data plan (docs/data/32-seed-data-plan.md).
    private static final Map<String, Integer> EXPECTED_ROWS = Map.of(
            "country", 249,
            "currency", 3,
            "city", 4);

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Flyway flyway;

    @Test
    void everyPlannedRowIsLoaded() {
        assertThat(countRows()).isEqualTo(EXPECTED_ROWS);
    }

    @Test
    void loadingTwiceChangesNothing() {
        // Flyway forgets the seed files (they have no version), so it runs all of them again.
        int seedFiles = jdbc.update("DELETE FROM flyway_schema_history WHERE version IS NULL");
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(seedFiles).isPositive();

        assertThat(countRows()).isEqualTo(EXPECTED_ROWS);
    }

    @Test
    void aSeededDatabaseStillOpensWithoutTheDevProfile() {
        // The same settings, but without the seed folder, as in Docker. validate() throws if Flyway would refuse to start.
        Flyway.configure().configuration(flyway.getConfiguration())
                .locations("classpath:db/migration/core")
                .load()
                .validate();
    }

    private Map<String, Integer> countRows() {
        Map<String, Integer> rows = new LinkedHashMap<>();
        for (String table : EXPECTED_ROWS.keySet()) {
            rows.put(table, jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class));
        }
        return rows;
    }
}
