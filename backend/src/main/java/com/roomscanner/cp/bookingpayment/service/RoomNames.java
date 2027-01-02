package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.Room;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * The provider name, room name, room type and images an order keeps. PP's quote may leave them out (Team 11's own
 * contract doesn't have them), so they are then read from PP's search and room list: the same answers the customer
 * just saw. Rules: docs/backend/79-orders-and-bookings.md §4.
 */
@Component
class RoomNames {

    private static final int PAGE_SIZE = 50; // the most PP allows
    /** No new call after this, however many pages a city has. The customer has already waited for the quote. */
    private static final Duration MAX_WAIT = Duration.ofSeconds(5);

    private static final Logger log = LoggerFactory.getLogger(RoomNames.class);

    private final PartnerClient partner;
    private final SearchApi search;
    private final Clock clock;

    RoomNames(PartnerClient partner, SearchApi search, Clock clock) {
        this.partner = partner;
        this.search = search;
        this.clock = clock;
    }

    static boolean missingIn(Quote quote) {
        return isBlank(quote.providerName()) || isBlank(quote.roomName()) || isBlank(quote.roomType())
                || quote.images() == null;
    }

    /**
     * The quote with its missing names filled in. What can't be found stays missing, and the caller refuses the quote.
     * Only 504 PARTNER_TIMEOUT is passed on: the customer can try that again.
     *
     * @param searchedCity the city the customer searched in, asked first; null when the browser didn't send it
     */
    Quote complete(Quote quote, String searchedCity, LocalDate checkIn, LocalDate checkOut) {
        if (!missingIn(quote)) {
            return quote;
        }
        try {
            Instant stopAt = clock.instant().plus(MAX_WAIT);
            for (String city : citiesOf(quote, searchedCity)) {
                String cursor = null;
                Set<String> asked = new HashSet<>();
                do {
                    checkTime(stopAt);
                    SearchResult result = partner.search(query(city, checkIn, checkOut, cursor));
                    for (ProviderSummary provider : result.providers()) {
                        RoomSummary summary = roomOf(provider, quote);
                        if (summary != null) {
                            return filled(quote, provider, summary, roomsFor(quote, city, checkIn, checkOut, stopAt));
                        }
                    }
                    cursor = result.nextCursor();
                } while (cursor != null && asked.add(cursor)); // a cursor that comes back would only repeat its pages
            }
        } catch (ApiException e) {
            if (CommonErrorCodes.PARTNER_TIMEOUT.equals(e.code())) {
                throw e;
            }
            log.warn("Could not look up the names for quote {}", quote.quoteId(), e);
        } catch (RuntimeException e) {
            log.warn("Could not look up the names for quote {}", quote.quoteId(), e);
        }
        return quote;
    }

    /**
     * The quote doesn't name its city, only the time zone, and all Vietnamese cities have the same one. The city of the
     * customer's search is nearly always the right one. It comes from the browser, so it only counts when it is one of
     * these cities.
     */
    private List<String> citiesOf(Quote quote, String searchedCity) {
        List<String> cities = new ArrayList<>(search.citiesIn(ZoneId.of(quote.timeZone())));
        if (cities.remove(searchedCity)) {
            cities.addFirst(searchedCity);
        }
        return cities;
    }

    /** PP's room list, or nothing when the quote already has what only that list knows. */
    private List<Room> roomsFor(Quote quote, String city, LocalDate checkIn, LocalDate checkOut, Instant stopAt) {
        if (!isBlank(quote.roomName()) && quote.images() != null) {
            return List.of();
        }
        checkTime(stopAt);
        return partner.providerRooms(quote.providerId(), query(city, checkIn, checkOut, null)).rooms();
    }

    private void checkTime(Instant stopAt) {
        if (!clock.instant().isBefore(stopAt)) {
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, CommonErrorCodes.PARTNER_TIMEOUT,
                    "The accommodation partner took too long to answer. Please try again.");
        }
    }

    /** The quoted room in this search result, or null. A provider's branch in another city has other rooms. */
    private static RoomSummary roomOf(ProviderSummary provider, Quote quote) {
        if (!quote.providerId().equals(provider.providerId())) {
            return null;
        }
        return provider.roomSummaries().stream()
                .filter(room -> quote.roomId().equals(room.roomId())).findFirst().orElse(null);
    }

    private static Quote filled(Quote quote, ProviderSummary provider, RoomSummary summary, List<Room> rooms) {
        Room room = rooms.stream().filter(r -> quote.roomId().equals(r.roomId())).findFirst().orElse(null);
        return new Quote(quote.quoteId(), quote.roomId(), quote.providerId(),
                isBlank(quote.providerName()) ? provider.name() : quote.providerName(),
                isBlank(quote.roomName()) && room != null ? room.name() : quote.roomName(),
                isBlank(quote.roomType()) ? summary.roomType() : quote.roomType(),
                quote.images() == null && room != null ? room.images() : quote.images(),
                quote.timeZone(), quote.nights(), quote.quantityAvailable(), quote.price(), quote.discountPolicy(),
                quote.expiresAt());
    }

    private static SearchQuery query(String city, LocalDate checkIn, LocalDate checkOut, String cursor) {
        return new SearchQuery(city, null, List.of(), List.of(), List.of(), checkIn, checkOut, cursor, PAGE_SIZE);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
