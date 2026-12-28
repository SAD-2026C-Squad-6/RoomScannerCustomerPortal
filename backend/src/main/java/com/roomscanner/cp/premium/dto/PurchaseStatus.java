package com.roomscanner.cp.premium.dto;

/** Where a Premium purchase is (data dictionary, {@code premium_subscription.purchase_status}). */
public enum PurchaseStatus {
    PENDING_PAYMENT,
    PAID,
    FAILED
}
