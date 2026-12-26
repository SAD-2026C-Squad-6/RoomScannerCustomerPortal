package com.roomscanner.cp.shared.partner.kafka;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * Creates cp.events in the background, and keeps trying until the broker answers. The backend can start long before
 * Kafka (Compose starts them independently), and without this topic PP can't send its event suggestions.
 */
class CpEventsTopicSetup implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(CpEventsTopicSetup.class);
    private static final Duration PAUSE = Duration.ofSeconds(15);

    private final KafkaAdmin admin;
    private volatile Thread worker;

    CpEventsTopicSetup(KafkaAdmin admin) {
        this.admin = admin;
    }

    @Override
    public void start() {
        worker = Thread.ofVirtual().name("cp-events-topic").start(this::createTopic);
    }

    @Override
    public void stop() {
        worker.interrupt();
    }

    @Override
    public boolean isRunning() {
        return worker != null && worker.isAlive();
    }

    private void createTopic() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                if (admin.initialize()) {
                    log.info("Kafka topic {} is there.", PartnerTopics.CP_EVENTS);
                    return;
                }
            } catch (RuntimeException e) {
                log.warn("Kafka topic {} is not created yet, so event suggestions can't arrive. Next try in {} s. "
                        + "Cause: {}", PartnerTopics.CP_EVENTS, PAUSE.toSeconds(),
                        NestedExceptionUtils.getMostSpecificCause(e).toString());
            }
            try {
                Thread.sleep(PAUSE);
            } catch (InterruptedException e) {
                return; // the backend is stopping
            }
        }
    }
}
