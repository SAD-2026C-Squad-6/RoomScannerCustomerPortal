package com.roomscanner.cp.bookingpayment.repository;

import com.roomscanner.cp.shared.partner.SavedBookings;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Tells the partner stub what CP saved about a booking. The real partner link never asks it. */
@Repository
class SavedBookingsRepository implements SavedBookings {

    private final JdbcClient jdbc;

    SavedBookingsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<SavedBooking> byRef(String bookingRef) {
        return jdbc.sql("""
                SELECT m.booking_ref, o.customer_id, o.provider_id::uuid AS provider_id, m.booking_status AS status,
                       o.check_in, o.property_time_zone AS time_zone
                FROM booking_mirror m JOIN booking_order o ON o.order_id = m.order_id
                WHERE m.booking_ref = :ref""")
                .param("ref", bookingRef).query(SavedBooking.class).optional();
    }
}
