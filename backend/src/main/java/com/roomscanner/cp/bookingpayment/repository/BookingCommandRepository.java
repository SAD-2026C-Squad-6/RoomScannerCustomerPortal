package com.roomscanner.cp.bookingpayment.repository;

import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * An order, its commands ("please book this", "please cancel this") and our copy of PP's booking, which change together
 * (#117 part 3, #120).
 */
@Repository
public class BookingCommandRepository {

    /**
     * @param bookingRef    PP's booking number, null while we have no booking
     * @param bookingStatus our copy's status, null while we have no booking
     * @param version       PP's last version of the booking part, 0 while we have no booking
     */
    public record LockedOrder(UUID orderId, UUID customerId, String status, String bookingRef, String bookingStatus,
            long version, String hotelName, String roomName, LocalDate checkIn, LocalDate checkOut, String timeZone,
            int quantity, Money total) {
    }

    private final JdbcClient jdbc;

    public BookingCommandRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @return false when the order is not a DRAFT any more */
    public boolean markSent(UUID orderId) {
        return jdbc.sql("UPDATE booking_order SET status = 'SENT', updated_at = now() "
                        + "WHERE order_id = :id AND status = 'DRAFT'")
                .param("id", orderId).update() == 1;
    }

    /** The order as PP wants it (contract 7c): what the quote was for, plus the proof of payment. */
    public BookingRequest paidBooking(UUID orderId, PaymentProof payment) {
        return jdbc.sql("""
                SELECT quote_id, customer_id, membership_at_quote, guest_name, provider_id, room_id, quantity, adults,
                       children, check_in, check_out
                  FROM booking_order WHERE order_id = :id
                """)
                .param("id", orderId)
                .query((rs, n) -> new BookingRequest(orderId, rs.getString("quote_id"),
                        rs.getObject("customer_id", UUID.class), Tier.valueOf(rs.getString("membership_at_quote")),
                        rs.getString("guest_name"),
                        rs.getString("provider_id"), rs.getString("room_id"), rs.getInt("quantity"),
                        rs.getInt("adults"), rs.getInt("children"),
                        rs.getObject("check_in", LocalDate.class), rs.getObject("check_out", LocalDate.class), payment))
                .single();
    }

    /** One per order, ever: the database refuses a second one. {@code requestId} is null with the stub. */
    public void insertCreate(UUID orderId, UUID requestId) {
        jdbc.sql("INSERT INTO booking_command (order_id, kind, request_id, status) "
                        + "VALUES (:order, 'CREATE', :request::uuid, 'SENT')")
                .param("order", orderId).param("request", requestId).update();
    }

    /** Locks the order until the transaction ends, so two answers are applied one after the other. */
    public Optional<String> lockOrderStatus(UUID orderId) {
        return jdbc.sql("SELECT status FROM booking_order WHERE order_id = :id FOR UPDATE")
                .param("id", orderId).query(String.class).optional();
    }

    /** The same lock, with everything we know about the order and its booking. */
    public Optional<LockedOrder> lockOrder(UUID orderId) {
        if (lockOrderStatus(orderId).isEmpty()) {
            return Optional.empty();
        }
        // A second query on purpose: in the locking one, PostgreSQL could show the booking as it was before the wait.
        return jdbc.sql("""
                SELECT o.order_id, o.customer_id, o.status, m.booking_ref, m.booking_status,
                       COALESCE(m.partner_version, 0) AS version, o.room_snapshot ->> 'providerName' AS hotel_name,
                       o.room_snapshot ->> 'roomName' AS room_name, o.check_in, o.check_out, o.property_time_zone,
                       o.quantity, o.total_minor, o.currency
                  FROM booking_order o LEFT JOIN booking_mirror m USING (order_id) WHERE o.order_id = :id
                """)
                .param("id", orderId)
                .query((rs, n) -> new LockedOrder(orderId, rs.getObject("customer_id", UUID.class),
                        rs.getString("status"), rs.getString("booking_ref"), rs.getString("booking_status"),
                        rs.getLong("version"), rs.getString("hotel_name"), rs.getString("room_name"),
                        rs.getObject("check_in", LocalDate.class), rs.getObject("check_out", LocalDate.class),
                        rs.getString("property_time_zone"), rs.getInt("quantity"),
                        new Money(rs.getLong("total_minor"), rs.getString("currency"))))
                .optional();
    }

    public boolean isPaidWith(UUID orderId, String paymentRef) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM payment_attempt WHERE order_id = :id AND status = 'SUCCEEDED' "
                        + "AND gateway_payment_ref = :ref)")
                .param("id", orderId).param("ref", paymentRef).query(Boolean.class).single();
    }

    public boolean isForRooms(UUID orderId, int quantity) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM booking_order WHERE order_id = :id AND quantity = :quantity)")
                .param("id", orderId).param("quantity", quantity).query(Boolean.class).single();
    }

    public boolean isBookedAs(UUID orderId, String bookingRef) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM booking_mirror WHERE order_id = :id AND booking_ref = :ref)")
                .param("id", orderId).param("ref", bookingRef).query(Boolean.class).single();
    }

    /** @return false when another order already has this booking number */
    public boolean insertBooking(UUID orderId, BookingConfirmation booking) {
        return jdbc.sql("""
                INSERT INTO booking_mirror (booking_ref, order_id, booking_status, partner_version, original_payment_ref)
                VALUES (:ref, :order, :status, :version, :payment) ON CONFLICT DO NOTHING
                """)
                .param("ref", booking.bookingRef()).param("order", orderId).param("status", booking.bookingStatus())
                .param("version", booking.version()).param("payment", booking.paymentRef()).update() == 1;
    }

    /**
     * Gives the order and its command the same new status.
     *
     * @param failureCode PP's error code, or null
     * @param replyJson   PP's answer, or null when there is none to keep
     */
    public void setStatus(UUID orderId, String status, String failureCode, String replyJson) {
        jdbc.sql("UPDATE booking_order SET status = :status, updated_at = now() WHERE order_id = :id")
                .param("status", status).param("id", orderId).update();
        jdbc.sql("""
                UPDATE booking_command
                   SET status = :status, failure_code = :code,
                       response_snapshot = COALESCE(:reply::jsonb, response_snapshot),
                       resolved_at = CASE WHEN :status IN ('ACCEPTED', 'REJECTED') THEN now() END
                 WHERE order_id = :id AND kind = 'CREATE'
                """)
                .param("status", status).param("code", failureCode).param("reply", replyJson).param("id", orderId)
                .update();
    }

    public void confirmBooking(UUID orderId, long version, Instant at) {
        jdbc.sql("""
                UPDATE booking_mirror SET booking_status = 'CONFIRMED', partner_version = :version,
                                          confirmed_at = COALESCE(confirmed_at, :at), synced_at = now()
                 WHERE order_id = :id""")
                .param("version", version).param("at", at.atOffset(ZoneOffset.UTC)).param("id", orderId).update();
    }

    /** Who and when stay as we first heard them. */
    public void cancelBooking(UUID orderId, long version, String cancelledBy, Instant at) {
        jdbc.sql("""
                UPDATE booking_mirror SET booking_status = 'CANCELLED', partner_version = :version,
                                          cancelled_by = COALESCE(cancelled_by, :by),
                                          cancelled_at = COALESCE(cancelled_at, :at), synced_at = now()
                 WHERE order_id = :id""")
                .param("version", version).param("by", cancelledBy).param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", orderId).update();
    }

    /**
     * PP's news that it refused the paid order. If its answer came first, that answer's code stays.
     *
     * @return false when we already had this news
     */
    public boolean recordRejection(UUID orderId, String reason, String newsJson) {
        // There is no booking to keep PP's version in, so the saved news itself shows that we had it.
        if (jdbc.sql("""
                UPDATE booking_command
                   SET status = 'REJECTED', failure_code = COALESCE(failure_code, :reason),
                       response_snapshot = :news::jsonb, resolved_at = COALESCE(resolved_at, now())
                 WHERE order_id = :id AND kind = 'CREATE'
                   AND (response_snapshot ->> 'bookingStatus') IS DISTINCT FROM 'REJECTED'""")
                .param("reason", reason).param("news", newsJson).param("id", orderId).update() == 0) {
            return false;
        }
        jdbc.sql("UPDATE booking_order SET status = 'REJECTED', updated_at = now() WHERE order_id = :id")
                .param("id", orderId).update();
        return true;
    }

    /** PP's reason for refusing the paid order, from its answer or its news; empty when it isn't refused. */
    public Optional<String> findRefusal(UUID orderId) {
        return jdbc.sql("SELECT failure_code FROM booking_command "
                        + "WHERE order_id = :id AND kind = 'CREATE' AND status = 'REJECTED'")
                .param("id", orderId).query(String.class).optional();
    }

    /** The order must be locked. {@code requestId} is null with the stub. */
    public void insertCancel(UUID orderId, UUID requestId) {
        jdbc.sql("INSERT INTO booking_command (order_id, kind, request_id, status) "
                        + "VALUES (:order, 'CANCEL', :request::uuid, 'SENT')")
                .param("order", orderId).param("request", requestId).update();
    }

    public boolean isCancelOpen(UUID orderId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM booking_command WHERE order_id = :id AND kind = 'CANCEL' "
                        + "AND status IN ('QUEUED', 'SENT', 'UNKNOWN'))")
                .param("id", orderId).query(Boolean.class).single();
    }

    /**
     * Sets the status of the open cancel request; there is at most one. {@code UNKNOWN} leaves it open.
     *
     * @return its {@code command_id}; empty when none was open
     */
    public Optional<UUID> setCancelStatus(UUID orderId, String status, String failureCode) {
        return jdbc.sql("""
                UPDATE booking_command
                   SET status = :status, failure_code = :code,
                       resolved_at = CASE WHEN :status IN ('ACCEPTED', 'REJECTED') THEN now() END
                 WHERE order_id = :id AND kind = 'CANCEL' AND status IN ('QUEUED', 'SENT', 'UNKNOWN')
                RETURNING command_id""")
                .param("status", status).param("code", failureCode).param("id", orderId).query(UUID.class).optional();
    }
}
