package com.roomscanner.cp.review.api;

import java.util.List;
import java.util.UUID;

public interface RatingReadApi {
    List<ProviderRatingDto> getOverallRatings(List<UUID> providers);
    RatingStatsDto getRatingStats(RatingStatsQuery query);
}
