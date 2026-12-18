package com.roomscanner.cp.eventnotification.api;

import java.time.Instant;
import java.util.UUID;

/**
 * A favourite whose reminder is due, with what the scheduler needs to check before it sends: Premium (through
 * {@code PremiumApi}), {@code status == PUBLISHED}, {@code endsAt > now} and {@code eventVersion ==
 * scheduledEventVersion}.
 */
public record DueFavorite(
        UUID favoriteId,
        UUID customerId,
        UUID eventId,
        String cityId,
        Instant startsAt,
        Instant endsAt,
        EventStatus status,
        long eventVersion,
        long scheduledEventVersion) {}
