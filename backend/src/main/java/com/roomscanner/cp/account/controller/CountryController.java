package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.account.dto.CountryListResponse;
import com.roomscanner.cp.account.service.CountryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /countries} (API contract §1, CP-REG-S04): the country-of-residence list for the registration
 * and profile forms.
 *
 * <p>The worked example every module copies: the controller only maps HTTP to a service call and returns a
 * DTO. No rules and no repositories here. Paths are written exactly as in the contract (the frontend's
 * {@code /api} prefix is removed by its proxy).
 */
@RestController
public class CountryController {

    private final CountryService countryService;

    public CountryController(CountryService countryService) {
        this.countryService = countryService;
    }

    @GetMapping("/countries")
    public CountryListResponse listCountries() {
        return countryService.listCountries();
    }
}
