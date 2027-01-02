package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Fixtures.City;
import com.roomscanner.fakepp.Fixtures.DiscountPackage;
import com.roomscanner.fakepp.Fixtures.Provider;
import com.roomscanner.fakepp.Fixtures.Room;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * PP's catalogue and quotes, as in {@code Team12_API_Contract_External.md} §4 and 7a: cities, search, a provider's
 * rooms and the quote. The filters work as agreed at Squad Meeting 2 (11 Dec): city and provider type narrow, keyword
 * words, room types and amenities score one point each, providers are ordered by their best room's score, then name.
 */
@Component
class Catalogue {

    static final Duration QUOTE_LIFETIME = Duration.ofMinutes(15);
    private static final int MAX_NIGHTS = 30;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final String CURRENCY = "USD";

    private static final Map<String, String> AMENITY_WORDS = Map.of(
            "wifi", "FREE_WIFI", "kitchen", "KITCHEN", "washing", "WASHING_MACHINE", "pets", "PETS_ALLOWED");
    private static final Map<String, String> ROOM_TYPE_WORDS = Map.of(
            "bunk", "BUNK", "single", "SINGLE_TWIN", "twin", "SINGLE_TWIN", "double", "DOUBLE");
    private static final Map<String, String> PROVIDER_TYPE_WORDS = Map.of(
            "resort", "RESORT", "hotel", "HOTEL", "motel", "MOTEL_HOSTEL", "hostel", "MOTEL_HOSTEL",
            "homestay", "HOMESTAY");

    // ---- Message bodies (the contract's field names)

    record Money(long amount, String currency) {
    }

    record SearchRequest(String providerId, String cityId, String keyword, List<String> providerTypes,
            List<String> roomTypes, List<String> amenities, LocalDate checkIn, LocalDate checkOut, String cursor,
            Integer pageSize) {
    }

    record CityList(List<City> cities) {
    }

    record SearchResult(List<ProviderSummary> providers, String nextCursor) {
    }

    record ProviderSummary(String providerId, String name, String logoUrl, String type, Double overallRating,
            List<String> amenities, List<String> roomTypes, List<RoomSummary> roomSummaries) {
    }

    record RoomSummary(String roomId, String roomType, int quantityAvailable, Money pricePerNight) {
    }

    record RoomList(List<RoomListing> rooms, String nextCursor) {
    }

    record RoomListing(String roomId, String branchId, String name, int quantityAvailable, Money pricePerNight,
            List<String> images, List<String> amenities, PremiumDiscount premiumDiscount) {
    }

    record PremiumDiscount(String packageId, String name, String type, BigDecimal value, String currency,
            LocalDate effectiveUntil) {
    }

    record QuoteRequest(String customerId, String membershipTier, String providerId, String roomId, Integer quantity,
            Integer adults, Integer children, LocalDate checkIn, LocalDate checkOut) {
    }

    /** The contract's quote (7a), with the names and images CP copies into the order. Team 11's own quote has none. */
    record Quote(String quoteId, String roomId, String providerId, String providerName, String roomName,
            String roomType, List<String> images, String timeZone, int nights, int quantityAvailable, Price price, DiscountPolicy discountPolicy, Instant expiresAt) {
    }

    record Price(Money subtotal, Money discount, Money total) {
    }

    record DiscountPolicy(String packageId, int version) {
    }

    /** A quote and what it was asked for, so the booking (#118 part B) can be checked against it. */
    record SavedQuote(Quote quote, QuoteRequest request) {
    }

    private final Fixtures fixtures;
    private final Stock stock;
    private final Modes modes;
    private final Clock clock;
    private final Map<String, SavedQuote> quotes = new ConcurrentHashMap<>();

    @Autowired
    Catalogue(Fixtures fixtures, Stock stock, Modes modes) {
        this(fixtures, stock, modes, Clock.systemUTC());
    }

    Catalogue(Fixtures fixtures, Stock stock, Modes modes, Clock clock) {
        this.fixtures = fixtures;
        this.stock = stock;
        this.modes = modes;
        this.clock = clock;
    }

    // ---- catalogue.cities.list

