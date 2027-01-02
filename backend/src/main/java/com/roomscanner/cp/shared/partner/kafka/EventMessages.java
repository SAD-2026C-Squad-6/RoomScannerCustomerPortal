package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventFavoritedSender;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code event.favorited} → {@code event.notification} (contract 5c, #132). The Reminder scheduler (#136) decides when a
 * favourite is due and calls {@link #send}; PP answers on {@code cp.events}, and the answer becomes an in-app notice.
 *
 * <p>The request is kept like a booking: sent again for about an hour while PP doesn't answer, with the same messageId,
 * so PP repeats its notice instead of making a second one. Its aggregate_key is {@code favoriteId/eventVersion}: PP's
 * answer doesn't name the favourite, and a late answer for an older version of the event must be dropped.
 */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class EventMessages implements EventFavoritedSender {

    static final String FAVORITED = "event.favorited";
    static final String NOTIFICATION = "event.notification";
    private static final String AGGREGATE = "EVENT_FAVORITE";

    private static final Logger log = LoggerFactory.getLogger(EventMessages.class);

    private final SavedRequests requests;
    private final PartnerMessages messages;
    private final PartnerSender sender;
    private final EventApi events;
    private final NotificationApi notifications;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    EventMessages(SavedRequests requests, PartnerMessages messages, PartnerSender sender, EventApi events,
            NotificationApi notifications, ObjectMapper json, PlatformTransactionManager transactions) {
        this.requests = requests;
        this.messages = messages;
        this.sender = sender;
        this.events = events;
        this.notifications = notifications;
        this.json = json;
        this.transaction = new TransactionTemplate(transactions);
    }

    /** The {@code data} of event.favorited (contract 5c). */
    record Favorited(String eventId, String cityId, String customerId, EventInfo event) {
    }

    record EventInfo(String name, String location, Instant startsAt, Instant endsAt) {
    }

    /**
     * Saves the request, sends it and waits until the broker has stored it (at most about 4 seconds). If the broker
     * doesn't take it, the saved request is deleted and this throws: the scheduler tries the favourite again later.
     */
    @Override
    public void send(DueFavorite favorite) {
        // The name and the location aren't in DueFavorite. The scheduler has just checked that it may still be sent.
        NotifiableFavorite event = events.findNotifiable(favorite.favoriteId(), Instant.now())
                .filter(found -> found.eventVersion() == favorite.eventVersion())
                .orElseThrow(() -> new IllegalStateException("Favourite " + favorite.favoriteId() + " changed meanwhile"));
        Favorited data = new Favorited(favorite.eventId().toString(), favorite.cityId(),
                favorite.customerId().toString(),
                new EventInfo(event.name(), event.location(), favorite.startsAt(), favorite.endsAt()));

        UUID id = UUID.randomUUID();
        SavedRequests.SavedRequest saved = requests.saveKeptForSending(id, FAVORITED, AGGREGATE,
                favorite.favoriteId() + "/" + favorite.eventVersion(),
                messages.request(UUID.randomUUID().toString(), id.toString(), FAVORITED, data));
        try {
            sender.send(PartnerTopics.PP_REQUESTS, saved.key(), saved.message()).join();
        } catch (CompletionException e) {
            requests.forget(id);
            throw new IllegalStateException("Kafka did not take event.favorited for favourite "
                    + favorite.favoriteId(), e.getCause());
        }
    }

    /**
     * PP's answer. It closes our request and becomes a notice, both or neither: if saving fails, Kafka gives us the
     * answer again. A repeated answer finds the notice already there, so the customer gets one (Notifications'
     * dedupe key: the favourite and the event version).
     */
    @KafkaListener(topics = PartnerTopics.CP_EVENTS)
    void onNotification(String text) {
        PartnerMessage answer;
        UUID id;
        try {
            answer = messages.read(text);
            id = UUID.fromString(answer.correlationId());
        } catch (BadPartnerMessageException e) {
            log.warn("Can't use a message on {}: {}", PartnerTopics.CP_EVENTS, e.getMessage());
            return;
        } catch (IllegalArgumentException e) {
            log.warn("Ignored an event notification whose correlationId isn't ours");
            return;
        }
        if (!NOTIFICATION.equals(answer.operation()) || answer.ok() == null) {
            log.warn("Ignored {} on {}: only an event.notification answer belongs there", answer.operation(),
                    PartnerTopics.CP_EVENTS);
            return;
        }
        if (answer.isFault()) {
            log.warn("PP had a fault of its own at {} {}; the same message is sent again", FAVORITED, id);
            return;
        }
        transaction.executeWithoutResult(status -> apply(id, answer));
    }

    private void apply(UUID id, PartnerMessage answer) {
        Optional<String> key = requests.answerKept(id, FAVORITED);
        if (key.isEmpty()) {
            log.warn("Ignored event notification {}: not one of our requests", id);
            return;
        }
        String[] favoriteAndVersion = key.get().split("/");
        UUID favoriteId = UUID.fromString(favoriteAndVersion[0]);
        if (answer.isFailure()) {
            // INVALID_REQUEST: a city PP doesn't know. Nothing to show, and asking again gives the same answer.
            log.warn("PP refused the event suggestions for favourite {}: {}", favoriteId, answer.error().code());
            return;
        }
        notifications.notifyEventSuggestion(new EventSuggestionNotice(favoriteId,
                Long.parseLong(favoriteAndVersion[1]), providers(answer.data())));
    }

    /** The places to stay PP suggested. One that can't be read is skipped; the notice still goes out (contract 5c). */
    private List<SuggestedProvider> providers(JsonNode data) {
        List<SuggestedProvider> providers = new ArrayList<>();
        for (JsonNode provider : data == null ? List.<JsonNode>of() : data.path("providers").values()) {
            if (provider.toString().contains("\\u0000")) {
                log.warn("Skipped a suggested place to stay with a zero character"); // PostgreSQL can't save it
                continue;
            }
            try {
                providers.add(json.treeToValue(provider, SuggestedProvider.class));
            } catch (JacksonException e) {
                // Not logged with the cause: its text can quote the message.
                log.warn("Skipped a suggested place to stay that can't be read");
            }
        }
        return providers;
    }

    /** Stops asking about one favourite whose last send got no answer either. False when there is none (left). */
    boolean giveUpOne() {
        Optional<SavedRequests.SavedRequest> unanswered = requests.giveUpKept(FAVORITED);
        unanswered.ifPresent(request -> log.warn(
                "PP never answered event.favorited {} (favourite/version {}); no notice for it", request.requestId(),
                request.key()));
        return unanswered.isPresent();
    }
}
