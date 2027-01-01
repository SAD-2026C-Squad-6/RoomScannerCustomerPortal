package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.BookingOutcomes.BookingOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.PayoutOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.UnfitOutcomeException;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.List;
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

    // Every field of the contract (7e) must be there. One that has nothing to say is null, never left out.
    private static final List<String> BOOKING_FIELDS = List.of("bookingRef", "cpOrderId", "version", "bookingStatus",
            "cancelledBy", "rejectionReason", "originalPaymentRef", "occurredAt");
    private static final List<String> PAYOUT_FIELDS = List.of("bookingRef", "cpOrderId", "version",
            "originalPaymentRef", "returnPayout", "occurredAt");
    private static final List<String> RETURN_PAYOUT_FIELDS = List.of("payoutRef", "status", "amount", "failureReason");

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
        } catch (FieldTwiceException e) {
            if (isAnswer(e.envelope())) {
                return;
            }
            UnfitOutcomeException problem = new UnfitOutcomeException(e.field(), "is there twice");
            inbox.setAsideAsItCame(e.envelope().messageId(), news.value(), problem.getMessage());
            answer(e.envelope(), refusal(e.envelope(), problem));
            return;
        } catch (BadPartnerMessageException e) {
            log.warn("Ignored a message about a booking outcome: {}", e.getMessage()); // no envelope to answer to
            return;
        }
        if (isAnswer(message)) {
            return;
        }
        String answer;
        try {
            answer = transaction.execute(open -> apply(news.topic(), message, open));
        } catch (UnfitOutcomeException e) {
            // The transaction above is rolled back, so nothing of this message was applied.
            inbox.setAside(message, e.getMessage());
            answer = refusal(message, e);
        }
        answer(message, answer);
    }

    private String refusal(PartnerMessage message, UnfitOutcomeException e) {
        log.error("PP's message {} ({}) doesn't fit and is set aside, please check it with PP: {}",
                message.messageId(), message.operation(), e.getMessage());
        return messages.failure(message, "INVALID_REQUEST", "The message does not fit: " + e.getMessage() + ".",
                e.field(), e.issue());
    }

    private void answer(PartnerMessage message, String answer) {
        sender.send(PartnerTopics.CP_RESPONSES, message.correlationId(), answer).whenComplete((sent, failure) -> {
            if (failure != null) {
                log.warn("The answer to PP's message {} could not be sent; PP will ask again", message.messageId());
            }
        });
    }

    /** News is a request. An answer, which has {@code ok}, must not use up the {@code outcomeId} of the real news. */
    private static boolean isAnswer(PartnerMessage message) {
        if (message.ok() == null) {
            return false;
        }
        log.warn("Ignored PP's message {}: it is an answer, not news about a booking", message.messageId());
        return true;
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
        // Checked before the first save, or that would fail and PP would never get an answer.
        String unsavable = PartnerInbox.fieldWithZero(data);
        if (unsavable != null) {
            throw new UnfitOutcomeException(unsavable, "has a zero character");
        }
        if (BookingOutcomes.isTooLong(outcomeId)) {
            throw new UnfitOutcomeException("outcomeId", "is longer than " + BookingOutcomes.LONGEST_ID + " characters");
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

    // Only the fields and their types are checked here. What they may say, also null, is up to the booking module.

    private static BookingOutcome readBooking(String outcomeId, JsonNode data) {
        checkPresent(data, "", BOOKING_FIELDS);
        return new BookingOutcome(outcomeId, text(data, "bookingRef", ""), order(data), version(data),
                text(data, "bookingStatus", ""), text(data, "cancelledBy", ""), text(data, "rejectionReason", ""),
                text(data, "originalPaymentRef", ""), time(data));
    }

    private static PayoutOutcome readPayout(String outcomeId, JsonNode data) {
        checkPresent(data, "", PAYOUT_FIELDS);
        JsonNode payout = data.path("returnPayout");
        if (!payout.isObject()) {
            throw new UnfitOutcomeException("returnPayout", "is not an object");
        }
        checkPresent(payout, "returnPayout.", RETURN_PAYOUT_FIELDS);
        return new PayoutOutcome(outcomeId, text(data, "bookingRef", ""), order(data), version(data),
                text(data, "originalPaymentRef", ""),
                new ReturnPayout(text(payout, "payoutRef", "returnPayout."), text(payout, "status", "returnPayout."),
                        amount(payout), text(payout, "failureReason", "returnPayout.")),
                time(data));
    }

    private static void checkPresent(JsonNode parent, String path, List<String> fields) {
        for (String field : fields) {
            if (!parent.has(field)) {
                throw new UnfitOutcomeException(path + field, "is missing");
            }
        }
    }

    private static Money amount(JsonNode payout) {
        JsonNode amount = payout.path("amount").path("amount");
        JsonNode currency = payout.path("amount").path("currency");
        if (!amount.isIntegralNumber() || !amount.canConvertToLong() || !currency.isString()) {
            throw new UnfitOutcomeException("returnPayout.amount", "is not an amount with a currency");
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
        throw new UnfitOutcomeException("cpOrderId", "is not one of our order ids");
    }

    private static long version(JsonNode data) {
        JsonNode version = data.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToLong()) {
            throw new UnfitOutcomeException("version", "is not a whole number");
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
