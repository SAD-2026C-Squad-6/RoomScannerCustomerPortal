package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.bookingpayment.dto.CancelOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.CancelOrderResponse;
import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.OrderDetail;
import com.roomscanner.cp.bookingpayment.dto.OrderResponse;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.bookingpayment.service.CancelInternalApi;
import com.roomscanner.cp.bookingpayment.service.OrderInternalApi;
import com.roomscanner.cp.shared.security.SignedIn;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Orders (contract 7g, 7h, 7j). */
@RestController
class OrderController {

    private final OrderInternalApi orders;
    private final BookingReadInternalApi bookings;
    private final CancelInternalApi cancels;

    OrderController(OrderInternalApi orders, BookingReadInternalApi bookings, CancelInternalApi cancels) {
        this.orders = orders;
        this.bookings = bookings;
        this.cancels = cancels;
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    OrderResponse create(@Valid @RequestBody CreateOrderRequest request, Principal principal) {
        return orders.create(SignedIn.idOf(principal), request);
    }

    /** The id stays a String so that a malformed one is 404 ORDER_NOT_FOUND, like any unknown order. */
    @GetMapping("/orders/{orderId}")
    OrderDetail order(@PathVariable String orderId, Principal principal) {
        return bookings.order(SignedIn.idOf(principal), orderId);
    }

    /** 202: PP still has to agree. The result shows on the booking and as a notice. */
    @PostMapping("/orders/{orderId}/cancel")
    @ResponseStatus(HttpStatus.ACCEPTED)
    CancelOrderResponse cancel(@PathVariable String orderId,
            @Valid @RequestBody(required = false) CancelOrderRequest request, Principal principal) {
        return cancels.cancel(SignedIn.idOf(principal), orderId, request == null ? null : request.reason());
    }
}
