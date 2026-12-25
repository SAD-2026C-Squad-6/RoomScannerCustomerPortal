package com.roomscanner.cp.premium.service;

import com.roomscanner.cp.premium.dto.PurchaseResponse;
import com.roomscanner.cp.premium.dto.SubscriptionStatusResponse;
import java.util.UUID;

/** What Premium's own controller calls (#34 §4.2). Other modules use {@code premium.api.PremiumApi}. */
public interface PremiumInternalApi {

    /** Tier, the current or last paid period, and the latest purchase. */
    SubscriptionStatusResponse statusOf(UUID customerId);

    /** Starts a purchase, or continues the one that already has this key. */
    PurchaseResponse startPurchase(UUID customerId, UUID idempotencyKey);
}
