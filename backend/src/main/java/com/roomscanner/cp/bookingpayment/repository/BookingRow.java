package com.roomscanner.cp.bookingpayment.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One order as the pages read it: the order, PP's booking copy, and the latest payment and return payout. Statuses
 * are the stored ones; the service turns them into the contract's.
 *
 * @param mirrorStatus  {@code booking_mirror.booking_status}, null when PP has no booking for it (yet)
 * @param payoutStatus  the latest {@code return_payout.status}, null when none
 * @param paymentStatus the latest {@code payment_attempt.status}, null when none
 * @param failureReason that attempt's {@code failure_reason}
 * @param cancelStatus  the latest CANCEL {@code booking_command.status}, null when the order was never asked to cancel
 */
public record BookingRow(UUID orderId, String providerId, String providerName, String roomName, LocalDate checkIn,
        LocalDate checkOut, int quantity, long totalMinor, String currency, String orderStatus,
        String propertyTimeZone, Instant quoteExpiresAt, String bookingRef, String mirrorStatus, String payoutStatus,
        String paymentStatus, String failureReason, String cancelStatus) {
}
