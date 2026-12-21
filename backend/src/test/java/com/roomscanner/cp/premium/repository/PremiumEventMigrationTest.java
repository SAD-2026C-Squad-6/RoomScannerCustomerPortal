package com.roomscanner.cp.premium.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.TestcontainersConfiguration;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * The #77 tables (Premium periods, regional events, favourites) on a real PostgreSQL, without the seed loader.
 * A refused statement ends the test's transaction, so it is always the last one.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class PremiumEventMigrationTest {

    private static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID A8 = UUID.fromString("10000000-0000-4000-8000-000000000008");

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void insertCustomerAdminAndCity() {
        jdbc.update("INSERT INTO country (country_code, name) VALUES ('AU', 'Australia')");
        jdbc.update("INSERT INTO currency (code, minor_unit_exponent, name) VALUES ('USD', 2, 'US dollar')");
        jdbc.update("INSERT INTO city (city_id, country_code, name, time_zone) VALUES "
                + "('AU-SYD', 'AU', 'Sydney', 'Australia/Sydney')");
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, 'a2@example.com', '+61', '412345602', 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now()),
                       (?, 'a8@example.com', '+61', '412345608', 'LOCAL', '$argon2id$test-only', 'ADMIN', 'ACTIVE', now())
                """, A2, A8);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", A2);
    }

    @Test
    void aRenewalStartsWhereThePreviousPeriodEndsAndIsPaidThroughPaymentAttempt() {
        paid("now() - interval '1 year'", "now()");
        paid("now()", "now() + interval '1 year'");
        UUID pending = jdbc.queryForObject("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PENDING_PAYMENT') RETURNING subscription_id
                """, UUID.class, A2);
        jdbc.update("""
                INSERT INTO payment_attempt (subscription_id, gateway, idempotency_key, amount_minor, currency)
                VALUES (?, 'STRIPE_SANDBOX', gen_random_uuid(), 10000, 'USD')
                """, pending);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM premium_subscription WHERE customer_id = ?",
                Integer.class, A2)).isEqualTo(3);
    }

    @Test
    void paidPeriodsOfOneCustomerNeverOverlap() {
        paid("now() - interval '1 month'", "now() + interval '11 months'");
        reject("23P01", paidInsert("now()", "now() + interval '1 year'"), A2);
    }

    @Test
    void onlyOnePurchaseWaitsForPayment() {
        String pending = """
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PENDING_PAYMENT')
                """;
        jdbc.update(pending, A2);
        reject("23505", pending, A2);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "purchase_status = 'PENDING_PAYMENT'", "starts_at = NULL", "ends_at = starts_at",
            "payment_ref = NULL", "amount_minor = 5000", "purchase_status = 'ACTIVE'"
    })
    void invalidPaidPeriodChangesAreRejected(String change) {
        UUID id = paid("now()", "now() + interval '1 year'");
        reject("23514", "UPDATE premium_subscription SET " + change + " WHERE subscription_id = ?", id);
    }

    @Test
    void aPremiumPaymentIsAlwaysUsd100() {
        UUID id = paid("now()", "now() + interval '1 year'");
        reject("23514", """
                INSERT INTO payment_attempt (subscription_id, gateway, idempotency_key, amount_minor, currency)
                VALUES (?, 'STRIPE_SANDBOX', gen_random_uuid(), 9900, 'USD')
                """, id);
    }

    @Test
    void aCustomerFavouritesAnEventOnce() {
        UUID event = insertEvent("now() + interval '100 days'", "now() + interval '107 days'");
        jdbc.update(favoriteInsert(), A2, event);
        reject("23505", favoriteInsert(), A2, event);
    }

    @Test
    void aFavouriteIsNeverScheduledBeforeItWasMade() {
        UUID event = insertEvent("now() + interval '100 days'", "now() + interval '107 days'");
        reject("23514", """
                INSERT INTO event_favorite (customer_id, event_id, notify_at, scheduled_event_version)
                VALUES (?, ?, now() - interval '1 day', 1)
                """, A2, event);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ends_at = starts_at", "status = 'DELETED'", "version = 0"})
    void invalidEventChangesAreRejected(String change) {
        UUID event = insertEvent("now() + interval '1 day'", "now() + interval '2 days'");
        reject("23514", "UPDATE regional_event SET " + change + " WHERE event_id = ?", event);
    }

    @Test
    void anEventIsInAKnownCity() {
        reject("23503", """
                INSERT INTO regional_event (city_id, created_by_account_id, name, description, location, starts_at, ends_at)
                VALUES ('AU-XXX', ?, 'Test', 'Test', 'Test', now(), now() + interval '1 day')
                """, A8);
    }

    private UUID paid(String startsAt, String endsAt) {
        return jdbc.queryForObject(paidInsert(startsAt, endsAt) + " RETURNING subscription_id", UUID.class, A2);
    }

    private static String paidInsert(String startsAt, String endsAt) {
        return "INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status, "
                + "starts_at, ends_at, payment_ref) VALUES (?, gen_random_uuid(), 10000, 'USD', 'PAID', "
                + startsAt + ", " + endsAt + ", 'pi_test')";
    }

    private UUID insertEvent(String startsAt, String endsAt) {
        return jdbc.queryForObject("""
                INSERT INTO regional_event (city_id, created_by_account_id, name, description, location, starts_at, ends_at)
                VALUES ('AU-SYD', ?, 'Harbour Lights Festival', 'Test event.', 'Circular Quay', %s, %s)
                RETURNING event_id
                """.formatted(startsAt, endsAt), UUID.class, A8);
    }

    private static String favoriteInsert() {
        return "INSERT INTO event_favorite (customer_id, event_id, notify_at, scheduled_event_version) "
                + "VALUES (?, ?, now() + interval '30 days', 1)";
    }

    private void reject(String sqlState, String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        failure -> assertThat(failure.getSQLState()).isEqualTo(sqlState));
    }
}
