package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** This module's door for the other modules (BE-M03). It only passes the calls on (#33 §2). */
@Service
class BookingPaymentService implements BookingPaymentApi {

    private static final int MAX_BOOKING_REF = 64; // booking_mirror.booking_ref is varchar(64)

    private final PaymentService payments;
    private final PartnerClient partner;

    BookingPaymentService(PaymentService payments, PartnerClient partner) {
        this.payments = payments;
        this.partner = partner;
    }

    @Override
    public PremiumCheckout paySubscription(PaySubscriptionRequest request) {
        return payments.payPremium(request);
    }

    @Override
    public ReviewEligibility checkReviewEligibility(UUID customerId, String bookingRef) {
        if (!canExist(bookingRef)) {
            throw new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "Unknown booking.");
        }
        PartnerClient.Eligibility answer = partner.reviewEligibility(customerId, bookingRef);
        return new ReviewEligibility(answer.bookingRef(), answer.customerId(), answer.providerId(), answer.eligible(),
                answer.eligibleFrom(), answer.timeZone(), answer.reason(), answer.checkedAt());
    }

    /** The number is whatever the customer sent. PostgreSQL can't save a NUL character with the question. */
    private static boolean canExist(String bookingRef) {
        return bookingRef != null && !bookingRef.isBlank() && bookingRef.length() <= MAX_BOOKING_REF
                && bookingRef.chars().noneMatch(Character::isISOControl);
    }
}