    CityList cities() {
        return new CityList(fixtures.cities());
    }

    // ---- catalogue.search

    SearchResult search(SearchRequest request) {
        City city = requireCity(request.cityId());
        checkStay(city, request.checkIn(), request.checkOut());
        if (modes.emptyResults()) {
            return new SearchResult(List.of(), null);
        }
        Wanted wanted = Wanted.from(request);

        record Hit(Provider provider, List<Room> rooms, int bestScore) {
        }
        List<Hit> hits = new ArrayList<>();
        for (Provider provider : fixtures.providers()) {
            if (!provider.cityId().equals(city.cityId()) || !wanted.allowsType(provider.type())) {
                continue;
            }
            List<Room> rooms = freeRooms(provider, wanted, request.checkIn(), request.checkOut());
            if (!rooms.isEmpty()) {
                hits.add(new Hit(provider, rooms, rooms.stream().mapToInt(wanted::score).max().orElse(0)));
            }
        }
        hits.sort(Comparator.comparingInt(Hit::bestScore).reversed().thenComparing(h -> h.provider().name()));

        Page page = Page.of(request.cursor(), request.pageSize(), hits.size());
        List<ProviderSummary> shown = hits.subList(page.from(), page.to()).stream()
                .map(h -> summary(h.provider(), h.rooms(), request.checkIn(), request.checkOut()))
                .toList();
        return new SearchResult(shown, page.nextCursor());
    }

    // ---- catalogue.provider.get

    RoomList providerRooms(SearchRequest request) {
        Provider provider = fixtures.provider(text(request.providerId(), "providerId"))
                .orElseThrow(() -> PartnerFailure.notFound("Unknown provider."));
        City city = requireCity(request.cityId());
        checkStay(city, request.checkIn(), request.checkOut());
        Wanted wanted = Wanted.from(request);
        // The same filters as the search: another city or provider type leaves no rooms, not an error.
        if (modes.emptyResults() || !provider.cityId().equals(city.cityId()) || !wanted.allowsType(provider.type())) {
            return new RoomList(List.of(), null);
        }
        // cursor and pageSize are accepted but ignored: every matching room comes in one reply (contract §4).
        List<RoomListing> shown = freeRooms(provider, wanted, request.checkIn(), request.checkOut()).stream()
                .map(r -> new RoomListing(r.roomId(), branchOf(provider), r.name(),
                        stock.roomsLeft(r, request.checkIn(), request.checkOut()), usd(r.priceCents()),
                        List.of(imageOf(r)), r.amenities(), discountOf(r)))
                .toList();
        return new RoomList(shown, null);
    }

    // ---- booking.quote.create

    Quote quote(QuoteRequest request) {
        Provider provider = fixtures.provider(text(request.providerId(), "providerId"))
                .orElseThrow(() -> PartnerFailure.notFound("Unknown provider."));
        Room room = provider.rooms().stream()
                .filter(r -> r.roomId().equals(text(request.roomId(), "roomId")))
                .findFirst()
                .orElseThrow(() -> PartnerFailure.notFound("Unknown room."));
        text(request.customerId(), "customerId");
        boolean premium = switch (text(request.membershipTier(), "membershipTier")) {
            case "PREMIUM" -> true;
            case "STANDARD" -> false;
            default -> throw PartnerFailure.invalid("membershipTier", "unknown_code",
                    "membershipTier must be STANDARD or PREMIUM.");
        };
        City city = requireCity(provider.cityId());
        int nights = checkStay(city, request.checkIn(), request.checkOut());
        int quantity = count(request.quantity(), "quantity");
        int adults = count(request.adults(), "adults");
        int children = count(request.children(), "children");
        if (quantity < 1 || quantity > adults + children) {
            throw PartnerFailure.invalid("quantity", "out_of_range",
                    "quantity must be at least 1 and at most adults + children.");
        }
        int left = stock.roomsLeft(room, request.checkIn(), request.checkOut());
        if (quantity > left) {
            throw new PartnerFailure("INSUFFICIENT_AVAILABILITY", "Not enough rooms are free for these dates.");
        }

        long subtotal = room.priceCents() * nights * quantity;
        Optional<DiscountPackage> applied = premium ? activePackage(room) : Optional.empty();
        long discount = applied.map(p -> discountOn(p, subtotal)).orElse(0L);
        Quote quote = new Quote("qte_fake_" + UUID.randomUUID().toString().substring(0, 8), room.roomId(),
                provider.providerId(), provider.name(), room.name(), room.roomType(), List.of(imageOf(room)),
                city.timeZone(), nights, left,
                new Price(usd(subtotal), usd(discount), usd(subtotal - discount)),
                applied.map(p -> new DiscountPolicy(p.packageId(), p.version())).orElse(null),
                clock.instant().plus(QUOTE_LIFETIME));
        quotes.put(quote.quoteId(), new SavedQuote(quote, request));
        return quote;
    }

