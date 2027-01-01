package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.CancelOrderResponse;
import java.util.UUID;

/** What the order controller calls to cancel a booking (contract 7h). */
public interface CancelInternalApi {

    /**
     * Asks PP to cancel the booking. The result comes later, see {@code BookingReplies}.
     *
     * @param orderId as the browser sent it: a malformed one is an unknown order
     * @param reason  the customer's note for PP, or null
     */
    CancelOrderResponse cancel(UUID customerId, String orderId, String reason);
}
