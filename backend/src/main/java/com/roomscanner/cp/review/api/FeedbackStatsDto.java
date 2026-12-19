package com.roomscanner.cp.review.api;

import java.math.BigDecimal;

public record FeedbackStatsDto(String optionCode, String label, long count, BigDecimal percent) {}
