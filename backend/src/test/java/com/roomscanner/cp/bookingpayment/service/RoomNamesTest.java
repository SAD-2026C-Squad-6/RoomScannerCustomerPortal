package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.Price;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.Room;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

/** The names Team 11's quote may not have, looked up in its search and room list. */
class RoomNamesTest {

    private static final LocalDate IN = LocalDate.of(2027, 1, 15);
    private static final LocalDate OUT = LocalDate.of(2027, 1, 17);
    private static final Money PRICE = new Money(7_000, "USD");

    private final PartnerClient partner = mock(PartnerClient.class);
    private final SearchApi search = mock(SearchApi.class);
    private final Clock clock = mock(Clock.class);
    private final RoomNames names = new RoomNames(partner, search, clock);
    private Instant now = Instant.parse("2027-01-01T00:00:00Z");

    @BeforeEach
    void vietnamHasTwoCities() {
        given(clock.instant()).willAnswer(call -> now);
        given(search.citiesIn(ZoneId.of("Asia/Ho_Chi_Minh"))).willReturn(List.of("VN-HCM", "VN-VTR"));
        given(partner.search(any())).willReturn(new SearchResult(List.of(), null));
        given(partner.providerRooms(any(), any())).willReturn(new RoomList(List.of(), null));
    }

    @Test
    void aQuoteWithItsNamesAsksNothing() {
        Quote quote = quote("Saigon Garden", "Deluxe Twin", "SINGLE_TWIN", List.of());
        assertThat(names.complete(quote, null, IN, OUT)).isSameAs(quote);
        verifyNoInteractions(partner, search);
    }

    @Test
    void theSearchAndTheRoomListHaveThem() {
        given(partner.search(query("VN-HCM", null))).willReturn(new SearchResult(
                List.of(provider("other", "Other Hotel", "r9"), provider("p1", "Saigon Garden", "r9", "r1")), null));
        given(partner.providerRooms("p1", query("VN-HCM", null))).willReturn(new RoomList(
                List.of(room("r9", "Bunk"), room("r1", "Deluxe Twin")), null));

        Quote found = names.complete(quote(null, null, null, null), null, IN, OUT);

        assertThat(found).isEqualTo(quote("Saigon Garden", "Deluxe Twin", "TYPE-r1", List.of("https://x/r1.jpg")));
        verify(partner, times(1)).search(any());
    }

