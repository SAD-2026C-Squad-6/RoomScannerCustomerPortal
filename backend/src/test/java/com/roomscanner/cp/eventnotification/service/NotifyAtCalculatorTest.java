package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CP-EVENT-U03: 00:00 city time on the start date - 2 months - 1 day. */
class NotifyAtCalculatorTest {

    private static final Instant EARLY = Instant.parse("2026-01-01T00:00:00Z");

    @ParameterizedTest(name = "{0} in {1} is due at {2}")
    @CsvSource({
            "2027-04-11T17:00:00Z, Asia/Ho_Chi_Minh, 2027-02-10T17:00:00Z", // the SRS example: 12 Apr, due 11 Feb
            "2027-04-30T10:00:00Z, Asia/Ho_Chi_Minh, 2027-02-26T17:00:00Z", // 30 Apr: 28 Feb, minus 1 day = 27 Feb
            "2027-05-20T08:00:00Z, Australia/Sydney, 2027-03-18T13:00:00Z", // due in summer time (+11), starts in +10
    })
    void isMidnightInTheCityTwoMonthsAndADayBefore(Instant startsAt, String zone, Instant due) {
        assertThat(NotifyAtCalculator.notifyAt(startsAt, ZoneId.of(zone), EARLY)).isEqualTo(due);
    }

    @Test
    void isAtOnceWhenTheMarkHasPassed() {
        Instant favoritedAt = Instant.parse("2027-02-15T08:30:00Z");
        assertThat(NotifyAtCalculator.notifyAt(Instant.parse("2027-04-11T17:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"),
                favoritedAt)).isEqualTo(favoritedAt);
    }
}
