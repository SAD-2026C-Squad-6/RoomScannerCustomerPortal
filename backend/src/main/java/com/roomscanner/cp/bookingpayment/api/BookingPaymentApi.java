package com.roomscanner.cp.bookingpayment.api;

import java.util.UUID;

/**
 * The entry of the Booking &amp; payment module (BE-M03, "Booking &amp; payment API" on the M1 diagram): the only
 * interface other modules call. Designed in {@code docs/backend/33-payment-port.md} (#33).
 */
public interface BookingPaymentApi {

    /**
     * "Pay subscription": opens (or reopens) the checkout page for one Premium purchase. The same
     * {@code purchaseKey} again gives the same page, never a second charge. The result arrives later through
     * {@code PremiumApi.activate} or {@code recordFailure}, never as this return value.
     *
     * <p>Call it with no database transaction open (#33 §4.3).
     *
     * @throws com.roomscanner.cp.shared.error.ApiException 502 {@code PAYMENT_GATEWAY_UNAVAILABLE} when the payment
     *         gateway can't be reached; safe to retry with the same key
     */
    PremiumCheckout paySubscription(PaySubscriptionRequest request);

    /** Check the partner's evidence before granting a review. A local booking alone is insufficient. */
    ReviewEligibility checkReviewEligibility(UUID customerId, String bookingRef);
}
