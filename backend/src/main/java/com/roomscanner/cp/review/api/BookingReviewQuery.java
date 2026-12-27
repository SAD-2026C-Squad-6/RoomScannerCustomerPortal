package com.roomscanner.cp.review.api;

import java.util.List;
import java.util.UUID;

public record BookingReviewQuery(UUID customerId, List<BookingReviewKey> bookings) {
    public BookingReviewQuery {
        if (bookings != null && (bookings.size() > 100 || bookings.stream().anyMatch(java.util.Objects::isNull))) {
            throw new ReviewReadException(ReviewReadErrorCode.INVALID_BOOKING_REVIEW_QUERY);
        }
        bookings = bookings == null ? null : List.copyOf(bookings);
    }
}
