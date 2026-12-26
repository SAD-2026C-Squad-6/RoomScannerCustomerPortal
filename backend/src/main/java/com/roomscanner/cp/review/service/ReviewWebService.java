package com.roomscanner.cp.review.service;

import static com.roomscanner.cp.review.api.ReviewReadErrorCode.*;
import static com.roomscanner.cp.review.service.ReviewFailures.translate;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.dto.RatingResponse;
import com.roomscanner.cp.review.dto.RatingResponse.*;
import com.roomscanner.cp.review.dto.ReviewData.Page;
import com.roomscanner.cp.review.dto.ReviewData.Review;
import java.util.EnumSet;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** Parse HTTP inputs and translate typed read failures at the browser boundary. */
@Service
@Profile("reviews")
class ReviewWebService implements ReviewWebInternalApi {
    private final ReviewInternalApi reviews;
    private final RatingReadApi ratings;

    ReviewWebService(ReviewInternalApi reviews, RatingReadApi ratings) {
        this.reviews = reviews;
        this.ratings = ratings;
    }

    @Override
    public Page mine(UUID owner, String cursor) {
        return translate(() -> reviews.mine(owner, cursor));
    }

    @Override
    public Review create(UUID owner, JsonNode body) {
        return translate(() -> reviews.create(owner, ReviewInput.create(body)));
    }

    @Override
    public Review edit(UUID owner, UUID id, JsonNode body) {
        return translate(() -> reviews.edit(owner, id, ReviewInput.edit(body)));
    }

    @Override
    public void archive(UUID owner, UUID id) {
        translate(() -> {
            reviews.archive(owner, id);
            return null;
        });
    }

    @Override
    public RatingResponse stats(String providerId, String scope, String cursor, String limit) {
        return translate(() -> project(ratings.getRatingStats(
                new RatingStatsQuery(provider(providerId), scopes(scope), cursor, limit(limit)))));
    }

    private RatingResponse project(RatingStatsDto stats) {
        var overall = stats.overall();
        var categories = stats.subcategories();
        return new RatingResponse(stats.providerId(),
                overall == null ? null : new Summary(overall.average(), overall.count()),
                categories == null ? null : new Categories(category(categories.service()),
                        category(categories.friendliness()), category(categories.room())),
                stats.totalReviews(), stats.comments() == null ? null : stats.comments().stream()
                        .map(c -> new Comment(c.reviewId(), c.overallStars(), c.comment(), c.createdAt())).toList(),
                stats.commentsCursor());
    }

    private Category category(SubcategoryStatsDto stats) {
        if (stats == null) return null;
        return new Category(stats.average(), stats.count(), stats.feedback().stream()
                .map(f -> new Feedback(f.optionCode(), f.label(), f.count(), f.percent())).toList());
    }

    private UUID provider(String raw) {
        try {
            UUID id = UUID.fromString(raw);
            if (id.toString().equalsIgnoreCase(raw)) return id;
        } catch (IllegalArgumentException ignored) { }
        throw new ReviewReadException(INVALID_PROVIDER_ID);
    }

    private EnumSet<RatingScope> scopes(String csv) {
        if (csv == null) return EnumSet.allOf(RatingScope.class);
        var scopes = EnumSet.noneOf(RatingScope.class);
        try {
            for (String scope : csv.split(",", -1)) scopes.add(RatingScope.valueOf(scope));
        } catch (IllegalArgumentException ex) {
            throw new ReviewReadException(INVALID_SCOPE);
        }
        return scopes;
    }

    private Integer limit(String value) {
        if (value == null) return null;
        if (!value.matches("[0-9]{1,2}")) throw new ReviewReadException(INVALID_COMMENTS_LIMIT);
        return Integer.parseInt(value);
    }
}
