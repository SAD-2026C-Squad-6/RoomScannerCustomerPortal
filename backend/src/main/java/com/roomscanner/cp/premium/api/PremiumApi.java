package com.roomscanner.cp.premium.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Premium as other modules see it (#34 §4.3). Premium is never a stored flag: a customer is Premium while a PAID
 * period covers the moment asked about, so expiry needs no job to flip anything.
 *
 * <p>Callers: Booking &amp; payment (the tier for a quote; {@link #activate} and {@link #recordFailure} from the Stripe
 * webhook), Events (every Premium-only call), the Reminder scheduler and Notifications (again at send time), and the
 * Premium-expiry daily job. Booking &amp; payment takes this interface through {@code ObjectProvider}, because Premium
 * also calls Booking &amp; payment ({@code BookingPaymentApi.paySubscription}) and two constructor injections would
 * make a startup loop (#33 §5.1).
 *
 * <p>A failure (for example the database is down) is thrown, never turned into "not Premium", so the caller can
 * retry instead of wrongly refusing or dropping something.
 */
public interface PremiumApi {

    /** True while a PAID period has {@code startsAt <= at < endsAt}. */
    boolean isActivePremium(UUID customerId, Instant at);

    /** The tier right now: {@code PREMIUM} or {@code STANDARD}. */
    MembershipTier tierOf(UUID customerId);

    /**
     * Stripe confirmed the payment: the purchase becomes PAID and its period starts. Idempotent: Stripe may send the
     * same webhook twice, and a PAID purchase stays PAID with the same period.
     */
    void activate(PremiumPaymentSucceeded payment);

    /** The checkout page expired unpaid (or was never opened): the purchase becomes FAILED. Idempotent. */
    void recordFailure(PremiumPaymentFailed payment);

    /**
     * For the daily expiry job: PAID periods that ended at or before {@code now}, whose expiry email was not sent yet,
     * and that have no later PAID period for the same customer (a renewal is not an expiry). At most {@code limit}.
     * Must run inside the caller's transaction: the periods stay locked until it ends, and periods another transaction
     * holds are skipped. The caller notifies and calls {@link #markExpiryNotified} in that same transaction.
     */
    List<ExpiredPeriod> claimExpiredPeriods(Instant now, int limit);

    /** The expiry email for this period was sent, so a restart never sends it twice. */
    void markExpiryNotified(UUID subscriptionId, Instant notifiedAt);
}
