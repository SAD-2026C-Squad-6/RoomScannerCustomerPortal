package com.roomscanner.cp.bookingpayment.dto;

import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** {@code GET /orders/{orderId}} (contract 7j): a {@link BookingSummary} plus the payment result and the deadline. */
public record OrderDetail(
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
        UUID reviewId,
        String paymentStatus,
        String failureReason,
        Instant expiresAt) {
}
