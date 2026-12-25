package com.roomscanner.cp.shared.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Eligibility;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import com.roomscanner.cp.shared.partner.SavedBookings.SavedBooking;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StubPartnerClientTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2027, 1, 15);
    private static final LocalDate CHECK_OUT = LocalDate.of(2027, 1, 18);
    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String BONDI = "a0000000-0000-4000-8000-000000000004";

    private final StubPartnerClient partner = newStub();

    @Test
    void searchNarrowsByCityAndByAProviderTypeTypedAsAKeyword() {
        assertThat(names(query("VN-HCM", null, List.of(), 20, null)))
                .containsExactly("Ben Thanh Guesthouse", "Saigon River Boutique");
        assertThat(names(query("VN-HCM", "homestay", List.of(), 20, null)))
                .containsExactly("Ben Thanh Guesthouse");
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
    void everyAmenityCodeAppearsSomewhere() {
        assertThat(partner.cities().stream()
                .flatMap(c -> partner.search(query(c.cityId(), null, List.of(), 20, null)).providers().stream())
                .flatMap(p -> p.amenities().stream())
                .distinct())
                .containsExactlyInAnyOrder("FREE_WIFI", "KITCHEN", "WASHING_MACHINE", "PETS_ALLOWED",
                        "PRIVATE_BATHROOM", "AIR_CONDITIONING", "DISABLED_FACILITIES");
    }

    @Test
    void quoteCarriesTheNamesForTheOrderCopy() {
        Quote quote = partner.quote(quote(Tier.STANDARD, BONDI, "room-bondi-double", 1));
        assertThat(quote.providerName()).isEqualTo("Bondi Coast Suites");
        assertThat(quote.roomName()).isEqualTo("Double Bed");
        assertThat(quote.roomType()).isEqualTo("DOUBLE");
        assertThat(quote.images()).containsExactly("https://cdn.roomscanner.example/rooms/room-bondi-double.jpg");
    }

    @Test
    void aPremiumQuoteOnBondiTakesTenPercentOff() {
        Quote premium = partner.quote(quote(Tier.PREMIUM, BONDI, "room-bondi-double", 1));
        assertThat(premium.nights()).isEqualTo(3);
        assertThat(premium.price().subtotal()).isEqualTo(new Money(73_500, "AUD"));
        assertThat(premium.price().discount()).isEqualTo(new Money(7_350, "AUD"));
        assertThat(premium.price().total()).isEqualTo(new Money(66_150, "AUD"));
        assertThat(premium.expiresAt()).isEqualTo(Instant.parse("2027-01-01T00:15:00Z"));

        Quote standard = partner.quote(quote(Tier.STANDARD, BONDI, "room-bondi-double", 1));
        assertThat(standard.price().discount().amount()).isZero();
        assertThat(standard.discountPolicy()).isNull();
    }

    @Test
    void quotingMoreRoomsThanAreLeftIsRefused() {
        assertCode("INSUFFICIENT_AVAILABILITY", () -> partner.quote(
                quote(Tier.STANDARD, "a0000000-0000-4000-8000-000000000001", "room-last-one", 2)));
    }

    @Test
    void theSameOrderIsOnlyBookedOnce() {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, "room-bondi-double", 1);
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
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, "room-bondi-double", 1);
        Quote quote = partner.quote(asked);

        assertCode("AMOUNT_MISMATCH", () -> partner.book(
                booking(UUID.randomUUID(), asked, quote, new Money(1, "AUD"), quote.expiresAt())));
        assertCode("QUOTE_EXPIRED", () -> partner.book(
                booking(UUID.randomUUID(), asked, quote, quote.price().total(), quote.expiresAt().plusSeconds(1))));
    }

    @Test
    void aBookingThatDoesNotRepeatItsQuoteIsRefused() {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, "room-bondi-double", 1);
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
        SavedBooking booking = new SavedBooking("bkg_1", CUSTOMER, UUID.fromString(BONDI), status, CHECK_IN,
                "Australia/Sydney");
        return newStub(now, ref -> Optional.of(booking).filter(b -> b.bookingRef().equals(ref)))
                .reviewEligibility(asking, "bkg_1");
    }

    private static void assertNotEligible(String reason, Eligibility answer) {
        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(reason);
    }

    private static StubPartnerClient newStub() {
        return newStub("2027-01-01T00:00:00Z", bookingRef -> Optional.empty());
    }

    private static StubPartnerClient newStub(String now, SavedBookings saved) {
        // Questions only: what the stub does after a payment needs a database and is in StubBookingTest.
        return new StubPartnerClient(Clock.fixed(Instant.parse(now), ZoneOffset.UTC), null, null, saved,
                null, null, null, null);
    }

    private static BookingConfirmation bookOnceWith(StubPartnerClient stub) {
        QuoteRequest asked = quote(Tier.STANDARD, BONDI, "room-bondi-double", 1);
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

    private static SearchQuery query(String cityId, String keyword, List<String> amenities, int pageSize,
            String cursor) {
        return new SearchQuery(cityId, keyword, List.of(), List.of(), amenities, CHECK_IN, CHECK_OUT, cursor, pageSize);
    }

    private static QuoteRequest quote(Tier tier, String providerId, String roomId, int quantity) {
        return new QuoteRequest(UUID.randomUUID(), tier, providerId, roomId, quantity, 2, 0, CHECK_IN, CHECK_OUT);
    }

    /** A booking for {@code quote} that repeats what {@code asked} contains (the quote's own request, or a wrong one). */
    private static BookingRequest booking(UUID orderId, QuoteRequest asked, Quote quote, Money amount, Instant paidAt) {
        return new BookingRequest(orderId, quote.quoteId(), asked.customerId(), asked.membershipTier(), asked.roomId(),
                asked.quantity(), asked.adults(), asked.children(), asked.checkIn(), asked.checkOut(),
                new PaymentProof("pi_test", amount, paidAt));
    }
}
