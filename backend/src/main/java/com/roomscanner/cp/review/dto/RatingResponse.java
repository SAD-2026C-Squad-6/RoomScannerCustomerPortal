package com.roomscanner.cp.review.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Explicit browser projection. A scope excluded by the caller stays present as JSON null. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record RatingResponse(UUID providerId, Summary overall, Categories subcategories, long totalReviews,
                             List<Comment> comments, String commentsCursor) {
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Summary(BigDecimal average, long count) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Categories(Category service, Category friendliness, Category room) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Category(BigDecimal average, long count, List<Feedback> feedback) {}
    public record Feedback(String optionCode, String label, long count, BigDecimal percent) {}
    public record Comment(UUID reviewId, int overallStars, String comment, Instant createdAt) {}
}
