package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.search.dto.CityListResponse;
import com.roomscanner.cp.search.dto.CityResponse;
import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cities, search and room lists. Implements the internal API (for the controller) and {@link SearchApi} (for other
 * modules). Cities are read from CP's own {@code city} table.
 */
@Service
public class SearchService implements SearchInternalApi, SearchApi {

    private final CityRepository cities;

    public SearchService(CityRepository cities) {
        this.cities = cities;
    }

    @Override
    @Transactional(readOnly = true)
    public CityListResponse listCities() {
        return new CityListResponse(cities.findAllByOrderByNameAsc().stream()
                .map(c -> new CityResponse(c.getCityId(), c.getName(), c.getCountryCode(), c.getTimeZone()))
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public ZoneId timeZoneOf(String cityId) {
        return cities.findById(cityId)
                .map(c -> ZoneId.of(c.getTimeZone()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "Unknown city."));
    }
}
