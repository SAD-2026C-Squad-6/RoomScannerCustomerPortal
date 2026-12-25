package com.roomscanner.cp.shared.partner;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * CP's own copy of a booking, for {@link StubPartnerClient} only: the stub has no database, and it must also know the
 * seeded bookings and those from before a restart. The booking module implements it.
 */
public interface SavedBookings {

    Optional<SavedBooking> byRef(String bookingRef);

    /** @param status {@code PENDING_APPROVAL}, {@code CONFIRMED} or {@code CANCELLED} */
    record SavedBooking(String bookingRef, UUID customerId, UUID providerId, String status, LocalDate checkIn,
            String timeZone) {
    }
}
