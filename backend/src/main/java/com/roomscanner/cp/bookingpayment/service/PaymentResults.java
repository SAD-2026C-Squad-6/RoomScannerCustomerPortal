package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttempt;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageState;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one place that settles a payment, whoever brings the news: Stripe's webhook, the job that asks Stripe, or the
 * pretend gateway. Each method locks the attempt and is safe to repeat. The payment and what follows from it (the
 * booking for PP, the Premium period) are saved together or not at all.
 */
@Service
class PaymentResults {

    static final String EXPIRED = "checkout_expired";
    private static final String NOT_OPENED = "checkout_not_opened";

    private static final Logger log = LoggerFactory.getLogger(PaymentResults.class);
    /** Stripe advises not to tell the customer these reasons (decided 21 Dec: they show only {@code card_declined}). */
    private static final Set<String> HIDDEN_DECLINES =
            Set.of("lost_card", "stolen_card", "pickup_card", "fraudulent", "merchant_blacklist");

    private final PaymentAttemptRepository attempts;
    private final BookingCommandRepository commands;
    private final PartnerClient partner;
    // Lazy: Premium also calls this module, and two normal parameters would be a startup loop (#33 §5.1).
    private final ObjectProvider<PremiumApi> premium;

    PaymentResults(PaymentAttemptRepository attempts, BookingCommandRepository commands, PartnerClient partner,
            ObjectProvider<PremiumApi> premium) {
        this.attempts = attempts;
        this.commands = commands;
        this.partner = partner;
        this.premium = premium;
    }

    /** What the gateway says about the page. OPEN changes nothing. */
    @Transactional
    public void apply(UUID paymentId, PageState page) {
        switch (page.status()) {
            case PAID -> paid(paymentId, page.paymentRef(), page.paid(), page.paidAt());
            case EXPIRED -> failed(paymentId, EXPIRED);
            case OPEN -> { }
        }
    }

    /** Also for an attempt that already FAILED: Stripe has the customer's money, so it counts. */
    @Transactional
    public void paid(UUID paymentId, String paymentRef, Money paid, Instant paidAt) {
        PaymentAttempt attempt = lock(paymentId);
        if (attempt.isSucceeded()) {
            return;
        }
        if (!attempt.amount().equals(paid)) {
            throw new IllegalStateException("Payment " + paymentId + ": Stripe charged " + paid + ", expected "
                    + attempt.amount());
        }
        attempts.markSucceeded(paymentId, paymentRef, paidAt);
        if (attempt.subscriptionId() != null) {
            premium.getObject().activate(new PremiumPaymentSucceeded(attempt.subscriptionId(), paymentRef, paidAt));
            return;
        }
        UUID orderId = attempt.orderId();
        if (!commands.markSent(orderId)) {
            throw new IllegalStateException("Order " + orderId + " was paid but is not a draft any more");
        }
        Optional<UUID> message =
                partner.sendBooking(commands.paidBooking(orderId, new PaymentProof(paymentRef, paid, paidAt)));
        commands.insertCreate(orderId, message.orElse(null));
        log.info("Order {} is paid and goes to the partner", orderId);
    }

    /**
     * The page can't be paid any more. A decline the customer saw before is the better cause, so it is kept.
     * A payment that already has a result keeps it.
     */
    @Transactional
    public void failed(UUID paymentId, String reason) {
        PaymentAttempt attempt = lock(paymentId);
        if (attempt.isSucceeded() || attempt.isFailed()) {
            return;
        }
        String cause = attempt.failureReason() == null ? reason : attempt.failureReason();
        attempts.markFailed(paymentId, cause);
        if (attempt.subscriptionId() != null) {
            premium.getObject().recordFailure(new PremiumPaymentFailed(attempt.subscriptionId(), cause));
        }
    }

    /** We never got a page for this attempt. If a slow request opened one just now, the customer has it: keep it. */
    @Transactional
    public void neverOpened(UUID paymentId) {
        if (lock(paymentId).isCreated()) {
            failed(paymentId, NOT_OPENED);
        }
    }

    /** A declined card. The page stays open for another card, so only the cause is kept. */
    @Transactional
    public void declined(UUID paymentId, String code, String declineCode) {
        PaymentAttempt attempt = lock(paymentId);
        if (attempt.isSucceeded() || attempt.isFailed()) {
            return;
        }
        attempts.keepCause(paymentId, causeOf(code, declineCode));
    }

    static String causeOf(String code, String declineCode) {
        if (code == null) {
            return "payment_failed";
        }
        return declineCode == null || declineCode.equals(code) || HIDDEN_DECLINES.contains(declineCode)
                ? code : code + ": " + declineCode;
    }

    private PaymentAttempt lock(UUID paymentId) {
        return attempts.lockById(paymentId)
                .orElseThrow(() -> new IllegalStateException("Unknown payment " + paymentId));
    }
}
