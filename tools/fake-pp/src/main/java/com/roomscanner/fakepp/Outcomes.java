package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Bookings.Booking;
import com.roomscanner.fakepp.Bookings.ReturnPayout;
import com.roomscanner.fakepp.Catalogue.Money;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The outcomes PP sends by itself (contract 7e, plan §4.1): the receptionist's answer, a rejection after payment and
 * the return payouts. One version counter per {@code cpOrderId}, every message takes the next number, and each
 * message has its own {@code outcomeId}:
 * <ul>
 * <li>confirmed: accepted 1 → confirmed 2;</li>
 * <li>the receptionist rejects: cancelled → payout PENDING → payout SUCCEEDED (or FAILED);</li>
 * <li>the customer cancels: the cancel reply carries the PENDING payout → payout SUCCEEDED (or FAILED);</li>
 * <li>refused after payment: REJECTED 1 → payout PENDING 2 → SUCCEEDED 3, or only REJECTED 1 when the money goes
 * back by hand ({@code NOT_FOUND}, {@code INVALID_REQUEST}).</li>
 * </ul>
 */
@Component
class Outcomes implements BookingNews, DisposableBean {

    static final String BOOKING_TOPIC = "booking.outcome";
    static final String PAYOUT_TOPIC = "payout.status";
    static final String BOOKING_OPERATION = "booking.outcome.record";
    static final String PAYOUT_OPERATION = "payout.status.record";
    static final String PAYOUT_FAILURE = "payout_failed: recipient_account_invalid";
    /** Refusals whose money PP sends back by return payout (7c); the others are returned by hand. */
    private static final Set<String> MONEY_BACK = Set.of("INSUFFICIENT_AVAILABILITY", "AMOUNT_MISMATCH",
            "QUOTE_EXPIRED");

    private static final Logger log = LoggerFactory.getLogger(Outcomes.class);

    // ---- Message bodies (the contract's field names)

    record BookingOutcome(String outcomeId, String bookingRef, String cpOrderId, long version, String bookingStatus,
            String cancelledBy, String rejectionReason, String originalPaymentRef, Instant occurredAt) {
    }

    record PayoutOutcome(String outcomeId, String bookingRef, String cpOrderId, long version,
            String originalPaymentRef, ReturnPayout returnPayout, Instant occurredAt) {
    }

    /** A paid order PP refused: it has no booking, but its money may still go back (7c). */
    static final class Refused {
        final String cpOrderId;
        final String paymentRef;
        final Money paid;
        long counter;
        ReturnPayout payout;

        Refused(String cpOrderId, String paymentRef, Money paid) {
            this.cpOrderId = cpOrderId;
            this.paymentRef = paymentRef;
            this.paid = paid;
        }
    }

    private final Publisher publisher;
    private final Stock stock;
    private final Modes modes;
    private final Clock clock;
    private final Duration receptionistDelay;
    private final Duration payoutDelay;
    private final ScheduledExecutorService later = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, Refused> refused = new ConcurrentHashMap<>();
    // The last message of each part per order, for the old-version test (plan §5).
    private final Map<String, BookingOutcome> lastBooking = new ConcurrentHashMap<>();
    private final Map<String, PayoutOutcome> lastPayout = new ConcurrentHashMap<>();

    @Autowired
    Outcomes(Publisher publisher, Stock stock, Modes modes,
            @Value("${fake-pp.receptionist-delay:10s}") Duration receptionistDelay,
            @Value("${fake-pp.payout-delay:5s}") Duration payoutDelay) {
        this(publisher, stock, modes, Clock.systemUTC(), receptionistDelay, payoutDelay);
    }

    Outcomes(Publisher publisher, Stock stock, Modes modes, Clock clock, Duration receptionistDelay,
            Duration payoutDelay) {
        this.publisher = publisher;
        this.stock = stock;
        this.modes = modes;
        this.clock = clock;
        this.receptionistDelay = receptionistDelay;
        this.payoutDelay = payoutDelay;
    }

    // ---- BookingNews: what follows a request from CP

