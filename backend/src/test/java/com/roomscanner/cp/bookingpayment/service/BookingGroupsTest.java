package com.roomscanner.cp.bookingpayment.service;

import static com.roomscanner.cp.bookingpayment.service.BookingGroups.Group.NOT_REVIEWED;
import static com.roomscanner.cp.bookingpayment.service.BookingGroups.Group.PAST;
import static com.roomscanner.cp.bookingpayment.service.BookingGroups.Group.PENDING_ACTIVE;
import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.bookingpayment.service.BookingGroups.Group;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The group table in docs/backend/79-orders-and-bookings.md §5, with today = 21 Dec 2026. */
class BookingGroupsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

    @ParameterizedTest
    @CsvSource({"CANCELLED, 2027-01-10, 2027-01-12", "CANCELLED, 2026-11-01, 2026-11-03",
            "REJECTED, 2027-01-10, 2027-01-12", "REJECTED, 2026-12-20, 2026-12-23"})
    void cancelledAndRejectedArePast(String status, LocalDate checkIn, LocalDate checkOut) {
        assertThat(BookingGroups.of(status, checkIn, checkOut, false, TODAY)).containsExactly(PAST);
    }

    @ParameterizedTest
    @CsvSource({"AWAITING_PP", "PENDING_APPROVAL"})
    void waitingIsPendingUntilCheckOutThenPast(String status) {
        assertThat(BookingGroups.of(status, LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 25), false, TODAY))
                .containsExactly(PENDING_ACTIVE);
        // The check-out day itself: the stay is over.
        assertThat(BookingGroups.of(status, LocalDate.of(2026, 12, 19), TODAY, false, TODAY)).containsExactly(PAST);
    }

    @Test
    void confirmedBeforeTheStayIsPendingAndActive() {
        assertThat(groups(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 26), false))
                .containsExactly(PENDING_ACTIVE);
    }

    @Test
    void confirmedDuringTheStayIsInBothGroupsUntilReviewed() {
        assertThat(groups(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 23), false))
                .containsExactlyInAnyOrder(PENDING_ACTIVE, NOT_REVIEWED);
        assertThat(groups(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 23), true))
                .containsExactly(PENDING_ACTIVE);
        // Check-in day counts as "the stay has started".
        assertThat(groups(TODAY, LocalDate.of(2026, 12, 23), false))
                .containsExactlyInAnyOrder(PENDING_ACTIVE, NOT_REVIEWED);
    }

    @Test
    void confirmedAfterCheckOutIsNotReviewedOrPast() {
        assertThat(groups(LocalDate.of(2026, 12, 18), TODAY, false)).containsExactly(NOT_REVIEWED);
        assertThat(groups(LocalDate.of(2026, 12, 18), TODAY, true)).containsExactly(PAST);
    }

    @Test
    void todayUsesTheHotelTimeZone() {
        // 14:30 UTC on 21 Dec is already 01:30 on 22 Dec in Sydney.
        Clock clock = Clock.fixed(Instant.parse("2026-12-21T14:30:00Z"), ZoneOffset.UTC);
        LocalDate sydney = BookingGroups.today(clock, "Australia/Sydney");
        assertThat(sydney).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(BookingGroups.today(clock, "UTC")).isEqualTo(TODAY);

        // Checked out "today" in Sydney, while it is still the last night in UTC.
        assertThat(BookingGroups.of("CONFIRMED", LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22), false,
                sydney)).containsExactly(NOT_REVIEWED);
    }

    private static Set<Group> groups(LocalDate checkIn, LocalDate checkOut, boolean reviewed) {
        return BookingGroups.of("CONFIRMED", checkIn, checkOut, reviewed, TODAY);
    }
}
