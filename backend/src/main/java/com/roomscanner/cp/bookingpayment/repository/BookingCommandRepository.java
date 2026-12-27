package com.roomscanner.cp.bookingpayment.repository;

import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** "Please book this": the order, its {@code CREATE} command and PP's booking, which change together (#117 part 3). */
@Repository
public class BookingCommandRepository {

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
                SELECT quote_id, customer_id, membership_at_quote, room_id, quantity, adults, children, check_in, check_out
                  FROM booking_order WHERE order_id = :id
                """)
                .param("id", orderId)
                .query((rs, n) -> new BookingRequest(orderId, rs.getString("quote_id"),
                        rs.getObject("customer_id", UUID.class), Tier.valueOf(rs.getString("membership_at_quote")),
                        rs.getString("room_id"), rs.getInt("quantity"), rs.getInt("adults"), rs.getInt("children"),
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
}
