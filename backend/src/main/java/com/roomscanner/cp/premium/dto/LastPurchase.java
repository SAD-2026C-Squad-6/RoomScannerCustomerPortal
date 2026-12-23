package com.roomscanner.cp.premium.dto;

import java.util.UUID;

/** The customer's latest {@code POST /subscriptions}. {@code failureReason} is the exact cause when FAILED. */
public record LastPurchase(UUID subscriptionId, PurchaseStatus purchaseStatus, String failureReason) {
}
