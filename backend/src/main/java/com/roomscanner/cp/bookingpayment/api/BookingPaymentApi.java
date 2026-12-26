package com.roomscanner.cp.bookingpayment.api;

import com.roomscanner.cp.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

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

    /** Only the partner can grant eligibility. Payment-only adapters must fail closed. */
    default ReviewEligibility checkReviewEligibility(UUID customerId, String bookingRef) {
        throw new ApiException(HttpStatus.BAD_GATEWAY,
                "REVIEW_ELIGIBILITY_UNAVAILABLE", "Cannot confirm eligibility.");
    }
}
