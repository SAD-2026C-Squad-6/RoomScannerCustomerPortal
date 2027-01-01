package com.roomscanner.cp;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.account.api.DevCustomerLookup;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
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
    private static final Map<String, Integer> EXPECTED_ROWS = Map.ofEntries(
            entry("country", 249),
            entry("currency", 3),
            entry("city", 20),
            entry("account", 8),
            entry("customer", 7),
            entry("sso_identity", 1),
            entry("activation_token", 1),
            entry("premium_subscription", 2),
            entry("payment_attempt", 48), // 46 bookings and 2 memberships
            entry("regional_event", 5),
            entry("event_favorite", 2),
            entry("booking_order", 46),
            entry("booking_command", 45),
            entry("booking_mirror", 41),
            entry("return_payout", 3),
            entry("notification", 9),
            entry("notification_suggestion", 2));

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Flyway flyway;

    @Autowired
    DevCustomerLookup devCustomer;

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

    @Test
    void theDevUserIsTheSeededLivParker() {
        assertThat(devCustomer.activeCustomerId())
                .contains(UUID.fromString("10000000-0000-4000-8000-000000000001"));
    }

    @Test
    void everyLocalAccountHasItsOwnPasswordHash() {
        // 19456, 2 and 1 are the Argon2id settings on card #30.
        assertThat(jdbc.queryForObject("""
                SELECT count(DISTINCT password_hash) FROM account
                WHERE auth_method = 'LOCAL' AND password_hash LIKE '$argon2id$v=19$m=19456,t=2,p=1$%'
                """, Integer.class)).isEqualTo(7);
    }

    @Test
    void onlyThePremiumAccountIsPremiumNow() {
        assertThat(jdbc.queryForList("""
                SELECT email_normalized FROM premium_subscription JOIN account ON account_id = customer_id
                WHERE purchase_status = 'PAID' AND starts_at <= now() AND now() < ends_at
                """, String.class)).containsExactly("premium@example.com");
    }

    @Test
    void fourEventsArePublishedAndOneIsOnRightNow() {
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM regional_event WHERE status = 'PUBLISHED'", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForList("""
                SELECT name FROM regional_event
                WHERE status = 'PUBLISHED' AND starts_at <= now() AND now() < ends_at
                """, String.class)).containsExactly("Yarra Riverside Food Week");
    }

    @Test
    void noFavouriteNoticeIsDueAndTheNextOneIsAtMidnightInSydney() {
        // A due notice would be sent for real as soon as the app starts.
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM event_favorite WHERE notified_at IS NULL AND notify_at <= now()
                """, Integer.class)).isZero();
        assertThat(jdbc.queryForList("""
                SELECT to_char(notify_at AT TIME ZONE 'Australia/Sydney', 'HH24:MI') FROM event_favorite
                WHERE notified_at IS NULL
                """, String.class)).containsExactly("00:00");
    }

    @Test
    void livParkerHasABookingInEveryState() {
        // Order status, Team 11's booking status, return payout status; "-" when there is none.
        assertThat(jdbc.queryForList("""
                SELECT concat_ws(' ', o.status, coalesce(m.booking_status, '-'), coalesce(r.status, '-'))
                FROM booking_order o
                JOIN account a ON a.account_id = o.customer_id
                JOIN payment_attempt p ON p.order_id = o.order_id
                LEFT JOIN booking_mirror m ON m.order_id = o.order_id
                LEFT JOIN return_payout r ON r.payment_id = p.payment_id
                WHERE a.email_normalized = 'liv.parker@example.com'
                ORDER BY o.quote_id
                """, String.class)).containsExactly(
                "DRAFT - -",
                "PAID - -",
                "SENT - -",
                "UNKNOWN - -",
                "REJECTED - PENDING",
                "ACCEPTED PENDING_APPROVAL -",
                "ACCEPTED CONFIRMED -",
                "ACCEPTED CONFIRMED -",
                "ACCEPTED CONFIRMED -",
                "ACCEPTED CONFIRMED -",
                "ACCEPTED CANCELLED SUCCEEDED",
                "ACCEPTED CANCELLED FAILED");
    }

    @Test
    void paymentsAndPayoutsMatchTheirOrder() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM booking_order o
                JOIN payment_attempt p ON p.order_id = o.order_id
                LEFT JOIN return_payout r ON r.payment_id = p.payment_id
                WHERE (p.amount_minor, p.currency) <> (o.total_minor, o.currency)
                   OR (r.amount_minor, r.currency) <> (o.total_minor, o.currency)
                """, Integer.class)).isZero();
        assertThat(jdbc.queryForList("""
                SELECT concat_ws(' ', subtotal_minor, discount_minor, total_minor, currency) FROM booking_order
                WHERE membership_at_quote = 'PREMIUM'
                """, String.class)).containsExactly("32000 3200 28800 USD");
    }

    @Test
    void everyRoomPriceIsInUsd() {
        assertThat(jdbc.queryForList("""
                SELECT currency FROM booking_order UNION SELECT currency FROM notification_suggestion
                """, String.class)).containsExactly("USD");
    }

    @Test
    void nothingIsWaitingToBeSent() {
        // Waiting rows would go to Team 11 or to customers for real as soon as the app starts.
        assertThat(jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM kafka_request) + (SELECT count(*) FROM core_outbox)
                     + (SELECT count(*) FROM booking_command WHERE status = 'QUEUED')
                     + (SELECT count(*) FROM notification WHERE delivery_status = 'PENDING')
                """, Integer.class)).isZero();
    }

    @Test
    void theBellShowsTheUnreadInAppNotices() {
        assertThat(jdbc.queryForList("""
                SELECT email_normalized || ' ' || count(*) FROM notification
                JOIN account ON account_id = customer_id
                WHERE channel = 'IN_APP' AND read_at IS NULL
                GROUP BY email_normalized
                """, String.class)).containsExactlyInAnyOrder(
                "liv.parker@example.com 2", "premium@example.com 1", "expired@example.com 1");
    }

    @Test
    void everyNoticeHasATitleATextAndTheDetailsOfItsKind() {
        // ?& = the JSON has all of these fields. Doubled, because a single ? is a parameter in JDBC.
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification
                WHERE content_snapshot ??& CASE kind
                    WHEN 'EVENT' THEN ARRAY['title', 'body', 'event', 'searchLink']
                    WHEN 'BOOKING' THEN ARRAY['title', 'body', 'booking']
                    ELSE ARRAY['title', 'body', 'subscription'] END
                """, Integer.class)).isEqualTo(9);
    }

    private Map<String, Integer> countRows() {
        Map<String, Integer> rows = new LinkedHashMap<>();
        for (String table : EXPECTED_ROWS.keySet()) {
            rows.put(table, jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class));
        }
        return rows;
    }
}
