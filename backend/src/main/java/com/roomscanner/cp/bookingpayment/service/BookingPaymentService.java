package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** This module's door for the other modules (BE-M03). It only passes the call on (#33 §2). */
@Service
class BookingPaymentService implements BookingPaymentApi {

    private final PaymentService payments;
    private final Optional<ReviewEligibilityService> eligibility;

    BookingPaymentService(PaymentService payments, Optional<ReviewEligibilityService> eligibility) {
        this.eligibility = eligibility;
        this.payments = payments;
    }

    @Override
    public ReviewEligibility checkReviewEligibility(UUID customerId, String bookingRef) {
        // PostgreSQL varchar(64) counts code points. Invalid references must never reach the partner: this one
        // becomes the Kafka key of the question.
        if (bookingRef == null || bookingRef.isBlank() || bookingRef.codePoints().anyMatch(Character::isISOControl)
                || bookingRef.codePointCount(0, bookingRef.length()) > 64) {
            throw new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "Unknown booking.");
        }
        // Only the reviews profile installs the mirror and provider checks.
        return eligibility.orElseThrow(() -> new ApiException(HttpStatus.BAD_GATEWAY,
                "REVIEW_ELIGIBILITY_UNAVAILABLE", "Cannot confirm eligibility.")).check(customerId, bookingRef);
    }

    @Override
    public PremiumCheckout paySubscription(PaySubscriptionRequest request) {
        return payments.payPremium(request);
    }
}
