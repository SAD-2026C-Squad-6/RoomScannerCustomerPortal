package com.roomscanner.cp.eventnotification.api;

/**
 * Asks the Provider Portal for places to stay near a favourited event. The Reminder scheduler (#136) calls it when a
 * reminder is due. The Kafka sender is {@code shared.partner.kafka.EventMessages} (#132).
 */
public interface EventFavoritedSender {

    /** Sends event.favorited for this favourite. Returns once the broker has stored it; throws when it couldn't. */
    void send(DueFavorite favorite);
}
