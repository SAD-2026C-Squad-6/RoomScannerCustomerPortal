package com.roomscanner.cp.bookingpayment.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Evidence returned by PP for a single booking and customer, External §6. */
public record ReviewEligibility(String bookingRef, UUID customerId, UUID providerId, Boolean eligible,
                                LocalDate eligibleFrom, String timeZone, String reason, Instant checkedAt) {}
