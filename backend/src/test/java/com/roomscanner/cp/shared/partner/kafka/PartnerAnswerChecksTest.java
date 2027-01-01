package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Room;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

/** An answer that breaks the contract is refused as a whole, before a customer sees a wrong price or half a room. */
class PartnerAnswerChecksTest {

    private static final String SEARCH = """
            {"providers":[{"providerId":"p1","name":"Saigon Garden","logoUrl":null,"type":"HOTEL","overallRating":4.5,
              "amenities":["FREE_WIFI"],"roomTypes":["DOUBLE"],"roomSummaries":[{"roomId":"r1","roomType":"DOUBLE",
              "quantityAvailable":3,"pricePerNight":{"amount":7000,"currency":"USD"}}]}],"nextCursor":null}""";
    private static final String ROOMS = """
            {"rooms":[{"roomId":"r1","branchId":"b1","name":"Deluxe Twin","quantityAvailable":3,
              "pricePerNight":{"amount":7000,"currency":"USD"},"images":[],"amenities":["KITCHEN"],
              "premiumDiscount":{"packageId":"d1","name":"Spring","type":"FIXED","value":500,"currency":"USD",
              "effectiveUntil":null}}],"nextCursor":null}""";
    private static final String QUOTE = """
            {"quoteId":"q1","roomId":"r1","providerId":"p1","providerName":"Saigon Garden","roomName":"Twin",
             "roomType":"SINGLE_TWIN","images":[],"timeZone":"Asia/Ho_Chi_Minh","nights":2,"quantityAvailable":3,
             "price":{"subtotal":{"amount":14000,"currency":"USD"},"discount":{"amount":0,"currency":"USD"},
             "total":{"amount":14000,"currency":"USD"}},"discountPolicy":null,"expiresAt":"2027-03-05T04:05:00Z"}""";
    private static final String CITIES = """
            {"cities":[{"cityId":"VN-HCM","name":"Ho Chi Minh City","countryCode":"VN","timeZone":"Asia/Ho_Chi_Minh"}]}""";

    private static final String BOOKING = """
            {"bookingRef":"bkg_1","cpOrderId":"457dc4b2-c157-57ca-8516-15ec868bbb99","bookingStatus":"PENDING_APPROVAL",
             "paymentRef":"pi_1","version":1,"inventory":{"reserved":1}}""";
    private static final String CANCELLATION = """
            {"bookingRef":"bkg_1","bookingStatus":"CANCELLED","cancelledBy":"CUSTOMER",
             "cancelledAt":"2027-03-20T02:10:00Z","originalPaymentRef":"pi_1","version":3,
             "returnPayout":{"payoutRef":null,"status":"PENDING","amount":{"amount":12600,"currency":"USD"},
                             "failureReason":null}}""";

    private static final SearchQuery QUERY = new SearchQuery("VN-HCM", null, List.of(), List.of(), List.of(),
            LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20);

    private final JsonMapper json = JsonMapper.builder().build();
    private final PartnerCalls calls = mock(PartnerCalls.class);
    private final KafkaPartnerClient partner = client();

    private KafkaPartnerClient client() {
        var beans = new StaticListableBeanFactory();
        beans.addBean("calls", calls);
        beans.addBean("bookings", mock(BookingMessages.class));
        return new KafkaPartnerClient(beans.getBeanProvider(PartnerCalls.class),
                beans.getBeanProvider(BookingMessages.class), json);
    }

    @Test
    void goodAnswersPassWithTheirAmountsUnchanged() {
        answer(SEARCH);
        assertThat(partner.search(QUERY).providers().getFirst().roomSummaries().getFirst().pricePerNight())
                .isEqualTo(new Money(7000, "USD"));
        answer(ROOMS);
        assertThat(partner.providerRooms("p1", QUERY).rooms().getFirst().premiumDiscount().value())
                .isEqualByComparingTo("500");
        answer(QUOTE);
        assertThat(quote().price().total()).isEqualTo(new Money(14_000, "USD"));
        answer(CITIES);
        assertThat(partner.cities()).hasSize(1);
    }

