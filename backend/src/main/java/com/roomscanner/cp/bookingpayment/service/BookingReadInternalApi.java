package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.MyBookingsResponse;
import com.roomscanner.cp.bookingpayment.dto.OrderDetail;
import java.util.UUID;

/** What the booking and order controllers read (contract 7f, 7j). */
public interface BookingReadInternalApi {

    /** My Bookings: the customer's bookings in their three groups. */
    MyBookingsResponse myBookings(UUID customerId);

    /** One of the customer's own orders; anyone else's, or an id that isn't a UUID, is 404 ORDER_NOT_FOUND. */
    OrderDetail order(UUID customerId, String orderId);
}
