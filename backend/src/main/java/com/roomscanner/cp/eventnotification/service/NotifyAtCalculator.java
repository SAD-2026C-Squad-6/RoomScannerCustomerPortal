package com.roomscanner.cp.eventnotification.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * When the "places to stay" notice of a favourite is due (CP-EVENT-U03, #34 §5.4): 00:00 in the event's city on the
 * start date minus 2 calendar months minus 1 day, or at once when that moment has already passed.
 */
final class NotifyAtCalculator {

    private NotifyAtCalculator() {
    }

    static Instant notifyAt(Instant startsAt, ZoneId zone, Instant favoritedAt) {
        Instant mark = LocalDate.ofInstant(startsAt, zone).minusMonths(2).minusDays(1).atStartOfDay(zone).toInstant();
        return mark.isAfter(favoritedAt) ? mark : favoritedAt;
    }
}
