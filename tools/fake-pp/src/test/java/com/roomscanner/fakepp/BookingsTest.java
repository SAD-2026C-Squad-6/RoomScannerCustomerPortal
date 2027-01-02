package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.fakepp.Bookings.CancelRequest;
import com.roomscanner.fakepp.Bookings.Cancellation;
import com.roomscanner.fakepp.Bookings.Confirmation;
import com.roomscanner.fakepp.Bookings.CreateRequest;
import com.roomscanner.fakepp.Bookings.Eligibility;
import com.roomscanner.fakepp.Bookings.EligibilityRequest;
import com.roomscanner.fakepp.Bookings.Payment;
import com.roomscanner.fakepp.Catalogue.Money;
import com.roomscanner.fakepp.Catalogue.Quote;
import com.roomscanner.fakepp.Catalogue.QuoteRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class BookingsTest {

    /** D, the seed date, is the test clock's day. */
    private static final LocalDate D = LocalDate.parse("2027-01-10");
    private static final String LIV = "10000000-0000-4000-8000-000000000001";
    private static final String GUEST = "Liv Parker";
    private static final String YARRA = "a0000000-0000-4000-8000-000000000005";
    private static final String YARRA_DOUBLE = "b0000000-0000-4000-8000-000000000005";

    private final Fixtures fixtures = TestData.fixtures();
    private final Stock stock = new Stock();
    private final Modes modes = new Modes("normal", false, "off");
    private final Catalogue catalogue = new Catalogue(fixtures, stock, modes, TestData.CLOCK);
    private final Bookings bookings = new Bookings(catalogue, stock, modes, fixtures, BookingNews.NONE,
            new SeedBookings(fixtures, SeedBookings.read(TestData.JSON), D.toString(), TestData.CLOCK),
            TestData.CLOCK);

    // ---- The seed

    @Test
    void theSeededBookingsAreCpsOrders() {
        Bookings.Booking b7 = bookings.find("bkg_seed_b07").orElseThrow();

        assertThat(b7.cpOrderId).isEqualTo("40000000-0000-4000-8000-000000000007");
        assertThat(b7.customerId).isEqualTo(LIV);
        assertThat(b7.status).isEqualTo("CONFIRMED");
        assertThat(b7.version).isEqualTo(2);
        assertThat(b7.checkIn).isEqualTo(D.plusDays(45));
        assertThat(b7.checkOut).isEqualTo(D.plusDays(48));
        assertThat(b7.quantity).isEqualTo(2);
        assertThat(b7.paid).isEqualTo(new Money(3 * 2 * 12_300, "USD"));
        assertThat(bookings.find("bkg_seed_b06").orElseThrow().status).isEqualTo("PENDING_APPROVAL");
        assertThat(bookings.find("bkg_seed_b11").orElseThrow().cancelledBy).isEqualTo("CUSTOMER");
        assertThat(bookings.find("bkg_seed_b12").orElseThrow().payout.failureReason())
                .isEqualTo("payout_failed: recipient_account_invalid");
        assertThat(bookings.find("bkg_seed_b13").orElseThrow().paid).isEqualTo(new Money(28_800, "USD"));
        // 46 orders, less B1 (never sent), B2 and B3 (not booked yet) and B5 (rejected)
        assertThat(bookings.all()).hasSize(42);
    }

    @Test
    void theSeedDateStaysCpsDateWhenTheFakeStartsOnTheNextDay() {
        Clock nextDay = Clock.fixed(Instant.parse("2027-01-11T09:00:00Z"), ZoneOffset.UTC);

        SeedBookings told = new SeedBookings(fixtures, SeedBookings.read(TestData.JSON), "2027-01-10", nextDay);
        SeedBookings notTold = new SeedBookings(fixtures, SeedBookings.read(TestData.JSON), "", nextDay);

        assertThat(told.seedDate()).isEqualTo(D);
        assertThat(notTold.seedDate()).isEqualTo(D.plusDays(1));
        Bookings fromTold = new Bookings(catalogue, new Stock(), modes, fixtures, BookingNews.NONE, told, nextDay);
        assertThat(fromTold.find("bkg_seed_b07").orElseThrow().checkIn).isEqualTo(D.plusDays(45));
    }

    @Test
    void seededBookingsTakeTheirRooms() {
        // B7 has both rooms of Yarra Laneway Inn from D+45 to D+48.
        assertThatThrownBy(() -> catalogue.quote(new QuoteRequest(LIV, "STANDARD", YARRA, YARRA_DOUBLE, 1, 1, 0,
                D.plusDays(46), D.plusDays(47)))).isInstanceOfSatisfying(PartnerFailure.class,
                        e -> assertThat(e.code()).isEqualTo("INSUFFICIENT_AVAILABILITY"));
    }

    // ---- booking.create

    @Test
    void aPaidBookingIsReservedAndTheSameOrderAgainIsTheSameBooking() {
        QuoteWithRequest quote = quote(YARRA_DOUBLE, 1);
        CreateRequest request = create("order-1", quote, 1, TestData.NOW.plusSeconds(60));

        Confirmation first = bookings.create(request);
        Confirmation again = bookings.create(request);

        assertThat(first.bookingRef()).matches("bkg_20270201_[0-9a-f]{8}");
        assertThat(first.bookingStatus()).isEqualTo("PENDING_APPROVAL");
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.inventory().reserved()).isEqualTo(1);
        assertThat(first.paymentRef()).isEqualTo("pi_order-1");
        assertThat(again).isEqualTo(first);
        assertThat(stock.roomsLeft(bookings.room(YARRA, YARRA_DOUBLE), quote.request().checkIn(),
                quote.request().checkOut())).isEqualTo(1);
    }

    @Test
    void b2PaidInTimeIsAcceptedThoughItArrivesLaterAndB4GetsItsBookingAgain() {
        CreateRequest b2 = new CreateRequest("40000000-0000-4000-8000-000000000002", "qte_seed_b02", LIV, "STANDARD",
                GUEST, YARRA, YARRA_DOUBLE, 1, 2, 0, D.plusDays(40), D.plusDays(42),
                new Payment("pi_seed_b02", new Money(24_600, "USD"),
                        D.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds(5 * 60)));
        CreateRequest b4 = new CreateRequest("40000000-0000-4000-8000-000000000004", "qte_seed_b04", LIV, "STANDARD",
                GUEST, "a0000000-0000-4000-8000-000000000001", "b0000000-0000-4000-8000-000000000001", 1, 2, 0,
                D.plusDays(25), D.plusDays(27),
                new Payment("pi_seed_b04", new Money(14_000, "USD"), TestData.NOW));

        assertThat(bookings.create(b2).bookingStatus()).isEqualTo("PENDING_APPROVAL");
        assertThat(bookings.create(b4).bookingRef()).isEqualTo("bkg_seed_b04");
    }

    @Test
    void lateWrongOrUnknownPaymentsAreRefusedAndTheRefusalIsRepeated() {
        QuoteWithRequest quote = quote(YARRA_DOUBLE, 1);
        Instant late = quote.expiresAt().plusSeconds(1);

        assertCode(() -> bookings.create(create("late", quote, 1, late)), "QUOTE_EXPIRED");
        assertCode(() -> bookings.create(new CreateRequest("wrong-amount", quote.quoteId(), LIV, "STANDARD", GUEST,
                YARRA, YARRA_DOUBLE, 1, 2, 0, quote.request().checkIn(), quote.request().checkOut(),
                new Payment("pi_x", new Money(1, "USD"), TestData.NOW))), "AMOUNT_MISMATCH");
        assertThatThrownBy(() -> bookings.create(create("other-quantity", quote, 2, TestData.NOW)))
                .isInstanceOfSatisfying(PartnerFailure.class, e -> assertThat(e.details())
                        .containsExactly(new PartnerFailure.Detail("quantity", "does_not_match_quote")));
        // Team 11 finds the database of a booking by its provider, so it must be there, and the right one (1 Jan).
        for (String providerId : new String[] {null, TestData.SAIGON_RIVER}) {
            assertThatThrownBy(() -> bookings.create(new CreateRequest("provider-" + providerId, quote.quoteId(), LIV,
                    "STANDARD", GUEST, providerId, YARRA_DOUBLE, 1, 2, 0, quote.request().checkIn(),
                    quote.request().checkOut(), new Payment("pi_x", new Money(1, "USD"), TestData.NOW))))
                    .isInstanceOfSatisfying(PartnerFailure.class, e -> assertThat(e.details())
                            .containsExactly(new PartnerFailure.Detail("providerId", "does_not_match_quote")));
        }
        assertThatThrownBy(() -> bookings.create(new CreateRequest("no-guest", quote.quoteId(), LIV, "STANDARD", " ",
                YARRA, YARRA_DOUBLE, 1, 2, 0, quote.request().checkIn(), quote.request().checkOut(),
                new Payment("pi_x", new Money(1, "USD"), TestData.NOW))))
                .isInstanceOfSatisfying(PartnerFailure.class, e -> assertThat(e.details())
                        .containsExactly(new PartnerFailure.Detail("guestName", "required")));
        assertThatThrownBy(() -> bookings.create(new CreateRequest("no-payment", quote.quoteId(), LIV, "STANDARD",
                GUEST, YARRA, YARRA_DOUBLE, 1, 2, 0, quote.request().checkIn(), quote.request().checkOut(), null)))
                .isInstanceOfSatisfying(PartnerFailure.class, e -> assertThat(e.details())
                        .containsExactly(new PartnerFailure.Detail("payment", "required")));
        assertCode(() -> bookings.create(new CreateRequest("no-quote", "qte_nope", LIV, "STANDARD", GUEST, YARRA,
                YARRA_DOUBLE, 1, 2, 0, D, D.plusDays(1), new Payment("pi_x", new Money(1, "USD"), TestData.NOW))),
                "NOT_FOUND");
        // B5 was refused before; its resend is refused the same way.
        assertCode(() -> bookings.create(new CreateRequest("40000000-0000-4000-8000-000000000005", "qte_seed_b05",
                LIV, "STANDARD", GUEST, "a0000000-0000-4000-8000-000000000012", "b0000000-0000-4000-8000-000000000012",
                1, 1, 0, D.plusDays(10), D.plusDays(11),
                new Payment("pi_seed_b05", new Money(2_900, "USD"), TestData.NOW))), "INSUFFICIENT_AVAILABILITY");
        // The same order again gets the same refusal, even with the right time now.
        assertCode(() -> bookings.create(create("late", quote, 1, TestData.NOW)), "QUOTE_EXPIRED");
    }

    @Test
    void theLastRoomCanBeBookedOnce() {
        QuoteWithRequest first = quote(TestData.SAIGON_LAST_DOUBLE, 1);
        QuoteWithRequest second = quote(TestData.SAIGON_LAST_DOUBLE, 1);   // quoted while the room was still free

        bookings.create(create("first", first, 1, TestData.NOW));

        assertCode(() -> bookings.create(create("second", second, 1, TestData.NOW)), "INSUFFICIENT_AVAILABILITY");
    }

    @Test
    void createErrorModeRefusesTheNextBookingOnly() {
        modes.setCreateError("not-found");

        assertCode(() -> bookings.create(create("forced", quote(YARRA_DOUBLE, 1), 1, TestData.NOW)), "NOT_FOUND");
        assertThat(bookings.create(create("normal", quote(YARRA_DOUBLE, 1), 1, TestData.NOW)).bookingStatus())
                .isEqualTo("PENDING_APPROVAL");
        assertThat(modes.createError()).isEqualTo("none");
    }

    // ---- booking.cancel

    @Test
    void cancellingB7ReturnsThePaymentAndFreesTheRooms() {
        CancelRequest request = new CancelRequest("bkg_seed_b07", "40000000-0000-4000-8000-000000000007", LIV, null);

        Cancellation cancelled = bookings.cancel(request);
        Cancellation again = bookings.cancel(request);

        assertThat(cancelled.bookingStatus()).isEqualTo("CANCELLED");
        assertThat(cancelled.cancelledBy()).isEqualTo("CUSTOMER");
        assertThat(cancelled.version()).isEqualTo(3);
        assertThat(cancelled.originalPaymentRef()).isEqualTo("pi_seed_b07");
        assertThat(cancelled.returnPayout().status()).isEqualTo("PENDING");
        assertThat(cancelled.returnPayout().payoutRef()).isNull();
        assertThat(cancelled.returnPayout().amount()).isEqualTo(new Money(73_800, "USD"));
        assertThat(again).isEqualTo(cancelled);
        assertThat(catalogue.quote(new QuoteRequest(LIV, "STANDARD", YARRA, YARRA_DOUBLE, 2, 2, 0, D.plusDays(45),
                D.plusDays(48))).quantityAvailable()).isEqualTo(2);
    }

    @Test
    void aStayThatHasStartedCantBeCancelledAndOnlyTheOwnerCanCancel() {
        assertCode(() -> bookings.cancel(new CancelRequest("bkg_seed_b08", "40000000-0000-4000-8000-000000000008",
                LIV, null)), "CANCELLATION_CLOSED");
        assertCode(() -> bookings.cancel(new CancelRequest("bkg_seed_b07", "40000000-0000-4000-8000-000000000007",
                "someone-else", null)), "NOT_FOUND");
        assertCode(() -> bookings.cancel(new CancelRequest("bkg_nope", "x", LIV, null)), "NOT_FOUND");
    }

    // ---- booking.eligibility.get

    @Test
    void eligibilityFollowsTheBookingsState() {
        Eligibility pastStay = bookings.eligibility(new EligibilityRequest("bkg_seed_b08", LIV));

        assertThat(pastStay.eligible()).isTrue();
        assertThat(pastStay.reason()).isNull();
        assertThat(pastStay.eligibleFrom()).isEqualTo(D.minusDays(9));
        assertThat(pastStay.timeZone()).isEqualTo("Asia/Ho_Chi_Minh");
        assertThat(pastStay.providerId()).isEqualTo(TestData.SAIGON_RIVER);
        assertThat(pastStay.checkedAt()).isEqualTo(TestData.NOW);
        assertThat(reason("bkg_seed_b07", LIV)).isEqualTo("STAY_NOT_STARTED");
        assertThat(reason("bkg_seed_b06", LIV)).isEqualTo("NOT_CONFIRMED");
        assertThat(reason("bkg_seed_b11", LIV)).isEqualTo("BOOKING_CANCELLED");
        assertThat(reason("bkg_seed_b08", "10000000-0000-4000-8000-000000000002")).isEqualTo("NOT_OWNER");
        assertCode(() -> bookings.eligibility(new EligibilityRequest("bkg_nope", LIV)), "NOT_FOUND");
    }

    // ---- Helpers

    private record QuoteWithRequest(Quote quote, QuoteRequest request) {
        String quoteId() {
            return quote.quoteId();
        }

        Instant expiresAt() {
            return quote.expiresAt();
        }
    }

    private QuoteWithRequest quote(String roomId, int quantity) {
        String providerId = fixtures.providers().stream()
                .filter(p -> p.rooms().stream().anyMatch(r -> r.roomId().equals(roomId)))
                .findFirst().orElseThrow().providerId();
        QuoteRequest request = new QuoteRequest(LIV, "STANDARD", providerId, roomId, quantity, 2, 0,
                LocalDate.parse("2027-02-01"), LocalDate.parse("2027-02-03"));
        return new QuoteWithRequest(catalogue.quote(request), request);
    }

    private static CreateRequest create(String orderId, QuoteWithRequest quote, int quantity, Instant paidAt) {
        QuoteRequest q = quote.request();
        return new CreateRequest(orderId, quote.quoteId(), q.customerId(), q.membershipTier(), GUEST,
                q.providerId(), q.roomId(), quantity, q.adults(), q.children(), q.checkIn(), q.checkOut(),
                new Payment("pi_" + orderId, quote.quote().price().total(), paidAt));
    }

    private String reason(String bookingRef, String customerId) {
        return bookings.eligibility(new EligibilityRequest(bookingRef, customerId)).reason();
    }

    private static void assertCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PartnerFailure.class, e -> assertThat(e.code()).isEqualTo(code));
    }
}
