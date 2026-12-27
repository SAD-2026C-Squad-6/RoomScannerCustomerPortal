package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Bookings.Booking;
import com.roomscanner.fakepp.Catalogue.DiscountPolicy;
import com.roomscanner.fakepp.Catalogue.Money;
import com.roomscanner.fakepp.Catalogue.Price;
import com.roomscanner.fakepp.Catalogue.Quote;
import com.roomscanner.fakepp.Catalogue.QuoteRequest;
import com.roomscanner.fakepp.Catalogue.SavedQuote;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The bookings PP already has when CP's test data is loaded (plan §8), built from {@code fixtures/bookings.json} the
 * same way {@code R__seed_4_bookings.sql} builds CP's orders: the same {@code cpOrderId}s, customers, rooms, dates and
 * amounts, with {@code bookingRef} {@code bkg_seed_bNN}, quote {@code qte_seed_bNN} and payment {@code pi_seed_bNN}.
 *
 * <p>Dates count from the seed date D, the day CP's test data was loaded (UTC). Both sides must use the same D, also
 * when the fake is started again on a later day: set {@code FAKE_PP_SEED_DATE} to CP's D. Left empty, D is today.
 */
@Component
class SeedBookings {

    private static final Logger log = LoggerFactory.getLogger(SeedBookings.class);

    /** The seed's hotel labels (#32) and their providers. */
    private static final Map<String, String> HOTELS = Map.of(
            "P1", "a0000000-0000-4000-8000-000000000001", "P2", "a0000000-0000-4000-8000-000000000002",
            "P3", "a0000000-0000-4000-8000-000000000003", "P4", "a0000000-0000-4000-8000-000000000004",
            "P5", "a0000000-0000-4000-8000-000000000005", "P6", "a0000000-0000-4000-8000-000000000012");
    private static final int PREMIUM_BOOKING = 13;
    private static final String PREMIUM_PACKAGE = "c0000000-0000-4000-8000-000000000004";

    /** One row of {@code bookings.json}: the columns of the SQL seed, plus what PP has for it. */
    record Row(int no, int account, String hotel, int firstDay, int nights, int rooms, int adults, int children,
            int orderedDaysAgo, String state) {
    }

    private final Fixtures fixtures;
    private final List<Row> rows;
    private final LocalDate seedDate;

    @Autowired
    SeedBookings(Fixtures fixtures, ObjectMapper json, @Value("${fake-pp.seed-date:}") String seedDate) {
        this(fixtures, read(json), seedDate, Clock.systemUTC());
    }

    SeedBookings(Fixtures fixtures, List<Row> rows, String seedDate, Clock clock) {
        this.fixtures = fixtures;
        this.rows = rows;
        this.seedDate = seedDate == null || seedDate.isBlank()
                ? LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
                : LocalDate.parse(seedDate.trim());
    }

    LocalDate seedDate() {
        return seedDate;
    }

