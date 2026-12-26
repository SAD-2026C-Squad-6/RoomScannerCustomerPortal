package com.roomscanner.cp.search.dto;

import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * The query parameters of {@code GET /search} and {@code GET /providers/{providerId}/rooms} (External contract §4).
 * Lists may come comma-joined ({@code amenities=FREE_WIFI,KITCHEN}) or repeated. Only the shape is checked here;
 * the date rules (not in the past, at most 30 nights) are the Provider Portal's.
 */
public record SearchParams(
        @NotBlank String cityId,
        String keyword,
        List<String> providerTypes,
        List<String> roomTypes,
        List<String> amenities,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
        String cursor,
        @Min(20) @Max(20) Integer pageSize) { // contract §4: always 20; may be left out

    /** Page size when the client sends none (contract: 20). */
    public static final int DEFAULT_PAGE_SIZE = 20;

    /** The same fields as the partner's query; missing or blank lists become empty, a missing page size becomes 20. */
    public SearchQuery toQuery() {
        return new SearchQuery(cityId, keyword, orEmpty(providerTypes), orEmpty(roomTypes), orEmpty(amenities),
                checkIn, checkOut, cursor, pageSize == null ? DEFAULT_PAGE_SIZE : pageSize);
    }

    /** A missing list becomes empty, and blank entries are dropped ("providerTypes=," is no filter). */
    private static List<String> orEmpty(List<String> list) {
        return list == null ? List.of() : list.stream().filter(s -> !s.isBlank()).toList();
    }
}
