package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stands in for Stripe while Premium is being built (#33 §6): sends the browser straight to the result page and
 * reports the payment a few seconds later. It writes nothing, because no money moves.
 *
 * <p>Only exists when {@code dev} is the only active profile and {@code cp.payment.stub} is not {@code false}
 * ({@link DevPaymentStubCondition}), so a deployed build can never give Premium away; {@link UnavailableBookingPaymentApi}
 * answers otherwise. #79 replaces both with the real implementation.
 */
@Service
@Conditional(DevPaymentStubCondition.class)
class DevBookingPaymentApiStub implements BookingPaymentApi {

    static final Duration CHECKOUT_LIFETIME = Duration.ofMinutes(30);
    static final Duration PAYS_AFTER = Duration.ofSeconds(3);

    /** What the pretend payment ends in; set with {@code cp.payment.stub-outcome}. */
    enum Outcome { PAID, FAILED }

    private static final Logger log = LoggerFactory.getLogger(DevBookingPaymentApiStub.class);

    private final ObjectProvider<PremiumApi> premium;
    private final TaskScheduler scheduler;
    private final String frontendUrl;
    private final Outcome outcome;
    private final Clock clock;

    // One entry per purchase key: the same key must give the same page. A ConcurrentHashMap is safe when two
    // requests arrive at the same moment.
    private final Map<UUID, PremiumCheckout> checkouts = new ConcurrentHashMap<>();

    @Autowired
    DevBookingPaymentApiStub(ObjectProvider<PremiumApi> premium, TaskScheduler scheduler,
            @Value("${cp.frontend-url:http://localhost:5173}") String frontendUrl,
            @Value("${cp.payment.stub-outcome:PAID}") Outcome outcome) {
        this(premium, scheduler, frontendUrl, outcome, Clock.systemUTC());
    }

    DevBookingPaymentApiStub(ObjectProvider<PremiumApi> premium, TaskScheduler scheduler, String frontendUrl,
            Outcome outcome, Clock clock) {
        this.premium = premium;
        this.scheduler = scheduler;
        this.frontendUrl = frontendUrl;
        this.outcome = outcome;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public PremiumCheckout paySubscription(PaySubscriptionRequest request) {
        return checkouts.computeIfAbsent(request.purchaseKey(), key -> open(request));
    }

    private PremiumCheckout open(PaySubscriptionRequest request) {
        scheduler.schedule(() -> settle(request), clock.instant().plus(PAYS_AFTER));
        return new PremiumCheckout(frontendUrl + "/premium/result", clock.instant().plus(CHECKOUT_LIFETIME));
    }

    private void settle(PaySubscriptionRequest request) {
        PremiumApi api = premium.getIfAvailable();
        if (api == null) {
            log.warn("Payment stub: no PremiumApi implementation yet (#73/#84), subscription {} stays pending",
                    request.subscriptionId());
            return;
        }
        if (outcome == Outcome.FAILED) {
            api.recordFailure(new PremiumPaymentFailed(request.subscriptionId(), "card_declined: insufficient_funds"));
            return;
        }
        String paymentRef = "dev_pay_" + request.purchaseKey().toString().substring(0, 8);
        api.activate(new PremiumPaymentSucceeded(request.subscriptionId(), paymentRef, clock.instant()));
    }
}
