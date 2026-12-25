package com.roomscanner.cp.bookingpayment.dto;

import jakarta.validation.constraints.Size;

/** {@code POST /orders/{orderId}/cancel} body (contract 7h): an optional note for the partner. */
public record CancelOrderRequest(@Size(max = 500) String reason) {
}
