package com.roomscanner.cp.review.api;

import java.math.BigDecimal;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record RatingSummaryDto(BigDecimal average, long count) {}
