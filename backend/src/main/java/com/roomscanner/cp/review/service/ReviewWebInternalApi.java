package com.roomscanner.cp.review.service;

import com.roomscanner.cp.review.dto.RatingResponse;
import com.roomscanner.cp.review.dto.ReviewData.Page;
import com.roomscanner.cp.review.dto.ReviewData.Review;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public interface ReviewWebInternalApi {
    Page mine(UUID owner, String cursor);
    Review create(UUID owner, JsonNode body);
    Review edit(UUID owner, UUID id, JsonNode body);
    void archive(UUID owner, UUID id);
    RatingResponse stats(String providerId, String scope, String cursor, String limit);
}
