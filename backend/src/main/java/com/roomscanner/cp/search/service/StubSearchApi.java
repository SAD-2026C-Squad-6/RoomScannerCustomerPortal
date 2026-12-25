package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Takes the city's time zone from the Provider Portal's city list, which is the stub for now. The search backend
 * (#80) replaces this with a read of CP's own {@code city} table, which only exists from #75 on.
 */
@Service
class StubSearchApi implements SearchApi {

    private final PartnerClient partner;

    StubSearchApi(PartnerClient partner) {
        this.partner = partner;
    }

    @Override
    public ZoneId timeZoneOf(String cityId) {
        return partner.cities().stream()
                .filter(c -> c.cityId().equals(cityId))
                .findFirst()
                .map(c -> ZoneId.of(c.timeZone()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "Unknown city."));
    }
}
