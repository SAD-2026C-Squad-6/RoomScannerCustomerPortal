package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.kafka.SavedRequests.SavedRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code booking.create} (contract 7c). A paid booking must not depend on a customer waiting, so nobody waits here: the
 * message is saved with the payment, {@link PartnerResends} sends it, and the answer goes to {@link BookingReplies}.
 */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class BookingMessages {

    static final String CREATE = "booking.create";
    private static final String UNUSABLE = "PP's answer does not fit the contract";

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

    /** Saves the message in the caller's transaction. The key is the order, so PP reads one order's messages in turn. */
    UUID save(BookingRequest booking) {
        UUID id = UUID.randomUUID();
        requests.saveKept(id, CREATE, "BOOKING_ORDER", booking.cpOrderId().toString(),
                messages.request(UUID.randomUUID().toString(), id.toString(), CREATE, booking));
        return id;
    }

    /**
     * Applies PP's answer and closes the request, both or neither. If that fails, Kafka gives us the answer again; if it
     * keeps failing, the request is still open and our next resend makes PP repeat its answer.
     */
    @Transactional
    public void onReply(UUID requestId, PartnerMessage reply) {
        Optional<UUID> order = requests.answerKept(requestId, CREATE).map(UUID::fromString);
        if (order.isEmpty()) {
            return; // not one of our bookings
        }
        if (reply.isFailure()) {
            replies.refused(order.get(), reply.error().code());
            return;
        }
        BookingConfirmation booking;
        try {
            booking = read(reply.data());
        } catch (BadPartnerMessageException e) {
            replies.unclear(order.get(), UNUSABLE + ": " + e.getMessage());
            return;
        }
        replies.accepted(order.get(), booking);
    }

    /** PP answered, but outside the contract, so we can't know if it booked. A person asks PP (backend/README.md). */
    @Transactional
    public void onUnusable(UUID requestId) {
        requests.answerKept(requestId, CREATE).map(UUID::fromString)
                .ifPresent(order -> replies.unclear(order, UNUSABLE));
    }

    /** Stops asking about one booking whose last send got no answer either. False when there is none (left). */
    @Transactional
    public boolean giveUpOne() {
        Optional<SavedRequest> unanswered = requests.giveUpKept(CREATE);
        unanswered.ifPresent(request -> replies.unclear(UUID.fromString(request.key()), "no answer from PP"));
        return unanswered.isPresent();
    }

    private BookingConfirmation read(JsonNode data) {
        AnswerCheck.booking(data); // before Jackson turns 1.9 rooms into 1
        try {
            return json.treeToValue(data, BookingConfirmation.class);
        } catch (JacksonException e) {
            // Not passed on as the cause: its text can quote the message.
            throw new BadPartnerMessageException("a field can't be read");
        }
    }
}
