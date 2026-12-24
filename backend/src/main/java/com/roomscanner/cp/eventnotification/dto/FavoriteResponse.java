package com.roomscanner.cp.eventnotification.dto;

import java.time.Instant;
import java.util.UUID;

/** A saved favourite and when its notice is due (contract 5b). */
public record FavoriteResponse(UUID favoriteId, UUID eventId, Instant favoritedAt, Instant notifyAt) {
}
