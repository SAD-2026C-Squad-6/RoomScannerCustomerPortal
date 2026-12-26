package com.roomscanner.cp.shared.partner.kafka;

import java.util.concurrent.CompletableFuture;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Sends one finished message ({@link PartnerMessages}) to a topic. Exists only when Kafka is switched on. */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
public class PartnerSender {

    private final KafkaTemplate<Object, Object> kafka;

    PartnerSender(KafkaTemplate<Object, Object> kafka) {
        this.kafka = kafka;
    }

    /**
     * The result is done once the broker has stored the message, or fails within about 4 seconds. It says nothing about
     * PP's answer. A failure isn't proof that nothing arrived, so send again only with the same ids.
     */
    public CompletableFuture<Void> send(String topic, String key, String message) {
        try {
            return kafka.send(topic, key, message).thenApply(sent -> null);
        } catch (KafkaException e) {
            return CompletableFuture.failedFuture(e); // the broker couldn't be reached at all
        }
    }
}
