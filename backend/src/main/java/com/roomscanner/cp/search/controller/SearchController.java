package com.roomscanner.cp.search.controller;

import com.roomscanner.cp.search.dto.CityListResponse;
import com.roomscanner.cp.search.service.SearchInternalApi;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The search endpoints (API contract §4 and §5b, CP-SEARCH). Guests may call them: no sign-in needed.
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
}
