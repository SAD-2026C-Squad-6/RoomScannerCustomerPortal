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

    /**
     * "Check eligibility": asks PP whether this customer may review this booking (contract 6c). PP decides, because it
     * owns the bookings, and a yes must also fit our own confirmed booking.
     *
     * <p>When the answer is no, {@code reason} is {@code NOT_OWNER}, {@code BOOKING_CANCELLED}, {@code NOT_CONFIRMED} or
     * {@code STAY_NOT_STARTED}. {@code eligibleFrom} is the first day of the stay, a date in {@code timeZone}.
     *
     * <p>Call it with no database transaction open: an answer can take 5 s.
     *
     * @throws com.roomscanner.cp.shared.error.ApiException 404 {@code NOT_FOUND} for a booking PP doesn't know, 504
     *         {@code PARTNER_TIMEOUT} after 5 s, 502 {@code REVIEW_ELIGIBILITY_UNAVAILABLE} when a yes doesn't fit our own
     *         booking or without the {@code reviews} profile, or another code when PP can't be asked or its answer is no use
     */
    ReviewEligibility checkReviewEligibility(UUID customerId, String bookingRef);
}
