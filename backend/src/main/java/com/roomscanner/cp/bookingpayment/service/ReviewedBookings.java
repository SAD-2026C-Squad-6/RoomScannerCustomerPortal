package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.BookingRow;
import com.roomscanner.cp.review.api.BookingReviewKey;
import com.roomscanner.cp.review.api.BookingReviewLookupDto;
import com.roomscanner.cp.review.api.BookingReviewQuery;
import com.roomscanner.cp.review.api.BookingReviewReadApi;
import com.roomscanner.cp.review.api.ReviewReadErrorCode;
import com.roomscanner.cp.review.api.ReviewReadException;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Asks Review which bookings already have a review (#36 §6, #127). Always asked fresh: a review can be written or
 * deleted at any moment, and only Review knows.
 */
@Service
class ReviewedBookings {

    private static final Logger log = LoggerFactory.getLogger(ReviewedBookings.class);

    /** Review refuses a longer list. */
    private static final int MAX_PER_QUESTION = 100;

    // Optional until the review module (#125) is on dev. Before that nobody can write a review, so there are none.
    private final ObjectProvider<BookingReviewReadApi> reviews;
    private final Clock clock;

    ReviewedBookings(ObjectProvider<BookingReviewReadApi> reviews, Clock clock) {
        this.reviews = reviews;
        this.clock = clock;
    }

    /**
     * The review of each reviewed booking, by booking number. A booking without a review is not in the map.
     *
     * @throws ApiException 503 {@code REVIEW_READ_UNAVAILABLE} when Review can't tell; never "not reviewed", or the
     *         customer would be asked for a second review
     */
    Map<String, UUID> reviewIds(UUID customerId, List<BookingRow> rows) {
        Map<String, UUID> ids = new HashMap<>();
        List<BookingReviewKey> bookings = rows.stream().filter(this::mayHaveAReview)
                .flatMap(row -> key(row).stream()).toList();
        BookingReviewReadApi api = reviews.getIfAvailable();
        if (api == null) {
            return ids;
        }
        for (int from = 0; from < bookings.size(); from += MAX_PER_QUESTION) {
            List<BookingReviewKey> group = bookings.subList(from, Math.min(from + MAX_PER_QUESTION, bookings.size()));
            for (BookingReviewLookupDto found : ask(api, new BookingReviewQuery(customerId, group))) {
                if (found.reviewId() != null) {
                    ids.put(found.bookingRef(), found.reviewId());
                }
            }
        }
        return ids;
    }

    /**
     * A review needs a confirmed booking whose first day has come, so the page of a new order never needs the review
     * databases. A cancelled booking counts too: the provider can cancel after the review was written.
     */
    private boolean mayHaveAReview(BookingRow row) {
        return row.bookingRef() != null && !"PENDING_APPROVAL".equals(row.mirrorStatus())
                && !BookingGroups.today(clock, row.propertyTimeZone()).isBefore(row.checkIn());
    }

    /** Empty when the provider id is no UUID: Review saves no review for such a provider. */
    private static Optional<BookingReviewKey> key(BookingRow row) {
        try {
            return Optional.of(new BookingReviewKey(UUID.fromString(row.providerId()), row.bookingRef()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static List<BookingReviewLookupDto> ask(BookingReviewReadApi api, BookingReviewQuery query) {
        try {
            return api.findActiveReviews(query);
        } catch (ReviewReadException e) {
            log.error("Review could not say which bookings are reviewed: {}", e.code());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE.name(),
                    "Your reviews can't be read right now. Please try again later.");
        }
    }
}
