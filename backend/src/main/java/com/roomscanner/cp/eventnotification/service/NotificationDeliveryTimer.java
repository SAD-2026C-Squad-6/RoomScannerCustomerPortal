package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.NotificationApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends the saved notices every 5 seconds, so the running app really delivers them (#88). A stand-in until Tài's job
 * runner exists: it then calls {@link NotificationApi#deliverPending} itself and this class is deleted. Like any job
 * it goes through the public API (decision E4). Switch it off with {@code cp.notifications.delivery-timer=false}.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "cp.notifications.delivery-timer", havingValue = "true", matchIfMissing = true)
class NotificationDeliveryTimer {

    /** How many notices one round sends at most; the rest wait for the next round. */
    static final int BATCH = 50;

    private final NotificationApi notifications;

    NotificationDeliveryTimer(NotificationApi notifications) {
        this.notifications = notifications;
    }

    /** Waits 5 seconds after a round ends before starting the next, so two rounds never overlap. */
    @Scheduled(initialDelay = 5000, fixedDelay = 5000)
    void sendDueNotices() {
        notifications.deliverPending(BATCH);
    }
}
