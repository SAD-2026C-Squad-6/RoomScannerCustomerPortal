package com.roomscanner.cp.review.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ReviewData {
    private ReviewData() {}

    public record Score(int stars, List<String> feedbackOptions) {
        public Score { feedbackOptions = List.copyOf(feedbackOptions); }
    }
    public record Scores(Score service, Score friendliness, Score room) {}
    public record Review(UUID reviewId, long version, UUID providerId, String bookingRef, int overall,
                         String comment, Scores subcategories, Instant createdAt, Instant updatedAt) {}
    public record Page(List<Review> items, String nextCursor, Long total) {
        public Page { items = List.copyOf(items); }
    }
    public record Change(int overall, String comment, Scores scores) {}
    public record Create(UUID providerId, String bookingRef, Change change) {}
    public record Edit(long version, Integer overall, boolean replaceComment, String comment, Scores scores) {
        public Change apply(Review current) {
            return new Change(overall == null ? current.overall() : overall,
                    replaceComment ? comment : current.comment(), scores == null ? current.subcategories() : scores);
        }
    }
}
