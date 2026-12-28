package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.BookingSummary;
import com.roomscanner.cp.bookingpayment.dto.MyBookingsResponse;
import com.roomscanner.cp.bookingpayment.dto.OrderDetail;
import com.roomscanner.cp.bookingpayment.repository.BookingReadRepository;
import com.roomscanner.cp.bookingpayment.repository.BookingRow;
import com.roomscanner.cp.bookingpayment.service.BookingGroups.Group;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * My Bookings (7f) and one order (7j), answered from CP's own tables with no call to PP; only Review is asked which
 * stays are reviewed. Status and group rules: docs/plans/backend/79-orders-and-bookings.md §5.
 */
@Service
class BookingReadService implements BookingReadInternalApi {

    // Pending & Active: the next stay first. Not Reviewed and Past: the most recent stay first.
    private static final Comparator<BookingSummary> SOONEST_CHECK_IN = Comparator.comparing(BookingSummary::checkIn);
    private static final Comparator<BookingSummary> LATEST_CHECK_OUT =
            Comparator.comparing(BookingSummary::checkOut).reversed();

    private final BookingReadRepository rows;
    private final ReviewedBookings reviews;
    private final Clock clock;

    BookingReadService(BookingReadRepository rows, ReviewedBookings reviews, Clock clock) {
        this.rows = rows;
        this.reviews = reviews;
        this.clock = clock;
    }

    @Override
    public MyBookingsResponse myBookings(UUID customerId) {
        List<BookingSummary> pendingActive = new ArrayList<>();
        List<BookingSummary> notReviewed = new ArrayList<>();
        List<BookingSummary> past = new ArrayList<>();
        List<BookingRow> bookings = rows.findForCustomer(customerId);
        Map<String, UUID> reviewIds = reviews.reviewIds(customerId, bookings);
        for (BookingRow row : bookings) {
            String status = BookingStatus.of(row.orderStatus(), row.mirrorStatus());
            if ("DRAFT".equals(status)) {
                continue; // nothing paid: not a booking yet
            }
            BookingSummary summary = summaryOf(row, status, reviewIds.get(row.bookingRef()));
            Set<Group> groups = BookingGroups.of(status, row.checkIn(), row.checkOut(), summary.reviewId() != null,
                    BookingGroups.today(clock, row.propertyTimeZone()));
            if (groups.contains(Group.PENDING_ACTIVE)) {
                pendingActive.add(summary);
            }
            if (groups.contains(Group.NOT_REVIEWED)) {
                notReviewed.add(summary);
            }
            if (groups.contains(Group.PAST)) {
                past.add(summary);
            }
        }
        pendingActive.sort(SOONEST_CHECK_IN);
        notReviewed.sort(LATEST_CHECK_OUT);
        past.sort(LATEST_CHECK_OUT);
        return new MyBookingsResponse(pendingActive, notReviewed, past);
    }

    /** Another customer's order, an unknown one and a malformed id all answer the same 404. */
    @Override
    public OrderDetail order(UUID customerId, String orderId) {
        UUID id;
        try {
            id = UUID.fromString(orderId);
        } catch (IllegalArgumentException e) {
            throw notFound();
        }
        BookingRow row = rows.findOne(id, customerId).orElseThrow(BookingReadService::notFound);
        BookingSummary s = summaryOf(row, BookingStatus.of(row.orderStatus(), row.mirrorStatus()),
                reviews.reviewIds(customerId, List.of(row)).get(row.bookingRef()));
        String payment = BookingStatus.payment(row.paymentStatus());
        return new OrderDetail(s.orderId(), s.bookingRef(), s.providerId(), s.providerName(), s.roomName(),
                s.checkIn(), s.checkOut(), s.quantity(), s.total(), s.status(), s.returnPayoutStatus(),
                s.cancellationStatus(), s.reviewId(),
                payment, "FAILED".equals(payment) ? row.failureReason() : null, row.quoteExpiresAt());
    }

    private static BookingSummary summaryOf(BookingRow row, String status, UUID reviewId) {
        return new BookingSummary(row.orderId(), row.bookingRef(), row.providerId(), row.providerName(),
                row.roomName(), row.checkIn(), row.checkOut(), row.quantity(),
                new Money(row.totalMinor(), row.currency()), status, row.payoutStatus(),
                BookingStatus.cancellation(row.cancelStatus()), reviewId);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "No such order.");
    }
}
