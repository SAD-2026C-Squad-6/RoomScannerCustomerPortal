package com.roomscanner.cp.review.api;

import java.math.BigDecimal;

/** {@code starGroup} says which stars the option belongs to: STARS_1_2, STAR_3 or STARS_4_5 (External contract 6b). */
public record FeedbackStatsDto(String optionCode, String starGroup, String label, long count, BigDecimal percent) {}
