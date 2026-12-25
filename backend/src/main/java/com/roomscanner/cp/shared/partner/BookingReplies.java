package com.roomscanner.cp.shared.partner;

import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelConfirmation;
import java.util.UUID;

/**
 * What PP answered to {@link PartnerClient#sendBooking} and {@link PartnerClient#sendCancel}. The booking module
 * implements it, so this package never has to know what an order is. Every method joins the caller's transaction and is
 * safe to repeat.
 */
public interface BookingReplies {

    /** PP says it reserved the rooms. The answer is not checked yet: that needs the order. */
    void accepted(UUID cpOrderId, BookingConfirmation booking);

    /** PP refused with one of the contract's error codes. */
    void refused(UUID cpOrderId, String code);

    /** No answer in time, or one we can't use. A later answer still counts. */
    void unclear(UUID cpOrderId, String reason);

    /**
     * PP says it cancelled the booking. Like {@link #accepted}, not checked yet.
     *
     * @return false when we can't use the answer; then it is unclear, and a later one still counts
     */
    boolean cancelled(UUID cpOrderId, CancelConfirmation answer);

    /**
     * PP did not cancel the booking, with one of the contract's error codes.
     *
     * @return false for a code we don't know; then it is unclear, and a later answer still counts
     */
    boolean cancelRefused(UUID cpOrderId, String code);

    /** Like {@link #unclear}, for a cancellation. */
    void cancelUnclear(UUID cpOrderId, String reason);
}
