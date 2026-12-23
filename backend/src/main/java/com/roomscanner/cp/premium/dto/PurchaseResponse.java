package com.roomscanner.cp.premium.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * {@code POST /subscriptions} (contract 5a): where to send the browser to pay.
 * When the key belongs to a purchase that is already PAID or FAILED there is no page to open: the status says so and
 * both checkout fields are null.
 */
public record PurchaseResponse(
        UUID subscriptionId,
        PurchaseStatus purchaseStatus,
        String checkoutUrl,
        Instant checkoutExpiresAt) {
}
