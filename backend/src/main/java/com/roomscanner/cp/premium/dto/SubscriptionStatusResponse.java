package com.roomscanner.cp.premium.dto;

import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.shared.money.Money;
import java.time.LocalDate;

/**
 * {@code GET /subscriptions/me} (contract 5a). After Premium ends the tier is STANDARD, but the dates of the last
 * period stay, so the page can show "Expired on ...". Price and payment reference are for the current period only.
 */
public record SubscriptionStatusResponse(
        MembershipTier membershipTier,
        LocalDate activeFrom,
        LocalDate activeTo,
        Money pricePaid,
        String paymentRef,
        LastPurchase lastPurchase) {
}
