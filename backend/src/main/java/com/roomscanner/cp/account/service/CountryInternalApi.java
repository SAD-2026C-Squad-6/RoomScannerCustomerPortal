package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.CountryListResponse;

/**
 * Account's internal API for countries: what this module's own controllers call (M1 BE design, "internal API").
 * Other modules never use it; they use the module's {@code api} package.
 */
public interface CountryInternalApi {

    /** All countries of residence, sorted by name (CP-REG-S04). */
    CountryListResponse listCountries();
}
