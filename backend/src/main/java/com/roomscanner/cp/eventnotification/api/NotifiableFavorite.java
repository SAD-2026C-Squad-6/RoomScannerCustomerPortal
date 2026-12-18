package com.roomscanner.cp.eventnotification.api;

import java.time.Instant;
import java.util.UUID;

/** What Notifications needs to build and send an event notice (#35 §4). */
public record NotifiableFavorite(
        UUID favoriteId,
        UUID customerId,
        UUID eventId,
        long eventVersion,
        String name,
        String cityId,
        String location,
        Instant startsAt) {}
