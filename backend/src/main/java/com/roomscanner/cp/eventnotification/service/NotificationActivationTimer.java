package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import com.roomscanner.cp.shared.email.EmailSender;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

/** A private single worker keeps blocking mail off the scheduler used by payment sweeps. */
@Component
@ConditionalOnProperty(name = "cp.notifications.activation-enabled", havingValue = "true")
class NotificationActivationTimer {
    private static final Logger log = LoggerFactory.getLogger(NotificationActivationTimer.class);
    private final ActivationQueueApi queue;
    private final EmailSender sender;
    private final ThreadPoolTaskScheduler worker = new ThreadPoolTaskScheduler();

    NotificationActivationTimer(ActivationQueueApi queue, EmailSender sender) {
        this.sender = sender;
        this.queue = queue;
    }

    @PostConstruct
    void start() {
        // Keep existing outbox rows untouched when SMTP settings are missing.
        if (sender.deliveryUnconfigured()) {
            log.warn("Activation email worker disabled because required SMTP settings are missing");
            return;
        }
        worker.setThreadNamePrefix("activation-mail-");
        worker.initialize();
        worker.scheduleWithFixedDelay(() -> queue.deliverPending(10),
                Instant.now().plusSeconds(5), Duration.ofSeconds(1));
    }

    @PreDestroy
    void stop() {
        worker.shutdown();
    }
}
