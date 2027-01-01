package com.roomscanner.cp.shared.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Eligibility;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import com.roomscanner.cp.shared.partner.SavedBookings.SavedBooking;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class StubPartnerClientTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2027, 1, 15);
    private static final LocalDate CHECK_OUT = LocalDate.of(2027, 1, 18);
    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String SAIGON = "a0000000-0000-4000-8000-000000000001";
    private static final String BONDI = "a0000000-0000-4000-8000-000000000004";
    private static final String BONDI_ROOM = "b0000000-0000-4000-8000-000000000004";
    private static final String LAST_ROOM = "b0000000-0000-4000-8000-000000000099";

    private final StubPartnerClient partner = newStub();

    @Test
    void searchNarrowsByCityAndByAProviderTypeTypedAsAKeyword() {
        assertThat(names(query("VN-HCM", null, List.of(), 20, null)))
                .containsExactly("Ben Thanh Guesthouse", "Saigon River Boutique");
        assertThat(names(query("VN-HCM", "homestay", List.of(), 20, null)))
                .containsExactly("Ben Thanh Guesthouse");
    }

    @Test
    void aCityWithoutStaysIsEmptyAndNotAnError() {
        assertThat(names(query("VN-HAN", null, List.of(), 20, null))).isEmpty();
    }

    @Test
    void roomFiltersKeepAnyMatchAndPutTheBestScoreFirst() {
        // Saigon River matches "single" and "wifi" (2 points), Ben Thanh only "wifi" (1 point).
        assertThat(names(query("VN-HCM", "single bed free wifi", List.of(), 20, null)))
                .containsExactly("Saigon River Boutique", "Ben Thanh Guesthouse");
        assertThat(names(query("VN-HCM", null, List.of("KITCHEN"), 20, null)))
                .containsExactly("Ben Thanh Guesthouse");
    }

    @Test
    void searchPagesWithACursor() {
        var first = partner.search(query("VN-HCM", null, List.of(), 1, null));
        assertThat(first.providers()).extracting(ProviderSummary::name).containsExactly("Ben Thanh Guesthouse");
        var second = partner.search(query("VN-HCM", null, List.of(), 1, first.nextCursor()));
        assertThat(second.providers()).extracting(ProviderSummary::name).containsExactly("Saigon River Boutique");
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    void aCursorPastTheEndGivesAnEmptyLastPage() {
        String largest = String.valueOf(Integer.MAX_VALUE); // from + 20 would overflow to a negative cursor

        var search = partner.search(query("VN-HCM", null, List.of(), 20, largest));
        assertThat(search.providers()).isEmpty();
        assertThat(search.nextCursor()).isNull();

        var rooms = partner.providerRooms(BONDI, query("AU-SYD", null, List.of(), 20, largest));
        assertThat(rooms.rooms()).isEmpty();
        assertThat(rooms.nextCursor()).isNull();
    }

    @Test
    void aNegativeCursorIsRefusedLikeAnyOtherBadOne() {
        for (String wrong : List.of("abc", "-1")) {
            assertCode("INVALID_REQUEST", () -> partner.search(query("VN-HCM", null, List.of(), 20, wrong)));
            assertCode("INVALID_REQUEST",
                    () -> partner.providerRooms(BONDI, query("AU-SYD", null, List.of(), 20, wrong)));
        }
    }

    @Test
    void onlyTheFourAgreedAmenitiesAppear() {
        assertThat(partner.cities().stream()
                .flatMap(c -> partner.search(query(c.cityId(), null, List.of(), 20, null)).providers().stream())
                .flatMap(p -> p.amenities().stream())
                .distinct())
                .containsExactlyInAnyOrder("FREE_WIFI", "KITCHEN", "WASHING_MACHINE", "PETS_ALLOWED");
    }

    @Test
    void roomsHaveTeam11sIdsAndUsdPrices() {
        assertThat(partner.cities().stream()
                .flatMap(c -> partner.search(query(c.cityId(), null, List.of(), 20, null)).providers().stream())
                .flatMap(p -> p.roomSummaries().stream())
                .collect(Collectors.toMap(RoomSummary::roomId, RoomSummary::pricePerNight)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "b0000000-0000-4000-8000-000000000001", new Money(7_000, "USD"),
                        "b0000000-0000-4000-8000-000000000002", new Money(3_700, "USD"),
                        "b0000000-0000-4000-8000-000000000003", new Money(7_800, "USD"),
                        BONDI_ROOM, new Money(16_000, "USD"),
                        "b0000000-0000-4000-8000-000000000005", new Money(12_300, "USD"),
                        "b0000000-0000-4000-8000-000000000012", new Money(2_900, "USD"),
                        LAST_ROOM, new Money(8_200, "USD")));
    }

    @Test
    void theDiscountPackageHasTeam11sId() {
        String packageId = "c0000000-0000-4000-8000-000000000004";
        assertThat(partner.providerRooms(BONDI, query("AU-SYD", null, List.of(), 20, null)).rooms().get(0)
                .premiumDiscount().packageId()).isEqualTo(packageId);
        assertThat(partner.quote(quote(Tier.PREMIUM, BONDI, BONDI_ROOM, 1)).discountPolicy().packageId())
                .isEqualTo(packageId);
    }

    @Test
    void quoteCarriesTheNamesForTheOrderCopy() {
        Quote quote = partner.quote(quote(Tier.STANDARD, BONDI, BONDI_ROOM, 1));
        assertThat(quote.providerName()).isEqualTo("Bondi Coast Suites");
        assertThat(quote.roomName()).isEqualTo("Double Bed");
        assertThat(quote.roomType()).isEqualTo("DOUBLE");
        assertThat(quote.images()).containsExactly("https://cdn.roomscanner.example/rooms/" + BONDI_ROOM + ".jpg");
    }

    @Test
    void theRoomListIsEmptyWhenTheCityOrProviderTypeDoesNotMatch() {
        // Bondi Coast Suites is a RESORT in AU-SYD.
        assertThat(rooms(query("AU-SYD", null, List.of(), 20, null))).hasSize(1);
        assertThat(rooms(query("VN-HCM", null, List.of(), 20, null))).isEmpty();
        assertThat(rooms(query("AU-SYD", "hotel", List.of(), 20, null))).isEmpty();
        assertThat(rooms(new SearchQuery("VN-HCM", null, List.of("HOTEL"), List.of(), List.of(), CHECK_IN, CHECK_OUT,
                null, 20))).isEmpty();
    }

    @Test
    void aValidQueryInAnotherCityGivesNoRoomsEvenWhenTheProviderIsAlreadyOnTheNextDay() {
        // 13:30 UTC on 21 Dec: 20:30 on the 21st in Ho Chi Minh City, already 00:30 on the 22nd in Sydney.
        PartnerClient atMidnight =
                new StubPartnerClient(Clock.fixed(Instant.parse("2026-12-21T13:30:00Z"), ZoneOffset.UTC), null, null,
                        null, null, null, null, null);
        SearchQuery tonightInHcm = new SearchQuery("VN-HCM", null, List.of(), List.of(), List.of(),
                LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 22), null, 20);

        assertThat(atMidnight.search(tonightInHcm).providers()).isNotEmpty();
        assertThat(atMidnight.providerRooms(BONDI, tonightInHcm).rooms()).isEmpty();
    }

    @Test
    void anUnknownProviderIsStillNotFound() {
        assertCode("NOT_FOUND", () -> partner.providerRooms("nobody", query("AU-SYD", null, List.of(), 20, null)));
    }

    @Test
    void aPremiumQuoteOnBondiTakesTenPercentOff() {
        Quote premium = partner.quote(quote(Tier.PREMIUM, BONDI, BONDI_ROOM, 1));
        assertThat(premium.nights()).isEqualTo(3);
        assertThat(premium.price().subtotal()).isEqualTo(new Money(48_000, "USD"));
        assertThat(premium.price().discount()).isEqualTo(new Money(4_800, "USD"));
        assertThat(premium.price().total()).isEqualTo(new Money(43_200, "USD"));
        assertThat(premium.expiresAt()).isEqualTo(Instant.parse("2027-01-01T00:15:00Z"));

        Quote standard = partner.quote(quote(Tier.STANDARD, BONDI, BONDI_ROOM, 1));
        assertThat(standard.price().discount().amount()).isZero();
        assertThat(standard.discountPolicy()).isNull();
    }

    @Test
    void quotingMoreRoomsThanAreLeftIsRefused() {
        assertCode("INSUFFICIENT_AVAILABILITY", () -> partner.quote(
                quote(Tier.STANDARD, SAIGON, LAST_ROOM, 2)));
    }

    @Test
    void theSameOrderIsOnlyBookedOnce() {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, BONDI_ROOM, 1);
        Quote quote = partner.quote(asked);
        BookingRequest request = booking(UUID.randomUUID(), asked, quote, quote.price().total(), quote.expiresAt());

        var first = partner.book(request);
        var again = partner.book(request);

        assertThat(first.bookingStatus()).isEqualTo("PENDING_APPROVAL");
        assertThat(again).isEqualTo(first);
    }

    /** The database keeps old bookings and refuses a number that another order already has. */
    @Test
    void aRestartedStubDoesNotUseABookingNumberAgain() {
        assertThat(bookOnceWith(newStub()).bookingRef()).isNotEqualTo(bookOnceWith(newStub()).bookingRef());
    }

    @Test
    void aWrongAmountOrALatePaymentIsRefused() {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, BONDI_ROOM, 1);
        Quote quote = partner.quote(asked);

        assertCode("AMOUNT_MISMATCH", () -> partner.book(
                booking(UUID.randomUUID(), asked, quote, new Money(1, "USD"), quote.expiresAt())));
        assertCode("QUOTE_EXPIRED", () -> partner.book(
                booking(UUID.randomUUID(), asked, quote, quote.price().total(), quote.expiresAt().plusSeconds(1))));
    }

    @Test
    void aBookingThatDoesNotRepeatItsQuoteIsRefused() {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, BONDI_ROOM, 1);
        Quote quote = partner.quote(asked);
        QuoteRequest otherDates = new QuoteRequest(asked.customerId(), asked.membershipTier(), asked.providerId(),
                asked.roomId(), asked.quantity(), asked.adults(), asked.children(), CHECK_IN.plusDays(1), CHECK_OUT);
        QuoteRequest otherCustomer = new QuoteRequest(UUID.randomUUID(), asked.membershipTier(), asked.providerId(),
                asked.roomId(), asked.quantity(), asked.adults(), asked.children(), CHECK_IN, CHECK_OUT);
        QuoteRequest moreRooms = new QuoteRequest(asked.customerId(), asked.membershipTier(), asked.providerId(),
                asked.roomId(), 2, asked.adults(), asked.children(), CHECK_IN, CHECK_OUT);

        for (QuoteRequest wrong : List.of(otherDates, otherCustomer, moreRooms)) {
            assertCode("INVALID_REQUEST", () -> partner.book(
                    booking(UUID.randomUUID(), wrong, quote, quote.price().total(), quote.expiresAt())));
        }
    }

    // "May this customer review this booking?" (contract 6c). The stay starts on 15 Jan at the hotel in Sydney.

    @Test
    void aStartedStayMayBeReviewed() {
        assertThat(reviewCheck("CONFIRMED", "2027-01-20T09:00:00Z", CUSTOMER)).isEqualTo(new Eligibility("bkg_1",
                CUSTOMER, UUID.fromString(BONDI), true, CHECK_IN, "Australia/Sydney", null,
                Instant.parse("2027-01-20T09:00:00Z")));
    }

    /** Midnight in Sydney (UTC+11) is 13:00 UTC on the day before. */
    @Test
    void theHotelsMidnightOpensTheReview() {
        assertThat(reviewCheck("CONFIRMED", "2027-01-14T12:59:59Z", CUSTOMER).reason()).isEqualTo("STAY_NOT_STARTED");
        assertThat(reviewCheck("CONFIRMED", "2027-01-14T13:00:00Z", CUSTOMER).eligible()).isTrue();
    }

    /** Midnight falls between the check and the answer: both must still be about one moment (Minh's #154 recheck). */
    @Test
    void theReasonAndTheTimeOfTheCheckAreOfTheSameMoment() {
        Instant midnight = Instant.parse("2027-01-14T13:00:00Z");
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(midnight.minusNanos(1), midnight);

        Eligibility answer = reviewCheck("CONFIRMED", clock, CUSTOMER);

        assertNotEligible("STAY_NOT_STARTED", answer);
        assertThat(answer.checkedAt()).isEqualTo(midnight.minusNanos(1));
    }

    @Test
    void aBookingThatMayNotBeReviewedSaysWhy() {
        String afterCheckIn = "2027-01-20T09:00:00Z";
        String beforeCheckIn = "2027-01-02T09:00:00Z";

        assertNotEligible("NOT_OWNER", reviewCheck("CANCELLED", beforeCheckIn, UUID.randomUUID()));
        assertNotEligible("BOOKING_CANCELLED", reviewCheck("CANCELLED", beforeCheckIn, CUSTOMER));
        assertNotEligible("NOT_CONFIRMED", reviewCheck("PENDING_APPROVAL", beforeCheckIn, CUSTOMER));
        assertNotEligible("NOT_CONFIRMED", reviewCheck("PENDING_APPROVAL", afterCheckIn, CUSTOMER));
        assertNotEligible("STAY_NOT_STARTED", reviewCheck("CONFIRMED", beforeCheckIn, CUSTOMER));
    }

    @Test
    void aBookingNobodyMadeCannotBeReviewed() {
        assertCode("NOT_FOUND", () -> newStub().reviewEligibility(CUSTOMER, "bkg_1"));
    }

    private static Eligibility reviewCheck(String status, String now, UUID asking) {
        return reviewCheck(status, Clock.fixed(Instant.parse(now), ZoneOffset.UTC), asking);
    }

    private static Eligibility reviewCheck(String status, Clock clock, UUID asking) {
        SavedBooking booking = new SavedBooking("bkg_1", CUSTOMER, UUID.fromString(BONDI), status, CHECK_IN,
                "Australia/Sydney");
        return newStub(clock, ref -> Optional.of(booking).filter(b -> b.bookingRef().equals(ref)))
                .reviewEligibility(asking, "bkg_1");
    }

    private static void assertNotEligible(String reason, Eligibility answer) {
        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(reason);
    }

    private static StubPartnerClient newStub() {
        return newStub(Clock.fixed(Instant.parse("2027-01-01T00:00:00Z"), ZoneOffset.UTC), bookingRef -> Optional.empty());
    }

    private static StubPartnerClient newStub(Clock clock, SavedBookings saved) {
        // Questions only: what the stub does after a payment needs a database and is in StubBookingTest.
        return new StubPartnerClient(clock, null, null, saved, null, null, null, null);
    }

    private static BookingConfirmation bookOnceWith(StubPartnerClient stub) {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, BONDI_ROOM, 1);
        Quote quote = stub.quote(asked);
        return stub.book(booking(UUID.randomUUID(), asked, quote, quote.price().total(), quote.expiresAt()));
    }

    private static void assertCode(String code, Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo(code));
    }

    private List<String> names(SearchQuery query) {
        return partner.search(query).providers().stream().map(ProviderSummary::name).toList();
    }

    private List<PartnerClient.Room> rooms(SearchQuery query) {
        return partner.providerRooms(BONDI, query).rooms();
    }

    private static SearchQuery query(String cityId, String keyword, List<String> amenities, int pageSize,
            String cursor) {
        return new SearchQuery(cityId, keyword, List.of(), List.of(), amenities, CHECK_IN, CHECK_OUT, cursor, pageSize);
    }

    private static QuoteRequest quote(Tier tier, String providerId, String roomId, int quantity) {
        return new QuoteRequest(UUID.randomUUID(), tier, providerId, roomId, quantity, 2, 0, CHECK_IN, CHECK_OUT);
    }

    /** A booking for {@code quote} that repeats what {@code asked} contains (the quote's own request, or a wrong one). */
    private static BookingRequest booking(UUID orderId, QuoteRequest asked, Quote quote, Money amount, Instant paidAt) {
        return new BookingRequest(orderId, quote.quoteId(), asked.customerId(), asked.membershipTier(), "Lan Tran",
                asked.providerId(), asked.roomId(), asked.quantity(), asked.adults(), asked.children(),
                asked.checkIn(), asked.checkOut(),
                new PaymentProof("pi_test", amount, paidAt));
    }
}
