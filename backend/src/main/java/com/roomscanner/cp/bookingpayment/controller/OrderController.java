package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.OrderDetail;
import com.roomscanner.cp.bookingpayment.dto.OrderResponse;
import com.roomscanner.cp.bookingpayment.service.BookingReadService;
import com.roomscanner.cp.bookingpayment.service.OrderService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Orders (contract 7g, 7j). */
@RestController
class OrderController {

    private final OrderService orders;
    private final BookingReadService bookings;

    OrderController(OrderService orders, BookingReadService bookings) {
        this.orders = orders;
        this.bookings = bookings;
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    OrderResponse create(@Valid @RequestBody CreateOrderRequest request, Principal principal) {
        return orders.create(CurrentCustomer.of(principal), request);
    }

    /** The id stays a String so that a malformed one is 404 ORDER_NOT_FOUND, like any unknown order. */
    @GetMapping("/orders/{orderId}")
    OrderDetail order(@PathVariable String orderId, Principal principal) {
        return bookings.order(CurrentCustomer.of(principal), orderId);
    }
}
