package com.roomscanner.cp.premium.api;

import java.util.UUID;

/**
 * Sent by Booking &amp; payment when the purchase can no longer be paid, e.g. {@code checkout_expired} or
 * {@code checkout_not_opened} (#33 §4.5). Copied into {@code premium_subscription.failure_reason}.
 */
public record PremiumPaymentFailed(UUID subscriptionId, String failureReason) {}
