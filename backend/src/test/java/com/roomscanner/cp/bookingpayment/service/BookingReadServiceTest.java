package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.bookingpayment.dto.BookingSummary;
import com.roomscanner.cp.bookingpayment.dto.MyBookingsResponse;
import com.roomscanner.cp.bookingpayment.dto.OrderDetail;
import com.roomscanner.cp.bookingpayment.repository.BookingReadRepository;
import com.roomscanner.cp.bookingpayment.repository.BookingRow;
import com.roomscanner.cp.review.api.ReviewReadErrorCode;
import com.roomscanner.cp.review.api.ReviewReadException;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Reading orders without a database; today is 21 Dec 2026 (UTC noon). */
class BookingReadServiceTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String HOTEL = "a0000000-0000-4000-8000-000000000003";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC);

    private final BookingReadRepository rows = mock(BookingReadRepository.class);
    private final ReviewedBookingsTest.Reviews reviews = new ReviewedBookingsTest.Reviews();
    private final BookingReadService service = new BookingReadService(rows,
            ReviewedBookingsTest.with(reviews, CLOCK), CLOCK);

    @Test
    void draftsAreLeftOut() {
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(row(1, "DRAFT", null, 10, 12, "FAILED")));

        MyBookingsResponse bookings = service.myBookings(CUSTOMER);

        assertThat(bookings.pendingActive()).isEmpty();
        assertThat(bookings.notReviewed()).isEmpty();
        assertThat(bookings.past()).isEmpty();
    }

    @Test
    void aConfirmedStayInProgressIsInTwoGroups() {
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(row(1, "ACCEPTED", "CONFIRMED", -1, 2, "SUCCEEDED")));

        MyBookingsResponse bookings = service.myBookings(CUSTOMER);

        assertThat(bookings.pendingActive()).extracting(BookingSummary::status).containsExactly("CONFIRMED");
        assertThat(bookings.notReviewed()).hasSize(1);
        assertThat(bookings.pendingActive().get(0).reviewId()).isNull();
        assertThat(bookings.pendingActive().get(0).total()).isEqualTo(new Money(24_000, "AUD"));
    }

    @Test
    void groupsAreSorted() {
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(
                row(1, "PAID", null, 20, 22, "SUCCEEDED"),
                row(2, "SENT", null, 5, 7, "SUCCEEDED"),
                row(3, "ACCEPTED", "CONFIRMED", -30, -28, "SUCCEEDED"),
                row(4, "ACCEPTED", "CONFIRMED", -10, -8, "SUCCEEDED"),
                row(5, "REJECTED", null, -40, -38, "SUCCEEDED"),
                row(6, "ACCEPTED", "CANCELLED", -5, -3, "SUCCEEDED")));

        MyBookingsResponse bookings = service.myBookings(CUSTOMER);

        // Pending & Active: soonest check-in first. The others: latest check-out first.
        assertThat(bookings.pendingActive()).extracting(BookingSummary::orderId).containsExactly(id(2), id(1));
        assertThat(bookings.notReviewed()).extracting(BookingSummary::orderId).containsExactly(id(4), id(3));
        assertThat(bookings.past()).extracting(BookingSummary::orderId).containsExactly(id(6), id(5));
    }

    @Test
    void aReviewedPastStayMovesToPast() {
        UUID review = reviews.add("bkg_1");
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(
                row(1, "ACCEPTED", "CONFIRMED", -10, -8, "SUCCEEDED"),
                row(2, "ACCEPTED", "CONFIRMED", -30, -28, "SUCCEEDED")));

        MyBookingsResponse bookings = service.myBookings(CUSTOMER);

        assertThat(bookings.past()).extracting(BookingSummary::orderId, BookingSummary::reviewId)
                .containsExactly(tuple(id(1), review));
        assertThat(bookings.notReviewed()).extracting(BookingSummary::orderId, BookingSummary::reviewId)
                .containsExactly(tuple(id(2), null));
        assertThat(reviews.asked).as("one question for the whole page").hasSize(1);
    }

    @Test
    void aReviewedStayInProgressIsOnlyPendingAndActive() {
        UUID review = reviews.add("bkg_1");
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(row(1, "ACCEPTED", "CONFIRMED", -1, 2, "SUCCEEDED")));

        MyBookingsResponse bookings = service.myBookings(CUSTOMER);

        assertThat(bookings.pendingActive()).extracting(BookingSummary::reviewId).containsExactly(review);
        assertThat(bookings.notReviewed()).isEmpty();
        assertThat(bookings.past()).isEmpty();
    }

    @Test
    void oneOrderShowsItsReview() {
        UUID review = reviews.add("bkg_1");
        given(rows.findOne(id(1), CUSTOMER))
                .willReturn(Optional.of(row(1, "ACCEPTED", "CONFIRMED", -10, -8, "SUCCEEDED")));

        assertThat(service.order(CUSTOMER, id(1).toString()).reviewId()).isEqualTo(review);
    }

    /** The page after a payment must open even when the review databases are down. */
    @Test
    void anOrderBeforeCheckInNeverAsksReview() {
        reviews.failure = new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
        given(rows.findOne(id(1), CUSTOMER)).willReturn(Optional.of(row(1, "DRAFT", null, 10, 12, "FAILED")));
        given(rows.findOne(id(2), CUSTOMER))
                .willReturn(Optional.of(row(2, "ACCEPTED", "CONFIRMED", 10, 12, "SUCCEEDED")));

        assertThat(service.order(CUSTOMER, id(1).toString()).reviewId()).isNull();
        assertThat(service.order(CUSTOMER, id(2).toString()).reviewId()).isNull();
        assertThat(reviews.asked).isEmpty();
    }

    /** A stay booked for today: check-in has come, but nobody can review it before the provider confirms it. */
    @Test
    void anOrderThatWaitsForTheProviderNeverAsksReview() {
        reviews.failure = new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
        BookingRow today = row(1, "ACCEPTED", "PENDING_APPROVAL", 0, 2, "SUCCEEDED");
        given(rows.findOne(id(1), CUSTOMER)).willReturn(Optional.of(today));
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(today));

        assertThat(service.order(CUSTOMER, id(1).toString()).status()).isEqualTo("PENDING_APPROVAL");
        assertThat(service.myBookings(CUSTOMER).pendingActive()).hasSize(1);
        assertThat(reviews.asked).isEmpty();
    }

    /** The provider can cancel during the stay, after the customer wrote a review. */
    @Test
    void aStayThatWasReviewedAndThenCancelledKeepsItsReview() {
        UUID review = reviews.add("bkg_1");
        given(rows.findForCustomer(CUSTOMER)).willReturn(List.of(row(1, "ACCEPTED", "CANCELLED", -1, 2, "SUCCEEDED")));

        assertThat(service.myBookings(CUSTOMER).past()).extracting(BookingSummary::reviewId).containsExactly(review);
    }

    @Test
    void failureReasonOnlyWhenFailed() {
        BookingRow paid = new BookingRowBuilder(row(1, "PAID", null, 10, 12, "SUCCEEDED")).failure("old").build();
        given(rows.findOne(id(1), CUSTOMER)).willReturn(Optional.of(paid));
        given(rows.findOne(id(2), CUSTOMER)).willReturn(Optional.of(
                new BookingRowBuilder(row(2, "DRAFT", null, 10, 12, "FAILED")).failure("card_declined").build()));

        OrderDetail ok = service.order(CUSTOMER, id(1).toString());
        OrderDetail failed = service.order(CUSTOMER, id(2).toString());

        assertThat(ok.paymentStatus()).isEqualTo("SUCCEEDED");
        assertThat(ok.failureReason()).isNull();
        assertThat(ok.status()).isEqualTo("AWAITING_PP");
        assertThat(failed.paymentStatus()).isEqualTo("FAILED");
        assertThat(failed.failureReason()).isEqualTo("card_declined");
        assertThat(failed.status()).isEqualTo("DRAFT");
    }

    @Test
    void notAUuidIsNotFound() {
        assertOrderNotFound("abc");
        verifyNoInteractions(rows);
    }

    @Test
    void unknownOrderIsNotFound() {
        given(rows.findOne(any(), any())).willReturn(Optional.empty());

        assertOrderNotFound(id(9).toString());
    }

    private void assertOrderNotFound(String orderId) {
        assertThatThrownBy(() -> service.order(CUSTOMER, orderId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.code()).isEqualTo("ORDER_NOT_FOUND");
                });
    }

    private static UUID id(int n) {
        return UUID.fromString("40000000-0000-4000-8000-%012d".formatted(n));
    }

    /** An order in Sydney; check-in and check-out are days from today. */
    private static BookingRow row(int n, String orderStatus, String mirrorStatus, int checkInDays, int checkOutDays,
            String paymentStatus) {
        return new BookingRow(id(n), HOTEL, "Harborview Hostel", "Single/Twin Bed",
                TODAY.plusDays(checkInDays), TODAY.plusDays(checkOutDays), 1, 24_000, "AUD", orderStatus,
                "Australia/Sydney", Instant.parse("2026-12-01T00:15:00Z"),
                mirrorStatus == null ? null : "bkg_" + n, mirrorStatus, null, paymentStatus, null, null);
    }

    private record BookingRowBuilder(BookingRow row) {

        BookingRowBuilder failure(String reason) {
            BookingRow r = row;
            return new BookingRowBuilder(new BookingRow(r.orderId(), r.providerId(), r.providerName(), r.roomName(),
                    r.checkIn(), r.checkOut(), r.quantity(), r.totalMinor(), r.currency(), r.orderStatus(),
                    r.propertyTimeZone(), r.quoteExpiresAt(), r.bookingRef(), r.mirrorStatus(), r.payoutStatus(),
                    r.paymentStatus(), reason, r.cancelStatus()));
        }

        BookingRow build() {
            return row;
        }
    }
}
