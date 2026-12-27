package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.BookingOutcomes.BookingOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.PayoutOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.UnfitOutcomeException;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * PP's news about bookings and return payouts (contract 7e): reads it, saves it together with what it changes, and then
 * answers "recorded". Without our answer PP sends the message again, so an error simply means: no answer.
 */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class OutcomeMessages {

    private static final Logger log = LoggerFactory.getLogger(OutcomeMessages.class);

    private static final String BOOKING = "booking.outcome.record";
    private static final String PAYOUT = "payout.status.record";

    /** Our answer. Both mean "stop sending"; {@code duplicate} says that we had it before. */
    private record Recorded(boolean recorded, boolean duplicate) {
    }

    private final PartnerMessages messages;
    private final PartnerInbox inbox;
    private final BookingOutcomes outcomes;
    private final PartnerSender sender;
    private final TransactionTemplate transaction;

    OutcomeMessages(PartnerMessages messages, PartnerInbox inbox, BookingOutcomes outcomes, PartnerSender sender,
            PlatformTransactionManager transactions) {
        this.messages = messages;
        this.inbox = inbox;
        this.outcomes = outcomes;
        this.sender = sender;
        this.transaction = new TransactionTemplate(transactions);
    }

    @KafkaListener(topics = {PartnerTopics.BOOKING_OUTCOME, PartnerTopics.PAYOUT_STATUS})
    void onNews(ConsumerRecord<String, String> news) {
        PartnerMessage message;
        try {
            message = messages.read(news.value());
        } catch (BadPartnerMessageException e) {
            log.warn("Ignored a message about a booking outcome: {}", e.getMessage()); // no envelope to answer to
            return;
        }
        String answer;
        try {
            answer = transaction.execute(open -> apply(news.topic(), message, open));
        } catch (UnfitOutcomeException e) {
            // The transaction above is rolled back, so nothing of this message was applied.
            inbox.setAside(message, e.getMessage());
            log.error("PP's message {} ({}) doesn't fit and is set aside, please check it with PP: {}",
                    message.messageId(), message.operation(), e.getMessage());
            answer = messages.failure(message, "INVALID_REQUEST", "The message does not fit: " + e.getMessage() + ".",
                    e.field(), e.issue());
        }
        // The order is the key, as in all messages about it.
        String key = message.data().path("cpOrderId").asString(message.correlationId());
        sender.send(PartnerTopics.CP_RESPONSES, key, answer).whenComplete((sent, failure) -> {
            if (failure != null) {
                log.warn("The answer to PP's message {} could not be sent; PP will ask again", message.messageId());
            }
        });
    }

    private String apply(String topic, PartnerMessage message, TransactionStatus open) {
        JsonNode data = message.data();
        boolean isBooking = PartnerTopics.BOOKING_OUTCOME.equals(topic);
        if (!(isBooking ? BOOKING : PAYOUT).equals(message.operation())) {
            throw new UnfitOutcomeException("operation", "does not belong on this topic");
        }
        String outcomeId = text(data, "outcomeId", "");
        if (outcomeId == null || outcomeId.isBlank()) {
            throw new UnfitOutcomeException("outcomeId", "is missing");
        }
        switch (inbox.record(outcomeId, data)) {
            case REPEAT -> {
                return messages.reply(message, new Recorded(true, true));
            }
            case OTHER_DATA -> throw new UnfitOutcomeException("outcomeId", "was already used with different data");
            case NEW -> { }
        }
        boolean ours = isBooking ? outcomes.booking(readBooking(outcomeId, data))
                : outcomes.payout(readPayout(outcomeId, data));
        if (!ours) {
            open.setRollbackOnly();
            log.warn("PP's message {} is about an order we don't have", message.messageId());
            return messages.failure(message, "NOT_FOUND", "We have no order with this cpOrderId.");
        }
        return messages.reply(message, new Recorded(true, false));
    }

    // Only the types are checked here. Which fields must be there, and what they may say, is up to the booking module.

    private static BookingOutcome readBooking(String outcomeId, JsonNode data) {
        return new BookingOutcome(outcomeId, text(data, "bookingRef", ""), order(data), version(data),
                text(data, "bookingStatus", ""), text(data, "cancelledBy", ""), text(data, "rejectionReason", ""),
                text(data, "originalPaymentRef", ""), time(data));
    }

    private static PayoutOutcome readPayout(String outcomeId, JsonNode data) {
        JsonNode payout = data.path("returnPayout");
        if (!payout.isObject()) {
            throw new UnfitOutcomeException("returnPayout", "is missing or not an object");
        }
        return new PayoutOutcome(outcomeId, text(data, "bookingRef", ""), order(data), version(data),
                text(data, "originalPaymentRef", ""),
                new ReturnPayout(text(payout, "payoutRef", "returnPayout."), text(payout, "status", "returnPayout."),
                        amount(payout), text(payout, "failureReason", "returnPayout.")),
                time(data));
    }

    private static Money amount(JsonNode payout) {
        JsonNode amount = payout.path("amount").path("amount");
        JsonNode currency = payout.path("amount").path("currency");
        if (!amount.isIntegralNumber() || !amount.canConvertToLong() || !currency.isString()) {
            throw new UnfitOutcomeException("returnPayout.amount", "is missing or not an amount with a currency");
        }
        return new Money(amount.asLong(), currency.asString());
    }

    private static UUID order(JsonNode data) {
        String text = text(data, "cpOrderId", "");
        try {
            // fromString alone also accepts short forms such as 1-2-3-4-5.
            if (text != null && text.length() == 36) {
                return UUID.fromString(text);
            }
        } catch (IllegalArgumentException e) {
            // answered below
        }
        throw new UnfitOutcomeException("cpOrderId", "is missing or not one of our order ids");
    }

    private static long version(JsonNode data) {
        JsonNode version = data.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToLong()) {
            throw new UnfitOutcomeException("version", "is missing or not a whole number");
        }
        return version.asLong();
    }

    private static Instant time(JsonNode data) {
        String text = text(data, "occurredAt", "");
        try {
            return text == null ? null : Instant.parse(text);
        } catch (DateTimeException e) {
            throw new UnfitOutcomeException("occurredAt", "is not a date and time like 2027-03-05T06:30:00Z");
        }
    }

    /** Null when the field is null or not there. */
    private static String text(JsonNode parent, String field, String path) {
        JsonNode value = parent.path(field);
        if (value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (!value.isString()) {
            throw new UnfitOutcomeException(path + field, "is not a text");
        }
        return value.asString();
    }
}