    /** The contract says "number": 12.5 percent is a good answer and must not become 12. */
    @Test
    void aDiscountPercentageMayHaveDecimals() {
        answer(broken(ROOMS, "\"type\":\"FIXED\",\"value\":500,\"currency\":\"USD\"",
                "\"type\":\"PERCENT\",\"value\":12.5,\"currency\":null"));

        assertThat(partner.providerRooms("p1", QUERY).rooms().getFirst().premiumDiscount().value())
                .isEqualByComparingTo("12.5");
    }

    @Test
    void emptyListsAreGoodAnswersToo() {
        answer("{\"providers\":[],\"nextCursor\":null}");
        assertThat(partner.search(QUERY).providers()).isEmpty();
        answer("{\"rooms\":[]}");
        assertThat(partner.providerRooms("p1", QUERY).rooms()).isEmpty();
    }

    /** PP sends both as null when it doesn't know a room's price. The other rooms of the answer still count. */
    @ParameterizedTest
    @ValueSource(strings = {
            "\"quantityAvailable\":null,\"pricePerNight\":null",
            "\"quantityAvailable\":3,\"pricePerNight\":null",
            "\"quantityAvailable\":null,\"pricePerNight\":{\"amount\":7000,\"currency\":\"USD\"}"})
    void aRoomWithoutAPriceOrANumberIsLeftOut(String unknown) {
        String summary = "{\"roomId\":\"r0\",\"roomType\":\"SUITE\"," + unknown + "},";
        answer(broken(SEARCH, "\"roomSummaries\":[", "\"roomSummaries\":[" + summary));
        assertThat(partner.search(QUERY).providers().getFirst().roomSummaries())
                .extracting(RoomSummary::roomId).containsExactly("r1");

        String room = "{\"roomId\":\"r0\",\"branchId\":\"b1\",\"name\":\"Suite\",\"images\":[],\"amenities\":[],"
                + unknown + "},";
        answer(broken(ROOMS, "\"rooms\":[", "\"rooms\":[" + room));
        assertThat(partner.providerRooms("p1", QUERY).rooms()).extracting(Room::roomId).containsExactly("r1");
    }

    /** Nobody can book there, and its card would have no price. The next page is still PP's. */
    @Test
    void aHotelWithoutAnyPriceIsLeftOutOfTheSearch() {
        String hotel = """
                {"providerId":"p0","name":"No Price Inn","type":"HOTEL","amenities":[],"roomTypes":["SUITE"],"roomSummaries":
                 [{"roomId":"r0","roomType":"SUITE","quantityAvailable":null,"pricePerNight":null}]},""";
        answer(broken(broken(SEARCH, "\"providers\":[", "\"providers\":[" + hotel),
                "\"nextCursor\":null", "\"nextCursor\":\"page2\""));

        SearchResult result = partner.search(QUERY);

        assertThat(result.providers()).extracting(ProviderSummary::providerId).containsExactly("p1");
        assertThat(result.nextCursor()).isEqualTo("page2");
    }

