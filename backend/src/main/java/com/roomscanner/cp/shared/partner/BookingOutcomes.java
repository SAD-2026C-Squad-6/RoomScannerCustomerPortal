package com.roomscanner.cp.shared.partner;

import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * What PP tells us by itself about a paid order (contract 7e): the receptionist's decision, and the money it returns.
 * The booking module implements it, like {@link BookingReplies}.
 *
 * <p>Both methods need the caller's transaction, so the message and what it changes are saved together. News we already
 * have, or that is older than what we have, changes nothing and is no error. News that doesn't fit the order throws
 * {@link UnfitOutcomeException}: the caller must roll back and set the message aside.
 */
public interface BookingOutcomes {

    /** PP's ids become part of a key or an index in our database, and PostgreSQL has a limit for those. */
    int LONGEST_ID = 512;

    /** Counts characters. Java's {@code length()} counts an emoji and other rare characters as two. */
    static boolean isTooLong(String id) {
        return id.codePointCount(0, id.length()) > LONGEST_ID;
    }

    /**
     * Under which name an outcome is saved in {@code inbox_message}. PP chooses its ids freely and the same table has
     * rows under names of our own ({@code set-aside:}, {@code rating:}), so PP's id never stands there without a prefix.
     */
    static String inboxId(String outcomeId) {
        return "outcome:" + outcomeId;
    }

    /** @return false when we don't have this order */
    boolean booking(BookingOutcome news);

    /**
     * News that comes before we know the booking or the refusal it belongs to is kept, and counts once we do.
     *
     * @return false when we don't have this order
     */
    boolean payout(PayoutOutcome news);

    /** {@code bookingRef} is null when PP refused the paid order. {@code version} counts per order. */
    record BookingOutcome(String outcomeId, String bookingRef, UUID cpOrderId, long version, String bookingStatus,
            String cancelledBy, String rejectionReason, String originalPaymentRef, Instant occurredAt) {
    }

    record PayoutOutcome(String outcomeId, String bookingRef, UUID cpOrderId, long version, String originalPaymentRef,
            ReturnPayout returnPayout, Instant occurredAt) {
    }

    /** {@code payoutRef} is null until the gateway gives one; {@code failureReason} is the gateway's cause. */
    record ReturnPayout(String payoutRef, String status, Money amount, String failureReason) {
    }
}
