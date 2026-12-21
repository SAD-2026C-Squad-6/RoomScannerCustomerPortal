package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.bookingpayment.dto.MyBookingsResponse;
import com.roomscanner.cp.bookingpayment.service.BookingReadService;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** My Bookings (contract 7f). */
@RestController
class BookingController {

    private final BookingReadService bookings;

    BookingController(BookingReadService bookings) {
        this.bookings = bookings;
    }

    @GetMapping("/bookings/me")
    MyBookingsResponse myBookings(Principal principal) {
        return bookings.myBookings(CurrentCustomer.of(principal));
    }
}
