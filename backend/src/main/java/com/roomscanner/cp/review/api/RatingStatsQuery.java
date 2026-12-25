package com.roomscanner.cp.review.api;

import java.util.Set;
import java.util.UUID;

public record RatingStatsQuery(UUID providerId, Set<RatingScope> scope, String commentsCursor, Integer commentsLimit) {
    public RatingStatsQuery {
        if (scope != null && scope.stream().anyMatch(java.util.Objects::isNull)) {
            throw new ReviewReadException(ReviewReadErrorCode.INVALID_SCOPE);
        }
        scope = scope == null ? Set.of(RatingScope.values()) : Set.copyOf(scope);
    }
}
