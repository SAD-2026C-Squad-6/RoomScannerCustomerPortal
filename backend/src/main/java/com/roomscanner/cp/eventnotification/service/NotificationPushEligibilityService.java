package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationPushEligibility;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.PushSubject;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * May this notice still be pushed to this customer (#35 §5.1)? Asked by our sender before the push and again by the
 * WebSocket adapter (#42) right before sending, because the customer may remove the favourite while the notice waits.
 * Its own class, not part of {@code NotificationService}, so the adapter can use it without a start-up loop.
 */
@Service
class NotificationPushEligibilityService implements NotificationPushEligibility {

    private final NotificationRepository notifications;
    // Through ObjectProvider: outside dev there is no EventApi until Edward's #85 lands.
    private final ObjectProvider<EventApi> events;

    NotificationPushEligibilityService(NotificationRepository notifications, ObjectProvider<EventApi> events) {
        this.notifications = notifications;
        this.events = events;
    }

    /**
     * False for someone else's or an unknown notice. Booking and membership notices may always be pushed; an event
     * notice only while Events still says its favourite may be notified, for the same event version.
     *
     * @throws IllegalStateException when the check can't be done (no {@code EventApi}); a database error is thrown too
     */
    @Override
    public boolean mayPush(UUID customerId, UUID notificationId) {
        Optional<PushSubject> found = notifications.findPushSubject(notificationId);
        if (found.isEmpty() || !found.get().customerId().equals(customerId)) {
            return false;
        }
        PushSubject notice = found.get();
        if (!NotificationKind.EVENT.name().equals(notice.kind())) {
            return true;
        }
        EventApi eventApi = events.getIfAvailable();
        if (eventApi == null) {
            throw new IllegalStateException("No EventApi yet: can't check whether the event notice may be pushed.");
        }
        return eventApi.findNotifiable(notice.favoriteId(), Instant.now())
                .filter(favorite -> favorite.eventVersion() == notice.eventVersion())
                .isPresent();
    }
}
