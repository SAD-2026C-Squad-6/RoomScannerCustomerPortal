package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.EventPage;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.dto.FavoriteResponse;
import com.roomscanner.cp.eventnotification.dto.UpdateEventRequest;
import java.time.Instant;
import java.util.UUID;

/** What the event controllers call (#34 §5.2). Other modules use {@code api.EventApi}. */
public interface EventInternalApi {

    /** Published events that end after {@code from} (default: now), soonest first. Active Premium only. */
    EventPage listPublished(UUID customerId, String cityId, Instant from, String cursor);

    /** The customer's favourites in every city. Active Premium only. */
    EventPage listFavorites(UUID customerId, String cursor);

    /** Saves a favourite, or returns the existing one. Active Premium only. */
    SavedFavorite favorite(UUID customerId, UUID eventId);

    /** Removes a favourite if there is one. Works without Premium, so a favourite never gets stuck. */
    void unfavorite(UUID customerId, UUID eventId);

    /** Every event that hasn't ended, also cancelled ones, soonest first: the admin page (#134). Admins only. */
    EventPage listForAdmin(String cursor);

    EventResponse create(UUID adminAccountId, CreateEventRequest request);

    EventResponse update(UUID eventId, UpdateEventRequest request);

    /** {@code isNew} picks the status: 201 for a new favourite, 200 for one that already existed. */
    record SavedFavorite(boolean isNew, FavoriteResponse favorite) {
    }
}