    void load(Bookings bookings) {
        int booked = 0;
        for (Row row : rows) {
            if ("NONE".equals(row.state())) {
                continue; // B1: the payment failed, CP never sent it
            }
            String label = "b%02d".formatted(row.no());
            String orderId = "40000000-0000-4000-8000-%012d".formatted(row.no());
            String customerId = "10000000-0000-4000-8000-%012d".formatted(row.account());
            String providerId = HOTELS.get(row.hotel());
            Fixtures.Provider provider = fixtures.provider(providerId).orElseThrow();
            Fixtures.Room room = provider.rooms().getFirst();
            String timeZone = fixtures.city(provider.cityId()).orElseThrow().timeZone();
            LocalDate checkIn = seedDate.plusDays(row.firstDay());
            LocalDate checkOut = checkIn.plusDays(row.nights());
            boolean premium = row.no() == PREMIUM_BOOKING;
            long subtotal = room.priceCents() * row.nights() * row.rooms();
            long discount = premium ? subtotal / 10 : 0;
            Money total = new Money(subtotal - discount, "USD");
            // CP's order was made on day D - orderedDaysAgo and paid 5 minutes later; its quote lasted 15 minutes. The
            // fake only knows the day, so its quote ends after that whole day: every seeded payment was in time.
            Instant quoteEnds = seedDate.minusDays(row.orderedDaysAgo() - 1L).atStartOfDay(ZoneOffset.UTC)
                    .toInstant().plusSeconds(15 * 60);

            bookings.addSeedQuote(new SavedQuote(
                    new Quote("qte_seed_" + label, room.roomId(), providerId, provider.name(), room.name(),
                            room.roomType(), List.of(), timeZone, row.nights(), room.stock(),
                            new Price(new Money(subtotal, "USD"), new Money(discount, "USD"), total),
                            premium ? new DiscountPolicy(PREMIUM_PACKAGE, 1) : null, quoteEnds),
                    new QuoteRequest(customerId, premium ? "PREMIUM" : "STANDARD", providerId, room.roomId(),
                            row.rooms(), row.adults(), row.children(), checkIn, checkOut)));

            switch (row.state()) {
                case "QUOTE_ONLY" -> {
                    // B2, B3: no booking yet; CP may still send it, and it is accepted (paid in time).
                }
                case "REJECTED" -> bookings.addRefused(orderId, new PartnerFailure("INSUFFICIENT_AVAILABILITY",
                        "Requested quantity is unavailable.")); // B5: a resend gets the same refusal
                default -> {
                    Booking booking = new Booking("bkg_seed_" + label, orderId, customerId, providerId,
                            room.roomId(), timeZone, checkIn, checkOut, row.rooms(), "pi_seed_" + label, total,
                            "PENDING_APPROVAL", 1);
                    // What PP answered to booking.create back then, so CP's resend (B4's lost reply) gets it again.
                    bookings.addCreated(orderId, Bookings.confirmation(booking));
                    applyState(booking, row);
                    bookings.add(booking);
                    booked++;
                }
            }
        }
        log.info("FAKE PP: seed date D = {} ({} seeded bookings). Set FAKE_PP_SEED_DATE if CP's test data was "
                + "loaded on another day.", seedDate, booked);
    }

    /** Booking versions as in CP's seed: 1 accepted, 2 confirmed, 3 cancelled (the counter goes on with the payouts). */
    private void applyState(Booking booking, Row row) {
        switch (row.state()) {
            case "PENDING_APPROVAL" -> {
            }
            case "CONFIRMED" -> confirm(booking);
            case "CANCELLED_BY_CUSTOMER" -> {
                confirm(booking);
                cancel(booking, "CUSTOMER", 50);
                booking.payout = new Bookings.ReturnPayout("po_seed_b11", "SUCCEEDED", booking.paid, null);
            }
            case "CANCELLED_BY_RECEPTIONIST" -> {
                confirm(booking);
                cancel(booking, "RECEPTIONIST", 2);
                booking.payout = new Bookings.ReturnPayout(null, "FAILED", booking.paid,
                        "payout_failed: recipient_account_invalid");
            }
            default -> throw new IllegalStateException("Unknown seed state " + row.state() + " in bookings.json");
        }
    }

    private static void confirm(Booking booking) {
        booking.status = "CONFIRMED";
        booking.version = 2;
        booking.counter = 2;
    }

    private void cancel(Booking booking, String by, int daysAgo) {
        booking.status = "CANCELLED";
        booking.version = 3;
        booking.counter = 5; // payout pending 4, then succeeded or failed 5 (plan §8)
        booking.cancelledBy = by;
        booking.cancelledAt = seedDate.minusDays(daysAgo).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    static List<Row> read(ObjectMapper json) {
        try (InputStream in = SeedBookings.class.getResourceAsStream("/fixtures/bookings.json")) {
            if (in == null) {
                throw new IllegalStateException("Missing /fixtures/bookings.json");
            }
            return json.readValue(in, new TypeReference<>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
