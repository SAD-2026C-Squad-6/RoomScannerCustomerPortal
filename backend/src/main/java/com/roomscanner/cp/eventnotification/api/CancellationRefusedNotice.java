package com.roomscanner.cp.eventnotification.api;

import java.util.UUID;

/**
 * What Booking &amp; payment sends when the partner refused to cancel a booking (#120, contract 7h). The booking itself
 * did not change, so there is no version of the partner's to tell two of these apart: {@code commandId} does that.
 *
 * @param commandId the customer's cancel request, so the same refusal never creates two notices
 * @param bookingStatus the status the booking keeps
 */
public record CancellationRefusedNotice(
        UUID customerId,
        UUID orderId,
        UUID commandId,
        String bookingRef,
        BookingStatus bookingStatus,
        String hotelName) {}
