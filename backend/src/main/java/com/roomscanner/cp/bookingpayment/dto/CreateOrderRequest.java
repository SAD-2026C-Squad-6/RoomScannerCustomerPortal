package com.roomscanner.cp.bookingpayment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * {@code POST /orders} body (contract 7g). The customer and the membership tier never come from here. Rules that
 * compare two fields (check-out after check-in, quantity at most the guests), and what counts as a name, are checked by
 * the service. {@code cityId}, the city the customer searched in, is optional and only says where to look first for the
 * room's names, so a wrong one is no error.
 */
public record CreateOrderRequest(
        @NotBlank String providerId,
        @NotBlank String roomId,
        @NotNull LocalDate checkIn,
        @NotNull LocalDate checkOut,
        @NotNull @Min(1) Integer quantity,
        @NotNull @Min(1) Integer adults,
        @NotNull @Min(0) Integer children,
        @NotBlank(message = "required") @Size(max = 100, message = "too_long") String guestName,
        String cityId) {
}