    @Override
    public void accepted(Booking booking) {
        switch (modes.receptionist()) {
            case CONFIRM -> after(receptionistDelay, () -> confirm(booking));
            case REJECT -> after(receptionistDelay, () -> reject(booking));
            case MANUAL -> log.info("FAKE PP: {} waits for the receptionist (/fake/bookings/{}/confirm or /reject)",
                    booking.bookingRef, booking.bookingRef);
        }
    }

    @Override
    public void refused(Bookings.CreateRequest request, PartnerFailure refusal) {
        Bookings.Payment payment = request.payment();
        if (payment == null || payment.paymentRef() == null || payment.amount() == null) {
            log.warn("FAKE PP: order {} was refused without a payment to name, so no REJECTED outcome is sent",
                    request.cpOrderId());
            return;
        }
        Refused order = new Refused(request.cpOrderId(), payment.paymentRef(), payment.amount());
        refused.put(order.cpOrderId, order);
        synchronized (order) {
            sendBooking(new BookingOutcome(newId(), null, order.cpOrderId, ++order.counter, "REJECTED", null,
                    refusal.code(), order.paymentRef, clock.instant()));
            if (!MONEY_BACK.contains(refusal.code())) {
                return; // NOT_FOUND, INVALID_REQUEST: the two teams return the money by hand
            }
            order.payout = new ReturnPayout(null, "PENDING", order.paid, null);
            sendPayout(new PayoutOutcome(newId(), null, order.cpOrderId, ++order.counter, order.paymentRef,
                    order.payout, clock.instant()));
        }
        after(payoutDelay, () -> finishPayout(order));
    }

    @Override
    public void cancelledByCustomer(Booking booking) {
        after(payoutDelay, () -> finishPayout(booking));
    }

    // ---- The receptionist, also from the control page

    /** Confirms a booking that waits for approval. */
    void confirm(Booking booking) {
        synchronized (booking) {
            if (!"PENDING_APPROVAL".equals(booking.status)) {
                throw new IllegalStateException(booking.bookingRef + " is " + booking.status + ", not waiting");
            }
            booking.status = "CONFIRMED";
            booking.version = booking.next();
            sendBooking(bookingOutcome(booking));
        }
    }

    /** The receptionist cancels: the booking is CANCELLED, and its money goes back by return payout. */
    void reject(Booking booking) {
        synchronized (booking) {
            receptionistCancels(booking);
            sendBooking(bookingOutcome(booking));
            booking.payout = new ReturnPayout(null, "PENDING", booking.paid, null);
            sendPayout(payoutOutcome(booking, booking.next()));
        }
        after(payoutDelay, () -> finishPayout(booking));
    }

