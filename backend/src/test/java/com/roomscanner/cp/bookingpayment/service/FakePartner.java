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
    public final List<CancelRequest> cancels = new CopyOnWriteArrayList<>();
    /** What {@code sendBooking} and {@code sendCancel} return: the saved message's id, as with Kafka. */
    public volatile UUID savedMessage;
    public volatile boolean broken;

    public void reset() {
        bookings.clear();
        cancels.clear();
        savedMessage = null;
        broken = false;
    }

    @Override
    public Optional<UUID> sendBooking(BookingRequest request) {
        return save(request, bookings);
    }

    @Override
    public Optional<UUID> sendCancel(CancelRequest request) {
        return save(request, cancels);
    }

    private <T> Optional<UUID> save(T request, List<T> saved) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new AssertionError("the message must be saved together with what it belongs to");
        }
        if (broken) {
            throw new IllegalStateException("the message could not be saved");
        }
        saved.add(request);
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

    @Override
    public Eligibility reviewEligibility(UUID customerId, String bookingRef) {
        throw new UnsupportedOperationException();
    }
}
