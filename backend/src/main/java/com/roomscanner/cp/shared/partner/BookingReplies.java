package com.roomscanner.cp.shared.partner;

import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import java.util.UUID;

/**
 * What PP answered to {@link PartnerClient#sendBooking}. The booking module implements it, so this package never has to
 * know what an order is. Every method joins the caller's transaction and is safe to repeat.
 */
public interface BookingReplies {

    /** PP says it reserved the rooms. The answer is not checked yet: that needs the order. */
    void accepted(UUID cpOrderId, BookingConfirmation booking);

    /** PP refused with one of the contract's error codes. */
    void refused(UUID cpOrderId, String code);

    /** No answer in time, or one we can't use. A later answer still counts. */
    void unclear(UUID cpOrderId, String reason);
}
