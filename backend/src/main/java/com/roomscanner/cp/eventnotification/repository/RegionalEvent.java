package com.roomscanner.cp.eventnotification.repository;

import com.roomscanner.cp.eventnotification.api.EventStatus;
import java.time.Instant;
import java.util.UUID;

/** One row of {@code regional_event}. {@code version} goes up by one on every edit. */
public record RegionalEvent(
        UUID eventId,
        String cityId,
        String name,
        String description,
        String location,
        Instant startsAt,
        Instant endsAt,
        EventStatus status,
        long version) {
}
