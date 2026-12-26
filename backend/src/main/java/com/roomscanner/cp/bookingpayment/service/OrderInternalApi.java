package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.OrderResponse;
import java.util.UUID;

/** What the order controller calls (contract 7g). Other modules use {@code bookingpayment.api.BookingPaymentApi}. */
public interface OrderInternalApi {

    /** Gets a quote from PP and saves it as a DRAFT order for this customer. */
    OrderResponse create(UUID customerId, CreateOrderRequest request);
}
