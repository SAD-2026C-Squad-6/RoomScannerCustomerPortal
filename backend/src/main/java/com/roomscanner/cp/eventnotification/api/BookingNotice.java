package com.roomscanner.cp.eventnotification.api;

import com.roomscanner.cp.shared.money.Money;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What Booking &amp; payment sends when a booking has news for the customer (#35 §4). The hotel, room, dates and total
 * are for the text and the confirmation email.
 *
 * @param version the Provider Portal's version of this outcome, so the same one never creates two notices
 * @param bookingRef null when a paid order was rejected
 * @param returnPayoutStatus null when no money goes back
 */
public record BookingNotice(
        UUID customerId,
        UUID orderId,
        long version,
        BookingNoticeType type,
        String bookingRef,
        BookingStatus bookingStatus,
        PayoutStatus returnPayoutStatus,
        String hotelName,
        String roomName,
        LocalDate checkIn,
        LocalDate checkOut,
        int quantity,
        Money total) {}
