package com.roomscanner.cp.eventnotification.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * What other modules call to tell a customer something (#35 §4). The notice is saved in the caller's transaction and
 * sent after the commit, so a rolled-back booking never leaves a notice. Calling twice for the same thing creates one
 * notice.
 */
public interface NotificationApi {

    /** A booking has news. In-app; {@code CONFIRMED} also sends an email. Called by Booking &amp; payment. */
    void notifyBookingOutcome(BookingNotice notice);

    /** The partner refused to cancel a booking. In-app only. Called by Booking &amp; payment. */
    void notifyCancellationRefused(CancellationRefusedNotice notice);

    /** Places to stay for a favourited event. In-app only. Called by the {@code cp.events} consumer. */
    void notifyEventSuggestion(EventSuggestionNotice notice);

    /** Premium has started. In-app only. Called by Premium. */
    void notifyPremiumActivated(UUID customerId, UUID subscriptionId, LocalDate activeTo);

    /** Premium has ended and was not renewed. In-app and email. Called by the daily job. */
    void notifyPremiumExpired(UUID customerId, UUID subscriptionId, LocalDate activeTo);

    /**
     * Sends the saved notices that are due, at most {@code limit}. Called by the job runner every few seconds, never
     * inside an open transaction: then it throws {@link IllegalStateException} and sends nothing.
     */
    void deliverPending(int limit);
}
