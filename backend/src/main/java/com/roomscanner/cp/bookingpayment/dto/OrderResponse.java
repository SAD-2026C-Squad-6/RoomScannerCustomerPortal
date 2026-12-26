package com.roomscanner.cp.bookingpayment.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The draft order answered by {@code POST /orders} (contract 7g), fields in the contract's order. */
public record OrderResponse(
        UUID orderId,
        String status,
        String providerId,
        String providerName,
        String roomId,
        String roomName,
        LocalDate checkIn,
        LocalDate checkOut,
        int nights,
        int quantity,
        int adults,
        int children,
        String timeZone,
        String membershipAtQuote,
        PriceResponse price,
        Instant expiresAt) {
}
