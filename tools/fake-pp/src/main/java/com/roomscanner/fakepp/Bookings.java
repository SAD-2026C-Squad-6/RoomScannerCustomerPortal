package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Catalogue.Money;
import com.roomscanner.fakepp.Catalogue.Quote;
import com.roomscanner.fakepp.Catalogue.QuoteRequest;
import com.roomscanner.fakepp.Catalogue.SavedQuote;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * PP's bookings: {@code booking.create} (7c), {@code booking.cancel} (7d) and {@code booking.eligibility.get} (6c).
 * Kept in memory, starting from the seeded bookings of {@link SeedBookings}.
 *
 * <p>What happens next (the receptionist, a rejection's outcome, the payouts) is {@link Outcomes}, told through
 * {@link BookingNews}.
 */
@Component
class Bookings {

    private static final Logger log = LoggerFactory.getLogger(Bookings.class);
    private static final DateTimeFormatter REF_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    // ---- Message bodies (the contract's field names)

    record Payment(String paymentRef, Money amount, Instant paidAt) {
    }

    record CreateRequest(String cpOrderId, String quoteId, String customerId, String membershipTier, String guestName,
            String providerId, String roomId, Integer quantity, Integer adults, Integer children,
            LocalDate checkIn, LocalDate checkOut, Payment payment) {
    }

    record Inventory(int reserved) {
    }

    record Confirmation(String bookingRef, String cpOrderId, String bookingStatus, String paymentRef, long version,
            Inventory inventory) {
    }

    record CancelRequest(String bookingRef, String cpOrderId, String customerId, String reason) {
    }

    record ReturnPayout(String payoutRef, String status, Money amount, String failureReason) {
    }

    record Cancellation(String bookingRef, String bookingStatus, String cancelledBy, Instant cancelledAt,
            String originalPaymentRef, long version, ReturnPayout returnPayout) {
    }

    record EligibilityRequest(String bookingRef, String customerId) {
    }

    record Eligibility(String bookingRef, String customerId, String providerId, boolean eligible,
            LocalDate eligibleFrom, String timeZone, String reason, Instant checkedAt) {
    }

    /** One booking as PP keeps it. Changed only inside {@link Requests#handle}, one request at a time. */
    static final class Booking {
        final String bookingRef;
        final String cpOrderId;
        final String customerId;
        final String providerId;
        final String roomId;
        final String timeZone;
        final LocalDate checkIn;
        final LocalDate checkOut;
        final int quantity;
        final String paymentRef;
        final Money paid;
        String status;
        /** The version of the booking part: the last booking.create, outcome or cancel reply. */
        long version;
        /** The last version of any message about this order, payouts included (7e: one counter per cpOrderId). */
        long counter;
        String cancelledBy;
        Instant cancelledAt;
        ReturnPayout payout;

        Booking(String bookingRef, String cpOrderId, String customerId, String providerId, String roomId,
                String timeZone, LocalDate checkIn, LocalDate checkOut, int quantity, String paymentRef, Money paid,
                String status, long version) {
            this.bookingRef = bookingRef;
            this.cpOrderId = cpOrderId;
            this.customerId = customerId;
            this.providerId = providerId;
            this.roomId = roomId;
            this.timeZone = timeZone;
            this.checkIn = checkIn;
            this.checkOut = checkOut;
            this.quantity = quantity;
            this.paymentRef = paymentRef;
            this.paid = paid;
            this.status = status;
            this.version = version;
            this.counter = version;
        }

        /** The next version for this order. */
        long next() {
            return ++counter;
        }

        boolean active() {
            return "PENDING_APPROVAL".equals(status) || "CONFIRMED".equals(status);
        }

        Stock.Held held() {
            return new Stock.Held(roomId, checkIn, checkOut, quantity);
        }

        Cancellation cancellation() {
            return new Cancellation(bookingRef, status, cancelledBy, cancelledAt, paymentRef, version, payout);
        }
    }

    private final Catalogue catalogue;
    private final Stock stock;
    private final Modes modes;
    private final Fixtures fixtures;
    private final Clock clock;
    private final BookingNews news;
    private final Map<String, Booking> byRef = new ConcurrentHashMap<>();
    // What each cpOrderId got, so the same order again is the same booking or the same refusal (7c).
    private final Map<String, Confirmation> created = new ConcurrentHashMap<>();
    private final Map<String, PartnerFailure> refused = new ConcurrentHashMap<>();
    private final Map<String, SavedQuote> seedQuotes = new ConcurrentHashMap<>();

    @Autowired
    Bookings(Catalogue catalogue, Stock stock, Modes modes, Fixtures fixtures, BookingNews news, SeedBookings seed) {
        this(catalogue, stock, modes, fixtures, news, seed, Clock.systemUTC());
    }

    Bookings(Catalogue catalogue, Stock stock, Modes modes, Fixtures fixtures, BookingNews news, SeedBookings seed,
            Clock clock) {
        this.news = news;
        this.catalogue = catalogue;
        this.stock = stock;
        this.modes = modes;
        this.fixtures = fixtures;
        this.clock = clock;
        seed.load(this);
    }

    // ---- booking.create

    Confirmation create(CreateRequest request) {
        String orderId = text(request.cpOrderId(), "cpOrderId");
        Confirmation earlier = created.get(orderId);
        if (earlier != null) {
            return earlier;
        }
        PartnerFailure earlierRefusal = refused.get(orderId);
        if (earlierRefusal != null) {
            throw earlierRefusal;
        }
        try {
            Confirmation confirmation = book(request);
            created.put(orderId, confirmation);
            news.accepted(byRef.get(confirmation.bookingRef()));
            return confirmation;
        } catch (PartnerFailure e) {
            refused.put(orderId, e);
            log.info("FAKE PP: booking for order {} refused with {}", orderId, e.code());
            news.refused(request, e);
            throw e;
        }
    }

    private Confirmation book(CreateRequest request) {
        String forcedError = modes.takeCreateError();
        if (forcedError != null) {
            throw new PartnerFailure(forcedError, "Refused on purpose (create-error mode).");
        }
        SavedQuote saved = quote(text(request.quoteId(), "quoteId"))
                .orElseThrow(() -> PartnerFailure.notFound("Unknown quote."));
        Quote quote = saved.quote();
        Optional<String> different = differentFromQuote(request, saved.request());
        if (different.isPresent()) {
            throw PartnerFailure.invalid(different.get(), "does_not_match_quote",
                    "The booking does not match its quote.");
        }
        text(request.guestName(), "guestName"); // the receptionist sees it and searches by it
        Payment payment = request.payment();
        if (payment == null) {
            throw PartnerFailure.invalid("payment", "required", "payment is required.");
        }
        text(payment.paymentRef(), "payment.paymentRef");
        if (payment.amount() == null) {
            throw PartnerFailure.invalid("payment.amount", "required", "payment.amount is required.");
        }
        if (payment.paidAt() == null) {
            throw PartnerFailure.invalid("payment.paidAt", "required", "payment.paidAt is required.");
        }
        // Paid in time counts, even if the message arrives late (plan §3).
        if (payment.paidAt().isAfter(quote.expiresAt())) {
            throw new PartnerFailure("QUOTE_EXPIRED", "The quote expired before the payment was made.");
        }
        if (!payment.amount().equals(quote.price().total())) {
            throw new PartnerFailure("AMOUNT_MISMATCH", "The paid amount is not the quote total.");
        }
        Fixtures.Room room = room(quote.providerId(), quote.roomId());
        if (stock.roomsLeft(room, request.checkIn(), request.checkOut()) < request.quantity()) {
            throw new PartnerFailure("INSUFFICIENT_AVAILABILITY", "Requested quantity is unavailable.");
        }
        // Not a counter: it would start at 1 again after a restart, while CP's database keeps the old bookings.
        String ref = "bkg_%s_%s".formatted(request.checkIn().format(REF_DATE),
                UUID.randomUUID().toString().substring(0, 8));
        Booking booking = new Booking(ref, request.cpOrderId(), request.customerId(), quote.providerId(),
                quote.roomId(), quote.timeZone(), request.checkIn(), request.checkOut(), request.quantity(),
                payment.paymentRef(), payment.amount(), "PENDING_APPROVAL", 1);
        add(booking);
        return confirmation(booking);
    }

    // ---- booking.cancel

    Cancellation cancel(CancelRequest request) {
        Booking booking = byRef.get(text(request.bookingRef(), "bookingRef"));
        if (booking == null || !booking.cpOrderId.equals(request.cpOrderId())
                || !booking.customerId.equals(request.customerId())) {
            throw PartnerFailure.notFound("No such booking for this customer.");
        }
        if (request.reason() != null && request.reason().length() > 500) {
            throw PartnerFailure.invalid("reason", "too_long", "reason is at most 500 characters.");
        }
        Cancellation cancelled;
        // Checks and change under the booking's lock, the one the receptionist takes too: a booking is cancelled once,
        // with one payout and its rooms freed once, even if both cancel at the same moment.
        synchronized (booking) {
            if ("CANCELLED".equals(booking.status)) {
                return booking.cancellation(); // already cancelled: the same answer again, nothing changes
            }
            if (!booking.active()) {
                throw PartnerFailure.invalid("bookingRef", "not_cancellable", "This booking can't be cancelled.");
            }
            if (!today(booking).isBefore(booking.checkIn)) {
                throw new PartnerFailure("CANCELLATION_CLOSED", "The first stay day has started.");
            }
            booking.status = "CANCELLED";
            booking.version = booking.next(); // the reply carries the pending payout too (7e)
            booking.cancelledBy = "CUSTOMER";
            booking.cancelledAt = clock.instant();
            booking.payout = new ReturnPayout(null, "PENDING", booking.paid, null);
            stock.release(booking.held());
            cancelled = booking.cancellation();
        }
        news.cancelledByCustomer(booking);
        return cancelled;
    }

    // ---- booking.eligibility.get

    Eligibility eligibility(EligibilityRequest request) {
        Booking booking = byRef.get(text(request.bookingRef(), "bookingRef"));
        if (booking == null) {
            throw PartnerFailure.notFound("Unknown bookingRef.");
        }
        String customerId = text(request.customerId(), "customerId");
        String reason;
        if (!booking.customerId.equals(customerId)) {
            reason = "NOT_OWNER";
        } else if ("CANCELLED".equals(booking.status)) {
            reason = "BOOKING_CANCELLED";
        } else if (!"CONFIRMED".equals(booking.status)) {
            reason = "NOT_CONFIRMED";
        } else if (today(booking).isBefore(booking.checkIn)) {
            reason = "STAY_NOT_STARTED";
        } else {
            reason = null;
        }
        return new Eligibility(booking.bookingRef, customerId, booking.providerId, reason == null, booking.checkIn,
                booking.timeZone, reason, clock.instant());
    }

    // ---- For the seed, the control page and the tests

    void add(Booking booking) {
        byRef.put(booking.bookingRef, booking);
        if (booking.active()) {
            stock.hold(booking.held());
        }
    }

    void addCreated(String cpOrderId, Confirmation confirmation) {
        created.put(cpOrderId, confirmation);
    }

    void addRefused(String cpOrderId, PartnerFailure refusal) {
        refused.put(cpOrderId, refusal);
    }

    void addSeedQuote(SavedQuote quote) {
        seedQuotes.put(quote.quote().quoteId(), quote);
    }

    Optional<Booking> findByOrder(String cpOrderId) {
        return byRef.values().stream().filter(b -> b.cpOrderId.equals(cpOrderId)).findFirst();
    }

    Optional<Booking> find(String bookingRef) {
        return Optional.ofNullable(byRef.get(bookingRef));
    }

    Collection<Booking> all() {
        return byRef.values();
    }

    Fixtures.Room room(String providerId, String roomId) {
        return fixtures.provider(providerId).stream()
                .flatMap(p -> p.rooms().stream())
                .filter(r -> r.roomId().equals(roomId))
                .findFirst()
                .orElseThrow(() -> PartnerFailure.notFound("Unknown room."));
    }

    static Confirmation confirmation(Booking booking) {
        return new Confirmation(booking.bookingRef, booking.cpOrderId, booking.status, booking.paymentRef,
                booking.version, new Inventory(booking.quantity));
    }

    // ---- Helpers

    private Optional<SavedQuote> quote(String quoteId) {
        return Optional.ofNullable(seedQuotes.get(quoteId)).or(() -> catalogue.savedQuote(quoteId));
    }

    /** The booking repeats what was quoted: customer, tier, provider, room, quantity, guests and dates. The first field that differs. */
    private static Optional<String> differentFromQuote(CreateRequest booking, QuoteRequest quoted) {
        Map<String, Boolean> same = new java.util.LinkedHashMap<>();
        same.put("customerId", Objects.equals(booking.customerId(), quoted.customerId()));
        same.put("membershipTier", Objects.equals(booking.membershipTier(), quoted.membershipTier()));
        same.put("providerId", Objects.equals(booking.providerId(), quoted.providerId()));
        same.put("roomId", Objects.equals(booking.roomId(), quoted.roomId()));
        same.put("quantity", Objects.equals(booking.quantity(), quoted.quantity()));
        same.put("adults", Objects.equals(booking.adults(), quoted.adults()));
        same.put("children", Objects.equals(booking.children(), quoted.children()));
        same.put("checkIn", Objects.equals(booking.checkIn(), quoted.checkIn()));
        same.put("checkOut", Objects.equals(booking.checkOut(), quoted.checkOut()));
        return same.entrySet().stream().filter(e -> !e.getValue()).map(Map.Entry::getKey).findFirst();
    }

    /** "The first stay day has started" is midnight in the property's time zone (6c, 7d). */
    private LocalDate today(Booking booking) {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of(booking.timeZone));
    }

    private static String text(String value, String field) {
        if (value == null || value.isBlank()) {
            throw PartnerFailure.invalid(field, "required", field + " is required.");
        }
        return value;
    }
}
