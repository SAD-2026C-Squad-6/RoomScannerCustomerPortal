package com.roomscanner.cp.search.api;

import java.time.ZoneId;

/** What other modules ask Search (the "City time zone" line on the container diagram). */
public interface SearchApi {

    /**
     * The time zone of a city, needed to work out "two months before the event" in the city's own time.
     *
     * @throws com.roomscanner.cp.shared.error.ApiException 404 {@code NOT_FOUND} for an unknown city
     */
    ZoneId timeZoneOf(String cityId);
}
