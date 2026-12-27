package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.search.dto.CityListResponse;
import com.roomscanner.cp.search.dto.CityResponse;
import com.roomscanner.cp.search.repository.City;
import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cities, search and room lists. Implements the internal API (for the controller) and {@link SearchApi} (for other
 * modules). Cities are read from CP's own {@code city} table; search and room lists are asked from the Provider
 * Portal and returned unchanged.
 */
@Service
public class SearchService implements SearchInternalApi, SearchApi {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);

    private final CityRepository cities;
    private final PartnerClient partner;

    public SearchService(CityRepository cities, PartnerClient partner) {
        this.cities = cities;
        this.partner = partner;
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

    @Override
    @Transactional(readOnly = true)
    public List<String> citiesIn(ZoneId timeZone) {
        return cities.findAllByTimeZoneOrderByNameAsc(timeZone.getId()).stream().map(City::getCityId).toList();
    }

    @Override
    public SearchResult search(SearchQuery query) {
        return askPartner(() -> partner.search(query));
    }

    @Override
    public RoomList providerRooms(String providerId, SearchQuery query) {
        return askPartner(() -> partner.providerRooms(providerId, query));
    }

    /**
     * Runs one PP call. The partner client itself waits at most 5 s: its 504 PARTNER_TIMEOUT passes through, as do PP's
     * other refusals (404, ...). PP refused our credentials (401) or failed (5xx): 502 PARTNER_UNAVAILABLE. PP's
     * INVALID_REQUEST: 400 VALIDATION_FAILED, the same code as CP's own checks, with PP's message and field details.
     */
    private <T> T askPartner(Supplier<T> call) {
        try {
            return call.get();
        } catch (ApiException e) {
            if ("INVALID_REQUEST".equals(e.code())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED, e.getMessage(),
                        e.details());
            }
            if (CommonErrorCodes.PARTNER_TIMEOUT.equals(e.code())
                    || e.status() != HttpStatus.UNAUTHORIZED && !e.status().is5xxServerError()) {
                throw e;
            }
            log.warn("The Provider Portal failed", e);
        } catch (RuntimeException e) {
            log.warn("The Provider Portal failed", e);
        }
        throw unavailable();
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, CommonErrorCodes.PARTNER_UNAVAILABLE,
                "The accommodation partner is not available. Please try again later.");
    }
}
