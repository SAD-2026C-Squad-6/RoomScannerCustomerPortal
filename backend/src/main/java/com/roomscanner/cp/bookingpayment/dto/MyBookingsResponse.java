package com.roomscanner.cp.bookingpayment.dto;

import java.util.List;

/** {@code GET /bookings/me} (contract 7f). One booking can be in both {@code pendingActive} and {@code notReviewed}. */
public record MyBookingsResponse(List<BookingSummary> pendingActive, List<BookingSummary> notReviewed,
        List<BookingSummary> past) {
}