    /**
     * For a confirmed booking: payout PENDING (the higher version) first, then, once CP has acknowledged it, the
     * cancellation. CP must apply both, because it keeps the booking part and the payout part apart (plan §5).
     */
    void outOfOrder(Booking booking) {
        BookingOutcome cancelled;
        PayoutOutcome pending;
        synchronized (booking) {
            if (!"CONFIRMED".equals(booking.status)) {
                throw new IllegalStateException(booking.bookingRef + " is " + booking.status + ", not CONFIRMED");
            }
            receptionistCancels(booking);
            cancelled = bookingOutcome(booking);
            booking.payout = new ReturnPayout(null, "PENDING", booking.paid, null);
            pending = payoutOutcome(booking, booking.next());
        }
        // Its own thread: the wait for CP must not hold up the other timers.
        Thread.ofVirtual().start(() -> {
            sendPayout(pending);
            try {
                Optional<Publisher.Ack> ack = publisher.awaitAck(pending.outcomeId(), Duration.ofSeconds(30));
                if (ack.isEmpty()) {
                    log.warn("FAKE PP: FAILED: no acknowledgement for payout v{}, the cancellation v{} is not sent",
                            pending.version(), cancelled.version());
                    return;
                }
                if (!ack.get().recorded()) {
                    // The test needs CP to have taken the newer payout first (plan §5).
                    log.warn("FAKE PP: FAILED: CP did not record payout v{} ({}), the cancellation v{} is not sent",
                            pending.version(), ack.get().answer(), cancelled.version());
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            sendBooking(cancelled);
        });
    }

    /** Sends the last message of one part again with a new outcomeId but the same version: CP must ignore it. */
    Optional<String> oldVersion(String cpOrderId, String part) {
        String outcomeId = newId();
        switch (part) {
            case "booking" -> {
                BookingOutcome last = lastBooking.get(cpOrderId);
                if (last == null) {
                    return Optional.empty();
                }
                sendBooking(new BookingOutcome(outcomeId, last.bookingRef(), cpOrderId, last.version(),
                        last.bookingStatus(), last.cancelledBy(), last.rejectionReason(), last.originalPaymentRef(),
                        clock.instant()));
            }
            case "payout" -> {
                PayoutOutcome last = lastPayout.get(cpOrderId);
                if (last == null) {
                    return Optional.empty();
                }
                sendPayout(new PayoutOutcome(outcomeId, last.bookingRef(), cpOrderId, last.version(),
                        last.originalPaymentRef(), last.returnPayout(), clock.instant()));
            }
            default -> throw new IllegalArgumentException("part must be booking or payout");
        }
        return Optional.of(outcomeId);
    }

    // ---- Helpers

    private void receptionistCancels(Booking booking) {
        if (!booking.active()) {
            throw new IllegalStateException(booking.bookingRef + " is " + booking.status);
        }
        booking.status = "CANCELLED";
        booking.version = booking.next();
        booking.cancelledBy = "RECEPTIONIST";
        booking.cancelledAt = clock.instant();
        stock.release(booking.held());
    }

    private void finishPayout(Booking booking) {
        synchronized (booking) {
            booking.payout = finished(booking.payout);
            sendPayout(payoutOutcome(booking, booking.next()));
        }
    }

    private void finishPayout(Refused order) {
        synchronized (order) {
            order.payout = finished(order.payout);
            sendPayout(new PayoutOutcome(newId(), null, order.cpOrderId, ++order.counter, order.paymentRef,
                    order.payout, clock.instant()));
        }
    }

    private ReturnPayout finished(ReturnPayout pending) {
        return modes.payoutFails()
                ? new ReturnPayout(null, "FAILED", pending.amount(), PAYOUT_FAILURE)
                : new ReturnPayout("tr_fake_" + UUID.randomUUID().toString().substring(0, 8), "SUCCEEDED",
                        pending.amount(), null);
    }

    private BookingOutcome bookingOutcome(Booking booking) {
        return new BookingOutcome(newId(), booking.bookingRef, booking.cpOrderId, booking.version, booking.status,
                booking.cancelledBy, null, booking.paymentRef, clock.instant());
    }

    private PayoutOutcome payoutOutcome(Booking booking, long version) {
        return new PayoutOutcome(newId(), booking.bookingRef, booking.cpOrderId, version, booking.paymentRef,
                booking.payout, clock.instant());
    }

    private void sendBooking(BookingOutcome outcome) {
        lastBooking.put(outcome.cpOrderId(), outcome);
        publisher.outcome(BOOKING_TOPIC, outcome.cpOrderId(), BOOKING_OPERATION, outcome.outcomeId(), outcome);
        log.info("FAKE PP: sent {} v{} {} for order {}", BOOKING_OPERATION, outcome.version(),
                outcome.bookingStatus(), outcome.cpOrderId());
    }

    private void sendPayout(PayoutOutcome outcome) {
        lastPayout.put(outcome.cpOrderId(), outcome);
        publisher.outcome(PAYOUT_TOPIC, outcome.cpOrderId(), PAYOUT_OPERATION, outcome.outcomeId(), outcome);
        log.info("FAKE PP: sent {} v{} {} for order {}", PAYOUT_OPERATION, outcome.version(),
                outcome.returnPayout().status(), outcome.cpOrderId());
    }

    private void after(Duration delay, Runnable task) {
        later.schedule(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("FAKE PP: {}", e.getMessage());
            }
        }, delay.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static String newId() {
        return "out_fake_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    @Override
    public void destroy() {
        later.shutdownNow();
    }
}
