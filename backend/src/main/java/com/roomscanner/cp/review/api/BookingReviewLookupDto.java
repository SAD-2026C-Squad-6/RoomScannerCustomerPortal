package com.roomscanner.cp.review.api;

import java.util.UUID;

public record BookingReviewLookupDto(UUID providerId, String bookingRef, UUID reviewId) {}
