package com.roomscanner.cp.premium.repository;

import com.roomscanner.cp.premium.dto.PurchaseStatus;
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

/** Data access for {@code premium_subscription}. Only Premium's service uses it. */
@Repository
public class PremiumSubscriptionRepository {

    private final JdbcClient jdbc;

    public PremiumSubscriptionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves a purchase waiting for payment. The database refuses a used key and a second waiting purchase of the same
     * customer with {@code DuplicateKeyException}, also when two requests arrive at the same moment.
     */
    public PremiumSubscription insertPending(UUID customerId, UUID purchaseKey, Money price, Instant createdAt) {
        return jdbc.sql("""
                INSERT INTO premium_subscription
                       (customer_id, purchase_key, amount_minor, currency, purchase_status, created_at)
                VALUES (:customerId, :key, :amount, :currency, 'PENDING_PAYMENT', :createdAt)
                RETURNING *
                """)
                .param("customerId", customerId).param("key", purchaseKey)
                .param("amount", price.amount()).param("currency", price.currency())
                .param("createdAt", utc(createdAt))
                .query(PremiumSubscriptionRepository::row).single();
    }

    public Optional<PremiumSubscription> findByPurchaseKey(UUID purchaseKey) {
        return jdbc.sql("SELECT * FROM premium_subscription WHERE purchase_key = :key")
                .param("key", purchaseKey).query(PremiumSubscriptionRepository::row).optional();
    }

    /** Locks the row until the transaction ends, so two webhooks for one purchase run one after the other. */
    public Optional<PremiumSubscription> findForUpdate(UUID subscriptionId) {
        return jdbc.sql("SELECT * FROM premium_subscription WHERE subscription_id = :id FOR UPDATE")
                .param("id", subscriptionId).query(PremiumSubscriptionRepository::row).optional();
    }

    /**
     * Holds this customer's Premium lock until the transaction ends, so two payments of one customer are activated one
     * after the other and the second period starts where the first one ends.
     */
    public void lockCustomer(UUID customerId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('premium_subscription'), hashtext(:customerId))")
                .param("customerId", customerId.toString()).query((rs, rowNumber) -> Boolean.TRUE).list();
    }

    public Optional<PremiumSubscription> findLatestPurchase(UUID customerId) {
        return jdbc.sql("""
                SELECT * FROM premium_subscription WHERE customer_id = :customerId
                 ORDER BY created_at DESC, subscription_id DESC LIMIT 1
                """)
                .param("customerId", customerId).query(PremiumSubscriptionRepository::row).optional();
    }

    /** The PAID period that covers {@code at}: {@code starts_at <= at < ends_at}. */
    public Optional<PremiumSubscription> findActivePeriod(UUID customerId, Instant at) {
        return jdbc.sql("""
                SELECT * FROM premium_subscription
                 WHERE customer_id = :customerId AND purchase_status = 'PAID'
                   AND starts_at <= :at AND ends_at > :at
                """)
                .param("customerId", customerId).param("at", utc(at))
                .query(PremiumSubscriptionRepository::row).optional();
    }

    /** The PAID period that ends last, whether it is over, running or still to come. */
    public Optional<PremiumSubscription> findLastPeriod(UUID customerId) {
        return jdbc.sql("""
                SELECT * FROM premium_subscription WHERE customer_id = :customerId AND purchase_status = 'PAID'
                 ORDER BY ends_at DESC LIMIT 1
                """)
                .param("customerId", customerId).query(PremiumSubscriptionRepository::row).optional();
    }

    public void markPaid(UUID subscriptionId, Instant startsAt, Instant endsAt, String paymentRef) {
        jdbc.sql("""
                UPDATE premium_subscription
                   SET purchase_status = 'PAID', starts_at = :startsAt, ends_at = :endsAt,
                       payment_ref = :paymentRef, failure_reason = NULL
                 WHERE subscription_id = :id
                """)
                .param("startsAt", utc(startsAt)).param("endsAt", utc(endsAt))
                .param("paymentRef", paymentRef).param("id", subscriptionId).update();
    }

    /** Only a purchase that still waits for payment can fail: a PAID one stays PAID. */
    public void markFailed(UUID subscriptionId, String failureReason) {
        jdbc.sql("""
                UPDATE premium_subscription SET purchase_status = 'FAILED', failure_reason = :reason
                 WHERE subscription_id = :id AND purchase_status = 'PENDING_PAYMENT'
                """)
                .param("reason", failureReason).param("id", subscriptionId).update();
    }

    /**
     * Remembers that this purchase has a Stripe page; the first time is kept.
     *
     * @return false when the purchase no longer waits for payment
     */
    public boolean markCheckoutOpened(UUID subscriptionId, Instant openedAt) {
        return jdbc.sql("""
                UPDATE premium_subscription SET checkout_opened_at = COALESCE(checkout_opened_at, :at)
                 WHERE subscription_id = :id AND purchase_status = 'PENDING_PAYMENT'
                """)
                .param("at", utc(openedAt)).param("id", subscriptionId).update() == 1;
    }

    /** Ends the customer's waiting purchase when it never had a Stripe page and is at least this old. */
    public void failUnopenedCreatedUpTo(UUID customerId, Instant createdUpTo, String failureReason) {
        jdbc.sql("""
                UPDATE premium_subscription SET purchase_status = 'FAILED', failure_reason = :reason
                 WHERE customer_id = :customerId AND purchase_status = 'PENDING_PAYMENT'
                   AND checkout_opened_at IS NULL AND created_at <= :upTo
                """)
                .param("reason", failureReason).param("customerId", customerId)
                .param("upTo", utc(createdUpTo)).update();
    }

    /**
     * Ended periods without an expiry notice and without a later period (a renewal is not an expiry), locked until the
     * caller's transaction ends. Rows another transaction holds are skipped, so two instances of the job never take the
     * same period.
     */
    public List<PremiumSubscription> findExpiredToNotify(Instant now, int limit) {
        return jdbc.sql("""
                SELECT * FROM premium_subscription p
                 WHERE p.purchase_status = 'PAID' AND p.expiry_notified_at IS NULL AND p.ends_at <= :now
                   AND NOT EXISTS (SELECT 1 FROM premium_subscription later
                                    WHERE later.customer_id = p.customer_id AND later.purchase_status = 'PAID'
                                      AND later.ends_at > p.ends_at)
                 ORDER BY p.ends_at LIMIT :limit
                   FOR UPDATE OF p SKIP LOCKED
                """)
                .param("now", utc(now)).param("limit", limit)
                .query(PremiumSubscriptionRepository::row).list();
    }

    public void markExpiryNotified(UUID subscriptionId, Instant notifiedAt) {
        jdbc.sql("""
                UPDATE premium_subscription SET expiry_notified_at = :at
                 WHERE subscription_id = :id AND purchase_status = 'PAID' AND expiry_notified_at IS NULL
                """)
                .param("at", utc(notifiedAt)).param("id", subscriptionId).update();
    }

    private static PremiumSubscription row(ResultSet rs, int rowNumber) throws SQLException {
        return new PremiumSubscription(
                rs.getObject("subscription_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("purchase_key", UUID.class),
                new Money(rs.getLong("amount_minor"), rs.getString("currency")),
                PurchaseStatus.valueOf(rs.getString("purchase_status")),
                instant(rs, "starts_at"),
                instant(rs, "ends_at"),
                rs.getString("payment_ref"),
                rs.getString("failure_reason"),
                instant(rs, "created_at"));
    }

    // The PostgreSQL driver reads and writes timestamptz as OffsetDateTime, not Instant.
    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
