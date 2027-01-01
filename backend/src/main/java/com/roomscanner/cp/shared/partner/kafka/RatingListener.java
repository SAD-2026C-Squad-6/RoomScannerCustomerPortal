package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@Profile("reviews")
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class RatingListener {
    private static final Logger LOG = LoggerFactory.getLogger(RatingListener.class);
    private final PartnerMessages messages;
    private final PartnerSender sender;
    private final RatingReadApi ratings;
    private final RatingReplies replies;

    RatingListener(PartnerMessages messages, PartnerSender sender, RatingReadApi ratings,
                   RatingReplies replies) {
        this.messages = messages;
        this.sender = sender;
        this.ratings = ratings;
        this.replies = replies;
    }

    @KafkaListener(topics = PartnerTopics.CP_REQUESTS)
    void receive(ConsumerRecord<String, String> record) {
        PartnerMessage request;
        try {
            request = messages.read(record.value());
        } catch (FieldTwiceException twice) {
            refuse(record, twice);
            return;
        } catch (BadPartnerMessageException malformed) {
            // PartnerMessages supplies fixed validation messages without quoting partner input.
            dropped(record, malformed.getMessage());
            return;
        }
        if (!isRatingRequest(request)) {
            dropped(record, "Expected a rating request.");
            return;
        }
        if (!valid(request.messageId()) || !valid(request.correlationId())) {
            dropped(record, "Invalid message or correlation ID.");
            return;
        }

        String key = record.key();
        // Agreed with Team 11 (28 Dec): the ordered IDs in the body determine the shards, never the batch key.
        if (request.data().hasNonNull("providerIds") && valid(key) && !request.correlationId().equals(key)) {
            LOG.warn("Nonstandard rating batch key at partition {} offset {}. Using the requested providers.",
                    record.partition(), record.offset());
        }
        String reply = replies.first(request, key,
                () -> valid(key) ? calculate(request, key) : invalid(request)).orElseGet(() -> invalid(request));
        publish(record, request, reply);
    }

    /** Saved like the other replies, but the corrected request may keep its IDs, because nothing was read. */
    private void refuse(ConsumerRecord<String, String> record, FieldTwiceException twice) {
        if (!isRatingRequest(twice.envelope())) {
            dropped(record, "Expected a rating request.");
            return;
        }
        Supplier<String> refusal = () -> messages.failure(twice.envelope(), "INVALID_REQUEST",
                "A field is there twice.", twice.field(), "is there twice");
        publish(record, twice.envelope(), replies.firstRefusal(twice, record.key(), refusal).orElseGet(refusal));
    }

    private static boolean isRatingRequest(PartnerMessage message) {
        return "rating.stats.get".equals(message.operation()) && message.ok() == null;
    }

    private void publish(ConsumerRecord<String, String> record, PartnerMessage request, String reply) {
        // K3 gives PP the retry clock. Avoid blocking the single partition with ten producer timeouts.
        try {
            sender.send(PartnerTopics.CP_RESPONSES, request.correlationId(), reply).join();
        } catch (CompletionException | org.springframework.kafka.KafkaException unavailable) {
            LOG.warn("Rating publish unconfirmed at partition {} offset {}. A PP resend can replay the saved result.",
                    record.partition(), record.offset());
        }
    }

    private static void dropped(ConsumerRecord<String, String> record, String reason) {
        LOG.warn("Dropped rating message at partition {} offset {}. {}", record.partition(), record.offset(), reason);
    }

    private boolean valid(String value) {
        return value != null && !value.isBlank() && !BookingOutcomes.isTooLong(value) && value.indexOf(0) < 0;
    }

    private String calculate(PartnerMessage request, String key) {
        try {
            return messages.reply(request, RatingRequests.answer(ratings, request, key));
        } catch (ReviewReadException e) {
            return messages.failure(request, e.code().name(), "Rating request could not be completed.");
        }
    }

    private String invalid(PartnerMessage request) {
        return messages.failure(request, "INVALID_REQUEST", "Invalid request key or conflicting replay.");
    }
}
