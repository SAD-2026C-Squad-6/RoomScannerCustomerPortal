package com.roomscanner.cp.review.service;

import com.roomscanner.cp.review.dto.ReviewData.*;
import java.util.UUID;

public interface ReviewInternalApi {
    Review create(UUID owner, Create request);
    Review edit(UUID owner, UUID id, Edit request);
    void archive(UUID owner, UUID id);
    Page mine(UUID owner, String cursor);
}
