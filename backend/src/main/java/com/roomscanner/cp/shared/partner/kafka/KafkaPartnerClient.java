package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The real {@link PartnerClient}: asks Team 11's Provider Portal over Kafka ({@code cp.partner.client=kafka}). The
 * bodies are those of {@code Team12_API_Contract_External.md} §4, 6c, 7a, 7c and 7d.
 */
@Component
@ConditionalOnProperty(name = "cp.partner.client", havingValue = "kafka")
class KafkaPartnerClient implements PartnerClient {

    private static final Logger log = LoggerFactory.getLogger(KafkaPartnerClient.class);

    private static final String CATALOGUE = "CATALOGUE";
    private static final String QUOTE = "QUOTE";
    private static final String BOOKING = "BOOKING";

    private record NoFields() {
    }

    private record ReviewCheck(String bookingRef, UUID customerId) {
    }

    private record CityList(List<City> cities) {
    }

    /** The search fields plus the provider: a Kafka message has no URL to put the ID in. */
    private record RoomsRequest(String providerId, String cityId, String keyword, List<String> providerTypes,
            List<String> roomTypes, List<String> amenities, LocalDate checkIn, LocalDate checkOut, String cursor,
            int pageSize) {
    }

    private final PartnerCalls partner;
    private final BookingMessages bookings;
    private final ObjectMapper json;

    KafkaPartnerClient(ObjectProvider<PartnerCalls> partner, ObjectProvider<BookingMessages> bookings,
            ObjectMapper json) {
        this.partner = partner.getIfAvailable();
        if (this.partner == null) {
            throw new IllegalStateException("CP_PARTNER_CLIENT=kafka also needs CP_KAFKA_ENABLED=true.");
        }
        this.bookings = bookings.getObject();
        this.json = json;
    }

    @Override
    public List<City> cities() {
        return ask("catalogue.cities.list", CATALOGUE, new NoFields(), CityList.class, CityList::cities).cities();
    }

    @Override
    public SearchResult search(SearchQuery query) {
        return ask("catalogue.search", CATALOGUE, query, SearchResult.class, SearchResult::providers);
    }

    @Override
    public RoomList providerRooms(String providerId, SearchQuery query) {
        return ask("catalogue.provider.get", CATALOGUE, new RoomsRequest(providerId, query.cityId(), query.keyword(),
                query.providerTypes(), query.roomTypes(), query.amenities(), query.checkIn(), query.checkOut(),
                query.cursor(), query.pageSize()), RoomList.class, RoomList::rooms);
    }

    @Override
    public Quote quote(QuoteRequest request) {
        return ask("booking.quote.create", QUOTE, request, Quote.class, Quote::quoteId);
    }

    @Override
    public Eligibility reviewEligibility(UUID customerId, String bookingRef) {
        return ask("booking.eligibility.get", BOOKING, bookingRef, new ReviewCheck(bookingRef, customerId),
                Eligibility.class, Eligibility::eligible);
    }

    @Override
    public Optional<UUID> sendBooking(BookingRequest request) {
        return Optional.of(bookings.save(request));
    }

    @Override
    public Optional<UUID> sendCancel(CancelRequest request) {
        return Optional.of(bookings.save(request));
    }

    private <T> T ask(String operation, String aggregateType, Object data, Class<T> type,
            Function<T, Object> required) {
        return ask(operation, aggregateType, null, data, type, required);
    }

    /**
     * @param key      see {@link PartnerCalls#ask}
     * @param required the field without which the reply is useless; a reply without it counts as "PP is broken"
     */
    private <T> T ask(String operation, String aggregateType, String key, Object data, Class<T> type,
            Function<T, Object> required) {
        JsonNode reply = partner.ask(operation, aggregateType, key, data);
        try {
            T answer = json.treeToValue(reply, type);
            if (answer != null && required.apply(answer) != null) {
                return answer;
            }
            log.warn("PP's reply to {} misses its main field", operation);
        } catch (JacksonException e) {
            // Without the cause: Jackson's text can quote the message.
            log.warn("PP's reply to {} doesn't fit the contract: {}", operation, e.getClass().getSimpleName());
        }
        throw PartnerCalls.unavailable();
    }
}
