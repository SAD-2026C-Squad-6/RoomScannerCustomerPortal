package com.roomscanner.cp.bookingpayment.dto;

import com.roomscanner.cp.shared.money.Money;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One booking in My Bookings (contract 7f). {@code cancellationStatus} comes from the latest cancellation (7h);
 * {@code reviewId} is the customer's active review of this stay, null when there is none.
 */
public record BookingSummary(
        UUID orderId,
        String bookingRef,
        String providerId,
        String providerName,
        String roomName,
        LocalDate checkIn,
        LocalDate checkOut,
        int quantity,
        Money total,
        String status,
        String returnPayoutStatus,
        String cancellationStatus,
        UUID reviewId) {
}
