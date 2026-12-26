package com.roomscanner.cp.search.dto;

import java.util.List;

/** Response of {@code GET /cities}: {@code { "cities": [ ... ] }} (API contract §5b). */
public record CityListResponse(List<CityResponse> cities) {
}