    /** The names are still open with Team 11: the order refuses a quote without them, not this check. */
    @Test
    void aQuoteWithoutTheOpenFieldsIsPassedOnToTheOrder() {
        answer(QUOTE.replace("\"providerName\":\"Saigon Garden\",\"roomName\":\"Twin\",", ""));

        assertThat(quote().roomName()).isNull();
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "currency":"USD"           | "currency":"VND"
            "currency":"USD"           | "currency":null
            "amount":7000              | "amount":-7000
            "amount":7000              | "amount":70.5
            "amount":7000              | "amount":"7000"
            "amount":7000,             |
            ,"pricePerNight":{"amount":7000,"currency":"USD"} |
            "providerId":"p1",         |
            "providerId":"p1"          | "providerId":" "
            "name":"Saigon Garden"     | "name":null
            "type":"HOTEL",            |
            "amenities":["FREE_WIFI"], |
            "roomTypes":["DOUBLE"]     | "roomTypes":[null]
            "roomId":"r1",             |
            "quantityAvailable":3,     |
            "quantityAvailable":3      | "quantityAvailable":-1
            "overallRating":4.5        | "overallRating":"4.5"
            "nextCursor":null          | "nextCursor":5
            """)
    void aBrokenSearchAnswerIsRefused(String good, String bad) {
        answer(broken(SEARCH, good, bad));

        assertUnavailable(() -> partner.search(QUERY));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            {"amount":7000,"currency":"USD"} | {"amount":7000,"currency":"AUD"}
            "roomId":"r1",             |
            "name":"Deluxe Twin",      |
            "quantityAvailable":3,     |
            "images":[],               |
            "amenities":["KITCHEN"]    | "amenities":"KITCHEN"
            "packageId":"d1",          |
            "type":"FIXED"             | "type":"GIFT"
            "value":500                | "value":-500
            "value":500                | "value":70.5
            "type":"FIXED","value":500 | "type":"PERCENT","value":101
            "type":"FIXED","value":500 | "type":"PERCENT","value":-1
            "type":"FIXED","value":500 | "type":"PERCENT","value":"10"
            "value":500,"currency":"USD" | "value":500,"currency":"VND"
            "effectiveUntil":null      | "effectiveUntil":"soon"
            """)
    void aBrokenRoomListIsRefused(String good, String bad) {
        answer(broken(ROOMS, good, bad));

        assertUnavailable(() -> partner.providerRooms("p1", QUERY));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "total":{"amount":14000,"currency":"USD"}   | "total":{"amount":14000,"currency":"AUD"}
            "discount":{"amount":0,"currency":"USD"},   |
            "discount":{"amount":0,"currency":"USD"}    | "discount":{"amount":-1,"currency":"USD"}
            "quoteId":"q1",            |
            "roomId":"r1",             |
            "providerId":"p1",         |
            "timeZone":"Asia/Ho_Chi_Minh", |
            "nights":2                 | "nights":2.5
            "roomName":"Twin"          | "roomName":"Tw\\u0000in"
            "quantityAvailable":3,     |
            "discountPolicy":null      | "discountPolicy":{"packageId":"d1"}
            "expiresAt":"2027-03-05T04:05:00Z" | "expiresAt":null
            "expiresAt":"2027-03-05T04:05:00Z" | "expiresAt":"tomorrow"
            """)
    void aBrokenQuoteIsRefused(String good, String bad) {
        answer(broken(QUOTE, good, bad));

        assertUnavailable(this::quote);
    }

    @Test
    void aCityWithoutItsTimeZoneIsRefused() {
        answer(broken(CITIES, ",\"timeZone\":\"Asia/Ho_Chi_Minh\"", null));

        assertUnavailable(partner::cities);
    }

    @Test
    void aGoodBookingAnswerPasses() {
        assertThatCode(() -> AnswerCheck.booking(json.readTree(BOOKING))).doesNotThrowAnyException();
    }

    /** Which version and how many rooms are right is the order's check; here it is only their form. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "version":1                | "version":1.9
            "version":1                | "version":1.0
            "version":1                | "version":"1"
            "version":1                | "version":-1
            "version":1                | "version":18446744073709551617
            "version":1                | "version":null
            "version":1,               |
            "reserved":1               | "reserved":1.9
            "reserved":1               | "reserved":"1"
            "reserved":1               | "reserved":true
            "reserved":1               |
            {"reserved":1}             | null
            {"reserved":1}             | 1
            "bookingRef":"bkg_1"       | "bookingRef":17
            "bookingRef":"bkg_1",      |
            "bookingRef":"bkg_1"       | "bookingRef":"bkg_\\u0000"
            "paymentRef":"pi_1"        | "paymentRef":" "
            "bookingStatus":"PENDING_APPROVAL" | "bookingStatus":null
            """)
    void aBrokenBookingAnswerIsRefused(String good, String bad) {
        assertThatThrownBy(() -> AnswerCheck.booking(json.readTree(broken(BOOKING, good, bad))))
                .isInstanceOf(BadPartnerMessageException.class);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "version":3         | "version":4
            "payoutRef":null    | "payoutRef":"tr_1"
            "status":"PENDING"  | "status":"FAILED"
            """)
    void aGoodCancelAnswerIsFine(String good, String other) {
        AnswerCheck.cancellation(json.readTree(broken(CANCELLATION, good, other)));
    }

    /**
     * Null says "nothing to tell". Left out says nothing, and once this answer counts, the complete one is too late
     * (Minh, #152 review).
     */
    @ParameterizedTest(name = "without {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "payoutRef":null,      | payoutRef
            ,"failureReason":null  | failureReason
            """)
    void aCancelAnswerThatLeavesOutAFieldOfThePayoutIsRefused(String field, String name) {
        String withoutIt = CANCELLATION.replaceAll("\\s*\n\\s*", "").replace(field, "");
        assertThatThrownBy(() -> AnswerCheck.cancellation(json.readTree(withoutIt)))
                .isInstanceOf(BadPartnerMessageException.class).hasMessageContaining("returnPayout." + name);
    }

