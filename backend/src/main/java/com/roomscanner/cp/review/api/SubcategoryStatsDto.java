package com.roomscanner.cp.review.api;

import java.math.BigDecimal;
import java.util.List;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record SubcategoryStatsDto(BigDecimal average, long count, List<FeedbackStatsDto> feedback) {
    public SubcategoryStatsDto {
        feedback = feedback == null ? null : List.copyOf(feedback);
    }
}
