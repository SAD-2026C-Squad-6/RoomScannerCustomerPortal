package com.roomscanner.cp.bookingpayment.repository;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("reviews")
public class ReviewBookingRepository {
    private final JdbcTemplate core;

    public ReviewBookingRepository(JdbcTemplate core) {
        this.core = core;
    }

    /** The locator needs a matching booking FK. A mirror alone can never authorize a review. */
    public boolean matches(UUID owner, String ref, UUID provider, LocalDate firstDay, String timeZone) {
        return Boolean.TRUE.equals(core.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM booking_mirror m JOIN booking_order o USING (order_id)
                    WHERE m.booking_ref=? AND o.customer_id=? AND o.provider_id=?
                      AND m.booking_status='CONFIRMED' AND o.check_in=? AND o.property_time_zone=?
                )
                """, Boolean.class, ref, owner, provider.toString(), firstDay, timeZone));
    }
}
