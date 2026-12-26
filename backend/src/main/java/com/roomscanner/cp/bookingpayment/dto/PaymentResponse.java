package com.roomscanner.cp.bookingpayment.dto;

import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * The answer to {@code POST /payments} (contract 7b). {@code PENDING} with Stripe's page, or {@code FAILED} without
 * one when this key's attempt has already failed.
 */
public record PaymentResponse(UUID orderId, String paymentStatus, Money amount, String checkoutUrl,
        Instant checkoutExpiresAt) {}
