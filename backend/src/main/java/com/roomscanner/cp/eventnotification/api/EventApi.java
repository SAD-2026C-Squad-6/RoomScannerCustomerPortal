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

    /**
     * Claims at most {@code limit} favourites that are due and not sent yet, for 5 minutes: during that time no other
     * call returns them. A favourite that isn't marked by then (a failed send, a crash) is returned again. An admin
     * edit ends the claim early. Favourites of cancelled or ended events are left out.
     */
    List<DueFavorite> claimDueFavorites(Instant now, int limit);

    /**
     * The reminder for this claimed favourite was sent. Changes nothing when an admin edit ended the claim meanwhile,
     * so the reminder for the new time still goes out.
     */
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
