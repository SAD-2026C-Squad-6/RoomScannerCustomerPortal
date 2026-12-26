package com.roomscanner.cp.bookingpayment.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Set;

/**
 * The three My Bookings groups (contract 7f). A booking can be in two groups at once: confirmed, during the stay,
 * before a review. The table is in docs/backend/79-orders-and-bookings.md §5.
 */
final class BookingGroups {

    enum Group { PENDING_ACTIVE, NOT_REVIEWED, PAST }

    private BookingGroups() {
    }

    /** "Today" is the date at the hotel, so a stay ends on the hotel's check-out day, not on UTC's. */
    static LocalDate today(Clock clock, String timeZone) {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of(timeZone));
    }

    /**
     * @param status the contract status from {@link BookingStatus#of}; never {@code DRAFT}
     * @param today  {@link #today} in the hotel's time zone
     */
    static Set<Group> of(String status, LocalDate checkIn, LocalDate checkOut, boolean reviewed, LocalDate today) {
        boolean beforeCheckOut = today.isBefore(checkOut);
        return switch (status) {
            case "CANCELLED", "REJECTED" -> EnumSet.of(Group.PAST);
            // Never confirmed and the stay is over: nothing left to do.
            case "AWAITING_PP", "PENDING_APPROVAL" -> EnumSet.of(beforeCheckOut ? Group.PENDING_ACTIVE : Group.PAST);
            case "CONFIRMED" -> {
                Set<Group> groups = EnumSet.noneOf(Group.class);
                if (beforeCheckOut) {
                    groups.add(Group.PENDING_ACTIVE);
                }
                boolean started = !today.isBefore(checkIn);
                if (started && !reviewed) {
                    groups.add(Group.NOT_REVIEWED);
                }
                if (!beforeCheckOut && reviewed) {
                    groups.add(Group.PAST);
                }
                yield groups;
            }
            default -> throw new IllegalStateException("No group for status: " + status);
        };
    }
}
