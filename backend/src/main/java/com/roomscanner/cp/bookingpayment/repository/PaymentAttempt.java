package com.roomscanner.cp.bookingpayment.repository;

import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.UUID;

/** One row of {@code payment_attempt}: for a booking order or for a Premium purchase, never both. */
public record PaymentAttempt(UUID paymentId, UUID orderId, UUID subscriptionId, String checkoutSessionId,
        Instant checkoutExpiresAt, UUID idempotencyKey, Money amount, String status, String failureReason,
        Instant createdAt) {

    public boolean isCreated() {
        return "CREATED".equals(status);
    }

    public boolean isSucceeded() {
        return "SUCCEEDED".equals(status);
    }

    public boolean isFailed() {
        return "FAILED".equals(status);
    }
}
