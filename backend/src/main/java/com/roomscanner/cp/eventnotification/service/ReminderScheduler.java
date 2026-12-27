package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventFavoritedSender;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends the 2-month reminders that are due (#136, CP-EVENT-U03). The notice itself is made later, from the Provider
 * Portal's answer. Switch it off with {@code cp.events.reminders=false}.
 */
@Component
@ConditionalOnProperty(name = "cp.events.reminders", havingValue = "true", matchIfMissing = true)
class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    /** One round's share. A send fails after about 4 seconds, so even 50 failures fit in the 5 minutes of a claim. */
    static final int BATCH = 50;

    private final EventApi events;
    private final Optional<EventFavoritedSender> sender;
    private final Clock clock;

    @Autowired
    ReminderScheduler(EventApi events, Optional<EventFavoritedSender> sender) {
        this(events, sender, Clock.systemUTC());
    }

    ReminderScheduler(EventApi events, Optional<EventFavoritedSender> sender, Clock clock) {
        this.events = events;
        this.sender = sender;
        this.clock = clock;
    }

    /** Every 10 seconds, so a favourite that is already due goes out at once and not with a daily run. */
    @Scheduled(initialDelay = 10_000, fixedDelay = 10_000)
    void sendDueReminders() {
        if (sender.isEmpty()) {
            return; // nothing can be sent (Kafka is off), so the reminders wait
        }
        for (DueFavorite favorite : events.claimDueFavorites(clock.instant(), BATCH)) {
            try {
                if (mayStillBeSent(favorite)) {
                    sender.get().send(favorite);
                    events.markNotified(favorite.favoriteId(), clock.instant());
                }
            } catch (RuntimeException e) {
                // Not marked, so it is tried again when its claim ends. The others still go out.
                log.warn("Reminder for favourite {} failed, it is tried again later", favorite.favoriteId(), e);
            }
        }
    }

    /**
     * Checks everything again just before sending (decision E3): Premium, the favourite and the event. Another version
     * than the claimed one means an admin edited the event meanwhile, and its reminder may have a new time.
     */
    private boolean mayStillBeSent(DueFavorite favorite) {
        return events.findNotifiable(favorite.favoriteId(), clock.instant())
                .filter(now -> now.eventVersion() == favorite.eventVersion())
                .isPresent();
    }
}
