package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * The payment pages at Stripe, as this module needs them. {@link StripeGateway} is the real one, {@link DevGateway}
 * pretends in {@code dev}, {@link UnavailableGateway} refuses when no key is set. {@link PaymentGatewayConfig} chooses.
 * No transaction may be open during a call.
 */
interface PaymentGateway {

    /** Opens a payment page. The same key and fields again give the same page. */
    Page open(PageRequest request);

    /** What the page is now. */
    PageState read(String sessionId);

    /** Closes an open page. A page that is already paid or expired is not an error: its state is returned. */
    PageState close(String sessionId);

    /** @param expiresAt when Stripe closes the page by itself: 30 minutes to 24 hours ahead */
    record PageRequest(UUID idempotencyKey, Money amount, String title, String successUrl, String cancelUrl,
            Instant expiresAt, Map<String, String> metadata) {}

    record Page(String sessionId, String url) {}

    /** {@code url} only when OPEN; the last three only when PAID. */
    record PageState(Status status, String url, String paymentRef, Money paid, Instant paidAt) {

        static PageState open(String url) {
            return new PageState(Status.OPEN, url, null, null, null);
        }

        static PageState expired() {
            return new PageState(Status.EXPIRED, null, null, null, null);
        }

        static PageState paid(String paymentRef, Money paid, Instant paidAt) {
            return new PageState(Status.PAID, null, paymentRef, paid, paidAt);
        }
    }

    enum Status { OPEN, PAID, EXPIRED }

    /** Stripe can't be reached, or refused. It says nothing about whether the customer paid. */
    class GatewayUnavailable extends RuntimeException {

        GatewayUnavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
