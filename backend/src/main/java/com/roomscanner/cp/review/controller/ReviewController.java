package com.roomscanner.cp.review.controller;

import com.roomscanner.cp.review.dto.ReviewData.Page;
import com.roomscanner.cp.review.dto.ReviewData.Review;
import com.roomscanner.cp.review.dto.RatingResponse;
import com.roomscanner.cp.review.service.ReviewWebInternalApi;
import java.security.Principal;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@Profile("reviews")
class ReviewController {
    private final ReviewWebInternalApi reviews;

    ReviewController(ReviewWebInternalApi reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/reviews/me")
    Page mine(Principal user, @RequestParam(required = false) String cursor) {
        return reviews.mine(UUID.fromString(user.getName()), cursor);
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    Review create(Principal user, @RequestBody(required = false) JsonNode body) {
        return reviews.create(UUID.fromString(user.getName()), body);
    }

    @PutMapping("/reviews/{id}")
    Review update(Principal user, @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
        return reviews.edit(UUID.fromString(user.getName()), id, body);
    }

    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(Principal user, @PathVariable UUID id) {
        reviews.archive(UUID.fromString(user.getName()), id);
    }

    @GetMapping("/providers/{providerId}/rating-stats")
    RatingResponse stats(@PathVariable String providerId, @RequestParam(required = false) String scope,
                         @RequestParam(required = false) String commentsCursor,
                         @RequestParam(required = false) String commentsLimit) {
        return reviews.stats(providerId, scope, commentsCursor, commentsLimit);
    }
}