    /** Both Vietnamese cities have the same time zone, and the quote doesn't say which one it is. */
    @Test
    void theNextCityIsAskedWhenTheFirstDoesNotHaveTheProvider() {
        given(partner.search(query("VN-VTR", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Hung Temple", "r1")), null));
        given(partner.providerRooms("p1", query("VN-VTR", null)))
                .willReturn(new RoomList(List.of(room("r1", "Double")), null));

        assertThat(names.complete(quote(null, null, null, null), null, IN, OUT).providerName())
                .isEqualTo("Hung Temple");
    }

    /** The room page knows the city, so the other cities of the time zone don't cost the customer any time. */
    @Test
    void theCityTheCustomerSearchedInIsAskedFirst() {
        given(partner.search(query("VN-VTR", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Hung Temple", "r1")), null));
        given(partner.providerRooms("p1", query("VN-VTR", null)))
                .willReturn(new RoomList(List.of(room("r1", "Double")), null));

        assertThat(names.complete(quote(null, null, null, null), "VN-VTR", IN, OUT))
                .isEqualTo(quote("Hung Temple", "Double", "TYPE-r1", List.of("https://x/r1.jpg")));
        verify(partner, times(1)).search(any());
    }

    /** The link can be old or changed by hand. The room is still found, and no city is asked twice. */
    @Test
    void theOtherCitiesAreAskedWhenTheRoomIsNotInThatCity() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r1")), null));
        given(partner.providerRooms("p1", query("VN-HCM", null)))
                .willReturn(new RoomList(List.of(room("r1", "Twin")), null));

        assertThat(names.complete(quote(null, null, null, null), "VN-VTR", IN, OUT).providerName())
                .isEqualTo("Saigon Garden");
        verify(partner, times(1)).search(query("VN-VTR", null));
        verify(partner, times(2)).search(any());
    }

    /** Only a city in the time zone of the quote can have the room. Anything else from the browser isn't sent to PP. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "AU-SYD", "vn-vtr", "nowhere"})
    void aCityThatDoesNotFitTheQuoteIsNotAsked(String cityId) {
        names.complete(quote(null, null, null, null), cityId, IN, OUT);

        InOrder asked = inOrder(partner);
        asked.verify(partner).search(query("VN-HCM", null));
        asked.verify(partner).search(query("VN-VTR", null));
        verify(partner, times(2)).search(any());
    }

    /** A provider can have a branch in each city. Only the city that has this room counts. */
    @Test
    void theOtherBranchOfTheSameProviderIsNotMistakenForThisOne() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r9")), null));
        given(partner.search(query("VN-VTR", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r1")), null));
        given(partner.providerRooms("p1", query("VN-VTR", null)))
                .willReturn(new RoomList(List.of(room("r1", "Sea View Double")), null));

        assertThat(names.complete(quote(null, null, null, null), null, IN, OUT))
                .isEqualTo(quote("Saigon Garden", "Sea View Double", "TYPE-r1", List.of("https://x/r1.jpg")));
        verify(partner, never()).providerRooms("p1", query("VN-HCM", null));
    }

    /** Each call may take up to 5 s, and there can be many. The customer must not wait for all of them. */
    @Test
    void aSlowLookUpIsStoppedAsATimeout() {
        given(partner.search(any())).willAnswer(call -> {
            now = now.plusSeconds(3);
            return new SearchResult(List.of(), "after " + now);
        });
        assertThatThrownBy(() -> names.complete(quote(null, null, null, null), null, IN, OUT))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
                    assertThat(e.code()).isEqualTo("PARTNER_TIMEOUT");
                });
        verify(partner, times(2)).search(any());
    }

    @Test
    void theNextPageIsReadToo() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("other", "Other", "r9")), "page2"));
        given(partner.search(query("VN-HCM", "page2")))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r1")), null));
        given(partner.providerRooms("p1", query("VN-HCM", null)))
                .willReturn(new RoomList(List.of(room("r1", "Twin")), null));

        assertThat(names.complete(quote(null, null, null, null), null, IN, OUT).providerName())
                .isEqualTo("Saigon Garden");
    }

    /** Team 11 limits the size of a page, not the number of providers in a city (Minh's review of #176). */
    @Test
    void aRoomOnALaterPageIsFound() {
        given(partner.search(any())).willAnswer(call -> {
            now = now.plusMillis(100);
            String cursor = call.<SearchQuery>getArgument(0).cursor();
            int page = cursor == null ? 1 : Integer.parseInt(cursor);
            return new SearchResult(List.of(page == 6 ? provider("p1", "Saigon Garden", "r1")
                    : provider("other" + page, "Other", "r9")), String.valueOf(page + 1));
        });
        given(partner.providerRooms("p1", query("VN-HCM", null)))
                .willReturn(new RoomList(List.of(room("r1", "Twin")), null));

        assertThat(names.complete(quote(null, null, null, null), null, IN, OUT).providerName())
                .isEqualTo("Saigon Garden");
        verify(partner, times(6)).search(any());
    }

    /** The same pages would come again and again. The other city is still asked. */
    @Test
    void aCursorThatComesBackEndsTheSearchInThatCity() {
        for (String city : List.of("VN-HCM", "VN-VTR")) {
            given(partner.search(query(city, null))).willReturn(new SearchResult(List.of(), "a"));
            given(partner.search(query(city, "a"))).willReturn(new SearchResult(List.of(), "b"));
            given(partner.search(query(city, "b"))).willReturn(new SearchResult(List.of(), "a"));
        }
        Quote quote = quote(null, null, null, null);
        assertThat(names.complete(quote, null, IN, OUT)).isEqualTo(quote);
        verify(partner, times(6)).search(any()); // three pages in each of the two cities
    }

    /** What the quote says about its own room counts more than the lists. */
    @Test
    void onlyTheMissingPartsAreFilledIn() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "From the search", "r1")), null));
        given(partner.providerRooms("p1", query("VN-HCM", null)))
                .willReturn(new RoomList(List.of(room("r1", "From the list")), null));

        assertThat(names.complete(quote("From the quote", " ", "DOUBLE", null), null, IN, OUT))
                .isEqualTo(quote("From the quote", "From the list", "DOUBLE", List.of("https://x/r1.jpg")));
    }

    /** The room list is one more wait for the customer, and here it has nothing we need (Minh's review of #176). */
    @Test
    void theRoomListIsNotAskedWhenTheQuoteHasTheRoom() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r1")), null));
        given(partner.providerRooms(any(), any())).willThrow(
                new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT", "Too slow."));

        assertThat(names.complete(quote(null, "Deluxe Twin", null, List.of()), null, IN, OUT))
                .isEqualTo(quote("Saigon Garden", "Deluxe Twin", "TYPE-r1", List.of()));
        verify(partner, never()).providerRooms(any(), any());
    }

    @Test
    void theRoomListIsAskedForTheImagesAlone() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r1")), null));
        given(partner.providerRooms("p1", query("VN-HCM", null)))
                .willReturn(new RoomList(List.of(room("r1", "From the list")), null));

        assertThat(names.complete(quote("Saigon Garden", "Deluxe Twin", "DOUBLE", null), null, IN, OUT))
                .isEqualTo(quote("Saigon Garden", "Deluxe Twin", "DOUBLE", List.of("https://x/r1.jpg")));
    }

    @Test
    void aRoomThatIsInNeitherListStaysWithoutNames() {
        given(partner.search(query("VN-HCM", null)))
                .willReturn(new SearchResult(List.of(provider("p1", "Saigon Garden", "r9")), null));
        given(partner.providerRooms("p1", query("VN-HCM", null)))
                .willReturn(new RoomList(List.of(room("r9", "Bunk")), null));

        Quote found = names.complete(quote(null, null, null, null), null, IN, OUT);
        assertThat(found.roomName()).isNull();
        assertThat(found.roomType()).isNull();
        assertThat(found.images()).isNull();
    }

    /** The customer can simply try again, so that is what they should read. */
    @Test
    void aPartnerThatIsTooSlowIsATimeout() {
        given(partner.search(any())).willThrow(
                new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT", "Too slow."));
        assertThatThrownBy(() -> names.complete(quote(null, null, null, null), null, IN, OUT))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("PARTNER_TIMEOUT"));
    }

    /** Our extra question was refused. That says nothing about the customer's own request, so it isn't passed on. */
    @Test
    void anyOtherProblemLeavesTheQuoteAsItIs() {
        Quote quote = quote(null, null, null, null);
        given(partner.search(any())).willThrow(
                new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "No."), new IllegalStateException("broken"));
        assertThat(names.complete(quote, null, IN, OUT)).isEqualTo(quote);
        assertThat(names.complete(quote, null, IN, OUT)).isEqualTo(quote);
        verify(partner, never()).providerRooms(any(), eq(query("VN-HCM", null)));
    }

    private static SearchQuery query(String city, String cursor) {
        return new SearchQuery(city, null, List.of(), List.of(), List.of(), IN, OUT, cursor, 50);
    }

    private static ProviderSummary provider(String id, String name, String... rooms) {
        return new ProviderSummary(id, name, null, "HOTEL", null, List.of(), List.of(), List.of(rooms).stream()
                .map(room -> new RoomSummary(room, "TYPE-" + room, 3, PRICE)).toList());
    }

    private static Room room(String id, String name) {
        return new Room(id, "b1", name, 3, PRICE, List.of("https://x/" + id + ".jpg"), List.of(), null);
    }

    private static Quote quote(String providerName, String roomName, String roomType, List<String> images) {
        return new Quote("q1", "r1", "p1", providerName, roomName, roomType, images, "Asia/Ho_Chi_Minh", 2, 3,
                new Price(PRICE, new Money(0, "USD"), PRICE), null, Instant.EPOCH);
    }
}
