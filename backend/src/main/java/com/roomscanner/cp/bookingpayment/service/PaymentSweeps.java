package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttempt;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * What the webhook alone can't do. Both jobs are safe to run twice, or in two backends at once: {@link PaymentResults}
 * settles a payment only once.
 */
@Service
class PaymentSweeps {

    static final Duration GIVE_UP_AFTER = Duration.ofMinutes(35); // #33 §4.5
    private static final int BATCH = 50;
    private static final Logger log = LoggerFactory.getLogger(PaymentSweeps.class);

    private final PaymentAttemptRepository attempts;
    private final PaymentGateway gateway;
    private final PaymentResults results;
    private final Clock clock;

    PaymentSweeps(PaymentAttemptRepository attempts, PaymentGateway gateway, PaymentResults results, Clock clock) {
        this.attempts = attempts;
        this.gateway = gateway;
        this.results = results;
        this.clock = clock;
    }

    /**
     * Closes pages whose time is up: a quote lasts 15 minutes, Stripe's page at least 30. Stripe's answer also shows a
     * payment whose webhook never arrived.
     */
    void closeOverdue() {
        each(attempts.findOverdue(clock.instant(), BATCH),
                attempt -> results.apply(attempt.paymentId(), gateway.close(attempt.checkoutSessionId())));
    }

    /** Gives up attempts that never got a page, so they don't block a new Premium purchase for ever. */
    void failNeverOpened() {
        each(attempts.findNeverOpened(clock.instant().minus(GIVE_UP_AFTER), BATCH),
                attempt -> results.neverOpened(attempt.paymentId()));
    }

    private void each(List<PaymentAttempt> due, Consumer<PaymentAttempt> job) {
        for (PaymentAttempt attempt : due) {
            try {
                job.accept(attempt);
            } catch (RuntimeException e) {
                log.warn("Payment {} is not settled yet, trying again later: {}", attempt.paymentId(), e.getMessage());
            }
        }
    }
}
