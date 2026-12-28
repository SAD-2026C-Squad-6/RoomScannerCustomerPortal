package com.roomscanner.fakepp;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** The fixtures and a fixed clock, as the unit tests use them. */
final class TestData {

    /** 10 Jan 2027, 00:00 UTC: already 10 Jan in Sydney and Ho Chi Minh City. */
    static final Instant NOW = Instant.parse("2027-01-10T00:00:00Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    static final ObjectMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    static final String SAIGON_RIVER = "a0000000-0000-4000-8000-000000000001";
    static final String BEN_THANH = "a0000000-0000-4000-8000-000000000002";
    static final String BONDI = "a0000000-0000-4000-8000-000000000004";
    static final String HUNG_TEMPLE = "a0000000-0000-4000-8000-000000000012";
    static final String SAIGON_TWIN = "b0000000-0000-4000-8000-000000000001";
    static final String SAIGON_LAST_DOUBLE = "b0000000-0000-4000-8000-000000000099";
    static final String BONDI_DOUBLE = "b0000000-0000-4000-8000-000000000004";
    static final String HUNG_TWIN = "b0000000-0000-4000-8000-000000000012";

    private TestData() {
    }

    static Fixtures fixtures() {
        return Fixtures.load(JSON);
    }
}
