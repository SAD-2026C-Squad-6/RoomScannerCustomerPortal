package com.roomscanner.cp.account.dto;

import java.util.List;

/** Response of {@code GET /countries}: {@code { "countries": [ { "code": "VN", "name": "Vietnam" } ] }}. */
public record CountryListResponse(List<CountryResponse> countries) {
}
