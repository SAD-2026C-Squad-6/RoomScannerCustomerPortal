package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.bookingpayment.service.StripeWebhookInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Stripe's messages (contract 7i). Nobody is signed in here: only the signature proves that it is Stripe. */
@RestController
class StripeWebhookController {

    /** Stripe's messages are a few KB. Anyone can call this address, so a huge body is never read to the end. */
    private static final int MAX_BODY = 256 * 1024;

    private final StripeWebhookInternalApi webhook;

    StripeWebhookController(StripeWebhookInternalApi webhook) {
        this.webhook = webhook;
    }

    @PostMapping("/webhooks/stripe")
    Map<String, Object> receive(HttpServletRequest request,
            @RequestHeader(name = "Stripe-Signature", required = false) String signature) throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "The message is too large.");
        }
        webhook.receive(body, signature);
        return Map.of();
    }
}
