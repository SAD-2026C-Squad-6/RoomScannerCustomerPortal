package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.kafka.SavedRequests.SavedRequest;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends saved bookings and cancellations for the first time, and unanswered requests again. It reads only
 * {@code kafka_request}, never the order or command status: the seed has unfinished orders on purpose, and those must
 * not go to Team 11.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class PartnerResends {

    private static final Logger log = LoggerFactory.getLogger(PartnerResends.class);

    private final SavedRequests requests;
    private final PartnerSender sender;
    private final BookingMessages bookings;
    private final EventMessages events;

    PartnerResends(SavedRequests requests, PartnerSender sender, BookingMessages bookings, EventMessages events) {
        this.requests = requests;
        this.sender = sender;
        this.bookings = bookings;
        this.events = events;
    }

    @Scheduled(fixedDelay = 1000)
    void send() {
        Optional<SavedRequest> due;
        while ((due = requests.takeDue()).isPresent()) {
            SavedRequest request = due.get();
            try {
                sender.send(PartnerTopics.PP_REQUESTS, request.key(), request.message()).join(); // at most about 4 s
            } catch (CompletionException e) {
                log.warn("Request {} could not be sent: Kafka is not reachable", request.requestId());
                requests.notSent(request.requestId());
                return; // the others would fail too, so they wait for a later run
            }
            requests.sent(request.requestId());
        }
    }

    @Scheduled(fixedDelay = 1000)
    void giveUp() {
        for (UUID id : requests.giveUp()) {
            log.warn("PP never answered request {}; it is not sent again", id);
        }
        while (bookings.giveUpOne()) {
            // the booking module logs which order needs a person
        }
        while (events.giveUpOne()) {
            // logged there: that customer gets no notice for this favourite
        }
    }

    /** Once a day, and shortly after every start. */
    @Scheduled(initialDelay = 60_000, fixedDelay = 24 * 60 * 60 * 1000)
    void cleanUp() {
        log.info("Deleted {} old questions to PP", requests.deleteOldQuestions());
    }
}
