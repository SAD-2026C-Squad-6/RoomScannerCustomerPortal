package com.roomscanner.cp.bookingpayment.dto;

import java.util.UUID;

/** The open cancel request (contract 7h). The booking keeps its status until the partner answers. */
public record CancelOrderResponse(UUID orderId, String bookingRef, String cancellationStatus) {
}
