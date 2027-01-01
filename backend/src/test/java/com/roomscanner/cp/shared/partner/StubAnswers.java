package com.roomscanner.cp.shared.partner;

import java.time.Clock;

/** The partner stub for tests of other modules that only ask it questions. */
public final class StubAnswers {

    private StubAnswers() {}

    public static PartnerClient from(SavedBookings saved, Clock clock) {
        return new StubPartnerClient(clock, null, null, saved, null, null, null, null);
    }
}
