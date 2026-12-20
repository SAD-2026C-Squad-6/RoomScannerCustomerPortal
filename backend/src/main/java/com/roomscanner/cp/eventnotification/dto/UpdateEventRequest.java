package com.roomscanner.cp.eventnotification.dto;

import com.roomscanner.cp.eventnotification.api.EventStatus;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** {@code PUT /admin/events/{eventId}}: the version last read, and only the fields to change (null = keep). */
public record UpdateEventRequest(
        @NotNull(message = "required") Long version,
        String name,
        String cityId,
        String location,
        Instant startsAt,
        Instant endsAt,
        String description,
        EventStatus status) {
}
