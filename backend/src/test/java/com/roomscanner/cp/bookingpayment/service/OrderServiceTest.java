package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.OrderResponse;
import com.roomscanner.cp.bookingpayment.repository.BookingOrder;
import com.roomscanner.cp.bookingpayment.repository.BookingOrderRepository;
import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.DiscountPolicy;
import com.roomscanner.cp.shared.partner.PartnerClient.Price;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Room;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** POST /orders rules without a database: docs/backend/79-orders-and-bookings.md §4. */
class OrderServiceTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String PROVIDER = "a0000000-0000-4000-8000-000000000004";
    private static final String ROOM = "room-bondi-double";
    private static final LocalDate CHECK_IN = LocalDate.of(2027, 1, 15);
    private static final LocalDate CHECK_OUT = LocalDate.of(2027, 1, 17);
    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant EXPIRES = NOW.plus(Duration.ofMinutes(15));
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final DiscountPolicy PACKAGE = new DiscountPolicy("pkg_seed_p4_10", 1);

    private final PartnerClient partner = mock(PartnerClient.class);
    private final PremiumApi premium = mock(PremiumApi.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<PremiumApi> premiumProvider = mock(ObjectProvider.class);
    private final BookingOrderRepository orders = mock(BookingOrderRepository.class);
    private final ObjectMapper json = JsonMapper.builder().build();
    private final SearchApi search = mock(SearchApi.class);
    private final OrderService service = new OrderService(partner, premiumProvider, orders,
            new RoomNames(partner, search, CLOCK), json, CLOCK);

    @BeforeEach
    void setUp() {
        given(premiumProvider.getIfAvailable()).willReturn(premium);
        given(premium.tierOf(CUSTOMER)).willReturn(MembershipTier.STANDARD);
        given(orders.currencyExists(any())).willReturn(true);
        given(orders.save(any())).willAnswer(call -> call.getArgument(0));
    }

    @Test
    void savesADraftFromTheQuote() {
        given(partner.quote(any())).willReturn(standardQuote());

        OrderResponse response = service.create(CUSTOMER, request(1, 2, 0));

        BookingOrder saved = savedOrder();
        assertThat(saved.getCustomerId()).isEqualTo(CUSTOMER);
        assertThat(saved.getGuestName()).as("without the spaces around it").isEqualTo("Lan Tran");
        assertThat(saved.getStatus()).isEqualTo("DRAFT");
        assertThat(saved.getQuoteId()).isEqualTo("qte_1");
        assertThat(saved.getQuoteExpiresAt()).isEqualTo(EXPIRES);
        assertThat(saved.getPropertyTimeZone()).isEqualTo("Australia/Sydney");
        assertThat(saved.getMembershipAtQuote()).isEqualTo("STANDARD");
        assertThat(saved.getDiscountPackageId()).isNull();
        assertThat(saved.getDiscountPackageVersion()).isNull();
        assertThat(saved.getSubtotalMinor()).isEqualTo(49_000);
        assertThat(saved.getDiscountMinor()).isZero();
        assertThat(saved.getTotalMinor()).isEqualTo(49_000);
        assertThat(saved.getCurrency()).isEqualTo("AUD");
        JsonNode snapshot = json.readTree(saved.getRoomSnapshot());
        assertThat(snapshot.get("providerName").asString()).isEqualTo("Bondi Coast Suites");
        assertThat(snapshot.get("roomName").asString()).isEqualTo("Double Bed");
        assertThat(snapshot.get("roomType").asString()).isEqualTo("DOUBLE");
        assertThat(snapshot.get("images").get(0).asString()).isEqualTo("https://img/1.jpg");

        assertThat(response.orderId()).isEqualTo(saved.getOrderId());
        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.providerName()).isEqualTo("Bondi Coast Suites");
        assertThat(response.roomName()).isEqualTo("Double Bed");
        assertThat(response.nights()).isEqualTo(2);
        assertThat(response.adults()).isEqualTo(2);
        assertThat(response.timeZone()).isEqualTo("Australia/Sydney");
        assertThat(response.membershipAtQuote()).isEqualTo("STANDARD");
        assertThat(response.price().total()).isEqualTo(new Money(49_000, "AUD"));
        assertThat(response.expiresAt()).isEqualTo(EXPIRES);
    }

    /** Team 11's quote may have no names. The order still keeps them, from the search and the room list. */
    @Test
    void namesTheQuoteDoesNotHaveAreLookedUpAndSaved() {
        given(partner.quote(any())).willReturn(withoutNames(aud(49_000)));
        given(search.citiesIn(ZoneId.of("Australia/Sydney"))).willReturn(List.of("AU-SYD"));
        given(partner.search(any())).willReturn(bondiInTheSearch());
        given(partner.providerRooms(any(), any())).willReturn(bondiRooms());

        OrderResponse response = service.create(CUSTOMER, request(1, 2, 0));

        assertThat(response.providerName()).isEqualTo("Bondi Coast Suites");
        assertThat(response.roomName()).isEqualTo("Double Bed");
        assertThat(json.readTree(savedOrder().getRoomSnapshot())).isEqualTo(json.readTree("""
                {"providerName":"Bondi Coast Suites","roomName":"Double Bed","roomType":"DOUBLE",
                 "images":["https://img/1.jpg"]}"""));
    }

    @Test
    void theNamesAreLookedUpInTheCityOfTheRequest() {
        given(partner.quote(any())).willReturn(withoutNames(aud(49_000)));
        given(search.citiesIn(any())).willReturn(List.of("AU-CBR", "AU-SYD"));
        given(partner.search(any())).willReturn(bondiInTheSearch());
        given(partner.providerRooms(any(), any())).willReturn(bondiRooms());

        service.create(CUSTOMER, request(1, 2, 0)); // in AU-SYD

        ArgumentCaptor<SearchQuery> asked = ArgumentCaptor.forClass(SearchQuery.class);
        verify(partner).search(asked.capture());
        assertThat(asked.getValue().cityId()).isEqualTo("AU-SYD");
    }

    /** Looking up the names can take seconds. A quote that runs out meanwhile must not become an order (#176 review). */
    @ParameterizedTest
    @CsvSource({"PT-1S, false", "PT0S, false", "PT0.000001S, true"})
    void aQuoteThatRunsOutDuringTheLookUpIsNotSaved(Duration leftAtTheSave, boolean saved) {
        Instant expires = EXPIRES.plusNanos(999); // saved without them, so they don't count
        Clock clock = mock(Clock.class);
        given(clock.instant()).willReturn(EXPIRES.minusSeconds(1));
        Quote q = withoutNames(aud(49_000));
        given(partner.quote(any())).willReturn(new Quote(q.quoteId(), q.roomId(), q.providerId(), null, null, null, null,
                q.timeZone(), q.nights(), q.quantityAvailable(), q.price(), null, expires));
        given(search.citiesIn(any())).willReturn(List.of("AU-SYD"));
        given(partner.search(any())).willReturn(bondiInTheSearch());
        given(partner.providerRooms(any(), any())).willAnswer(call -> {
            given(clock.instant()).willReturn(EXPIRES.minus(leftAtTheSave));
            return bondiRooms();
        });
        OrderService late = new OrderService(partner, premiumProvider, orders, new RoomNames(partner, search, clock),
                json, clock);

        if (saved) {
            assertThat(late.create(CUSTOMER, request(1, 2, 0)).expiresAt()).isEqualTo(EXPIRES);
            verify(orders).save(any());
        } else {
            assertThatThrownBy(() -> late.create(CUSTOMER, request(1, 2, 0)))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE"));
            verify(orders, never()).save(any());
        }
    }

    private static SearchResult bondiInTheSearch() {
        return new SearchResult(List.of(new ProviderSummary(PROVIDER, "Bondi Coast Suites", null, "RESORT", null,
                List.of(), List.of(), List.of(new RoomSummary(ROOM, "DOUBLE", 2, aud(24_500))))), null);
    }

    private static RoomList bondiRooms() {
        return new RoomList(List.of(new Room(ROOM, "b1", "Double Bed", 2, aud(24_500), List.of("https://img/1.jpg"),
                List.of(), null)), null);
    }

    @Test
    void anOrderIsNeverSavedWithoutNames() {
        given(partner.quote(any())).willReturn(withoutNames(aud(49_000)));
        given(search.citiesIn(any())).willReturn(List.of("AU-SYD"));
        given(partner.search(any())).willReturn(new SearchResult(List.of(), null));

        assertPartnerUnavailable();
    }

    @Test
    void namesAreNotLookedUpForAQuoteWeRefuseAnyway() {
        given(partner.quote(any())).willReturn(withoutNames(aud(48_000))); // not subtotal - discount

        assertPartnerUnavailable();
        verifyNoInteractions(search);
        verify(partner, never()).search(any());
    }

    private static Quote withoutNames(Money total) {
        return new Quote("qte_1", ROOM, PROVIDER, null, null, null, null, "Australia/Sydney", 2, 2,
                new Price(aud(49_000), aud(0), total), null, EXPIRES);
    }

    /** PostgreSQL keeps microseconds, so the answer must not show more than what is read back later. */
    @Test
    void theExpiryIsAnsweredAsItIsSaved() {
        Quote q = standardQuote();
        given(partner.quote(any())).willReturn(new Quote(q.quoteId(), q.roomId(), q.providerId(), q.providerName(),
                q.roomName(), q.roomType(), q.images(), q.timeZone(), q.nights(), q.quantityAvailable(), q.price(),
                q.discountPolicy(), EXPIRES.plusNanos(1_234)));

        OrderResponse response = service.create(CUSTOMER, request(1, 2, 0));

        assertThat(response.expiresAt()).isEqualTo(EXPIRES.plusNanos(1_000));
        assertThat(savedOrder().getQuoteExpiresAt()).isEqualTo(response.expiresAt());
    }

    @Test
    void premiumGetsThePackage() {
        given(premium.tierOf(CUSTOMER)).willReturn(MembershipTier.PREMIUM);
        given(partner.quote(any())).willReturn(quote(PROVIDER, ROOM, aud(49_000), aud(4_900), aud(44_100), PACKAGE,
                "Bondi Coast Suites", List.of()));

        OrderResponse response = service.create(CUSTOMER, request(1, 2, 0));

        assertThat(quoteAsked().membershipTier()).isEqualTo(Tier.PREMIUM);
        BookingOrder saved = savedOrder();
        assertThat(saved.getMembershipAtQuote()).isEqualTo("PREMIUM");
        assertThat(saved.getDiscountPackageId()).isEqualTo("pkg_seed_p4_10");
        assertThat(saved.getDiscountPackageVersion()).isEqualTo(1);
        assertThat(response.price().discount()).isEqualTo(aud(4_900));
    }

    @Test
    void premiumOnARoomWithoutAPackageIsFine() {
        given(premium.tierOf(CUSTOMER)).willReturn(MembershipTier.PREMIUM);
        given(partner.quote(any())).willReturn(standardQuote());

        service.create(CUSTOMER, request(1, 2, 0));

        assertThat(savedOrder().getMembershipAtQuote()).isEqualTo("PREMIUM");
    }

    @Test
    void noPremiumModuleMeansStandard() {
        given(premiumProvider.getIfAvailable()).willReturn(null);
        given(partner.quote(any())).willReturn(standardQuote());

        service.create(CUSTOMER, request(1, 2, 0));

        assertThat(quoteAsked().membershipTier()).isEqualTo(Tier.STANDARD);
    }

    @Test
    void checkOutMustBeAfterCheckIn() {
        var request = new CreateOrderRequest(PROVIDER, ROOM, CHECK_IN, CHECK_IN, 1, 2, 0, "Lan Tran", null);

        assertValidationFailed(request, "checkOut");
    }

    @Test
    void quantityIsAtMostTheGuests() {
        assertValidationFailed(request(3, 1, 1), "quantity");
    }

    @Test
    void partnerErrorsPassThrough() {
        var soldOut = new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_AVAILABILITY", "No rooms.");
        given(partner.quote(any())).willThrow(soldOut);

        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0))).isSameAs(soldOut);
        verify(orders, never()).save(any());
    }

    @Test
    void aRoomThePartnerDoesNotKnowStaysNotFound() {
        var unknown = new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "No such room.");
        given(partner.quote(any())).willThrow(unknown);

        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0))).isSameAs(unknown);
    }

    // Contract 7g and §4 (decided 23 Dec): one code for "fix your input", keeping the partner's field details.
    @Test
    void aRequestThePartnerRefusesIsAValidationErrorWithItsDetails() {
        given(partner.quote(any())).willThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "Bad dates.", List.of(new FieldIssue("checkIn", "in_the_past"))));

        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.code()).isEqualTo("VALIDATION_FAILED");
                    assertThat(e.details()).containsExactly(new FieldIssue("checkIn", "in_the_past"));
                });
        verify(orders, never()).save(any());
    }

    @ParameterizedTest
    @MethodSource("partnerFailures")
    void aPartnerThatFailsOrRefusesOurLoginIsUnavailable(RuntimeException failure) {
        given(partner.quote(any())).willThrow(failure);

        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE");
                });
        verify(orders, never()).save(any());
    }

    static Stream<RuntimeException> partnerFailures() {
        return Stream.of(
                new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Who are you?"), // our partner login
                new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DOWN", "Down."),
                new IllegalStateException("the client broke"));
    }

    /** The 5 s wait itself is in the Kafka client. Its 504 must reach the customer, not turn into a 502. */
    @Test
    void aPartnerThatDidNotAnswerInTimeStaysATimeout() {
        var tooSlow = new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT", "Too slow.");
        given(partner.quote(any())).willThrow(tooSlow);

        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0))).isSameAs(tooSlow);
        verify(orders, never()).save(any());
    }

    @Test
    void aCurrencyWeDoNotKnowIsRefused() {
        given(orders.currencyExists("AUD")).willReturn(false);
        given(partner.quote(any())).willReturn(standardQuote());

        assertPartnerUnavailable();
    }

    static Stream<Arguments> badQuotes() {
        return Stream.of(
                Arguments.of("another room",
                        quote(PROVIDER, "room-other", aud(49_000), aud(0), aud(49_000), null, "Bondi", List.of())),
                Arguments.of("another provider",
                        quote("p-other", ROOM, aud(49_000), aud(0), aud(49_000), null, "Bondi", List.of())),
                Arguments.of("mixed currencies", quote(PROVIDER, ROOM, aud(49_000), aud(0),
                        new Money(49_000, "USD"), null, "Bondi", List.of())),
                Arguments.of("total is not subtotal - discount",
                        quote(PROVIDER, ROOM, aud(49_000), aud(0), aud(48_000), null, "Bondi", List.of())),
                Arguments.of("total is zero",
                        quote(PROVIDER, ROOM, aud(0), aud(0), aud(0), null, "Bondi", List.of())),
                Arguments.of("negative discount",
                        quote(PROVIDER, ROOM, aud(49_000), aud(-100), aud(49_100), null, "Bondi", List.of())),
                Arguments.of("standard customer got a discount",
                        quote(PROVIDER, ROOM, aud(49_000), aud(4_900), aud(44_100), PACKAGE, "Bondi", List.of())),
                Arguments.of("standard customer got a package",
                        quote(PROVIDER, ROOM, aud(49_000), aud(0), aud(49_000), PACKAGE, "Bondi", List.of())),
                Arguments.of("blank provider name",
                        quote(PROVIDER, ROOM, aud(49_000), aud(0), aud(49_000), null, " ", List.of())),
                Arguments.of("no images list",
                        quote(PROVIDER, ROOM, aud(49_000), aud(0), aud(49_000), null, "Bondi", null)),
                // A bad zone would be saved and then break My Bookings for this customer on every read.
                Arguments.of("unknown time zone", raw("qte_1", "Mars/Base", standardPrice(), EXPIRES)),
                Arguments.of("no time zone", raw("qte_1", null, standardPrice(), EXPIRES)),
                Arguments.of("no expiry", raw("qte_1", "Australia/Sydney", standardPrice(), null)),
                Arguments.of("blank quote id", raw(" ", "Australia/Sydney", standardPrice(), EXPIRES)),
                Arguments.of("quote id longer than the column",
                        raw("q".repeat(65), "Australia/Sydney", standardPrice(), EXPIRES)),
                Arguments.of("no price", raw("qte_1", "Australia/Sydney", null, EXPIRES)),
                Arguments.of("no subtotal", raw("qte_1", "Australia/Sydney",
                        new Price(null, aud(0), aud(49_000)), EXPIRES)),
                // Minh's #114 review: each of these was saved as a draft before.
                Arguments.of("no quote at all", null),
                Arguments.of("no currency", raw("qte_1", "Australia/Sydney",
                        new Price(new Money(49_000, null), new Money(0, null), new Money(49_000, null)), EXPIRES)),
                Arguments.of("nights do not match the dates", stay(1, 2, EXPIRES)),
                Arguments.of("nothing available", stay(2, 0, EXPIRES)),
                Arguments.of("expired long ago", stay(2, 2, Instant.EPOCH)),
                Arguments.of("expires right now", stay(2, 2, NOW)));
    }

    @Test
    void aQuoteIdWeAlreadySavedIsRefused() {
        given(partner.quote(any())).willReturn(standardQuote());
        given(orders.save(any())).willThrow(new DataIntegrityViolationException("uq_booking_order_quote"));

        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE");
                });
    }

    private static Quote raw(String quoteId, String timeZone, Price price, Instant expiresAt) {
        return new Quote(quoteId, ROOM, PROVIDER, "Bondi", "Double Bed", "DOUBLE", List.of(), timeZone, 2, 2, price,
                null, expiresAt);
    }

    /** The standard quote with other nights, rooms left or expiry. The request is for 15 – 17 Jan (2 nights), 1 room. */
    private static Quote stay(int nights, int quantityAvailable, Instant expiresAt) {
        return new Quote("qte_1", ROOM, PROVIDER, "Bondi", "Double Bed", "DOUBLE", List.of(), "Australia/Sydney",
                nights, quantityAvailable, standardPrice(), null, expiresAt);
    }

    @Test
    void fewerRoomsLeftThanAskedIsRefused() {
        given(partner.quote(any())).willReturn(stay(2, 1, EXPIRES));

        assertThatThrownBy(() -> service.create(CUSTOMER, request(2, 2, 0)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE"));
        verify(orders, never()).save(any());
    }

    private static Price standardPrice() {
        return new Price(aud(49_000), aud(0), aud(49_000));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("badQuotes")
    void aQuoteThatBreaksTheRulesIsRefused(String rule, Quote quote) {
        given(partner.quote(any())).willReturn(quote);

        assertPartnerUnavailable();
    }

    @Test
    void aPremiumDiscountNeedsAPackage() {
        given(premium.tierOf(CUSTOMER)).willReturn(MembershipTier.PREMIUM);
        given(partner.quote(any())).willReturn(
                quote(PROVIDER, ROOM, aud(49_000), aud(4_900), aud(44_100), null, "Bondi", List.of()));

        assertPartnerUnavailable();
    }

    private void assertValidationFailed(CreateOrderRequest request, String field) {
        assertThatThrownBy(() -> service.create(CUSTOMER, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.code()).isEqualTo("VALIDATION_FAILED");
                    assertThat(e.details()).extracting(FieldIssue::field).containsExactly(field);
                });
        verifyNoInteractions(partner);
    }

    private void assertPartnerUnavailable() {
        assertThatThrownBy(() -> service.create(CUSTOMER, request(1, 2, 0)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE");
                });
        verify(orders, never()).save(any());
    }

    private BookingOrder savedOrder() {
        ArgumentCaptor<BookingOrder> saved = ArgumentCaptor.forClass(BookingOrder.class);
        verify(orders).save(saved.capture());
        return saved.getValue();
    }

    private QuoteRequest quoteAsked() {
        ArgumentCaptor<QuoteRequest> asked = ArgumentCaptor.forClass(QuoteRequest.class);
        verify(partner).quote(asked.capture());
        return asked.getValue();
    }

    private static CreateOrderRequest request(int quantity, int adults, int children) {
        return new CreateOrderRequest(PROVIDER, ROOM, CHECK_IN, CHECK_OUT, quantity, adults, children, " Lan Tran ",
                "AU-SYD");
    }

    private static Quote standardQuote() {
        return quote(PROVIDER, ROOM, aud(49_000), aud(0), aud(49_000), null, "Bondi Coast Suites",
                List.of("https://img/1.jpg"));
    }

    private static Quote quote(String providerId, String roomId, Money subtotal, Money discount, Money total,
            DiscountPolicy policy, String providerName, List<String> images) {
        return new Quote("qte_1", roomId, providerId, providerName, "Double Bed", "DOUBLE", images,
                "Australia/Sydney", 2, 2, new Price(subtotal, discount, total), policy, EXPIRES);
    }

    private static Money aud(long amount) {
        return new Money(amount, "AUD");
    }
}
