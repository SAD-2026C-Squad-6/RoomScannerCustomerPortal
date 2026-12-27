package com.roomscanner.cp.eventnotification.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Events as other parts see them (#34 §5.5): the Reminder scheduler reads due favourites, and Notifications asks
 * whether a favourite may still be notified. Nobody outside Events reads its tables.
 *
 * <p>A failure (for example the database is down) is thrown, never returned as an empty result, so the caller retries
 * instead of dropping the notice.
 */
public interface EventApi {

    /** Favourites with {@code notified_at} null and {@code notify_at <= now}, at most {@code limit}. */
    List<DueFavorite> claimDueFavorites(Instant now, int limit);

    /** The reminder for this favourite was sent. */
    void markNotified(UUID favoriteId, Instant notifiedAt);

    /**
     * The favourite as it may be notified now, or empty when it must not be: the favourite is gone, the customer is
     * no longer Premium, the event is cancelled or over, or its version changed since {@code notify_at} was worked
     * out (decision E3). Changes nothing, but locks the event and the favourite until the caller's transaction ends:
     * call it inside the transaction that saves the notice, so an admin edit or a removal waits until the notice is
     * committed. The Premium check goes through {@code PremiumApi}.
     */
    Optional<NotifiableFavorite> findNotifiable(UUID favoriteId, Instant now);
}
