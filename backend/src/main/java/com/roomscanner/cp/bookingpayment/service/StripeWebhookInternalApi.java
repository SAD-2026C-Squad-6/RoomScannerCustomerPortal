package com.roomscanner.cp.bookingpayment.service;

/** What the webhook controller may ask (BE-M04). */
public interface StripeWebhookInternalApi {

    /**
     * Checks Stripe's signature on the exact bytes received and applies the event once (contract 7i).
     *
     * @throws com.roomscanner.cp.shared.error.ApiException 400 when the signature is missing or wrong
     */
    void receive(byte[] body, String signature);
}
