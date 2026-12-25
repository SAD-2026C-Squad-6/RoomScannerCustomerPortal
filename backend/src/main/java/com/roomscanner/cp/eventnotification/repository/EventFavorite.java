package com.roomscanner.cp.eventnotification.repository;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of {@code event_favorite}. {@code scheduledEventVersion} is the event's version when {@code notifyAt} was
 * worked out; a notice is only sent while the two versions are equal (decision E3).
 */
public record EventFavorite(
        UUID favoriteId,
        UUID customerId,
        UUID eventId,
        Instant createdAt,
        Instant notifyAt,
        long scheduledEventVersion) {
}
