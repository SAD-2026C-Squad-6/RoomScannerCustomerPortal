package com.roomscanner.cp.review.api;

import java.util.UUID;

/** Ranking projection. Comments and internal shard metadata stay out of the partner batch. */
public record ProviderRatingDto(UUID providerId, RatingSummaryDto overall) {}
