package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Stand-in for {@link NotificationApi} (#74), so other modules can call it before the real service (#88) replaces it. It
 * only logs: nothing is saved or sent. Active in every profile, because it can't grant or change anything.
 */
@Service
class NotificationApiStub implements NotificationApi {

    private static final Logger log = LoggerFactory.getLogger(NotificationApiStub.class);

    @Override
    public void notifyBookingOutcome(BookingNotice notice) {
        log.info("Notification stub: booking {}, order {}", notice.type(), notice.orderId());
    }

    @Override
    public void notifyEventSuggestion(EventSuggestionNotice notice) {
        log.info("Notification stub: {} suggestion(s) for favourite {}", notice.providers().size(), notice.favoriteId());
    }

    @Override
    public void notifyPremiumActivated(UUID customerId, UUID subscriptionId, LocalDate activeTo) {
        log.info("Notification stub: Premium activated, subscription {}, until {}", subscriptionId, activeTo);
    }

    @Override
    public void notifyPremiumExpired(UUID customerId, UUID subscriptionId, LocalDate activeTo) {
        log.info("Notification stub: Premium expired, subscription {}, on {}", subscriptionId, activeTo);
    }

    @Override
    public void deliverPending(int limit) {
        // The stub saves nothing, so nothing is waiting. No log line: a job calls this every few seconds.
    }
}
