package com.roomscanner.cp.shared.partner;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes.BookingOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.PayoutOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.SavedBookings.SavedBooking;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Answers for the Provider Portal from fixed data, so search and booking work before the Kafka link exists
 * (Sprint 4). The providers are the seed plan's (#32). The room ids, the package id and the USD prices are Team 11's
 * (their answer B1 of 21 Dec), and the fake Provider Portal (#118) must use the same ones.
 *
 * <p>It keeps quotes and bookings in memory only (after a restart it refuses a booking for an older quote), and does not
 * reduce the rooms left when one is booked. A booking must repeat its quote's customer, tier, room, quantity, guests and
 * dates, or it is refused with {@code 400 INVALID_REQUEST}, so a wrong booking command from #79 fails here and not only
 * at the real Provider Portal.
 *
 * <p>It also plays the receptionist and Team 11's payout job (#120): every booking is confirmed after a while, every
 * cancellation is accepted, and the money comes back a little later. A booking it doesn't know (the seed's, or one from
 * before a restart) is not cancelled and never confirmed. Only "may this customer review?" also works for those: the
 * answer comes from CP's own copy ({@link SavedBookings}, #127).
 */
@Component
@ConditionalOnProperty(name = "cp.partner.client", havingValue = "stub", matchIfMissing = true)
class StubPartnerClient implements PartnerClient {

    private static final Duration QUOTE_LIFETIME = Duration.ofMinutes(15);
    private static final int MAX_NIGHTS = 30;
    private static final String PACKAGE_ID = "c0000000-0000-4000-8000-000000000004";
    private static final int PACKAGE_PERCENT = 10;

