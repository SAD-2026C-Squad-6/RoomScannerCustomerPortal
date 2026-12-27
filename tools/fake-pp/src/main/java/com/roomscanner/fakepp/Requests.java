package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Envelope.Request;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Answers CP's requests on {@code pp.requests} (plan §3). The reply to every request is saved, under its
 * {@code messageId}, before it is sent (#37 §7 point 5): the same request again gets the saved reply and nothing is
 * done twice, so a resent quote keeps its {@code quoteId}. The same {@code messageId} with another body is refused.
 *
 * <p>Saved in memory only: its guarantees hold for one run of the fake (plan §1.1).
 */
@Component
class Requests {

    private static final Logger log = LoggerFactory.getLogger(Requests.class);

    static final String EVENT_FAVORITED = "event.favorited";

    /**
     * Changes, whose reply is saved before it is sent: the same messageId again gets the same reply (a resent quote
     * keeps its quoteId, a resent event.favorited its notification). Reads (cities, search, rooms, the review check)
     * are answered again from the current state.
     */
    static final Set<String> SAVED = Set.of("booking.quote.create", "booking.create", "booking.cancel",
            EVENT_FAVORITED);

    /**
     * What a request got: the reply and where it goes. {@code reply} is empty when the fake doesn't answer. {@code topic}
     * is {@code pp.responses}, or {@code cp.events} for {@code event.favorited} (5c). {@code key} is null when the reply
     * keeps the request's own key, or the {@code eventId} of an event notification.
     */
    record Handled(Request request, Optional<String> reply, boolean repeat, String topic, String key) {
    }

    private record Saved(String operation, JsonNode data, String reply, String topic, String key) {
    }

    private final Envelope envelope;
    private final Catalogue catalogue;
    private final Bookings bookings;
    private final EventSuggestions events;
    private final Map<String, Saved> replies = new ConcurrentHashMap<>();
    // Every messageId seen, so a resent read still counts as a repeat (for the reply modes).
    private final Set<String> seen = ConcurrentHashMap.newKeySet();

    Requests(Envelope envelope, Catalogue catalogue, Bookings bookings, EventSuggestions events) {
        this.envelope = envelope;
        this.events = events;
        this.catalogue = catalogue;
        this.bookings = bookings;
    }

    /** @throws IllegalArgumentException when the text isn't a request from CP; it can't be answered */
    synchronized Handled handle(String text) {
        Request request = envelope.read(text);
        Saved saved = replies.get(request.messageId());
        if (saved != null) {
            if (saved.operation().equals(request.operation()) && saved.data().equals(request.data())) {
                return new Handled(request, Optional.of(saved.reply()), true, saved.topic(), saved.key());
            }
            log.warn("FAKE PP: messageId {} reused with a different body", request.messageId());
            // It goes where the first answer went, under that answer's name: on cp.events only event.notification (5c).
            String operation = EventSuggestions.TOPIC.equals(saved.topic()) ? EventSuggestions.OPERATION
                    : request.operation();
            PartnerFailure reused = PartnerFailure.invalid("messageId", "reused_with_different_body",
                    "messageId reused with a different body");
            return new Handled(request, Optional.of(envelope.failure(request, operation, reused)), true,
                    saved.topic(), saved.key());
        }
        boolean repeat = !seen.add(request.messageId());
        Saved answered = EVENT_FAVORITED.equals(request.operation()) ? notify(request)
                : new Saved(request.operation(), request.data(), answer(request), RequestListener.RESPONSES, null);
        if (SAVED.contains(request.operation())) {
            replies.put(request.messageId(), answered);
        }
        return new Handled(request, Optional.of(answered.reply()), repeat, answered.topic(), answered.key());
    }

    /** @throws IllegalArgumentException when the text isn't a request from CP */
    String messageIdOf(String text) {
        return envelope.read(text).messageId();
    }

    boolean answered(String messageId) {
        return seen.contains(messageId);
    }

    int savedCount() {
        return replies.size();
    }

    /** {@code event.favorited} is answered by an {@code event.notification} on cp.events, keyed by the event (5c). */
    private Saved notify(Request request) {
        String eventId = request.data().path("eventId").asString(null);
        String reply;
        try {
            reply = envelope.reply(request, EventSuggestions.OPERATION,
                    events.suggest(envelope.body(request, EventSuggestions.Favorited.class)));
        } catch (PartnerFailure e) {
            reply = envelope.failure(request, EventSuggestions.OPERATION, e);
        }
        return new Saved(request.operation(), request.data(), reply, EventSuggestions.TOPIC,
                eventId == null || eventId.isBlank() ? request.correlationId() : eventId);
    }

    private String answer(Request request) {
        try {
            Object data = switch (request.operation()) {
                case "catalogue.cities.list" -> catalogue.cities();
                case "catalogue.search" -> catalogue.search(envelope.body(request, Catalogue.SearchRequest.class));
                case "catalogue.provider.get" ->
                        catalogue.providerRooms(envelope.body(request, Catalogue.SearchRequest.class));
                case "booking.quote.create" -> catalogue.quote(envelope.body(request, Catalogue.QuoteRequest.class));
                case "booking.create" -> bookings.create(envelope.body(request, Bookings.CreateRequest.class));
                case "booking.cancel" -> bookings.cancel(envelope.body(request, Bookings.CancelRequest.class));
                case "booking.eligibility.get" ->
                        bookings.eligibility(envelope.body(request, Bookings.EligibilityRequest.class));
                default -> throw PartnerFailure.invalid("operation", "unknown", "Unknown operation.");
            };
            return envelope.reply(request, data);
        } catch (PartnerFailure e) {
            return envelope.failure(request, e);
        }
    }
}
