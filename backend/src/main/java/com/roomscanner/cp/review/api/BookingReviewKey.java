package com.roomscanner.cp.review.api;

import java.util.UUID;

public record BookingReviewKey(UUID providerId, String bookingRef) {}
