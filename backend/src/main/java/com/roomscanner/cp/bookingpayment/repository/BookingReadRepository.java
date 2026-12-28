package com.roomscanner.cp.bookingpayment.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Reads orders for My Bookings (7f) and one order (7j) in one query, so the five tables are joined in one place. */
@Repository
public class BookingReadRepository {

    private static final String SELECT = """
            SELECT o.order_id, o.provider_id, o.room_snapshot ->> 'providerName' AS provider_name,
                   o.room_snapshot ->> 'roomName' AS room_name, o.check_in, o.check_out, o.quantity, o.total_minor,
                   o.currency, o.status, o.property_time_zone, o.quote_expires_at,
                   m.booking_ref, m.booking_status, rp.status AS payout_status,
                   pa.status AS payment_status, pa.failure_reason, cc.status AS cancel_status
            FROM booking_order o
            LEFT JOIN booking_mirror m ON m.order_id = o.order_id
            LEFT JOIN LATERAL (
                SELECT p.status, p.failure_reason FROM payment_attempt p
                WHERE p.order_id = o.order_id
                ORDER BY p.created_at DESC, p.status = 'FAILED', p.payment_id DESC LIMIT 1
            ) pa ON true
            LEFT JOIN LATERAL (
                SELECT r.status FROM return_payout r
                JOIN payment_attempt p ON p.payment_id = r.payment_id
                WHERE p.order_id = o.order_id
                ORDER BY r.updated_at DESC, r.status = 'FAILED', r.return_payout_id DESC LIMIT 1
            ) rp ON true
            LEFT JOIN LATERAL (
                SELECT c.status FROM booking_command c
                WHERE c.order_id = o.order_id AND c.kind = 'CANCEL'
                ORDER BY c.created_at DESC, c.command_id DESC LIMIT 1
            ) cc ON true
            WHERE o.customer_id = ?
            """;

    private final JdbcTemplate jdbc;

    public BookingReadRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<BookingRow> findForCustomer(UUID customerId) {
        return jdbc.query(SELECT, BookingReadRepository::row, customerId);
    }

    /** Empty when the order doesn't exist or belongs to another customer: the caller can't tell which. */
    public Optional<BookingRow> findOne(UUID orderId, UUID customerId) {
        return jdbc.query(SELECT + " AND o.order_id = ?", BookingReadRepository::row, customerId, orderId)
                .stream().findFirst();
    }

    private static BookingRow row(ResultSet rs, int rowNum) throws SQLException {
        return new BookingRow(rs.getObject("order_id", UUID.class), rs.getString("provider_id"),
                rs.getString("provider_name"), rs.getString("room_name"),
                rs.getObject("check_in", java.time.LocalDate.class), rs.getObject("check_out", java.time.LocalDate.class),
                rs.getInt("quantity"), rs.getLong("total_minor"), rs.getString("currency"), rs.getString("status"),
                rs.getString("property_time_zone"),
                rs.getObject("quote_expires_at", java.time.OffsetDateTime.class).toInstant(),
                rs.getString("booking_ref"), rs.getString("booking_status"), rs.getString("payout_status"),
                rs.getString("payment_status"), rs.getString("failure_reason"), rs.getString("cancel_status"));
    }
}
