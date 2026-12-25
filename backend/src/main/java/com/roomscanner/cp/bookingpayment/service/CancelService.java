package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.CancelOrderResponse;
import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository;
import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository.LockedOrder;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelRequest;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code POST /orders/{orderId}/cancel} (contract 7h). We check the rules we know and ask PP, which decides. The request
 * and the message to PP are saved together, so neither can exist without the other.
 */
@Service
class CancelService implements CancelInternalApi {

    private static final Logger log = LoggerFactory.getLogger(CancelService.class);

    private final BookingCommandRepository orders;
    private final PartnerClient partner;
    private final Clock clock;

    CancelService(BookingCommandRepository orders, PartnerClient partner, Clock clock) {
        this.orders = orders;
        this.partner = partner;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CancelOrderResponse cancel(UUID customerId, String orderId, String reason) {
        // Locked until the end, so a double click finds the first request open.
        LockedOrder order = idOf(orderId).flatMap(orders::lockOrder)
                .filter(found -> found.customerId().equals(customerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "No such order."));

        boolean booked = "PENDING_APPROVAL".equals(order.bookingStatus()) || "CONFIRMED".equals(order.bookingStatus());
        if (!booked || orders.isCancelOpen(order.orderId())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_CANCELLABLE", "This booking can't be cancelled.");
        }
        if (!BookingGroups.today(clock, order.timeZone()).isBefore(order.checkIn())) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCELLATION_WINDOW_CLOSED",
                    "A booking can only be cancelled before its first day.");
        }

        Optional<UUID> message = partner.sendCancel(new CancelRequest(order.bookingRef(), order.orderId(), customerId,
                reason == null || reason.isBlank() ? null : reason.strip()));
        orders.insertCancel(order.orderId(), message.orElse(null));
        log.info("The customer asks to cancel order {}", order.orderId());
        return new CancelOrderResponse(order.orderId(), order.bookingRef(), "REQUESTED");
    }

    private static Optional<UUID> idOf(String orderId) {
        try {
            return Optional.of(UUID.fromString(orderId));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
