package com.roomscanner.cp.review.api;

import java.util.List;

public interface BookingReviewReadApi {
    List<BookingReviewLookupDto> findActiveReviews(BookingReviewQuery query);
}