    Optional<SavedQuote> savedQuote(String quoteId) {
        return Optional.ofNullable(quotes.get(quoteId));
    }

    int quoteCount() {
        return quotes.size();
    }

    // ---- Helpers

    /** What the filters and the typed keyword ask for. City and provider type narrow; the rest only scores. */
    private record Wanted(Set<String> providerTypes, Set<String> roomTypes, Set<String> amenities) {

        static Wanted from(SearchRequest request) {
            Set<String> providerTypes = known(request.providerTypes(), PROVIDER_TYPE_WORDS, "providerTypes");
            Set<String> roomTypes = known(request.roomTypes(), ROOM_TYPE_WORDS, "roomTypes");
            Set<String> amenities = known(request.amenities(), AMENITY_WORDS, "amenities");
            if (request.keyword() != null) {
                for (String word : request.keyword().toLowerCase(Locale.ROOT).split("\\W+")) {
                    addIfKnown(providerTypes, PROVIDER_TYPE_WORDS, word);
                    addIfKnown(roomTypes, ROOM_TYPE_WORDS, word);
                    addIfKnown(amenities, AMENITY_WORDS, word);
                }
            }
            return new Wanted(providerTypes, roomTypes, amenities);
        }

        /** Only the contract's codes (Shared rules): an unknown one is refused, not silently ignored. */
        private static Set<String> known(List<String> asked, Map<String, String> words, String field) {
            Set<String> codes = new HashSet<>(orEmpty(asked));
            for (String code : codes) {
                if (!words.containsValue(code)) {
                    throw PartnerFailure.invalid(field, "unknown_code", field + " has a code the contract doesn't know.");
                }
            }
            return codes;
        }

        private static void addIfKnown(Set<String> into, Map<String, String> words, String word) {
            String code = words.get(word);
            if (code != null) {
                into.add(code);
            }
        }

        boolean allowsType(String providerType) {
            return providerTypes.isEmpty() || providerTypes.contains(providerType);
        }

        /** Without room filters every room is kept; with them, a room must match at least one (OR). */
        boolean keeps(Room room) {
            return roomTypes.isEmpty() && amenities.isEmpty() || score(room) > 0;
        }

        int score(Room room) {
            int matchedAmenities = (int) room.amenities().stream().filter(amenities::contains).count();
            return (roomTypes.contains(room.roomType()) ? 1 : 0) + matchedAmenities;
        }
    }

    /** {@code nextCursor} is opaque to CP: base64 of the next offset. */
    private record Page(int from, int to, String nextCursor) {

        static Page of(String cursor, Integer pageSize, int total) {
            int size = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
            if (size < 1 || size > 50) {
                throw PartnerFailure.invalid("pageSize", "out_of_range", "pageSize must be from 1 to 50.");
            }
            int from = Math.min(offset(cursor), total);
            int to = (int) Math.min(total, (long) from + size);
            return new Page(from, to, to < total ? encode(to) : null);
        }

        private static int offset(String cursor) {
            if (cursor == null || cursor.isEmpty()) {
                return 0;
            }
            try {
                String text = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                if (!text.startsWith("offset:")) {
                    throw new IllegalArgumentException();
                }
                int offset = Integer.parseInt(text.substring("offset:".length()));
                if (offset < 0) {
                    throw new IllegalArgumentException();
                }
                return offset;
            } catch (IllegalArgumentException e) {
                throw PartnerFailure.invalid("cursor", "invalid", "Unknown cursor.");
            }
        }