    /** Team 11's whole list, the same as our city table. Only the first four have stays here. */
    private static final List<City> CITIES = List.of(
            new City("VN-HCM", "Ho Chi Minh City", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-VTR", "Viet Tri", "VN", "Asia/Ho_Chi_Minh"),
            new City("AU-SYD", "Sydney", "AU", "Australia/Sydney"),
            new City("AU-MEL", "Melbourne", "AU", "Australia/Melbourne"),
            new City("VN-HAN", "Hanoi", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-DAD", "Da Nang", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-HOI", "Hoi An", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-HUE", "Hue", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-NHA", "Nha Trang", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-HLG", "Ha Long", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-DLI", "Da Lat", "VN", "Asia/Ho_Chi_Minh"),
            new City("VN-PQC", "Phu Quoc", "VN", "Asia/Ho_Chi_Minh"),
            new City("AU-BNE", "Brisbane", "AU", "Australia/Brisbane"),
            new City("AU-OOL", "Gold Coast", "AU", "Australia/Brisbane"),
            new City("AU-CNS", "Cairns", "AU", "Australia/Brisbane"),
            new City("AU-PER", "Perth", "AU", "Australia/Perth"),
            new City("AU-ADL", "Adelaide", "AU", "Australia/Adelaide"),
            new City("AU-CBR", "Canberra", "AU", "Australia/Sydney"),
            new City("AU-HBA", "Hobart", "AU", "Australia/Hobart"),
            new City("AU-DRW", "Darwin", "AU", "Australia/Darwin"));

    private record StubRoom(String roomId, String name, String roomType, int stock, Money pricePerNight,
            List<String> amenities, boolean discounted) {
    }

    private record StubProvider(String providerId, String name, String type, String cityId, List<StubRoom> rooms) {
    }

    private static final List<StubProvider> PROVIDERS = List.of(
            new StubProvider("a0000000-0000-4000-8000-000000000001", "Saigon River Boutique", "HOTEL", "VN-HCM", List.of(
                    room("b0000000-0000-4000-8000-000000000001", "Single/Twin Bed", "SINGLE_TWIN", 3, 7_000, false,
                            "FREE_WIFI"),
                    // Only one of these, for testing "sold out". Ours alone: Team 11 has no such room.
                    room("b0000000-0000-4000-8000-000000000099", "Double Bed", "DOUBLE", 1, 8_200, false,
                            "FREE_WIFI"))),
            new StubProvider("a0000000-0000-4000-8000-000000000002", "Ben Thanh Guesthouse", "HOMESTAY", "VN-HCM",
                    List.of(room("b0000000-0000-4000-8000-000000000002", "Bunk Bed", "BUNK", 6, 3_700, false,
                            "FREE_WIFI", "KITCHEN", "WASHING_MACHINE"))),
            new StubProvider("a0000000-0000-4000-8000-000000000003", "Harborview Hostel", "MOTEL_HOSTEL", "AU-SYD",
                    List.of(room("b0000000-0000-4000-8000-000000000003", "Single/Twin Bed", "SINGLE_TWIN", 4, 7_800,
                            false, "FREE_WIFI", "KITCHEN"))),
            new StubProvider("a0000000-0000-4000-8000-000000000004", "Bondi Coast Suites", "RESORT", "AU-SYD",
                    List.of(room("b0000000-0000-4000-8000-000000000004", "Double Bed", "DOUBLE", 2, 16_000, true,
                            "FREE_WIFI", "PETS_ALLOWED"))),
            new StubProvider("a0000000-0000-4000-8000-000000000005", "Yarra Laneway Inn", "HOTEL", "AU-MEL",
                    List.of(room("b0000000-0000-4000-8000-000000000005", "Double Bed", "DOUBLE", 2, 12_300, false,
                            "FREE_WIFI"))),
            new StubProvider("a0000000-0000-4000-8000-000000000012", "Hung Temple Hotel", "HOTEL", "VN-VTR",
                    List.of(room("b0000000-0000-4000-8000-000000000012", "Single/Twin Bed", "SINGLE_TWIN", 5, 2_900,
                            false))));

    private static final Map<String, String> AMENITY_WORDS = Map.of(
            "wifi", "FREE_WIFI", "kitchen", "KITCHEN", "washing", "WASHING_MACHINE", "pets", "PETS_ALLOWED");
    private static final Map<String, String> ROOM_TYPE_WORDS = Map.of(
            "bunk", "BUNK", "single", "SINGLE_TWIN", "twin", "SINGLE_TWIN", "double", "DOUBLE");
    private static final Map<String, String> PROVIDER_TYPE_WORDS = Map.of(
            "resort", "RESORT", "hotel", "HOTEL", "motel", "MOTEL_HOSTEL", "hostel", "MOTEL_HOSTEL",
            "homestay", "HOMESTAY");

    private static final Logger log = LoggerFactory.getLogger(StubPartnerClient.class);

    /** A booking as PP would have it: {@code version} goes up with every change, and nothing follows a cancellation. */
    private record Booked(BookingRequest request, BookingConfirmation answer, String status, long version) {

        Booked next(String newStatus) {
            return "CANCELLED".equals(status) ? this : new Booked(request, answer, newStatus, version + 1);
        }

        String paymentRef() {
            return request.payment().paymentRef();
        }
    }

    private final Clock clock;
    private final BookingReplies replies;
    private final BookingOutcomes outcomes;
    private final SavedBookings saved;
    private final PlatformTransactionManager transactions;
    private final TaskScheduler scheduler;
    private final Duration confirmAfter;
    private final Duration payoutAfter;
    private final Map<String, Quote> quotes = new ConcurrentHashMap<>();
    // What each quote was asked for, so a booking can be checked against it.
    private final Map<String, QuoteRequest> quoteRequests = new ConcurrentHashMap<>();
    private final Map<UUID, Booked> bookings = new ConcurrentHashMap<>();

    StubPartnerClient(Clock clock, BookingReplies replies, BookingOutcomes outcomes, SavedBookings saved,
            PlatformTransactionManager transactions, TaskScheduler scheduler,
            @Value("${cp.partner.stub.confirm-after:10s}") Duration confirmAfter,
            @Value("${cp.partner.stub.payout-after:5s}") Duration payoutAfter) {
        this.clock = clock;
        this.replies = replies;
        this.outcomes = outcomes;
        this.saved = saved;
        this.transactions = transactions;
        this.scheduler = scheduler;
        this.confirmAfter = confirmAfter;
        this.payoutAfter = payoutAfter;
    }

    @Override
    public List<City> cities() {
        return CITIES;
    }

    @Override
    public SearchResult search(SearchQuery query) {
        City city = requireCity(query.cityId());
        checkStay(city, query.checkIn(), query.checkOut());
        Wanted wanted = Wanted.from(query);

        record Hit(StubProvider provider, int bestScore) {
        }
        List<ProviderSummary> matches = PROVIDERS.stream()
                .filter(p -> p.cityId().equals(query.cityId()))
                .filter(p -> wanted.providerTypes.isEmpty() || wanted.providerTypes.contains(p.type()))
                .map(p -> new Hit(p, p.rooms().stream().mapToInt(wanted::score).max().orElse(0)))
                .filter(hit -> !wanted.hasRoomFilters() || hit.bestScore() > 0)
                .sorted(Comparator.comparingInt(Hit::bestScore).reversed()
                        .thenComparing(hit -> hit.provider().name()))
                .map(hit -> summary(hit.provider(), wanted))
                .toList();

        int from = offset(query.cursor());
        if (from >= matches.size()) {
            return new SearchResult(List.of(), null); // past the end: checked first, so from + size can't overflow
        }
        int to = Math.min(matches.size(), from + pageSize(query));
        String next = to < matches.size() ? String.valueOf(to) : null;
        return new SearchResult(matches.subList(from, to), next);
    }

    @Override
    public RoomList providerRooms(String providerId, SearchQuery query) {
        StubProvider provider = PROVIDERS.stream()
                .filter(p -> p.providerId().equals(providerId))
                .findFirst()
                .orElseThrow(() -> notFound("Unknown provider."));
        // The dates are checked in the searched city, as the search did: near midnight the provider's own city can
        // already be on the next day, and a valid query must still give an empty list, not 400 (Minh, PR #110).
        checkStay(requireCity(query.cityId()), query.checkIn(), query.checkOut());
        Wanted wanted = Wanted.from(query);
        // The room list takes the search's filters (External §4): a city or provider type that doesn't match
        // this provider leaves no rooms, not an error (Tài, card #72, 21 Dec).
        boolean otherCity = !provider.cityId().equals(query.cityId());
        boolean otherType = !wanted.providerTypes.isEmpty() && !wanted.providerTypes.contains(provider.type());
        if (otherCity || otherType) {
            return new RoomList(List.of(), null);
        }

        List<Room> rooms = provider.rooms().stream()
                .filter(r -> !wanted.hasRoomFilters() || wanted.score(r) > 0)
                .map(r -> new Room(r.roomId(), "br_" + provider.providerId().substring(34), r.name(), r.stock(),
                        r.pricePerNight(), List.of(imageOf(r)),
                        r.amenities(), r.discounted()
                                ? new PremiumDiscount(PACKAGE_ID, "Premium 10%", "PERCENT",
                                        BigDecimal.valueOf(PACKAGE_PERCENT), null, null)
                                : null))
                .toList();

        int from = offset(query.cursor());
        if (from >= rooms.size()) {
            return new RoomList(List.of(), null); // past the end: checked first, so from + size can't overflow
        }
        int to = Math.min(rooms.size(), from + pageSize(query));
        String next = to < rooms.size() ? String.valueOf(to) : null;
        return new RoomList(rooms.subList(from, to), next);
    }

    @Override
    public Quote quote(QuoteRequest request) {
        StubProvider provider = PROVIDERS.stream()
                .filter(p -> p.providerId().equals(request.providerId()))
                .findFirst()
                .orElseThrow(() -> notFound("Unknown provider."));
        StubRoom room = provider.rooms().stream()
                .filter(r -> r.roomId().equals(request.roomId()))
                .findFirst()
                .orElseThrow(() -> notFound("Unknown room."));
        City city = requireCity(provider.cityId());
        int nights = checkStay(city, request.checkIn(), request.checkOut());
        if (request.quantity() < 1 || request.quantity() > request.adults() + request.children()) {
            throw invalid("quantity must be at least 1 and at most adults + children.");
        }
        if (request.quantity() > room.stock()) {
            throw conflict("INSUFFICIENT_AVAILABILITY", "Not enough rooms are free for these dates.");
        }

        String currency = room.pricePerNight().currency();
        long subtotal = room.pricePerNight().amount() * nights * request.quantity();
        boolean discounted = room.discounted() && request.membershipTier() == Tier.PREMIUM;
        long discount = discounted ? percentOf(subtotal, PACKAGE_PERCENT) : 0;

        Quote quote = new Quote("qte_dev_" + UUID.randomUUID().toString().substring(0, 8), room.roomId(),
                provider.providerId(), provider.name(), room.name(), room.roomType(), List.of(imageOf(room)),
                city.timeZone(), nights, room.stock(),
                new Price(new Money(subtotal, currency), new Money(discount, currency),
                        new Money(subtotal - discount, currency)),
                discounted ? new DiscountPolicy(PACKAGE_ID, 1) : null,
                clock.instant().plus(QUOTE_LIFETIME));
        quotes.put(quote.quoteId(), quote);
        quoteRequests.put(quote.quoteId(), request);
        return quote;
    }

    /**
     * Answers right after the payment is committed, never before. Nothing is saved for it: if the backend stops exactly in
     * between, the order stays open. With Kafka the message is saved together with the payment, so that can't happen.
     */
    @Override
    public Optional<UUID> sendBooking(BookingRequest request) {
        afterCommit(() -> answer(request));
        return Optional.empty();
    }

    private void answer(BookingRequest request) {
        UUID order = request.cpOrderId();
        BookingConfirmation booking;
        try {
            booking = book(request);
        } catch (ApiException refusal) {
            tell(order, () -> replies.refused(order, refusal.code()));
            return;
        }
        tell(order, () -> replies.accepted(order, booking));
        later(confirmAfter, () -> confirm(order));
    }

    private void confirm(UUID order) {
        Booked booking = bookings.computeIfPresent(order, (id, booked) -> booked.next("CONFIRMED"));
        if ("CONFIRMED".equals(booking.status())) {
            tell(order, () -> outcomes.booking(new BookingOutcome(newId("out"), booking.answer().bookingRef(), order,
                    booking.version(), "CONFIRMED", null, null, booking.paymentRef(), clock.instant())));
        }
    }

    @Override
    public Eligibility reviewEligibility(UUID customerId, String bookingRef) {
        SavedBooking booking = saved.byRef(bookingRef).orElseThrow(() -> notFound("Unknown booking."));
        Instant now = clock.instant(); // once, so the reason and the time of the check always agree
        String reason = whyNotReviewable(booking, customerId, now);
        return new Eligibility(booking.bookingRef(), customerId, booking.providerId(), reason == null,
                booking.checkIn(), booking.timeZone(), reason, now);
    }

    private static String whyNotReviewable(SavedBooking booking, UUID customerId, Instant now) {
        if (!booking.customerId().equals(customerId)) {
            return "NOT_OWNER";
        }
        if ("CANCELLED".equals(booking.status())) {
            return "BOOKING_CANCELLED";
        }
        if (!"CONFIRMED".equals(booking.status())) {
            return "NOT_CONFIRMED";
        }
        LocalDate today = LocalDate.ofInstant(now, ZoneId.of(booking.timeZone()));
        return today.isBefore(booking.checkIn()) ? "STAY_NOT_STARTED" : null;
    }

    /** Answers right after the request is committed, never before. */
    @Override
    public Optional<UUID> sendCancel(CancelRequest request) {
        afterCommit(() -> cancel(request.cpOrderId()));
        return Optional.empty();
    }

    private void cancel(UUID order) {
        Booked booking = bookings.computeIfPresent(order, (id, booked) -> booked.next("CANCELLED"));
        if (booking == null) {
            tell(order, () -> replies.cancelRefused(order, "NOT_FOUND"));
            return;
        }
        String bookingRef = booking.answer().bookingRef();
        Money amount = booking.request().payment().amount();
        tell(order, () -> replies.cancelled(order, new CancelConfirmation(bookingRef, "CANCELLED", "CUSTOMER",
                clock.instant(), booking.paymentRef(), booking.version(),
                new ReturnPayout(null, "PENDING", amount, null))));
        later(payoutAfter, () -> tell(order, () -> outcomes.payout(new PayoutOutcome(newId("out"), bookingRef, order,
                booking.version() + 1, booking.paymentRef(),
                new ReturnPayout(newId("po"), "SUCCEEDED", amount, null), clock.instant()))));
    }

    private static void afterCommit(Runnable work) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                work.run();
            }
        });
    }

    private void later(Duration delay, Runnable work) {
        scheduler.schedule(work, clock.instant().plus(delay));
    }

    private void tell(UUID order, Runnable news) {
        // A transaction of its own: the caller's one is already committed here, so joining it would save nothing.
        TransactionTemplate separate = new TransactionTemplate(transactions);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            separate.executeWithoutResult(open -> news.run());
        } catch (RuntimeException e) {
            // The payment or the cancel request is saved, so whoever sent it must not get an error.
            log.error("The stub's news about order {} could not be saved", order, e);
        }
    }

    private static String newId(String kind) {
        return kind + "_dev_" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** The same order again returns the same booking. */
    BookingConfirmation book(BookingRequest request) {
        return bookings.computeIfAbsent(request.cpOrderId(),
                id -> new Booked(request, newBooking(request), "PENDING_APPROVAL", 1)).answer();
    }

    private BookingConfirmation newBooking(BookingRequest request) {
        Quote quote = quotes.get(request.quoteId());
        if (quote == null) {
            throw notFound("Unknown quote.");
        }
        if (!matchesQuote(request, quoteRequests.get(request.quoteId()))) {
            throw invalid("The booking does not match its quote.");
        }
        Instant paidAt = request.payment().paidAt();
        if (paidAt.isAfter(quote.expiresAt())) {
            throw conflict("QUOTE_EXPIRED", "The quote expired before the payment was made.");
        }
        if (!request.payment().amount().equals(quote.price().total())) {
            throw conflict("AMOUNT_MISMATCH", "The paid amount is not the quote total.");
        }
        // Not a counter: it would start at 1 again after a restart, and the database keeps the old bookings.
        String bookingRef = "bkg_%s_%s".formatted(request.checkIn().format(DateTimeFormatter.BASIC_ISO_DATE),
                UUID.randomUUID().toString().substring(0, 8));
        return new BookingConfirmation(bookingRef, request.cpOrderId(), "PENDING_APPROVAL",
                request.payment().paymentRef(), 1, new Inventory(request.quantity()));
    }

    private static boolean matchesQuote(BookingRequest booking, QuoteRequest quoted) {
        return booking.customerId().equals(quoted.customerId())
                && booking.membershipTier() == quoted.membershipTier()
                && booking.providerId().equals(quoted.providerId())
                && booking.roomId().equals(quoted.roomId())
                && booking.quantity() == quoted.quantity()
                && booking.adults() == quoted.adults()
                && booking.children() == quoted.children()
                && booking.checkIn().equals(quoted.checkIn())
                && booking.checkOut().equals(quoted.checkOut());
    }

    /** What the filters and the typed keyword ask for. City and provider type narrow; the rest only scores. */
    private record Wanted(Set<String> providerTypes, Set<String> roomTypes, Set<String> amenities) {

        static Wanted from(SearchQuery query) {
            Set<String> providerTypes = new HashSet<>(query.providerTypes());
            Set<String> roomTypes = new HashSet<>(query.roomTypes());
            Set<String> amenities = new HashSet<>(query.amenities());
            if (query.keyword() != null) {
                for (String word : query.keyword().toLowerCase(Locale.ROOT).split("\\W+")) {
                    addIfKnown(providerTypes, PROVIDER_TYPE_WORDS, word);
                    addIfKnown(roomTypes, ROOM_TYPE_WORDS, word);
                    addIfKnown(amenities, AMENITY_WORDS, word);
                }
            }
            return new Wanted(providerTypes, roomTypes, amenities);
        }

        private static void addIfKnown(Set<String> into, Map<String, String> words, String word) {
            String code = words.get(word);
            if (code != null) {
                into.add(code);
            }
        }

        boolean hasRoomFilters() {
            return !roomTypes.isEmpty() || !amenities.isEmpty();
        }

        int score(StubRoom room) {
            int matchedAmenities = (int) room.amenities().stream().filter(amenities::contains).count();
            return (roomTypes.contains(room.roomType()) ? 1 : 0) + matchedAmenities;
        }
    }

    private static ProviderSummary summary(StubProvider provider, Wanted wanted) {
        List<StubRoom> shown = provider.rooms().stream()
                .filter(r -> !wanted.hasRoomFilters() || wanted.score(r) > 0)
                .toList();
        return new ProviderSummary(provider.providerId(), provider.name(),
                "https://cdn.roomscanner.example/logos/" + provider.providerId() + ".png", provider.type(), null,
                provider.rooms().stream().flatMap(r -> r.amenities().stream()).distinct().toList(),
                provider.rooms().stream().map(StubRoom::roomType).distinct().toList(),
                shown.stream()
                        .map(r -> new RoomSummary(r.roomId(), r.roomType(), r.stock(), r.pricePerNight()))
                        .toList());
    }

    private static String imageOf(StubRoom room) {
        return "https://cdn.roomscanner.example/rooms/" + room.roomId() + ".jpg";
    }

    private static StubRoom room(String id, String name, String type, int stock, long usdCents,
            boolean discounted, String... amenities) {
        return new StubRoom(id, name, type, stock, new Money(usdCents, "USD"), List.of(amenities), discounted);
    }

    /** Checks the stay and returns the number of nights. */
    private int checkStay(City city, LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw invalid("checkOut must be after checkIn.");
        }
        if (checkIn.isBefore(LocalDate.ofInstant(clock.instant(), ZoneId.of(city.timeZone())))) {
            throw invalid("checkIn can't be in the past.");
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (nights > MAX_NIGHTS) {
            throw invalid("A stay is at most 30 nights.");
        }
        return (int) nights;
    }

    private static City requireCity(String cityId) {
        return CITIES.stream()
                .filter(c -> c.cityId().equals(cityId))
                .findFirst()
                .orElseThrow(() -> notFound("Unknown city."));
    }

    private static int pageSize(SearchQuery query) {
        return query.pageSize() > 0 ? query.pageSize() : 20;
    }

    private static int offset(String cursor) {
        if (cursor == null) {
            return 0;
        }
        try {
            int from = Integer.parseInt(cursor);
            if (from >= 0) {
                return from;
            }
        } catch (NumberFormatException e) {
            // not a number: refused below, like a negative one
        }
        throw invalid("Unknown cursor.");
    }

    /** Half up to the cent, as the contract says. */
    private static long percentOf(long cents, int percent) {
        return (cents * percent + 50) / 100;
    }

    private static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
