package com.roomscanner.cp.bookingpayment.repository;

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
 * The #75 tables (reference data, orders, payments, commands, mirrors, payouts, outbox, Kafka requests) on a real
 * PostgreSQL, without the seed loader. A refused statement ends the test's transaction, so it is always the last one.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class BookingPaymentMigrationTest {

    private static final UUID A1 = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired
    JdbcTemplate jdbc;

    private UUID order;

    @BeforeEach
    void insertCustomerAndOrder() {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, 'a1@example.com', '+61', '412345601', 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, A1);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", A1);
        order = insertOrder("qte_test_1");
    }

    @Test
    void aCancelledBookingWithItsPayoutAndARejectedOrderBothFit() {
        UUID payment = insertSucceededPayment(order, "pi_test_1");
        jdbc.update("INSERT INTO booking_command (order_id, kind, status, resolved_at) VALUES (?, 'CREATE', 'ACCEPTED', now())", order);
        jdbc.update("""
                INSERT INTO booking_mirror (booking_ref, order_id, booking_status, partner_version, original_payment_ref,
                                            cancelled_by, confirmed_at, cancelled_at)
                VALUES ('bkg_test_1', ?, 'CANCELLED', 3, 'pi_test_1', 'CUSTOMER', now(), now())
                """, order);
        jdbc.update("""
                INSERT INTO return_payout (payment_id, booking_ref, payout_ref, amount_minor, currency, status, partner_version)
                VALUES (?, 'bkg_test_1', 'po_test_1', 36000, 'AUD', 'SUCCEEDED', 5)
                """, payment);

        // Rejected after payment: no booking was created, so the payout has no booking_ref.
        UUID rejected = insertOrder("qte_test_2");
        UUID rejectedPayment = insertSucceededPayment(rejected, "pi_test_2");
        jdbc.update("""
                INSERT INTO return_payout (payment_id, amount_minor, currency, status, partner_version)
                VALUES (?, 36000, 'AUD', 'PENDING', 1)
                """, rejectedPayment);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM return_payout", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM booking_order WHERE order_id = ?", String.class, order))
                .isEqualTo("DRAFT");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "check_out = check_in", "quantity = 0", "quantity = 4", "adults = 0", "children = -1",
            "total_minor = 1", "discount_minor = -1", "discount_package_id = 'pkg_test'",
            "status = 'CONFIRMED'", "membership_at_quote = 'GOLD'"
    })
    void invalidOrderChangesAreRejected(String change) {
        reject("23514", "UPDATE booking_order SET " + change + " WHERE order_id = ?", order);
    }

    @Test
    void aQuoteMakesOnlyOneOrder() {
        reject("23505", orderInsert(), A1, "qte_test_1");
    }

    /** The orders from before the column, and the test data: Team 11 refuses a booking without a name. */
    @Test
    void anOrderAlwaysHasTheNameOfAGuest() {
        assertThat(jdbc.queryForObject("SELECT guest_name FROM booking_order WHERE order_id = ?", String.class, order))
                .isEqualTo("Guest");
        reject("23514", "UPDATE booking_order SET guest_name = '  ' WHERE order_id = ?", order);
    }

    @Test
    void theNameOfTheGuestCantBeTakenAway() {
        reject("23502", "UPDATE booking_order SET guest_name = NULL WHERE order_id = ?", order);
    }

    @Test
    void moneyNeedsAKnownCurrency() {
        reject("23503", "UPDATE booking_order SET currency = 'EUR' WHERE order_id = ?", order);
    }

    @Test
    void aFailedPaymentCanBeRetriedButOnlyOneAttemptIsOpen() {
        jdbc.update(paymentInsert("FAILED"), order, UUID.randomUUID());
        jdbc.update(paymentInsert("CREATED"), order, UUID.randomUUID());
        reject("23505", paymentInsert("PENDING"), order, UUID.randomUUID());
    }

    @Test
    void aPaymentIsForAnOrderOrASubscription() {
        reject("23514", """
                INSERT INTO payment_attempt (gateway, idempotency_key, amount_minor, currency)
                VALUES ('STRIPE_SANDBOX', gen_random_uuid(), 36000, 'AUD')
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "status = 'SUCCEEDED'", "checkout_session_id = 'cs_test'", "status = 'PAID'", "amount_minor = 0"
    })
    void invalidPaymentChangesAreRejected(String change) {
        jdbc.update(paymentInsert("CREATED"), order, UUID.randomUUID());
        reject("23514", "UPDATE payment_attempt SET " + change + " WHERE order_id = ?", order);
    }

    @Test
    void anOrderIsCreatedAtPpOnlyOnce() {
        jdbc.update("INSERT INTO booking_command (order_id, kind, status) VALUES (?, 'CREATE', 'UNKNOWN')", order);
        reject("23505", "INSERT INTO booking_command (order_id, kind) VALUES (?, 'CREATE')", order);
    }

    @Test
    void aRefusedCancelCanBeAskedAgainButOnlyOneWaits() {
        jdbc.update("INSERT INTO booking_command (order_id, kind, status) VALUES (?, 'CANCEL', 'REJECTED')", order);
        jdbc.update("INSERT INTO booking_command (order_id, kind) VALUES (?, 'CANCEL')", order);
        reject("23505", "INSERT INTO booking_command (order_id, kind, status) VALUES (?, 'CANCEL', 'SENT')", order);
    }

    @Test
    void aKafkaRequestBelongsToOneCommand() {
        UUID request = jdbc.queryForObject("""
                INSERT INTO kafka_request (topic, reply_topic, operation, aggregate_type, aggregate_key, payload)
                VALUES ('pp.requests', 'pp.responses', 'booking.create', 'BOOKING_ORDER', ?, '{}')
                RETURNING request_id
                """, UUID.class, order.toString());
        jdbc.update("INSERT INTO booking_command (order_id, kind, request_id) VALUES (?, 'CREATE', ?)", order, request);
        reject("23505", "INSERT INTO booking_command (order_id, kind, request_id) VALUES (?, 'CANCEL', ?)", order, request);
    }

    @Test
    void aRepliedRequestRecordsWhen() {
        reject("23514", """
                INSERT INTO kafka_request (topic, reply_topic, operation, aggregate_type, aggregate_key, payload, status)
                VALUES ('pp.requests', 'pp.responses', 'booking.create', 'BOOKING_ORDER', 'x', '{}', 'REPLIED')
                """);
    }

    @Test
    void anOrderHasOneMirror() {
        jdbc.update(mirrorInsert("bkg_test_1", "PENDING_APPROVAL"), order);
        reject("23505", mirrorInsert("bkg_test_2", "PENDING_APPROVAL"), order);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONFIRMED", "CANCELLED", "ON_HOLD"})
    void aMirrorStatusNeedsItsDetails(String status) {
        reject("23514", mirrorInsert("bkg_test_1", status), order);
    }

    @Test
    void onlyOnePayoutIsInProgressOrPaidPerPayment() {
        UUID payment = insertSucceededPayment(order, "pi_test_1");
        jdbc.update(payoutInsert("FAILED"), payment);
        jdbc.update(payoutInsert("PENDING"), payment);
        reject("23505", payoutInsert("PENDING"), payment);
    }

    @Test
    void aPaidPayoutHasItsReference() {
        UUID payment = insertSucceededPayment(order, "pi_test_1");
        reject("23514", payoutInsert("SUCCEEDED"), payment);
    }

    @Test
    void theSameOutboxWorkIsSavedOnce() {
        String insert = """
                INSERT INTO core_outbox (aggregate_type, aggregate_key, aggregate_version, event_type, payload)
                VALUES ('NOTIFICATION', 'n-1', 1, 'SEND_EMAIL', '{}')
                """;
        jdbc.update(insert);
        assertThat(jdbc.queryForObject("SELECT attempt_count FROM core_outbox", Integer.class)).isZero();
        reject("23505", insert);
    }

    private UUID insertOrder(String quoteId) {
        return jdbc.queryForObject(orderInsert() + " RETURNING order_id", UUID.class, A1, quoteId);
    }

    private static String orderInsert() {
        return """
                INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in,
                                           check_out, property_time_zone, quantity, adults, children,
                                           membership_at_quote, subtotal_minor, total_minor, currency, room_snapshot)
                VALUES (?, 'prv_seed_p3', 'room_seed_p3', ?, now() + interval '15 minutes', DATE '2027-01-10',
                        DATE '2027-01-13', 'Australia/Sydney', 1, 2, 1, 'STANDARD', 36000, 36000, 'AUD', '{}')
                """;
    }

    private UUID insertSucceededPayment(UUID orderId, String gatewayRef) {
        return jdbc.queryForObject("""
                INSERT INTO payment_attempt (order_id, gateway, gateway_payment_ref, idempotency_key, amount_minor,
                                             currency, status, succeeded_at)
                VALUES (?, 'STRIPE_SANDBOX', ?, gen_random_uuid(), 36000, 'AUD', 'SUCCEEDED', now())
                RETURNING payment_id
                """, UUID.class, orderId, gatewayRef);
    }

    private static String paymentInsert(String status) {
        return "INSERT INTO payment_attempt (order_id, gateway, idempotency_key, amount_minor, currency, status) "
                + "VALUES (?, 'STRIPE_SANDBOX', ?, 36000, 'AUD', '" + status + "')";
    }

    private static String mirrorInsert(String bookingRef, String status) {
        return "INSERT INTO booking_mirror (booking_ref, order_id, booking_status, partner_version, original_payment_ref) "
                + "VALUES ('" + bookingRef + "', ?, '" + status + "', 1, 'pi_test_1')";
    }

    private static String payoutInsert(String status) {
        return "INSERT INTO return_payout (payment_id, amount_minor, currency, status, partner_version) "
                + "VALUES (?, 36000, 'AUD', '" + status + "', 4)";
    }

    private void reject(String sqlState, String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        failure -> assertThat(failure.getSQLState()).isEqualTo(sqlState));
    }
}
