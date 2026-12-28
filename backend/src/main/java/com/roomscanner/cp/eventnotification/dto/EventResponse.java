package com.roomscanner.cp.eventnotification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import java.time.Instant;
import java.util.UUID;

/** An event in the contract's shape (5b). {@code isFavorite} is only for customers; admin answers leave it out. */
public record EventResponse(
        UUID eventId,
        long version,
        String name,
        String cityId,
        String timeZone,
        String location,
        Instant startsAt,
        Instant endsAt,
        String description,
        EventStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean isFavorite) {
}
