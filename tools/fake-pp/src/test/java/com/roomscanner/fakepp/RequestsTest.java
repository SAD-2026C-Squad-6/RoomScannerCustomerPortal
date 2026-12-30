package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.fakepp.Requests.Handled;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class RequestsTest {

    private static final String FAVORITED = """
                {"eventId":"evt_1","cityId":"AU-MEL","customerId":"u1",
                 "event":{"name":"Jazz night","location":"Fed Square","startsAt":"2027-02-01T09:00:00Z",
                          "endsAt":"2027-02-01T12:00:00Z"}}""";

    private static final String QUOTE_DATA = """
            {"customerId":"457dc4b2-c157-57ca-8516-15ec868bbb99","membershipTier":"PREMIUM",
             "providerId":"a0000000-0000-4000-8000-000000000004","roomId":"b0000000-0000-4000-8000-000000000004",
             "quantity":1,"adults":2,"children":0,"checkIn":"2027-02-01","checkOut":"2027-02-03"}""";

    private final Envelope envelope = new Envelope(TestData.JSON, TestData.CLOCK);
    private final Fixtures fixtures = TestData.fixtures();
    private final Stock stock = new Stock();
    private final Modes modes = new Modes("normal", false, "off");
    private final Catalogue catalogue = new Catalogue(fixtures, stock, modes, TestData.CLOCK);
    private final Bookings bookings = new Bookings(catalogue, stock, modes, fixtures, BookingNews.NONE,
            new SeedBookings(fixtures, java.util.List.of(), "2027-01-10", TestData.CLOCK), TestData.CLOCK);
    private final Requests requests = new Requests(envelope, catalogue, bookings, new EventSuggestions(fixtures, modes));

    @Test
    void theReplyEchoesTheCorrelationIdInPpsEnvelope() {
        JsonNode reply = reply(requests.handle(request("m1", "c1", "catalogue.cities.list", "{}")));

        assertThat(reply.path("correlationId").asString()).isEqualTo("c1");
        assertThat(reply.path("operation").asString()).isEqualTo("catalogue.cities.list");
        assertThat(reply.path("source").asString()).isEqualTo("sea:pp");
        assertThat(reply.path("target").asString()).isEqualTo("sea:cp");
        assertThat(reply.path("schemaVersion").asString()).isEqualTo("1.0");
        assertThat(reply.path("messageId").asString()).startsWith("fake-");
        assertThat(reply.path("ok").asBoolean()).isTrue();
        assertThat(reply.path("error").isNull()).isTrue();
        assertThat(reply.path("data").path("cities")).hasSize(20);
    }

    @Test
    void aResentQuoteGetsTheSavedReplyAndTheSameQuote() {
        Handled first = requests.handle(request("m2", "c2", "booking.quote.create", QUOTE_DATA));
        Handled again = requests.handle(request("m2", "c2", "booking.quote.create", QUOTE_DATA));

        assertThat(again.repeat()).isTrue();
        assertThat(again.reply()).isEqualTo(first.reply());
        assertThat(catalogue.quoteCount()).isEqualTo(1);
        JsonNode data = reply(first).path("data");
        assertThat(data.path("quoteId").asString()).startsWith("qte_fake_");
        assertThat(data.path("price").path("total").path("amount").asLong()).isEqualTo(28_800);
        assertThat(data.path("quantityAvailable").asInt()).isEqualTo(2);
    }

    @Test
    void theSameMessageIdWithAnotherBodyIsRefused() {
        requests.handle(request("m3", "c3", "booking.quote.create", QUOTE_DATA));

        JsonNode reply = reply(requests.handle(request("m3", "c3", "booking.quote.create",
                QUOTE_DATA.replace("\"quantity\":1", "\"quantity\":2"))));

        assertThat(reply.path("ok").asBoolean()).isFalse();
        assertThat(reply.path("data").isNull()).isTrue();
        assertThat(reply.path("error").path("code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(reply.path("error").path("details").isArray()).isTrue();
        assertThat(catalogue.quoteCount()).isEqualTo(1);
    }

    @Test
    void aRefusalIsSavedAndRepeatedToo() {
        String unknownRoom = QUOTE_DATA.replace("b0000000-0000-4000-8000-000000000004", "nope");
        Handled first = requests.handle(request("m4", "c4", "booking.quote.create", unknownRoom));
        Handled again = requests.handle(request("m4", "c4", "booking.quote.create", unknownRoom));

        assertThat(reply(first).path("error").path("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(again.reply()).isEqualTo(first.reply());
    }

    @Test
    void aBodyThatDoesntFitAndAnUnknownOperationAreInvalidRequests() {
        JsonNode wrongType = reply(requests.handle(request("m5", "c5", "catalogue.search",
                "{\"cityId\":\"VN-HCM\",\"checkIn\":\"tomorrow\",\"checkOut\":\"2027-02-03\"}")));
        JsonNode unknown = reply(requests.handle(request("m6", "c6", "catalogue.everything", "{}")));

        assertThat(wrongType.path("error").path("code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(detail(wrongType)).isEqualTo("checkIn invalid");
        assertThat(unknown.path("error").path("code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(detail(unknown)).isEqualTo("operation unknown");
    }

    @Test
    void everyInvalidRequestNamesTheWrongField() {
        JsonNode badTier = reply(requests.handle(request("m10", "c10", "booking.quote.create",
                QUOTE_DATA.replace("PREMIUM", "GOLD"))));
        JsonNode noCity = reply(requests.handle(request("m11", "c11", "catalogue.search",
                "{\"checkIn\":\"2027-02-01\",\"checkOut\":\"2027-02-03\"}")));
        JsonNode backwards = reply(requests.handle(request("m12", "c12", "catalogue.search",
                "{\"cityId\":\"VN-HCM\",\"checkIn\":\"2027-02-03\",\"checkOut\":\"2027-02-01\"}")));

        assertThat(detail(badTier)).isEqualTo("membershipTier unknown_code");
        assertThat(detail(noCity)).isEqualTo("cityId required");
        assertThat(detail(backwards)).isEqualTo("checkOut before_check_in");
    }

    @Test
    void anUnknownRoomTypeAmenityOrProviderTypeIsRefused() {
        String search = "{\"cityId\":\"VN-HCM\",\"checkIn\":\"2027-02-01\",\"checkOut\":\"2027-02-03\",%s}";

        JsonNode room = reply(requests.handle(request("m13", "c13", "catalogue.search",
                search.formatted("\"roomTypes\":[\"PENTHOUSE\"]"))));
        JsonNode amenity = reply(requests.handle(request("m14", "c14", "catalogue.search",
                search.formatted("\"amenities\":[\"FREE_WIFI\",\"POOL\"]"))));
        JsonNode type = reply(requests.handle(request("m15", "c15", "catalogue.search",
                search.formatted("\"providerTypes\":[\"CASTLE\"]"))));

        assertThat(detail(room)).isEqualTo("roomTypes unknown_code");
        assertThat(detail(amenity)).isEqualTo("amenities unknown_code");
        assertThat(detail(type)).isEqualTo("providerTypes unknown_code");
    }

    @Test
    void aResentReadIsAnsweredAgainFromTheCurrentState() {
        String rooms = "{\"providerId\":\"a0000000-0000-4000-8000-000000000001\",\"cityId\":\"VN-HCM\","
                + "\"checkIn\":\"2027-02-01\",\"checkOut\":\"2027-02-03\"}";
        Handled first = requests.handle(request("m16", "c16", "catalogue.provider.get", rooms));
        modes.setEmptyResults(true);
        Handled again = requests.handle(request("m16", "c16", "catalogue.provider.get", rooms));

        assertThat(again.repeat()).isTrue();
        assertThat(reply(first).path("data").path("rooms")).isNotEmpty();
        assertThat(reply(again).path("data").path("rooms")).isEmpty();
        assertThat(requests.savedCount()).isZero();
    }

    @Test
    void eventFavoritedIsAnsweredOnCpEventsWithTheTwoBestProviders() {
        String favorited = FAVORITED;
        Handled handled = requests.handle(request("m7", "c7", "event.favorited", favorited));

        assertThat(handled.topic()).isEqualTo("cp.events");
        assertThat(handled.key()).isEqualTo("evt_1");
        JsonNode reply = reply(handled);
        assertThat(reply.path("operation").asString()).isEqualTo("event.notification");
        assertThat(reply.path("correlationId").asString()).isEqualTo("c7");
        JsonNode data = reply.path("data");
        assertThat(data.path("event").path("name").asString()).isEqualTo("Jazz night");
        assertThat(data.path("searchPath").asString()).isEqualTo("/search?cityId=AU-MEL");
        assertThat(data.path("providers").size()).isBetween(0, 2);
        for (JsonNode provider : data.path("providers")) {
            assertThat(provider.path("roomName").isString()).isTrue();
            assertThat(provider.path("pricePerNight").path("currency").asString()).isEqualTo("USD");
        }

        Handled again = requests.handle(request("m7", "c7", "event.favorited", favorited));
        assertThat(again.repeat()).isTrue();
        assertThat(again.reply()).isEqualTo(handled.reply());
        assertThat(again.topic()).isEqualTo("cp.events");
    }

    @Test
    void anEventInACityPpDoesntKnowIsRefusedOnCpEvents() {
        Handled handled = requests.handle(request("m8", "c8", "event.favorited", FAVORITED.replace("AU-MEL", "XX-NOPE")));

        assertThat(handled.topic()).isEqualTo("cp.events");
        JsonNode reply = reply(handled);
        assertThat(reply.path("operation").asString()).isEqualTo("event.notification");
        assertThat(reply.path("ok").asBoolean()).isFalse();
        assertThat(reply.path("error").path("code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(detail(reply)).isEqualTo("cityId unknown_city");
    }

    @Test
    void anEventWithoutItsEventOrIdIsRefusedNamingTheField() {
        JsonNode noEvent = reply(requests.handle(request("m17", "c17", "event.favorited",
                "{\"eventId\":\"evt_3\",\"cityId\":\"AU-MEL\",\"customerId\":\"u1\"}")));
        JsonNode noId = reply(requests.handle(request("m18", "c18", "event.favorited",
                FAVORITED.replace("\"eventId\":\"evt_1\",", ""))));

        assertThat(detail(noEvent)).isEqualTo("event required");
        assertThat(detail(noId)).isEqualTo("eventId required");
    }

    @Test
    void aReusedEventMessageIdIsRefusedAsAnEventNotification() {
        requests.handle(request("m19", "c19", "event.favorited", FAVORITED));

        Handled reused = requests.handle(request("m19", "c19", "event.favorited", FAVORITED.replace("AU-MEL", "VN-HCM")));

        assertThat(reused.topic()).isEqualTo("cp.events");
        JsonNode reply = reply(reused);
        assertThat(reply.path("operation").asString()).isEqualTo("event.notification");
        assertThat(detail(reply)).isEqualTo("messageId reused_with_different_body");
    }

    @Test
    void aMessageThatIsNotACpRequestCantBeAnswered() {
        assertThatThrownBy(() -> requests.handle("not json")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> requests.handle(request("m8", "c8", "catalogue.cities.list", "{}")
                .replace("\"source\":\"sea:cp\"", "\"source\":\"sea:pp\"")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static String request(String messageId, String correlationId, String operation, String data) {
        return """
                {"schemaVersion":"1.0","messageId":"%s","correlationId":"%s","operation":"%s",
                 "source":"sea:cp","target":"sea:pp","sentAt":"2027-01-10T00:00:00Z","data":%s}"""
                .formatted(messageId, correlationId, operation, data);
    }

    private static String detail(JsonNode reply) {
        JsonNode first = reply.path("error").path("details").path(0);
        return first.path("field").asString() + " " + first.path("issue").asString();
    }

    private static JsonNode reply(Handled handled) {
        return TestData.JSON.readTree(handled.reply().orElseThrow());
    }
}
