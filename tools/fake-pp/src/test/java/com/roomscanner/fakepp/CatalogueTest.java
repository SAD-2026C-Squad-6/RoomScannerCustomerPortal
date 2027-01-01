package com.roomscanner.fakepp;

import static com.roomscanner.fakepp.TestData.BEN_THANH;
import static com.roomscanner.fakepp.TestData.BONDI;
import static com.roomscanner.fakepp.TestData.BONDI_DOUBLE;
import static com.roomscanner.fakepp.TestData.HUNG_TEMPLE;
import static com.roomscanner.fakepp.TestData.HUNG_TWIN;
import static com.roomscanner.fakepp.TestData.SAIGON_LAST_DOUBLE;
import static com.roomscanner.fakepp.TestData.SAIGON_RIVER;
import static com.roomscanner.fakepp.TestData.SAIGON_TWIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.fakepp.Catalogue.Quote;
import com.roomscanner.fakepp.Catalogue.QuoteRequest;
import com.roomscanner.fakepp.Catalogue.RoomList;
import com.roomscanner.fakepp.Catalogue.SearchRequest;
import com.roomscanner.fakepp.Catalogue.SearchResult;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogueTest {

    private static final LocalDate IN = LocalDate.parse("2027-02-01");
    private static final LocalDate OUT = LocalDate.parse("2027-02-03");

    private final Fixtures fixtures = TestData.fixtures();
    private final Stock stock = new Stock();
    private final Modes modes = new Modes("normal", false, "off");
    private final Catalogue catalogue = new Catalogue(fixtures, stock, modes, TestData.CLOCK);

    @Test
    void team11sTwentyCitiesWithTheirTimeZones() {
        assertThat(catalogue.cities().cities()).hasSize(20)
                .extracting(Fixtures.City::cityId, Fixtures.City::timeZone)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("VN-HCM", "Asia/Ho_Chi_Minh"),
                        org.assertj.core.groups.Tuple.tuple("VN-VTR", "Asia/Ho_Chi_Minh"),
                        org.assertj.core.groups.Tuple.tuple("AU-SYD", "Australia/Sydney"),
                        org.assertj.core.groups.Tuple.tuple("AU-MEL", "Australia/Melbourne"),
                        org.assertj.core.groups.Tuple.tuple("AU-OOL", "Australia/Brisbane"),
                        org.assertj.core.groups.Tuple.tuple("AU-CBR", "Australia/Sydney"));
    }

    @Test
    void aSearchKeepsTheCityAndOrdersByTheBestRoomsScoreThenName() {
        // "single" scores Saigon River's twin room; Ben Thanh has no single room but keeps its Wi-Fi point.
        SearchResult result = catalogue.search(search("VN-HCM", "single bed free wifi", List.of(), List.of()));

        assertThat(result.providers()).extracting(Catalogue.ProviderSummary::providerId)
                .containsExactly(SAIGON_RIVER, BEN_THANH);
        assertThat(result.providers().getFirst().roomSummaries()).extracting(Catalogue.RoomSummary::roomId)
                .containsExactly(SAIGON_TWIN, SAIGON_LAST_DOUBLE);   // both have Wi-Fi, so both match (OR)
        assertThat(result.providers().getFirst().roomSummaries().getFirst().pricePerNight())
                .isEqualTo(new Catalogue.Money(7_000, "USD"));
        assertThat(result.nextCursor()).isNull();
    }

    @Test
    void aProviderTypeAlwaysNarrowsAlsoWhenTyped() {
        assertThat(catalogue.search(search("VN-HCM", "homestay", List.of(), List.of())).providers())
                .extracting(Catalogue.ProviderSummary::providerId).containsExactly(BEN_THANH);
        assertThat(catalogue.search(search("VN-HCM", null, List.of("RESORT"), List.of())).providers()).isEmpty();
    }

    @Test
    void roomFiltersLeaveOutRoomsThatMatchNothing() {
        SearchResult result = catalogue.search(search("VN-HCM", null, List.of(), List.of("KITCHEN")));

        assertThat(result.providers()).extracting(Catalogue.ProviderSummary::providerId).containsExactly(BEN_THANH);
    }

    @Test
    void pagesFollowTheOpaqueCursorWithoutRepeatsOrGaps() {
        SearchRequest first = new SearchRequest(null, "VN-HCM", null, null, null, null, IN, OUT, null, 1);
        SearchResult page1 = catalogue.search(first);
        SearchResult page2 = catalogue.search(new SearchRequest(null, "VN-HCM", null, null, null, null, IN, OUT,
                page1.nextCursor(), 1));

        assertThat(page1.providers()).extracting(Catalogue.ProviderSummary::providerId).containsExactly(BEN_THANH);
        assertThat(page2.providers()).extracting(Catalogue.ProviderSummary::providerId).containsExactly(SAIGON_RIVER);
        assertThat(page2.nextCursor()).isNull();
        assertThat(page1.nextCursor()).doesNotContain("1");   // opaque, not the bare offset
    }

    @Test
    void aBadStayOrCursorIsAnInvalidRequest() {
        assertCode(() -> catalogue.search(new SearchRequest(null, "VN-HCM", null, null, null, null, OUT, IN, null,
                20)), "INVALID_REQUEST");
        assertCode(() -> catalogue.search(new SearchRequest(null, "VN-HCM", null, null, null, null, IN,
                IN.plusDays(31), null, 20)), "INVALID_REQUEST");
        assertCode(() -> catalogue.search(new SearchRequest(null, null, null, null, null, null, IN, OUT, null, 20)),
                "INVALID_REQUEST");
        assertCode(() -> catalogue.search(new SearchRequest(null, "VN-HCM", null, null, null, null, IN, OUT,
                "not-a-cursor", 20)), "INVALID_REQUEST");
    }

    @Test
    void checkInIsCheckedAgainstTodayInTheCitysTimeZone() {
        // At 00:00 UTC on 10 Jan it is already 10 Jan in Sydney, so 9 Jan is in the past there.
        assertCode(() -> catalogue.search(new SearchRequest(null, "AU-SYD", null, null, null, null,
                LocalDate.parse("2027-01-09"), LocalDate.parse("2027-01-11"), null, 20)), "INVALID_REQUEST");
        assertThat(catalogue.search(new SearchRequest(null, "AU-SYD", null, null, null, null,
                LocalDate.parse("2027-01-10"), LocalDate.parse("2027-01-11"), null, 20)).providers()).isNotEmpty();
    }

    @Test
    void roomsLeftIsTheLowestNightNotTheSumOfBookings() {
        // Stock 2: one booking on night 1 and another on night 2 still leave 1 for the two nights.
        stock.hold(new Stock.Held(BONDI_DOUBLE, IN, IN.plusDays(1), 1));
        stock.hold(new Stock.Held(BONDI_DOUBLE, IN.plusDays(1), OUT, 1));

        SearchResult search = catalogue.search(search("AU-SYD", "resort", List.of(), List.of()));
        RoomList rooms = catalogue.providerRooms(rooms(BONDI, "AU-SYD"));
        Quote quote = catalogue.quote(quote(BONDI, BONDI_DOUBLE, "STANDARD", 1));

        assertThat(search.providers().getFirst().roomSummaries().getFirst().quantityAvailable()).isEqualTo(1);
        assertThat(rooms.rooms().getFirst().quantityAvailable()).isEqualTo(1);
        assertThat(quote.quantityAvailable()).isEqualTo(1);
        assertCode(() -> catalogue.quote(quote(BONDI, BONDI_DOUBLE, "STANDARD", 2)), "INSUFFICIENT_AVAILABILITY");
    }

    @Test
    void aSoldOutRoomIsNotShown() {
        stock.hold(new Stock.Held(SAIGON_LAST_DOUBLE, IN, OUT, 1));

        assertThat(catalogue.providerRooms(rooms(SAIGON_RIVER, "VN-HCM")).rooms())
                .extracting(Catalogue.RoomListing::roomId).containsExactly(SAIGON_TWIN);
    }

    @Test
    void aProvidersRoomsShowThePremiumPackage() {
        Catalogue.RoomListing room = catalogue.providerRooms(rooms(BONDI, "AU-SYD")).rooms().getFirst();

        assertThat(room.premiumDiscount().type()).isEqualTo("PERCENT");
        assertThat(room.premiumDiscount().value()).isEqualByComparingTo("10");
        assertThat(room.images()).hasSize(1);
    }

    @Test
    void anotherCityGivesNoRoomsAndAnUnknownProviderIsNotFound() {
        assertThat(catalogue.providerRooms(rooms(BONDI, "AU-MEL")).rooms()).isEmpty();
        assertCode(() -> catalogue.providerRooms(rooms("nope", "AU-SYD")), "NOT_FOUND");
    }

    @Test
    void emptyResultsModeEmptiesSearchAndRooms() {
        modes.setEmptyResults(true);

        assertThat(catalogue.search(search("VN-HCM", null, List.of(), List.of())).providers()).isEmpty();
        assertThat(catalogue.providerRooms(rooms(SAIGON_RIVER, "VN-HCM")).rooms()).isEmpty();
    }

    @Test
    void aStandardQuoteHasNoDiscount() {
        Quote quote = catalogue.quote(quote(BONDI, BONDI_DOUBLE, "STANDARD", 2));

        assertThat(quote.nights()).isEqualTo(2);
        assertThat(quote.price().subtotal()).isEqualTo(new Catalogue.Money(64_000, "USD"));   // 160.00 × 2 × 2
        assertThat(quote.price().discount()).isEqualTo(new Catalogue.Money(0, "USD"));
        assertThat(quote.price().total()).isEqualTo(new Catalogue.Money(64_000, "USD"));
        assertThat(quote.discountPolicy()).isNull();
        assertThat(quote.timeZone()).isEqualTo("Australia/Sydney");
        assertThat(quote.expiresAt()).isEqualTo(TestData.NOW.plus(Catalogue.QUOTE_LIFETIME));
        assertThat(quote.providerName()).isEqualTo("Bondi Coast Suites");
        assertThat(catalogue.savedQuote(quote.quoteId())).isPresent();
    }

    @Test
    void aPremiumQuoteTakesThePercentOrFixedPackage() {
        Quote percent = catalogue.quote(quote(BONDI, BONDI_DOUBLE, "PREMIUM", 1));
        Quote fixed = catalogue.quote(new QuoteRequest("c1", "PREMIUM", HUNG_TEMPLE, HUNG_TWIN, 1, 1, 0, IN, OUT));

        assertThat(percent.price().discount().amount()).isEqualTo(3_200);       // 10 % of 320.00
        assertThat(percent.price().total().amount()).isEqualTo(28_800);
        assertThat(percent.discountPolicy()).isEqualTo(
                new Catalogue.DiscountPolicy("c0000000-0000-4000-8000-000000000004", 1));
        assertThat(fixed.price().subtotal().amount()).isEqualTo(5_800);          // 29.00 × 2
        assertThat(fixed.price().discount().amount()).isEqualTo(500);
        assertThat(fixed.price().total().amount()).isEqualTo(5_300);
    }

    @Test
    void aQuoteChecksTheGuestsAndTheRoom() {
        assertCode(() -> catalogue.quote(new QuoteRequest("c1", "STANDARD", BONDI, BONDI_DOUBLE, 2, 1, 0, IN, OUT)),
                "INVALID_REQUEST");
        assertCode(() -> catalogue.quote(new QuoteRequest("c1", "GOLD", BONDI, BONDI_DOUBLE, 1, 1, 0, IN, OUT)),
                "INVALID_REQUEST");
        assertCode(() -> catalogue.quote(quote(BONDI, "nope", "STANDARD", 1)), "NOT_FOUND");
        assertCode(() -> catalogue.quote(new QuoteRequest("c1", "STANDARD", BONDI, BONDI_DOUBLE, 3, 3, 0, IN, OUT)),
                "INSUFFICIENT_AVAILABILITY");
    }

    private static SearchRequest search(String cityId, String keyword, List<String> providerTypes,
            List<String> amenities) {
        return new SearchRequest(null, cityId, keyword, providerTypes, List.of(), amenities, IN, OUT, null, 20);
    }

    private static SearchRequest rooms(String providerId, String cityId) {
        return new SearchRequest(providerId, cityId, null, null, null, null, IN, OUT, null, 20);
    }

    private static QuoteRequest quote(String providerId, String roomId, String tier, int quantity) {
        return new QuoteRequest("457dc4b2-c157-57ca-8516-15ec868bbb99", tier, providerId, roomId, quantity, 2, 0, IN,
                OUT);
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PartnerFailure.class, e -> assertThat(e.code()).isEqualTo(code));
    }
}
