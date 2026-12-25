package com.roomscanner.cp.search.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class StubSearchApiTest {

    private final PartnerClient partner = mock(PartnerClient.class);
    private final StubSearchApi search = new StubSearchApi(partner);

    @Test
    void givesTheTimeZoneOfAKnownCity() {
        when(partner.cities()).thenReturn(List.of(
                new PartnerClient.City("AU-SYD", "Sydney", "AU", "Australia/Sydney")));

        assertThat(search.timeZoneOf("AU-SYD")).isEqualTo(ZoneId.of("Australia/Sydney"));
    }

    @Test
    void anUnknownCityIsNotFound() {
        when(partner.cities()).thenReturn(List.of());

        assertThatThrownBy(() -> search.timeZoneOf("XX-NONE"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }
}
