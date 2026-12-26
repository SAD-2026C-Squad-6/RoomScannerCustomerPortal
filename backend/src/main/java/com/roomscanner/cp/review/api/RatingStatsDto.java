package com.roomscanner.cp.review.api;

import java.util.List;
import java.util.UUID;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record RatingStatsDto(UUID providerId, RatingSummaryDto overall, SubcategoriesDto subcategories, long totalReviews,
                             List<RatingCommentDto> comments, String commentsCursor) {
    public RatingStatsDto {
        comments = comments == null ? null : List.copyOf(comments);
    }
}
