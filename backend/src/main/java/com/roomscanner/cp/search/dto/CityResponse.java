package com.roomscanner.cp.search.dto;

/** One city: {@code { "cityId": "VN-HCM", "name": "Ho Chi Minh City", "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" }}. */
public record CityResponse(String cityId, String name, String countryCode, String timeZone) {
}
