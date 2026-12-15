package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.CountryListResponse;
import com.roomscanner.cp.account.dto.CountryResponse;
import com.roomscanner.cp.account.repository.CountryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The country-of-residence list (CP-REG-S04). Implements the internal API the controller calls. Services hold
 * the rules and the transaction, read through repositories, and turn entities into DTOs before returning.
 */
@Service
public class CountryService implements CountryInternalApi {

    private final CountryRepository countries;

    public CountryService(CountryRepository countries) {
        this.countries = countries;
    }

    @Override
    @Transactional(readOnly = true)
    public CountryListResponse listCountries() {
        return new CountryListResponse(countries.findAllByOrderByNameAsc().stream()
                .map(c -> new CountryResponse(c.getCountryCode(), c.getName()))
                .toList());
    }
}
