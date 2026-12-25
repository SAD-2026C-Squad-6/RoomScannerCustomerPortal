package com.roomscanner.cp.premium.repository;

import com.roomscanner.cp.premium.dto.PurchaseStatus;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.UUID;

/** One row of {@code premium_subscription}: one yearly purchase. {@code startsAt}/{@code endsAt} exist once PAID. */
public record PremiumSubscription(
        UUID subscriptionId,
        UUID customerId,
        UUID purchaseKey,
        Money price,
        PurchaseStatus status,
        Instant startsAt,
        Instant endsAt,
        String paymentRef,
        String failureReason,
        Instant createdAt) {
}
