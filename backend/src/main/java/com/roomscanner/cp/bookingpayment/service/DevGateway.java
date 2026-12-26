package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.TaskScheduler;

/**
 * Pretends to be Stripe in {@code dev}, for bookings and Premium, so nobody needs a Stripe key: the browser goes
 * straight to the result page and the payment is reported a few seconds later, through the same code as a real one.
 * Only exists when {@code dev} is the only active profile ({@link DevPaymentStubCondition}), so a deployed build can
 * never give anything away.
 */
class DevGateway implements PaymentGateway {

    static final String SESSION_PREFIX = "cs_dev_";
    static final Duration PAYS_AFTER = Duration.ofSeconds(3);

    /** What the pretend payment ends in; set with {@code cp.payment.stub-outcome}. */
    enum Outcome { PAID, FAILED }

    private final PaymentAttemptRepository attempts;
    private final PaymentResults results;
    private final TaskScheduler scheduler;
    private final Outcome outcome;
    private final Clock clock;

    // In memory only: after a restart every page counts as expired, and the customer simply pays again.
    private final Map<String, PageState> pages = new ConcurrentHashMap<>();

    DevGateway(PaymentAttemptRepository attempts, PaymentResults results, TaskScheduler scheduler, Outcome outcome,
            Clock clock) {
        this.attempts = attempts;
        this.results = results;
        this.scheduler = scheduler;
        this.outcome = outcome;
        this.clock = clock;
    }

    @Override
    public Page open(PageRequest request) {
        String sessionId = SESSION_PREFIX + request.idempotencyKey();
        if (pages.putIfAbsent(sessionId, PageState.open(request.successUrl())) == null) {
            scheduler.schedule(() -> finish(sessionId, request), clock.instant().plus(PAYS_AFTER));
        }
        return new Page(sessionId, request.successUrl());
    }

    @Override
    public PageState read(String sessionId) {
        checkOurs(sessionId);
        return pages.getOrDefault(sessionId, PageState.expired());
    }

    @Override
    public PageState close(String sessionId) {
        checkOurs(sessionId);
        return pages.compute(sessionId, (id, page) ->
                page == null || page.status() == Status.OPEN ? PageState.expired() : page);
    }

    /** A page the real Stripe opened before the developer switched to this one: only Stripe knows whether it was paid. */
    private static void checkOurs(String sessionId) {
        if (!sessionId.startsWith(SESSION_PREFIX)) {
            throw new GatewayUnavailable("The pretend Stripe can't tell about a page of the real one", null);
        }
    }

    private void finish(String sessionId, PageRequest request) {
        PageState end = outcome == Outcome.FAILED ? PageState.expired()
                : PageState.paid("dev_pay_" + request.idempotencyKey(), request.amount(), clock.instant());
        PageState now = pages.computeIfPresent(sessionId, (id, page) -> page.status() == Status.OPEN ? end : page);
        if (now != end) {
            return; // closed in the meantime
        }
        UUID paymentId = attempts.findByKey(request.idempotencyKey()).orElseThrow().paymentId();
        if (outcome == Outcome.FAILED) {
            results.declined(paymentId, "card_declined", "insufficient_funds");
        }
        results.apply(paymentId, end);
    }
}
