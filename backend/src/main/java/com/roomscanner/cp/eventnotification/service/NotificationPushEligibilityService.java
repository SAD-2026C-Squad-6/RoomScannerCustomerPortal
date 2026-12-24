package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationPushEligibility;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.PushSubject;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * May this notice still be pushed to this customer (#35 §5.1)? Asked by our sender before the push and again by the
 * WebSocket adapter (#42) right before sending, because the customer may remove the favourite while the notice waits.
 * Its own class, not part of {@code NotificationService}, so the adapter can use it without a start-up loop.
 */
@Service
class NotificationPushEligibilityService implements NotificationPushEligibility {

    private final NotificationRepository notifications;
    private final EventApi events;

    NotificationPushEligibilityService(NotificationRepository notifications, EventApi events) {
        this.notifications = notifications;
        this.events = events;
    }

    /**
     * False for someone else's or an unknown notice. Booking and membership notices may always be pushed; an event
     * notice only while Events still says its favourite may be notified, for the same event version. A check
     * that fails (the database is down) is thrown, never answered with false, so the sender tries again.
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
        return events.findNotifiable(notice.favoriteId(), Instant.now())
                .filter(favorite -> favorite.eventVersion() == notice.eventVersion())
                .isPresent();
    }
}
