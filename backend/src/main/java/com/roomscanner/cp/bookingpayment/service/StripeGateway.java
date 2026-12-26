package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.shared.money.Money;
import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionCreateParams.AllowedPaymentMethodType;
import com.stripe.param.checkout.SessionCreateParams.LineItem;
import com.stripe.param.checkout.SessionCreateParams.PaymentIntentData;
import com.stripe.param.checkout.SessionRetrieveParams;
import com.stripe.service.checkout.SessionService;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/** Stripe's hosted checkout page in test mode (contract 7b). Card details go only to Stripe. */
class StripeGateway implements PaymentGateway {

    private static final int CONNECT_TIMEOUT_MS = 3_000;

    private final SessionService sessions;

    StripeGateway(String secretKey) {
        this(secretKey, null, Duration.ofSeconds(10), 1);
    }

    /** For tests: another address, a shorter wait, no second try. */
    StripeGateway(String secretKey, String apiBase, Duration readTimeout, int networkRetries) {
        StripeClient.StripeClientBuilder builder = StripeClient.builder().setApiKey(secretKey)
                .setConnectTimeout(CONNECT_TIMEOUT_MS).setReadTimeout((int) readTimeout.toMillis())
                .setMaxNetworkRetries(networkRetries);
        if (apiBase != null) {
            builder.setApiBase(apiBase);
        }
        this.sessions = builder.build().v1().checkout().sessions();
    }

    @Override
    public Page open(PageRequest request) {
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .addAllowedPaymentMethodType(AllowedPaymentMethodType.CARD) // a card is paid or declined at once
                // Otherwise Stripe converts the price and offers the visitor's own currency first (dong instead of $).
                .setAdaptivePricing(SessionCreateParams.AdaptivePricing.builder().setEnabled(false).build())
                .setSuccessUrl(request.successUrl())
                .setCancelUrl(request.cancelUrl())
                .setExpiresAt(request.expiresAt().getEpochSecond())
                .addLineItem(LineItem.builder().setQuantity(1L)
                        .setPriceData(LineItem.PriceData.builder()
                                .setCurrency(request.amount().currency().toLowerCase(Locale.ROOT))
                                .setUnitAmount(request.amount().amount())
                                .setProductData(LineItem.PriceData.ProductData.builder()
                                        .setName(request.title()).build())
                                .build())
                        .build())
                .putAllMetadata(request.metadata())
                // A declined card arrives as a PaymentIntent, so it needs the metadata too.
                .setPaymentIntentData(PaymentIntentData.builder().putAllMetadata(request.metadata()).build())
                .build();
        try {
            Session session = sessions.create(params,
                    RequestOptions.builder().setIdempotencyKey(request.idempotencyKey().toString()).build());
            return new Page(session.getId(), session.getUrl());
        } catch (StripeException e) {
            throw unavailable("open a page", e);
        }
    }

    @Override
    public PageState read(String sessionId) {
        if (isPretend(sessionId)) {
            return PageState.expired();
        }
        try {
            return stateOf(sessions.retrieve(sessionId,
                    SessionRetrieveParams.builder().addExpand("payment_intent.latest_charge").build()));
        } catch (StripeException e) {
            throw unavailable("read a page", e);
        }
    }

    @Override
    public PageState close(String sessionId) {
        if (isPretend(sessionId)) {
            return PageState.expired();
        }
        try {
            sessions.expire(sessionId);
            return PageState.expired();
        } catch (InvalidRequestException e) {
            return read(sessionId); // only an open page can be closed: it was paid or expired in the meantime
        } catch (StripeException e) {
            throw unavailable("close a page", e);
        }
    }

    private static PageState stateOf(Session session) {
        if ("expired".equals(session.getStatus())) {
            return PageState.expired();
        }
        if ("complete".equals(session.getStatus()) && "paid".equals(session.getPaymentStatus())) {
            // The time of the charge, not of this call: PP compares it with the quote's deadline (contract 7b).
            Instant paidAt = Instant.ofEpochSecond(
                    session.getPaymentIntentObject().getLatestChargeObject().getCreated());
            return PageState.paid(session.getPaymentIntent(), new Money(session.getAmountTotal(),
                    session.getCurrency().toUpperCase(Locale.ROOT)), paidAt);
        }
        return PageState.open(session.getUrl());
    }

    /** A page made by {@link DevGateway} before the developer switched to the real Stripe. */
    private static boolean isPretend(String sessionId) {
        return sessionId.startsWith(DevGateway.SESSION_PREFIX);
    }

    private static GatewayUnavailable unavailable(String action, StripeException e) {
        return new GatewayUnavailable("Stripe could not " + action + ": " + e.getClass().getSimpleName()
                + " (HTTP " + e.getStatusCode() + ", request " + e.getRequestId() + ")", e);
    }
}
