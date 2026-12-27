package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Two reminder schedulers claiming at the same moment (#136). The data is really saved, because the second one works
 * in its own transaction and couldn't see it otherwise.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class EventClaimTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z");
    private static final UUID CUSTOMER = UUID.fromString("13600000-0000-4000-8000-000000000001");

    @Autowired
    EventApi events;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate transaction;

    @BeforeEach
    void saveThreeDueFavourites() {
        deleteAll();
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, 'claim@example.com', '+61', '412345636', 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, CUSTOMER);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", CUSTOMER);
        for (int i = 0; i < 3; i++) {
            UUID event = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO regional_event (event_id, city_id, created_by_account_id, name, description, location,
                                                starts_at, ends_at)
                    VALUES (?, 'AU-SYD', ?, 'Festival', '', 'Somewhere', '2026-12-30T00:00Z', '2026-12-31T00:00Z')
                    """, event, CUSTOMER);
            jdbc.update("""
                    INSERT INTO event_favorite (customer_id, event_id, created_at, notify_at, scheduled_event_version)
                    VALUES (?, ?, '2026-12-20T08:00Z', '2026-12-20T08:00Z', 1)
                    """, CUSTOMER, event);
        }
    }

    @AfterEach
    void deleteAll() {
        jdbc.update("DELETE FROM event_favorite WHERE customer_id = ?", CUSTOMER);
        jdbc.update("DELETE FROM regional_event WHERE created_by_account_id = ?", CUSTOMER);
        jdbc.update("DELETE FROM customer WHERE customer_id = ?", CUSTOMER);
        jdbc.update("DELETE FROM account WHERE account_id = ?", CUSTOMER);
    }

    @Test
    void twoSchedulersAtOnceNeverGetTheSameFavourite() {
        transaction.executeWithoutResult(open -> {
            List<UUID> first = ids(events.claimDueFavorites(NOW, 2));
            // The first claim isn't committed yet. The second scheduler takes what is left, without waiting for it.
            List<UUID> second = CompletableFuture.supplyAsync(() -> ids(events.claimDueFavorites(NOW, 10)))
                    .orTimeout(10, TimeUnit.SECONDS).join();

            assertThat(first).hasSize(2);
            assertThat(second).hasSize(1).doesNotContainAnyElementsOf(first);
        });
        assertThat(events.claimDueFavorites(NOW, 10)).isEmpty();
    }

    private static List<UUID> ids(List<DueFavorite> due) {
        return due.stream().map(DueFavorite::favoriteId).toList();
    }
}
