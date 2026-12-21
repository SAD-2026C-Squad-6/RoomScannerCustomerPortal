package com.roomscanner.cp.eventnotification.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * The #78 tables (notices and their suggested providers) on a real PostgreSQL, without the seed loader.
 * A refused statement ends the test's transaction, so it is always the last one.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class NotificationMigrationTest {

    private static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");

    @Autowired
    JdbcTemplate jdbc;

    private UUID event;
    private UUID order;
    private UUID subscription;

    @BeforeEach
    void insertCustomerEventOrderAndSubscription() {
        jdbc.update("INSERT INTO country (country_code, name) VALUES ('AU', 'Australia')");
        jdbc.update("""
                INSERT INTO currency (code, minor_unit_exponent, name)
                VALUES ('AUD', 2, 'Australian dollar'), ('USD', 2, 'US dollar')
                """);
        jdbc.update("INSERT INTO city (city_id, country_code, name, time_zone) VALUES "
                + "('AU-SYD', 'AU', 'Sydney', 'Australia/Sydney')");
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, 'a2@example.com', '+61', '412345602', 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, A2);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", A2);
        event = jdbc.queryForObject("""
                INSERT INTO regional_event (city_id, created_by_account_id, name, description, location, starts_at, ends_at)
                VALUES ('AU-SYD', ?, 'Harbour Lights Festival', 'Test event.', 'Circular Quay', now(), now() + interval '1 day')
                RETURNING event_id
                """, UUID.class, A2);
        order = jdbc.queryForObject("""
                INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in, check_out,
                                           property_time_zone, quantity, adults, children, membership_at_quote,
                                           subtotal_minor, total_minor, currency, room_snapshot)
                VALUES (?, 'provider-1', 'room-1', 'qte_test_1', now(), DATE '2027-03-01', DATE '2027-03-03',
                        'Australia/Sydney', 1, 2, 0, 'STANDARD', 36000, 36000, 'AUD', '{}')
                RETURNING order_id
                """, UUID.class, A2);
        subscription = jdbc.queryForObject("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PENDING_PAYMENT') RETURNING subscription_id
                """, UUID.class, A2);
    }

    @Test
    void everyKindOfNoticeFitsAndABookingCanAlsoBeEmailed() {
        insertEventNotice();
        insertPremiumNotice();
        jdbc.update("""
                INSERT INTO notification (customer_id, kind, order_id, channel, content_snapshot, dedupe_key, published_at)
                VALUES (?, 'BOOKING', ?, 'IN_APP', '{}', 'booking-in-app', now())
                """, A2, order);
        jdbc.update("""
                INSERT INTO notification (customer_id, kind, order_id, channel, content_snapshot, dedupe_key)
                VALUES (?, 'BOOKING', ?, 'EMAIL', '{}', 'booking-email')
                """, A2, order);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE delivery_status = 'PENDING'",
                Integer.class)).isEqualTo(4);
    }

    @Test
    void aNoticeCanBeSentAndRead() {
        UUID notice = insertPremiumNotice();
        assertThat(jdbc.update("""
                UPDATE notification SET delivery_status = 'SENT', delivered_at = now(), read_at = now()
                WHERE notification_id = ?
                """, notice)).isEqualTo(1);
    }

    @Test
    void theSameNoticeIsSavedOnce() {
        insertPremiumNotice();
        assertThatThrownBy(this::insertPremiumNotice)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_notification_dedupe_key");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            kind = 'REVIEW'                                           | ck_notification_kind
            channel = 'SMS'                                           | ck_notification_channel
            delivery_status = 'READ'                                  | ck_notification_delivery_status
            subscription_id = NULL                                    | ck_notification_subject
            kind = 'BOOKING'                                          | ck_notification_subject
            event_id = (SELECT event_id FROM regional_event)          | ck_notification_subject
            published_at = NULL                                       | ck_notification_published_in_app
            channel = 'EMAIL'                                         | ck_notification_published_in_app
            channel = 'EMAIL', published_at = NULL, read_at = now()   | ck_notification_read_in_app
            delivery_status = 'SENT'                                  | ck_notification_sent_has_time
            customer_id = gen_random_uuid()                           | notification_customer_id_fkey
            """)
    void invalidNoticeChangesAreRejected(String change, String rule) {
        UUID notice = insertPremiumNotice();
        reject(rule, "UPDATE notification SET " + change + " WHERE notification_id = ?", notice);
    }

    @ParameterizedTest
    @CsvSource({"favorite_instance_id", "event_version"})
    void anEventNoticeKeepsItsFavouriteAndVersion(String column) {
        UUID notice = insertEventNotice();
        reject("ck_notification_event_source",
                "UPDATE notification SET " + column + " = NULL WHERE notification_id = ?", notice);
    }

    @Test
    void anEventNoticeHasTwoSuggestionsAtMost() {
        UUID notice = insertEventNotice();
        jdbc.update(suggestionInsert(), notice, 1, "provider-1");
        jdbc.update(suggestionInsert(), notice, 2, "provider-2");
        reject("ck_notification_suggestion_rank", suggestionInsert(), notice, 3, "provider-3");
    }

    @Test
    void aProviderIsSuggestedOncePerNotice() {
        UUID notice = insertEventNotice();
        jdbc.update(suggestionInsert(), notice, 1, "provider-1");
        reject("uq_notification_suggestion_provider", suggestionInsert(), notice, 2, "provider-1");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            provider_type = 'CASTLE'   | ck_notification_suggestion_provider_type
            room_type = 'SUITE'        | ck_notification_suggestion_room_type
            overall_rating = 0.5       | ck_notification_suggestion_rating
            overall_rating = 5.5       | ck_notification_suggestion_rating
            nightly_amount_minor = 0   | ck_notification_suggestion_price
            currency = 'EUR'           | notification_suggestion_currency_fkey
            """)
    void invalidSuggestionChangesAreRejected(String change, String rule) {
        UUID notice = insertEventNotice();
        jdbc.update(suggestionInsert(), notice, 1, "provider-1");
        reject(rule, "UPDATE notification_suggestion SET " + change + " WHERE notification_id = ?", notice);
    }

    private UUID insertPremiumNotice() {
        return jdbc.queryForObject("""
                INSERT INTO notification (customer_id, kind, subscription_id, channel, content_snapshot, dedupe_key, published_at)
                VALUES (?, 'SUBSCRIPTION', ?, 'IN_APP', '{}', 'premium-in-app', now()) RETURNING notification_id
                """, UUID.class, A2, subscription);
    }

    private UUID insertEventNotice() {
        return jdbc.queryForObject("""
                INSERT INTO notification (customer_id, kind, event_id, favorite_instance_id, event_version, channel,
                                          content_snapshot, dedupe_key, published_at)
                VALUES (?, 'EVENT', ?, gen_random_uuid(), 1, 'IN_APP', '{}', 'event-in-app', now()) RETURNING notification_id
                """, UUID.class, A2, event);
    }

    /** A hotel without ratings, logo or room details: those columns may be empty. */
    private static String suggestionInsert() {
        return "INSERT INTO notification_suggestion (notification_id, rank, provider_id, provider_name, provider_type, "
                + "nightly_amount_minor, currency) VALUES (?, ?, ?, 'Harborview Hostel', 'MOTEL_HOSTEL', 12000, 'AUD')";
    }

    /** The database refuses the statement, and names the rule we expect. */
    private void reject(String rule, String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("\"" + rule + "\"");
    }
}
