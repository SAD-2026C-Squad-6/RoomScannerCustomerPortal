package com.roomscanner.cp.review.api;

import java.time.Instant;
import java.util.UUID;

public record RatingCommentDto(UUID reviewId, int overallStars, String comment, Instant createdAt) {}
