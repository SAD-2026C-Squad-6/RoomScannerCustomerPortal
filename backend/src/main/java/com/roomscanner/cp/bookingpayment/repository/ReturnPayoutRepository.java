package com.roomscanner.cp.bookingpayment.repository;

import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The money PP returns for a cancelled or refused booking: {@code return_payout}, one row per payout PP tried. */
@Repository
public class ReturnPayoutRepository {

    /**
     * @param amount in the smallest unit of the payment's currency
     * @param version PP's version of the last news about it
     */
    public record Payout(UUID returnPayoutId, String payoutRef, String status, long amount, long version) {
    }

    private final JdbcClient jdbc;

    public ReturnPayoutRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The payment that PP is returning; empty when the order wasn't paid with it. */
    public Optional<UUID> findPayment(UUID orderId, String paymentRef) {
        return jdbc.sql("SELECT payment_id FROM payment_attempt WHERE order_id = :id AND status = 'SUCCEEDED' "
                        + "AND gateway_payment_ref = :ref")
                .param("id", orderId).param("ref", paymentRef).query(UUID.class).optional();
    }

    /** The one with the newest news. */
    public Optional<Payout> findLatest(UUID paymentId) {
        return jdbc.sql("""
                SELECT return_payout_id, payout_ref, status, amount_minor AS amount, partner_version AS version
                  FROM return_payout WHERE payment_id = :payment ORDER BY partner_version DESC LIMIT 1""")
                .param("payment", paymentId).query(Payout.class).optional();
    }

    /** Whether another payout than {@code own} (null for a new one) already has this number. */
    public boolean isRefTaken(String payoutRef, UUID own) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM return_payout WHERE payout_ref = :ref "
                        + "AND return_payout_id IS DISTINCT FROM :own::uuid)")
                .param("ref", payoutRef).param("own", own).query(Boolean.class).single();
    }

    public void insert(UUID paymentId, String bookingRef, ReturnPayout payout, long version) {
        jdbc.sql("""
                INSERT INTO return_payout (payment_id, booking_ref, payout_ref, amount_minor, currency, status,
                                           failure_reason, partner_version)
                VALUES (:payment, :booking, :ref, :amount, :currency, :status, :reason, :version)""")
                .param("payment", paymentId).param("booking", bookingRef).param("ref", payout.payoutRef())
                .param("amount", payout.amount().amount()).param("currency", payout.amount().currency())
                .param("status", payout.status()).param("reason", payout.failureReason()).param("version", version)
                .update();
    }

    public void update(UUID returnPayoutId, ReturnPayout payout, long version) {
        jdbc.sql("""
                UPDATE return_payout SET payout_ref = COALESCE(:ref, payout_ref), amount_minor = :amount, status = :status,
                                         failure_reason = :reason, partner_version = :version, updated_at = now()
                 WHERE return_payout_id = :id""")
                .param("ref", payout.payoutRef()).param("amount", payout.amount().amount())
                .param("status", payout.status()).param("reason", payout.failureReason()).param("version", version)
                .param("id", returnPayoutId).update();
    }

    // ---- News about a payout that came before the booking or the refusal it belongs to: it waits in inbox_message

    /** The Kafka listener has already saved the message in this transaction; then only its status changes. */
    public void keepWaiting(String outcomeId, String newsJson) {
        jdbc.sql("""
                INSERT INTO inbox_message (source_system, source_event_id, payload_hash, payload, status)
                VALUES ('PP', :id, sha256(convert_to(:news, 'UTF8')), :news::jsonb, 'RECEIVED')
                ON CONFLICT (source_system, source_event_id) DO UPDATE SET status = 'RECEIVED', processed_at = NULL""")
                .param("id", BookingOutcomes.inboxId(outcomeId)).param("news", newsJson).update();
    }

    /** As JSON, in the order PP sent them. */
    public List<String> findWaiting(UUID orderId) {
        // lower(): PP may write our order id in capitals.
        return jdbc.sql("""
                SELECT payload::text FROM inbox_message
                 WHERE source_system = 'PP' AND status = 'RECEIVED' AND lower(payload ->> 'cpOrderId') = :order
                 ORDER BY (payload ->> 'version')::numeric""")
                .param("order", orderId.toString()).query(String.class).list();
    }

    /** @param problem why it doesn't fit, so a person must look at it; null when it was applied */
    public void endWaiting(String outcomeId, String problem) {
        jdbc.sql("""
                UPDATE inbox_message
                   SET status = CASE WHEN :problem::text IS NULL THEN 'PROCESSED' ELSE 'QUARANTINED' END,
                       processed_at = CASE WHEN :problem::text IS NULL THEN now() END, last_error = :problem
                 WHERE source_system = 'PP' AND source_event_id = :id""")
                .param("problem", problem).param("id", BookingOutcomes.inboxId(outcomeId)).update();
    }
}
