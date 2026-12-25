package com.roomscanner.cp.bookingpayment.dto;

import jakarta.validation.constraints.NotBlank;

/** {@code POST /payments} (contract 7b). No amount: it is the order's total, read on the server. */
public record PayOrderRequest(@NotBlank(message = "required") String orderId) {}
