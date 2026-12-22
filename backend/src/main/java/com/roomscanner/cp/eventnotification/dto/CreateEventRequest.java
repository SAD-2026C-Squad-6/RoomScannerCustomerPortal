package com.roomscanner.cp.eventnotification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * {@code POST /admin/events}. That {@code endsAt} is after {@code startsAt} is checked in the service. The text limits
 * are in the data dictionary (§ regional_event); the columns are plain {@code text}.
 */
public record CreateEventRequest(
        @NotBlank(message = "required") @Size(max = EventLimits.NAME, message = "too_long") String name,
        @NotBlank(message = "required") String cityId,
        @NotBlank(message = "required") @Size(max = EventLimits.LOCATION, message = "too_long") String location,
        @NotNull(message = "required") Instant startsAt,
        @NotNull(message = "required") Instant endsAt,
        @Size(max = EventLimits.DESCRIPTION, message = "too_long") String description) {
}
