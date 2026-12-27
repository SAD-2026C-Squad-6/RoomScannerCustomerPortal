package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.shared.partner.PartnerClient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Team 11 for the payment tests: remembers the bookings it was given, and never answers by itself. */
public class FakePartner implements PartnerClient {

    public final List<BookingRequest> bookings = new CopyOnWriteArrayList<>();
    /** What {@code sendBooking} returns: the saved message's id, as with Kafka. */
    public volatile UUID savedMessage;
    public volatile boolean broken;

    public void reset() {
        bookings.clear();
        savedMessage = null;
        broken = false;
    }

    @Override
    public Optional<UUID> sendBooking(BookingRequest request) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new AssertionError("the booking must be saved together with its payment");
        }
        if (broken) {
            throw new IllegalStateException("the message could not be saved");
        }
        bookings.add(request);
        return Optional.ofNullable(savedMessage);
    }

    @Override
    public List<City> cities() {
        throw new UnsupportedOperationException();
    }

    @Override
    public SearchResult search(SearchQuery query) {
        throw new UnsupportedOperationException();
    }

    @Override
    public RoomList providerRooms(String providerId, SearchQuery query) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Quote quote(QuoteRequest request) {
        throw new UnsupportedOperationException();
    }
}
