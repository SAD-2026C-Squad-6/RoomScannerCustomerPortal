package com.roomscanner.cp.premium.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.premium.api.ExpiredPeriod;
import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import com.roomscanner.cp.premium.dto.LastPurchase;
import com.roomscanner.cp.premium.dto.PurchaseResponse;
import com.roomscanner.cp.premium.dto.PurchaseStatus;
import com.roomscanner.cp.premium.dto.SubscriptionStatusResponse;
import com.roomscanner.cp.premium.repository.PremiumSubscription;
import com.roomscanner.cp.premium.repository.PremiumSubscriptionRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.money.Money;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Premium (#34 §4): buying the yearly plan, activating it after payment, and answering "is this customer Premium?".
 * Premium is never a stored flag. It is worked out from the PAID periods every time, so it ends at the exact
 * {@code ends_at} moment without any job.
 */
@Service
class PremiumService implements PremiumInternalApi, PremiumApi {

    static final Money PRICE = new Money(10_000, "USD"); // USD 100 a year, never from the client
    /**
     * A purchase that never got a Stripe page blocks a new one this long (#33 §4.5). With a page it blocks until
     * Payment reports the result: the customer may have paid while the webhook is late.
     */
    static final Duration WITHOUT_CHECKOUT_FOR = Duration.ofMinutes(35);

    private final PremiumSubscriptionRepository subscriptions;
    private final BookingPaymentApi payments;
    // Lazy: Notifications asks Events, and Events asks Premium, so a normal parameter would be a startup loop.
    private final ObjectProvider<NotificationApi> notifications;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Autowired
    PremiumService(PremiumSubscriptionRepository subscriptions, BookingPaymentApi payments,
            ObjectProvider<NotificationApi> notifications, PlatformTransactionManager transactions) {
        this(subscriptions, payments, notifications, transactions, Clock.systemUTC());
    }

    PremiumService(PremiumSubscriptionRepository subscriptions, BookingPaymentApi payments,
            ObjectProvider<NotificationApi> notifications, PlatformTransactionManager transactions, Clock clock) {
        this.subscriptions = subscriptions;
        this.payments = payments;
        this.notifications = notifications;
        this.transaction = new TransactionTemplate(transactions);
        this.clock = clock;
    }

    // ---- For this module's controller

    @Override
    @Transactional(readOnly = true)
    public SubscriptionStatusResponse statusOf(UUID customerId) {
        Optional<PremiumSubscription> active = subscriptions.findActivePeriod(customerId, clock.instant());
        PremiumSubscription shown = active.or(() -> subscriptions.findLastPeriod(customerId)).orElse(null);
        return new SubscriptionStatusResponse(
                active.isPresent() ? MembershipTier.PREMIUM : MembershipTier.STANDARD,
                shown == null ? null : utcDate(shown.startsAt()),
                shown == null ? null : utcDate(shown.endsAt()),
                active.map(PremiumSubscription::price).orElse(null),
                active.map(PremiumSubscription::paymentRef).orElse(null),
                subscriptions.findLatestPurchase(customerId)
                        .map(p -> new LastPurchase(p.subscriptionId(), p.status(), p.failureReason()))
                        .orElse(null));
    }

    // Not @Transactional on purpose: the purchase row must be committed before Payment is called, and no transaction
    // may be open during the call to Stripe (#33 §4.3).
    @Override
    public PurchaseResponse startPurchase(UUID customerId, UUID idempotencyKey) {
        PremiumSubscription purchase = findOwn(customerId, idempotencyKey)
                .orElseGet(() -> savePurchase(customerId, idempotencyKey));
        if (purchase.status() != PurchaseStatus.PENDING_PAYMENT) {
            return settled(purchase);
        }
        PremiumCheckout checkout = payments.paySubscription(
                new PaySubscriptionRequest(customerId, purchase.subscriptionId(), idempotencyKey));
        // Saved before the customer gets the link, so a purchase without this time can never be paid.
        if (!subscriptions.markCheckoutOpened(purchase.subscriptionId(), clock.instant())) {
            return settled(findOwn(customerId, idempotencyKey).orElseThrow()); // it ended during the call
        }
        return new PurchaseResponse(purchase.subscriptionId(), PurchaseStatus.PENDING_PAYMENT,
                checkout.checkoutUrl(), checkout.checkoutExpiresAt());
    }

    private static PurchaseResponse settled(PremiumSubscription purchase) {
        return new PurchaseResponse(purchase.subscriptionId(), purchase.status(), null, null);
    }

    private Optional<PremiumSubscription> findOwn(UUID customerId, UUID key) {
        Optional<PremiumSubscription> found = subscriptions.findByPurchaseKey(key);
        if (found.isPresent() && !found.get().customerId().equals(customerId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                    "Use a new Idempotency-Key.", List.of(new FieldIssue("Idempotency-Key", "already_used")));
        }
        return found;
    }

    private PremiumSubscription savePurchase(UUID customerId, UUID key) {
        Instant now = clock.instant();
        try {
            return transaction.execute(status -> {
                subscriptions.failUnopenedCreatedUpTo(customerId, now.minus(WITHOUT_CHECKOUT_FOR), "checkout_not_opened");
                return subscriptions.insertPending(customerId, key, PRICE, now);
            });
        } catch (DuplicateKeyException e) {
            // The same key arrived twice at once (a double click): continue that purchase.
            // Otherwise another purchase of this customer is still waiting for payment.
            return findOwn(customerId, key).orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                    "PAYMENT_IN_PROGRESS", "Another Premium purchase is still waiting for payment."));
        }
    }

    // ---- For other modules

    @Override
    @Transactional(readOnly = true)
    public boolean isActivePremium(UUID customerId, Instant at) {
        return subscriptions.findActivePeriod(customerId, at).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public MembershipTier tierOf(UUID customerId) {
        return isActivePremium(customerId, clock.instant()) ? MembershipTier.PREMIUM : MembershipTier.STANDARD;
    }

    @Override
    @Transactional
    public void activate(PremiumPaymentSucceeded payment) {
        PremiumSubscription purchase = lock(payment.subscriptionId());
        if (purchase.status() == PurchaseStatus.PAID) {
            return; // the same webhook again
        }
        // A FAILED purchase is activated too: Stripe has the customer's money, so they get what they paid for.
        // So a late payment and a new one can arrive at once: lock the customer before reading the last period.
        subscriptions.lockCustomer(purchase.customerId());
        Instant startsAt = subscriptions.findLastPeriod(purchase.customerId())
                .map(PremiumSubscription::endsAt)
                .filter(end -> end.isAfter(payment.paidAt())) // a renewal starts when the current period ends
                .orElse(payment.paidAt());
        Instant endsAt = startsAt.atZone(ZoneOffset.UTC).plusYears(1).toInstant();
        subscriptions.markPaid(purchase.subscriptionId(), startsAt, endsAt, payment.paymentRef());
        notifications.ifAvailable(n -> n.notifyPremiumActivated(
                purchase.customerId(), purchase.subscriptionId(), utcDate(endsAt)));
    }

    @Override
    @Transactional
    public void recordFailure(PremiumPaymentFailed payment) {
        lock(payment.subscriptionId());
        subscriptions.markFailed(payment.subscriptionId(), payment.failureReason());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY) // the rows stay locked until the caller marks them
    public List<ExpiredPeriod> claimExpiredPeriods(Instant now, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return subscriptions.findExpiredToNotify(now, limit).stream()
                .map(p -> new ExpiredPeriod(p.subscriptionId(), p.customerId(), utcDate(p.endsAt())))
                .toList();
    }

    @Override
    @Transactional
    public void markExpiryNotified(UUID subscriptionId, Instant notifiedAt) {
        subscriptions.markExpiryNotified(subscriptionId, notifiedAt);
    }

    // An unknown purchase is an error, not "nothing to do": the webhook must fail, so Stripe sends it again.
    private PremiumSubscription lock(UUID subscriptionId) {
        return subscriptions.findForUpdate(subscriptionId)
                .orElseThrow(() -> new IllegalStateException("Unknown Premium purchase " + subscriptionId));
    }

    private static LocalDate utcDate(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneOffset.UTC);
    }
}
