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

    /** Its answer is an event.notification on cp.events, which comes with #119. Until then it gets no answer. */
    static final Set<String> LATER = Set.of("event.favorited");

    /**
     * Changes, whose reply is saved before it is sent: the same messageId again gets the same reply (a resent quote
     * keeps its quoteId). Reads (cities, search, rooms, the review check) are answered again from the current state.
     */
    static final Set<String> SAVED = Set.of("booking.quote.create", "booking.create", "booking.cancel");

    /** What a request got. {@code reply} is empty when the fake doesn't answer. */
    record Handled(Request request, Optional<String> reply, boolean repeat) {
    }

    private record Saved(String operation, JsonNode data, String reply) {
    }

    private final Envelope envelope;
    private final Catalogue catalogue;
    private final Bookings bookings;
    private final Map<String, Saved> replies = new ConcurrentHashMap<>();
    // Every messageId seen, so a resent read still counts as a repeat (for the reply modes).
    private final Set<String> seen = ConcurrentHashMap.newKeySet();

    Requests(Envelope envelope, Catalogue catalogue, Bookings bookings) {
        this.envelope = envelope;
        this.catalogue = catalogue;
        this.bookings = bookings;
    }

    /** @throws IllegalArgumentException when the text isn't a request from CP; it can't be answered */
    synchronized Handled handle(String text) {
        Request request = envelope.read(text);
        Saved saved = replies.get(request.messageId());
        if (saved != null) {
            if (saved.operation().equals(request.operation()) && saved.data().equals(request.data())) {
                return new Handled(request, Optional.of(saved.reply()), true);
            }
            log.warn("FAKE PP: messageId {} reused with a different body", request.messageId());
            return new Handled(request, Optional.of(envelope.failure(request, "INVALID_REQUEST",
                    "messageId reused with a different body")), true);
        }
        if (LATER.contains(request.operation())) {
            log.warn("FAKE PP: {} is not answered yet (it comes with #119)", request.operation());
            return new Handled(request, Optional.empty(), false);
        }
        boolean repeat = !seen.add(request.messageId());
        String reply = answer(request);
        if (SAVED.contains(request.operation())) {
            replies.put(request.messageId(), new Saved(request.operation(), request.data(), reply));
        }
        return new Handled(request, Optional.of(reply), repeat);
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
