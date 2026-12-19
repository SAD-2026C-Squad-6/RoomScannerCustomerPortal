package com.roomscanner.cp.review.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Adapter for PartnerClient to supply when #37 wires booking.eligibility.get. */
public interface BookingEligibilityApi {
    Decision check(UUID customerId, String bookingRef);

    record Decision(String bookingRef, UUID customerId, UUID providerId, Boolean eligible,
                    LocalDate eligibleFrom, String timeZone, String reason, Instant checkedAt) {}
}
