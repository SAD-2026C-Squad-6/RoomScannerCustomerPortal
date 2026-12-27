package com.roomscanner.cp.eventnotification.dto;

import com.roomscanner.cp.eventnotification.api.EventStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** {@code PUT /admin/events/{eventId}}: the version last read, and only the fields to change (null = keep). */
public record UpdateEventRequest(
        @NotNull(message = "required") Long version,
        @Size(max = EventLimits.NAME, message = "too_long") String name,
        String cityId,
        @Size(max = EventLimits.LOCATION, message = "too_long") String location,
        Instant startsAt,
        Instant endsAt,
        @Size(max = EventLimits.DESCRIPTION, message = "too_long") String description,
        EventStatus status) {
}
