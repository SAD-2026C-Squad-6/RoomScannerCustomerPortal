package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.bookingpayment.dto.MyBookingsResponse;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.shared.security.SignedIn;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** My Bookings (contract 7f). */
@RestController
class BookingController {

    private final BookingReadInternalApi bookings;

    BookingController(BookingReadInternalApi bookings) {
        this.bookings = bookings;
    }

    @GetMapping("/bookings/me")
    MyBookingsResponse myBookings(Principal principal) {
        return bookings.myBookings(SignedIn.idOf(principal));
    }
}
