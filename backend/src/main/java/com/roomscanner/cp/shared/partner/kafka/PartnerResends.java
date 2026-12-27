package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.kafka.SavedRequests.SavedRequest;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends unanswered requests again. It reads only {@code kafka_request}, never the order or command status: the seed has
 * unfinished orders on purpose, and those must not go to Team 11.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class PartnerResends {

    private static final Logger log = LoggerFactory.getLogger(PartnerResends.class);

    private final SavedRequests requests;
    private final PartnerSender sender;

    PartnerResends(SavedRequests requests, PartnerSender sender) {
        this.requests = requests;
        this.sender = sender;
    }

    @Scheduled(fixedDelay = 1000)
    void resend() {
        for (UUID id : requests.giveUp()) {
            log.warn("PP never answered request {}; it is not sent again", id);
        }
        Optional<SavedRequest> due;
        while ((due = requests.takeDue()).isPresent()) {
            SavedRequest request = due.get();
            CompletableFuture<Void> sent = sender.send(PartnerTopics.PP_REQUESTS, request.key(), request.message());
            if (sent.isCompletedExceptionally()) {
                // The broker is down. The others keep their tries for a later run.
                log.warn("Request {} could not be sent again: Kafka is not reachable", request.requestId());
                return;
            }
        }
    }
}
