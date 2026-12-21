package com.roomscanner.cp.search.controller;

import com.roomscanner.cp.search.dto.CityListResponse;
import com.roomscanner.cp.search.dto.SearchParams;
import com.roomscanner.cp.search.service.SearchInternalApi;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * The search endpoints (API contract §4 and §5b, CP-SEARCH). Guests may call them: no sign-in needed.
 * Search and room lists answer with the Provider Portal's JSON, unchanged.
 */
@RestController
public class SearchController {

    private final SearchInternalApi search;

    public SearchController(SearchInternalApi search) {
        this.search = search;
    }

    @GetMapping("/cities")
    public CityListResponse listCities() {
        return search.listCities();
    }

    @GetMapping("/search")
    public SearchResult search(@Valid SearchParams params) {
        return search.search(params.toQuery());
    }

    @GetMapping("/providers/{providerId}/rooms")
    public RoomList providerRooms(@PathVariable String providerId, @Valid SearchParams params) {
        return search.providerRooms(providerId, params.toQuery());
    }
}
