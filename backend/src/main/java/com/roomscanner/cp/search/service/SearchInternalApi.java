package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.dto.CityListResponse;

/**
 * Search's internal API: what this module's own controllers call. Other modules use {@code api.SearchApi}.
 */
public interface SearchInternalApi {

    /** CP's copy of the Provider Portal's city list, sorted by name. */
    CityListResponse listCities();
}
