package com.roomscanner.cp.review.controller;

import static com.roomscanner.cp.review.api.ReviewReadErrorCode.*;
import static com.roomscanner.cp.review.service.ReviewFailures.translate;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.dto.ReviewData.*;
import com.roomscanner.cp.review.service.RatingInternalApi;
import com.roomscanner.cp.review.service.ReviewInput;
import com.roomscanner.cp.review.service.ReviewInternalApi;
import java.security.Principal;
import java.util.EnumSet;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@Profile("reviews")
class ReviewController {
    private final ReviewInternalApi reviews;
    private final RatingInternalApi ratings;

    ReviewController(ReviewInternalApi reviews, RatingInternalApi ratings) {
        this.reviews = reviews;
        this.ratings = ratings;
    }

    @GetMapping("/reviews/me")
    Page mine(Principal user, @RequestParam(required = false) String cursor) {
        return translate(() -> reviews.mine(UUID.fromString(user.getName()), cursor));
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    Review create(Principal user, @RequestBody JsonNode body) {
        return translate(() -> reviews.create(UUID.fromString(user.getName()), ReviewInput.create(body)));
    }

    @PutMapping("/reviews/{id}")
    Review update(Principal user, @PathVariable UUID id, @RequestBody JsonNode body) {
        return translate(() -> reviews.edit(UUID.fromString(user.getName()), id, ReviewInput.edit(body)));
    }

    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(Principal user, @PathVariable UUID id) {
        translate(() -> {
            reviews.archive(UUID.fromString(user.getName()), id);
            return null;
        });
    }

    @GetMapping("/providers/{providerId}/rating-stats")
    RatingStatsDto stats(@PathVariable String providerId, @RequestParam(required = false) String scope,
                         @RequestParam(required = false) String commentsCursor,
                         @RequestParam(required = false) String commentsLimit) {
        return translate(() -> ratings.getRatingStats(new RatingStatsQuery(
                provider(providerId), scopes(scope), commentsCursor, limit(commentsLimit))));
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
