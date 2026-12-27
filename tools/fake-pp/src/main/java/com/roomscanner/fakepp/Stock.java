package com.roomscanner.fakepp;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;

/**
 * Rooms left (plan §3): each night of the stay counts separately, and the stay gets the lowest of them. Stock 2 with
 * one booking on night 1 and another on night 2 still leaves 1 for both nights. Bookings come with #118 part B; the
 * same number is used in search, a provider's rooms, the quote and the booking.
 */
@Component
class Stock {

    /** Rooms taken by an active booking (not cancelled or rejected), for the nights {@code [checkIn, checkOut)}. */
    record Held(String roomId, LocalDate checkIn, LocalDate checkOut, int quantity) {
    }

    private final List<Held> held = new CopyOnWriteArrayList<>();

    void hold(Held booking) {
        held.add(booking);
    }

    void release(Held booking) {
        held.remove(booking);
    }

    int roomsLeft(Fixtures.Room room, LocalDate checkIn, LocalDate checkOut) {
        int mostTaken = 0;
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            LocalDate n = night;
            int taken = held.stream()
                    .filter(h -> h.roomId().equals(room.roomId()))
                    .filter(h -> !n.isBefore(h.checkIn()) && n.isBefore(h.checkOut()))
                    .mapToInt(Held::quantity)
                    .sum();
            mostTaken = Math.max(mostTaken, taken);
        }
        return Math.max(0, room.stock() - mostTaken);
    }

    int heldCount() {
        return held.size();
    }
}
