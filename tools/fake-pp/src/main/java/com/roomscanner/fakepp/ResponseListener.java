package com.roomscanner.fakepp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads CP's answers on {@code cp.responses}: the acknowledgement of each outcome ({@code {recorded, duplicate}},
 * 7e) and the rating statistics (6b), matched by {@code correlationId}.
 */
@Component
class ResponseListener {

    static final String TOPIC = "cp.responses";

    private static final Logger log = LoggerFactory.getLogger(ResponseListener.class);

    private final ObjectMapper json;
    private final Outbox outbox;
    private final RatingAsks ratings;

    ResponseListener(ObjectMapper json, Outbox outbox, RatingAsks ratings) {
        this.json = json;
        this.outbox = outbox;
        this.ratings = ratings;
    }

    @KafkaListener(topics = TOPIC)
    void onResponse(String text) {
        JsonNode message;
        try {
            message = json.readTree(text);
        } catch (JacksonException e) {
            log.warn("FAKE PP: ignored a message on {} that is not JSON", TOPIC);
            return;
        }
        if (!Envelope.CP.equals(message.path("source").asString("")) || !Envelope.PP.equals(
                message.path("target").asString(""))) {
            log.warn("FAKE PP: ignored a message on {} that is not from sea:cp to sea:pp", TOPIC);
            return;
        }
        String correlationId = message.path("correlationId").asString("");
        String operation = message.path("operation").asString("");
        boolean ok = message.path("ok").asBoolean(false);
        JsonNode answer = ok ? message.path("data") : message.path("error");
        boolean ours = switch (operation) {
            case Outcomes.BOOKING_OPERATION, Outcomes.PAYOUT_OPERATION -> outbox.acknowledged(correlationId, ok,
                    answer);
            case RatingAsks.OPERATION -> ratings.reply(correlationId, ok, answer);
            default -> false;
        };
        if (!ours) {
            log.warn("FAKE PP: an answer on {} that matches nothing we sent: {} {}", TOPIC, operation,
                    correlationId);
        }
    }
}