        private static String encode(int offset) {
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(("offset:" + offset).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** The provider's rooms that fit the filters and are free on every night of the stay. */
    private List<Room> freeRooms(Provider provider, Wanted wanted, LocalDate checkIn, LocalDate checkOut) {
        return provider.rooms().stream()
                .filter(wanted::keeps)
                .filter(r -> stock.roomsLeft(r, checkIn, checkOut) > 0)
                .toList();
    }

    private ProviderSummary summary(Provider provider, List<Room> shown, LocalDate checkIn, LocalDate checkOut) {
        return new ProviderSummary(provider.providerId(), provider.name(),
                "https://cdn.roomscanner.example/logos/" + provider.providerId() + ".png", provider.type(),
                provider.overallRating(),
                provider.rooms().stream().flatMap(r -> r.amenities().stream()).distinct().toList(),
                provider.rooms().stream().map(Room::roomType).distinct().toList(),
                shown.stream()
                        .map(r -> new RoomSummary(r.roomId(), r.roomType(), stock.roomsLeft(r, checkIn, checkOut),
                                usd(r.priceCents())))
                        .toList());
    }

    private PremiumDiscount discountOf(Room room) {
        return activePackage(room)
                .map(p -> new PremiumDiscount(p.packageId(), p.name(), p.type(), p.value(), p.currency(),
                        p.effectiveUntil()))
                .orElse(null);
    }

    private Optional<DiscountPackage> activePackage(Room room) {
        if (room.packageId() == null) {
            return Optional.empty();
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of("UTC"));
        return fixtures.discountPackage(room.packageId())
                .filter(p -> p.effectiveUntil() == null || !p.effectiveUntil().isBefore(today));
    }

    /** PERCENT is rounded half up to the cent (contract Conventions); FIXED is taken once, at most the subtotal. */
    private static long discountOn(DiscountPackage discountPackage, long subtotal) {
        if ("PERCENT".equals(discountPackage.type())) {
            return BigDecimal.valueOf(subtotal).multiply(discountPackage.value())
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
        }
        return Math.min(subtotal, discountPackage.value().longValueExact());
    }

    /** Checks the stay and returns the number of nights. "Today" is today in the city's time zone. */
    private int checkStay(City city, LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null) {
            throw PartnerFailure.invalid("checkIn", "required", "checkIn is required.");
        }
        if (checkOut == null) {
            throw PartnerFailure.invalid("checkOut", "required", "checkOut is required.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw PartnerFailure.invalid("checkOut", "before_check_in", "checkOut must be after checkIn.");
        }
        if (checkIn.isBefore(LocalDate.ofInstant(clock.instant(), ZoneId.of(city.timeZone())))) {
            throw PartnerFailure.invalid("checkIn", "in_the_past", "checkIn can't be in the past.");
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (nights > MAX_NIGHTS) {
            throw PartnerFailure.invalid("checkOut", "too_many_nights", "A stay is at most 30 nights.");
        }
        return (int) nights;
    }

    private City requireCity(String cityId) {
        if (cityId == null || cityId.isBlank()) {
            throw PartnerFailure.invalid("cityId", "required", "cityId is required.");
        }
        return fixtures.city(cityId).orElseThrow(() -> PartnerFailure.notFound("Unknown city."));
    }

    private static String text(String value, String field) {
        if (value == null || value.isBlank()) {
            throw PartnerFailure.invalid(field, "required", field + " is required.");
        }
        return value;
    }

    private static int count(Integer value, String field) {
        if (value == null || value < 0) {
            throw PartnerFailure.invalid(field, "out_of_range", field + " must be zero or more.");
        }
        return value;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list.stream().filter(Objects::nonNull).toList();
    }

    private static String branchOf(Provider provider) {
        return "br_" + provider.providerId().substring(provider.providerId().length() - 2);
    }

    private static String imageOf(Room room) {
        return "https://cdn.roomscanner.example/rooms/" + room.roomId() + ".jpg";
    }

    private static Money usd(long cents) {
        return new Money(cents, CURRENCY);
    }
}
