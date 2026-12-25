package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.repository.BookingRow;
import com.roomscanner.cp.review.api.BookingReviewKey;
import com.roomscanner.cp.review.api.BookingReviewLookupDto;
import com.roomscanner.cp.review.api.BookingReviewQuery;
import com.roomscanner.cp.review.api.BookingReviewReadApi;
import com.roomscanner.cp.review.api.ReviewReadErrorCode;
import com.roomscanner.cp.review.api.ReviewReadException;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;

/** Which bookings we ask Review about, and what we do with the answer. Today is 21 Dec 2026, 15:00 UTC. */
class ReviewedBookingsTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID HOTEL = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), ZoneOffset.UTC);

    private final Reviews reviews = new Reviews();
    private final ReviewedBookings reviewed = with(reviews, CLOCK);

    @Test
    void aReviewedBookingGetsItsReviewAndTheOthersGetNone() {
        UUID review = reviews.add("bkg_1");

        assertThat(ids(row("bkg_1", TODAY.minusDays(9)), row("bkg_2", TODAY.minusDays(5))))
                .containsExactly(Map.entry("bkg_1", review));
        assertThat(reviews.asked).containsExactly(new BookingReviewQuery(CUSTOMER,
                List.of(new BookingReviewKey(HOTEL, "bkg_1"), new BookingReviewKey(HOTEL, "bkg_2"))));
    }

    @Test
    void onlyStartedStaysWithABookingNumberAreAsked() {
        ids(row("bkg_future", TODAY.plusDays(1)), row(null, TODAY.minusDays(3)), row("bkg_today", TODAY));

        assertThat(askedRefs()).containsExactly("bkg_today");
    }

    /** 15:00 UTC on the 21st is already the 22nd in Sydney (UTC+11), and still the 21st in Viet Nam. */
    @Test
    void theHotelsDateDecidesWhetherAStayStarted() {
        LocalDate tomorrow = TODAY.plusDays(1);

        ids(row("bkg_sydney", tomorrow, "Australia/Sydney", HOTEL.toString()),
                row("bkg_saigon", tomorrow, "Asia/Ho_Chi_Minh", HOTEL.toString()));

        assertThat(askedRefs()).containsExactly("bkg_sydney");
    }

    @Test
    void moreThanAHundredAreAskedInGroups() {
        UUID last = reviews.add("bkg_201");

        Map<String, UUID> ids = ids(IntStream.rangeClosed(1, 201)
                .mapToObj(n -> row("bkg_" + n, TODAY.minusDays(n))).toArray(BookingRow[]::new));

        assertThat(reviews.asked).extracting(query -> query.bookings().size()).containsExactly(100, 100, 1);
        assertThat(ids).containsExactly(Map.entry("bkg_201", last));
    }

    /** One odd row must not break the whole page, and Review saves no review for such a provider. */
    @Test
    void aProviderIdThatIsNoUuidIsNotAsked() {
        ids(row("bkg_1", TODAY, "Asia/Ho_Chi_Minh", "provider-1"), row("bkg_2", TODAY));

        assertThat(askedRefs()).containsExactly("bkg_2");
    }

    @Test
    void nothingToAskMeansNoCall() {
        assertThat(ids(row("bkg_1", TODAY.plusDays(3)))).isEmpty();
        assertThat(reviews.asked).isEmpty();
    }

    @Test
    void withoutAReviewModuleNothingIsReviewed() {
        assertThat(with(null, CLOCK).reviewIds(CUSTOMER, List.of(row("bkg_1", TODAY)))).isEmpty();
    }

    /** Never "not reviewed": the customer would be asked for a second review. */
    @Test
    void unreadableReviewsAre503() {
        for (ReviewReadErrorCode code : List.of(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE,
                ReviewReadErrorCode.INVALID_BOOKING_REVIEW_QUERY)) {
            reviews.failure = new ReviewReadException(code);

            assertThatThrownBy(() -> ids(row("bkg_1", TODAY)))
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                        assertThat(e.code()).isEqualTo("REVIEW_READ_UNAVAILABLE");
                    });
        }
    }

    private Map<String, UUID> ids(BookingRow... rows) {
        return reviewed.reviewIds(CUSTOMER, List.of(rows));
    }

    private List<String> askedRefs() {
        return reviews.asked.stream().flatMap(query -> query.bookings().stream()).map(BookingReviewKey::bookingRef)
                .toList();
    }

    static ReviewedBookings with(BookingReviewReadApi reviews, Clock clock) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (reviews != null) {
            beans.addBean("reviews", reviews);
        }
        return new ReviewedBookings(beans.getBeanProvider(BookingReviewReadApi.class), clock);
    }

    private static BookingRow row(String bookingRef, LocalDate checkIn) {
        return row(bookingRef, checkIn, "Asia/Ho_Chi_Minh", HOTEL.toString());
    }

    private static BookingRow row(String bookingRef, LocalDate checkIn, String timeZone, String providerId) {
        return new BookingRow(UUID.randomUUID(), providerId, "Saigon River Boutique", "Twin", checkIn,
                checkIn.plusDays(2), 1, 14_000, "USD", "ACCEPTED", timeZone, Instant.parse("2026-12-01T00:15:00Z"),
                bookingRef, bookingRef == null ? null : "CONFIRMED", null, "SUCCEEDED", null, null);
    }

    /** Answers like the review module: one line for each booking asked, with a null id when there is no review. */
    static class Reviews implements BookingReviewReadApi {
        final List<BookingReviewQuery> asked = new ArrayList<>();
        final Map<String, UUID> written = new HashMap<>();
        ReviewReadException failure;

        UUID add(String bookingRef) {
            UUID id = UUID.randomUUID();
            written.put(bookingRef, id);
            return id;
        }

        @Override
        public List<BookingReviewLookupDto> findActiveReviews(BookingReviewQuery query) {
            asked.add(query);
            if (failure != null) {
                throw failure;
            }
            return query.bookings().stream().map(b -> new BookingReviewLookupDto(b.providerId(), b.bookingRef(),
                    written.get(b.bookingRef()))).toList();
        }
    }
}
