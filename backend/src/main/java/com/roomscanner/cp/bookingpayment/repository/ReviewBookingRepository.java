package com.roomscanner.cp.bookingpayment.repository;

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
    public boolean matches(UUID owner, String ref, UUID provider) {
        return Boolean.TRUE.equals(core.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM booking_mirror m JOIN booking_order o USING (order_id)
                    WHERE m.booking_ref=? AND o.customer_id=? AND o.provider_id=?
                      AND m.booking_status='CONFIRMED'
                )
                """, Boolean.class, ref, owner, provider.toString()));
    }
}
