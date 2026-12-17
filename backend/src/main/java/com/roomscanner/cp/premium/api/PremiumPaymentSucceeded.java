package com.roomscanner.cp.premium.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Sent by Booking &amp; payment when Stripe confirms a Premium payment. {@code paymentRef} is copied into
 * {@code premium_subscription.payment_ref}, so Premium never reads {@code payment_attempt}.
 */
public record PremiumPaymentSucceeded(UUID subscriptionId, String paymentRef, Instant paidAt) {}
