package com.roomscanner.cp.review.api;

public interface RatingReadApi {
    RatingStatsDto getRatingStats(RatingStatsQuery query);
}
