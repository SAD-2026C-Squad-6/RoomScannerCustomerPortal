package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Catalogue.Money;
import com.roomscanner.fakepp.Fixtures.Provider;
import com.roomscanner.fakepp.Fixtures.Room;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The answer to {@code event.favorited}: an {@code event.notification} on {@code cp.events} (contract 5c, plan §4.2)
 * with the event echoed and the two best providers of its city: highest {@code overallRating}, then most reviews, then
 * name, unrated ones last. Each with its lowest base (undiscounted) nightly price and that room's name and type.
 */
@Component
class EventSuggestions {

    static final String TOPIC = "cp.events";
    static final String OPERATION = "event.notification";
    private static final int TOP = 2;

    record EventInfo(String name, String location, Instant startsAt, Instant endsAt) {
    }

    record Favorited(String eventId, String cityId, String customerId, EventInfo event) {
    }

    record Suggestion(String providerId, String name, String logoUrl, String type, Double overallRating,
            Money pricePerNight, String roomName, String roomType) {
    }

    record Notification(String eventId, String cityId, EventInfo event, List<Suggestion> providers,
            String searchPath) {
    }

    private static final Comparator<Provider> BEST = Comparator
            .comparing((Provider p) -> p.overallRating() == null)                 // rated ones first
            .thenComparing(p -> p.overallRating() == null ? 0 : -p.overallRating())
            .thenComparing(p -> -p.reviewCount())
            .thenComparing(Provider::name);

    private final Fixtures fixtures;
    private final Modes modes;

    EventSuggestions(Fixtures fixtures, Modes modes) {
        this.fixtures = fixtures;
        this.modes = modes;
    }

    Notification suggest(Favorited request) {
        required(request.eventId(), "eventId");
        required(request.cityId(), "cityId");
        required(request.customerId(), "customerId");
        EventInfo event = request.event();
        if (event == null) {
            throw PartnerFailure.invalid("event", "required", "event is required.");
        }
        required(event.name(), "event.name");
        required(event.location(), "event.location");
        required(event.startsAt(), "event.startsAt");
        required(event.endsAt(), "event.endsAt");
        if (fixtures.city(request.cityId()).isEmpty()) {
            throw PartnerFailure.invalid("cityId", "unknown_city", "PP doesn't know this city.");
        }
        List<Suggestion> best = modes.emptyResults() ? List.of() : fixtures.providers().stream()
                .filter(p -> p.cityId().equals(request.cityId()))
                .sorted(BEST)
                .limit(TOP)
                .map(EventSuggestions::suggestion)
                .toList();
        return new Notification(request.eventId(), request.cityId(), request.event(), best,
                "/search?cityId=" + request.cityId());
    }

    private static void required(Object value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            throw PartnerFailure.invalid(field, "required", field + " is required.");
        }
    }

    private static Suggestion suggestion(Provider provider) {
        Room cheapest = provider.rooms().stream().min(Comparator.comparingLong(Room::priceCents)).orElseThrow();
        return new Suggestion(provider.providerId(), provider.name(),
                "https://cdn.roomscanner.example/logos/" + provider.providerId() + ".png", provider.type(),
                provider.overallRating(), new Money(cheapest.priceCents(), "USD"), cheapest.name(),
                cheapest.roomType());
    }
}
