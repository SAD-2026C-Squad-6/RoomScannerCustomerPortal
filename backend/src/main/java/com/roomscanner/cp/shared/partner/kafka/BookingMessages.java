package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelRequest;
import com.roomscanner.cp.shared.partner.kafka.SavedRequests.SavedRequest;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code booking.create} and {@code booking.cancel} (contract 7c and 7d). They must not depend on a customer waiting, so
 * nobody waits here: the message is saved with the payment or the cancel request, {@link PartnerResends} sends it, and
 * the answer goes to {@link BookingReplies}.
 */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class BookingMessages {

    static final String CREATE = "booking.create";
    static final String CANCEL = "booking.cancel";
    static final Set<String> OPERATIONS = Set.of(CREATE, CANCEL);

    private final SavedRequests requests;
    private final PartnerMessages messages;
    private final BookingReplies replies;
    private final ObjectMapper json;

    BookingMessages(SavedRequests requests, PartnerMessages messages, BookingReplies replies, ObjectMapper json) {
        this.requests = requests;
        this.messages = messages;
        this.replies = replies;
        this.json = json;
    }

    UUID save(BookingRequest booking) {
        return save(CREATE, booking.cpOrderId(), booking);
    }

    UUID save(CancelRequest cancel) {
        return save(CANCEL, cancel.cpOrderId(), cancel);
    }

    /** Saves the message in the caller's transaction. The key is the order, so PP reads one order's messages in turn. */
    private UUID save(String operation, UUID cpOrderId, Object data) {
        UUID id = UUID.randomUUID();
        requests.saveKept(id, operation, "BOOKING_ORDER", cpOrderId.toString(),
                messages.request(UUID.randomUUID().toString(), id.toString(), operation, data));
        return id;
    }

    /**
     * Applies PP's answer and closes the request, both or neither. If that fails, Kafka gives us the answer again; if it
     * keeps failing, the request is still open and our next resend makes PP repeat its answer.
     */
    @Transactional
    public void onReply(UUID requestId, PartnerMessage reply) {
        if (CANCEL.equals(reply.operation())) {
            onCancelReply(requestId, reply);
        } else {
            onBookingReply(requestId, reply);
        }
    }

    private void onBookingReply(UUID requestId, PartnerMessage reply) {
        Optional<UUID> order = requests.answerKept(requestId, CREATE).map(UUID::fromString);
        if (order.isEmpty()) {
            return; // not one of our bookings
        }
        if (reply.isFailure()) {
            replies.refused(order.get(), reply.error().code());
            return;
        }
        BookingConfirmation booking = read(reply.data(), BookingConfirmation.class);
        if (booking == null) {
            replies.unclear(order.get(), "PP's answer does not fit the contract");
        } else {
            replies.accepted(order.get(), booking);
        }
    }

    /**
     * Only the first answer we can use counts: a customer may ask again after a refusal, and a repeated "no" to the first
     * request must not close the second.
     */
    private void onCancelReply(UUID requestId, PartnerMessage reply) {
        Optional<UUID> order = requests.firstAnswerKept(requestId, CANCEL).map(UUID::fromString);
        if (order.isEmpty()) {
            return;
        }
        if (!isUsed(order.get(), reply)) {
            requests.markUnusable(requestId);
        }
    }

    private boolean isUsed(UUID order, PartnerMessage reply) {
        if (reply.isFailure()) {
            return replies.cancelRefused(order, reply.error().code());
        }
        CancelConfirmation answer = read(reply.data(), CancelConfirmation.class);
        if (answer == null) {
            replies.cancelUnclear(order, "PP's answer does not fit the contract");
            return false;
        }
        return replies.cancelled(order, answer);
    }

    /** Stops asking about one request whose last send got no answer either. False when there is none (left). */
    @Transactional
    public boolean giveUpOne() {
        Optional<SavedRequest> unanswered = requests.giveUpKept();
        unanswered.ifPresent(request -> {
            UUID order = UUID.fromString(request.key());
            if (CANCEL.equals(request.operation())) {
                replies.cancelUnclear(order, "no answer from PP");
            } else {
                replies.unclear(order, "no answer from PP");
            }
        });
        return unanswered.isPresent();
    }

    private <T> T read(JsonNode data, Class<T> type) {
        try {
            return json.treeToValue(data, type);
        } catch (JacksonException e) {
            return null; // not logged: Jackson's text can quote the message
        }
    }
}
