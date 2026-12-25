package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Like the #88 timer, replace with the common job runner once it owns these rows. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "cp.notifications.activation-timer", havingValue = "true", matchIfMissing = true)
class NotificationActivationTimer {
    private final ActivationQueueApi queue;

    NotificationActivationTimer(ActivationQueueApi queue) {
        this.queue = queue;
    }

    @Scheduled(initialDelay = 5000, fixedDelay = 1000)
    void deliver() {
        queue.deliverPending(10);
    }
}
