package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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
 * bodies are those of {@code Team12_API_Contract_External.md} §4 and 7a.
 */
@Component
@ConditionalOnProperty(name = "cp.partner.client", havingValue = "kafka")
class KafkaPartnerClient implements PartnerClient {

    private static final Logger log = LoggerFactory.getLogger(KafkaPartnerClient.class);

    private static final String CATALOGUE = "CATALOGUE";
    private static final String QUOTE = "QUOTE";

    private record NoFields() {
    }

    private record CityList(List<City> cities) {
    }

    /** The search fields plus the provider: a Kafka message has no URL to put the ID in. */
    private record RoomsRequest(String providerId, String cityId, String keyword, List<String> providerTypes,
            List<String> roomTypes, List<String> amenities, LocalDate checkIn, LocalDate checkOut, String cursor,
            int pageSize) {
    }

    /** The contract's names; ours has {@code availableQuantity}. */
    private record QuoteReply(String quoteId, String roomId, String providerId, String timeZone, int nights,
            int quantityAvailable, Price price, DiscountPolicy discountPolicy, Instant expiresAt) {
    }

    private final PartnerCalls partner;
    private final ObjectMapper json;

    KafkaPartnerClient(ObjectProvider<PartnerCalls> partner, ObjectMapper json) {
        this.partner = partner.getIfAvailable();
        this.json = json;
        if (this.partner == null) {
            throw new IllegalStateException("CP_PARTNER_CLIENT=kafka also needs CP_KAFKA_ENABLED=true.");
        }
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
        QuoteReply quote = ask("booking.quote.create", QUOTE, request, QuoteReply.class, QuoteReply::quoteId);
        return new Quote(quote.quoteId(), quote.roomId(), quote.providerId(), quote.timeZone(), quote.nights(),
                quote.quantityAvailable(), quote.price(), quote.discountPolicy(), quote.expiresAt());
    }

    /** A paid booking must never depend on someone waiting: it is saved with the payment and sent from there. */
    @Override
    public BookingConfirmation createBooking(BookingRequest request) {
        throw new UnsupportedOperationException("Bookings over Kafka come with #117 part 3.");
    }

    /** @param required the field without which the reply is useless; a reply without it counts as "PP is broken" */
    private <T> T ask(String operation, String aggregateType, Object data, Class<T> type,
            Function<T, Object> required) {
        JsonNode reply = partner.ask(operation, aggregateType, data);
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
