package com.roomscanner.cp.eventnotification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** {@code POST /admin/events}. That {@code endsAt} is after {@code startsAt} is checked in the service. */
public record CreateEventRequest(
        @NotBlank(message = "required") String name,
        @NotBlank(message = "required") String cityId,
        @NotBlank(message = "required") String location,
        @NotNull(message = "required") Instant startsAt,
        @NotNull(message = "required") Instant endsAt,
        String description) {
}
