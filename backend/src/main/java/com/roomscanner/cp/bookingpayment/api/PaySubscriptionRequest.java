package com.roomscanner.cp.bookingpayment.api;

import java.util.UUID;

/**
 * There is no amount or currency here on purpose: the fee (USD 100) is fixed inside Booking &amp; payment.
 *
 * @param customerId     who pays
 * @param subscriptionId the {@code PENDING_PAYMENT} subscription row Premium has just saved
 * @param purchaseKey    the {@code Idempotency-Key} of {@code POST /subscriptions}
 */
public record PaySubscriptionRequest(UUID customerId, UUID subscriptionId, UUID purchaseKey) {
}
