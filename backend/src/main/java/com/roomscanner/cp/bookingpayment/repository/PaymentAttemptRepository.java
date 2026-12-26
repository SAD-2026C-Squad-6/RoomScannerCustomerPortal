package com.roomscanner.cp.bookingpayment.repository;

import com.roomscanner.cp.shared.money.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Payments against Stripe, and what a payment changes on its order (#79 part 2). The database itself refuses a second
 * open or paid attempt for one order or one Premium purchase ({@code DuplicateKeyException}).
 */
@Repository
public class PaymentAttemptRepository {

    /** What a payment needs from its order. */
    public record OrderToPay(UUID orderId, String quoteId, String status, Money total, Instant expiresAt,
            String providerName, String roomName) {}

    private static final String GATEWAY = "STRIPE_SANDBOX";

    private final JdbcClient jdbc;

    public PaymentAttemptRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---- The order

    /** Locks the order until the transaction ends, so two payments of one order are checked one after the other. */
    public Optional<OrderToPay> lockOrder(UUID orderId, UUID customerId) {
        return jdbc.sql("""
                SELECT order_id, quote_id, status, total_minor, currency, quote_expires_at,
                       room_snapshot ->> 'providerName' AS provider_name, room_snapshot ->> 'roomName' AS room_name
                  FROM booking_order WHERE order_id = :orderId AND customer_id = :customerId FOR UPDATE
                """)
                .param("orderId", orderId).param("customerId", customerId)
                .query((rs, n) -> new OrderToPay(rs.getObject("order_id", UUID.class), rs.getString("quote_id"),
                        rs.getString("status"), new Money(rs.getLong("total_minor"), rs.getString("currency")),
                        instant(rs, "quote_expires_at"), rs.getString("provider_name"), rs.getString("room_name")))
                .optional();
    }

    /** @return false when the order is not a DRAFT any more */
    public boolean markOrderPaid(UUID orderId) {
        return jdbc.sql("UPDATE booking_order SET status = 'PAID', updated_at = now() "
                        + "WHERE order_id = :id AND status = 'DRAFT'")
                .param("id", orderId).update() == 1;
    }

    /** "Please book this", waiting to be sent to PP (#117 part 3 sends it). One per order, ever. */
    public void queueCreateCommand(UUID orderId) {
        jdbc.sql("INSERT INTO booking_command (order_id, kind, status) VALUES (:id, 'CREATE', 'QUEUED')")
                .param("id", orderId).update();
    }

    // ---- The attempt

    public PaymentAttempt insertForOrder(UUID orderId, UUID key, Money amount, Instant createdAt) {
        return insert(orderId, null, key, amount, createdAt);
    }

    public PaymentAttempt insertForPremium(UUID subscriptionId, UUID key, Money amount, Instant createdAt) {
        return insert(null, subscriptionId, key, amount, createdAt);
    }

    private PaymentAttempt insert(UUID orderId, UUID subscriptionId, UUID key, Money amount, Instant createdAt) {
        return jdbc.sql("""
                INSERT INTO payment_attempt
                       (order_id, subscription_id, gateway, idempotency_key, amount_minor, currency, status, created_at)
                VALUES (:orderId::uuid, :subscriptionId::uuid, :gateway, :key, :amount, :currency, 'CREATED', :createdAt)
                RETURNING *
                """)
                .param("orderId", orderId).param("subscriptionId", subscriptionId).param("gateway", GATEWAY)
                .param("key", key).param("amount", amount.amount()).param("currency", amount.currency())
                .param("createdAt", utc(createdAt))
                .query(PaymentAttemptRepository::row).single();
    }

    public Optional<PaymentAttempt> findByKey(UUID idempotencyKey) {
        return one("SELECT * FROM payment_attempt WHERE idempotency_key = :value", idempotencyKey);
    }

    public Optional<PaymentAttempt> findBySession(String checkoutSessionId) {
        return one("SELECT * FROM payment_attempt WHERE checkout_session_id = :value", checkoutSessionId);
    }

    /** The order's open or paid attempt; a failed one doesn't count. */
    public Optional<PaymentAttempt> findLiveForOrder(UUID orderId) {
        return one("SELECT * FROM payment_attempt WHERE order_id = :value AND status <> 'FAILED'", orderId);
    }

    /** Locks the attempt until the transaction ends, so two results for one payment are applied one after the other. */
    public Optional<PaymentAttempt> lockById(UUID paymentId) {
        return one("SELECT * FROM payment_attempt WHERE payment_id = :value FOR UPDATE", paymentId);
    }

    /** @return false when the attempt already has a page or a result */
    public boolean markOpened(UUID paymentId, String checkoutSessionId, Instant checkoutExpiresAt) {
        return jdbc.sql("""
                UPDATE payment_attempt
                   SET status = 'PENDING', checkout_session_id = :session, checkout_expires_at = :expiresAt
                 WHERE payment_id = :id AND status = 'CREATED'
                """)
                .param("session", checkoutSessionId).param("expiresAt", utc(checkoutExpiresAt))
                .param("id", paymentId).update() == 1;
    }

    public void markSucceeded(UUID paymentId, String gatewayPaymentRef, Instant paidAt) {
        jdbc.sql("""
                UPDATE payment_attempt
                   SET status = 'SUCCEEDED', gateway_payment_ref = :ref, succeeded_at = :paidAt, failure_reason = NULL
                 WHERE payment_id = :id
                """)
                .param("ref", gatewayPaymentRef).param("paidAt", utc(paidAt)).param("id", paymentId).update();
    }

    public void markFailed(UUID paymentId, String failureReason) {
        jdbc.sql("UPDATE payment_attempt SET status = 'FAILED', failure_reason = :reason WHERE payment_id = :id")
                .param("reason", failureReason).param("id", paymentId).update();
    }

    /** A declined card: the attempt stays open, only the cause is kept. */
    public void keepCause(UUID paymentId, String failureReason) {
        jdbc.sql("UPDATE payment_attempt SET failure_reason = :reason WHERE payment_id = :id")
                .param("reason", failureReason).param("id", paymentId).update();
    }

    /** Attempts whose page should be closed by now. */
    public List<PaymentAttempt> findOverdue(Instant now, int limit) {
        return due("SELECT * FROM payment_attempt WHERE status = 'PENDING' AND checkout_expires_at <= :at "
                + "ORDER BY checkout_expires_at LIMIT :limit", now, limit);
    }

    /** Attempts created at or before {@code createdUpTo} that never got a page. */
    public List<PaymentAttempt> findNeverOpened(Instant createdUpTo, int limit) {
        return due("SELECT * FROM payment_attempt WHERE status = 'CREATED' AND created_at <= :at "
                + "ORDER BY created_at LIMIT :limit", createdUpTo, limit);
    }

    // ---- Stripe's messages

    /**
     * Remembers one Stripe event in the caller's transaction, so it is applied once: a second delivery waits for the
     * first one to commit and then gets {@code false}. If applying fails, this row is rolled back with it.
     */
    public boolean recordStripeEvent(String eventId, byte[] payloadHash, String payloadJson, Instant now) {
        return jdbc.sql("""
                INSERT INTO inbox_message (source_system, source_event_id, payload_hash, payload, status, received_at,
                                           processed_at)
                VALUES ('GATEWAY', :id, :hash, :payload::jsonb, 'PROCESSED', :now, :now)
                ON CONFLICT DO NOTHING
                """)
                .param("id", eventId).param("hash", payloadHash).param("payload", payloadJson).param("now", utc(now))
                .update() == 1;
    }

    private Optional<PaymentAttempt> one(String sql, Object value) {
        return jdbc.sql(sql).param("value", value).query(PaymentAttemptRepository::row).optional();
    }

    private List<PaymentAttempt> due(String sql, Instant at, int limit) {
        return jdbc.sql(sql).param("at", utc(at)).param("limit", limit).query(PaymentAttemptRepository::row).list();
    }

    private static PaymentAttempt row(ResultSet rs, int rowNumber) throws SQLException {
        return new PaymentAttempt(rs.getObject("payment_id", UUID.class), rs.getObject("order_id", UUID.class),
                rs.getObject("subscription_id", UUID.class), rs.getString("checkout_session_id"),
                instant(rs, "checkout_expires_at"), rs.getObject("idempotency_key", UUID.class),
                new Money(rs.getLong("amount_minor"), rs.getString("currency")), rs.getString("status"),
                rs.getString("failure_reason"), instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
