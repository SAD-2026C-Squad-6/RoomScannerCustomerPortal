package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.shared.error.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Answers for the Booking & payment module until the real Stripe implementation lands (#79), whenever the development
 * stub is off. It lets the app start in every profile (CI, Docker, {@code prod}) once Premium takes
 * {@code BookingPaymentApi} as a normal constructor parameter (#84), and it never grants anything: every payment is
 * refused with the contract's "payment service not responding" error, which the client may retry. #79 replaces it.
 */
@Service
@Conditional(DevPaymentStubCondition.Off.class)
class UnavailableBookingPaymentApi implements BookingPaymentApi {
    private final Optional<ReviewEligibilityService> eligibility;

    UnavailableBookingPaymentApi(Optional<ReviewEligibilityService> eligibility) {
        this.eligibility = eligibility;
    }

    @Override
    public ReviewEligibility checkReviewEligibility(UUID owner, String ref) {
        return eligibility.map(service -> service.check(owner, ref))
                .orElseGet(() -> BookingPaymentApi.super.checkReviewEligibility(owner, ref));
    }

    @Override
    public PremiumCheckout paySubscription(PaySubscriptionRequest request) {
        throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE",
                "The payment service is not responding. Please try again.");
    }
}