    /** Its number may be null until the transfer exists, but the payout itself is always there (7d). */
    @ParameterizedTest
    @ValueSource(strings = {"", ",\"returnPayout\":null", ",\"returnPayout\":\"PENDING\""})
    void aCancelAnswerWithoutThePayoutIsRefused(String returnPayout) {
        String withoutIt = CANCELLATION.substring(0, CANCELLATION.indexOf(",", CANCELLATION.indexOf("\"version\"")));
        assertThatThrownBy(() -> AnswerCheck.cancellation(json.readTree(withoutIt + returnPayout + "}")))
                .isInstanceOf(BadPartnerMessageException.class).hasMessageContaining("returnPayout");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "version":3                 | "version":3.9
            "version":3                 | "version":"3"
            "version":3,                |
            "bookingRef":"bkg_1"        | "bookingRef":17
            "bookingStatus":"CANCELLED" | "bookingStatus":null
            "cancelledBy":"CUSTOMER",   |
            "2027-03-20T02:10:00Z"      | 1805508600
            "originalPaymentRef":"pi_1" | "originalPaymentRef":" "
            "status":"PENDING"          | "status":1
            "payoutRef":null            | "payoutRef":7
            "payoutRef":null            | "payoutRef":"tr_\\u0000"
            "failureReason":null        | "failureReason":{}
            "amount":12600              | "amount":12600.9
            "amount":12600              | "amount":"12600"
            "currency":"USD"            | "currency":"VND"
            {"amount":12600,"currency":"USD"} | 12600
            """)
    void aBrokenCancelAnswerIsRefused(String good, String bad) {
        assertThatThrownBy(() -> AnswerCheck.cancellation(json.readTree(broken(CANCELLATION, good, bad))))
                .isInstanceOf(BadPartnerMessageException.class);
    }

    private Quote quote() {
        return partner.quote(new QuoteRequest(UUID.randomUUID(), Tier.STANDARD, "p1", "r1", 1, 2, 0,
                LocalDate.of(2027, 4, 12), LocalDate.of(2027, 4, 14)));
    }

    private void answer(String data) {
        given(calls.ask(any(), any(), any(), any())).willReturn(json.readTree(data));
    }

    /** The good answer with one part changed. {@code bad} is null when the part is left out. */
    private static String broken(String answer, String good, String bad) {
        assertThat(answer).contains(good);
        return answer.replace(good, bad == null ? "" : bad);
    }

    private static void assertUnavailable(ThrowingCallable question) {
        assertThatThrownBy(question).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
            assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE");
        });
    }
}
