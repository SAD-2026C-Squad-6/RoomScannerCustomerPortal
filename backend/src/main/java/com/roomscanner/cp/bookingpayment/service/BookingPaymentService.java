package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import org.springframework.stereotype.Service;

/** This module's door for the other modules (BE-M03). It only passes the call on (#33 §2). */
@Service
class BookingPaymentService implements BookingPaymentApi {

    private final PaymentService payments;

    BookingPaymentService(PaymentService payments) {
        this.payments = payments;
    }

    @Override
    public PremiumCheckout paySubscription(PaySubscriptionRequest request) {
        return payments.payPremium(request);
    }
}
