package com.roomscanner.cp.premium.service;

import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.premium.api.ExpiredPeriod;
import com.roomscanner.cp.premium.api.PremiumApi;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The daily Premium expiry job (#34 §4.3 and §4.5, card #124): {@code claimExpiredPeriods} →
 * {@code notifyPremiumExpired} → {@code markExpiryNotified}, one period per transaction.
 * <ul>
 * <li>The claim locks the period until the transaction ends and skips periods another transaction holds, so two
 * instances never take the same one.</li>
 * <li>The notice is saved and the period marked in the same transaction: a crash or restart before the commit leaves
 * neither, and the next run sends it. Notifications also make the notice unique per subscription.</li>
 * <li>A period whose notice fails is left for the next run, and the job goes on with the others.</li>
 * </ul>
 */
@Component
class PremiumExpiryJob {

    /** A safety limit per run; the next run carries on. */
    static final int MAX_PER_RUN = 1_000;

    private static final Logger log = LoggerFactory.getLogger(PremiumExpiryJob.class);

    private final PremiumApi premium;
    private final NotificationApi notifications;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Autowired
    PremiumExpiryJob(PremiumApi premium, NotificationApi notifications, PlatformTransactionManager transactions) {
        this(premium, notifications, transactions, Clock.systemUTC());
    }

    PremiumExpiryJob(PremiumApi premium, NotificationApi notifications, PlatformTransactionManager transactions,
            Clock clock) {
        this.premium = premium;
        this.notifications = notifications;
        this.transaction = new TransactionTemplate(transactions);
        this.clock = clock;
    }

    /** @return how many expiry notices were sent in this run */
    int run() {
        Instant now = clock.instant();
        Set<UUID> failed = new HashSet<>(); // tried in this run and failed: not again until the next run
        int sent = 0;
        while (sent + failed.size() < MAX_PER_RUN) {
            int failedBefore = failed.size();
            Optional<ExpiredPeriod> done;
            try {
                done = transaction.execute(status -> notifyNext(now, failed));
            } catch (RuntimeException e) {
                if (failed.size() > failedBefore) {
                    continue; // one notice failed and its transaction rolled back: go on with the next period
                }
                log.warn("Premium expiry: could not read the ended periods; trying again on the next run", e);
                break; // the claim itself failed (database down): no point in trying again at once
            }
            if (done.isEmpty()) {
                break;
            }
            sent++;
        }
        if (sent > 0 || !failed.isEmpty()) {
            log.info("Premium expiry: {} notice(s) sent, {} left for the next run", sent, failed.size());
        }
        return sent;
    }

    /** Takes the first ended period not failed in this run, notifies and marks it. Empty when none is left. */
    private Optional<ExpiredPeriod> notifyNext(Instant now, Set<UUID> failed) {
        // The failed ones come first again (the list is in end order), so ask for enough rows to get past them.
        Optional<ExpiredPeriod> next = premium.claimExpiredPeriods(now, failed.size() + 1).stream()
                .filter(period -> !failed.contains(period.subscriptionId()))
                .findFirst();
        next.ifPresent(period -> {
            try {
                notifications.notifyPremiumExpired(period.customerId(), period.subscriptionId(), period.activeTo());
                premium.markExpiryNotified(period.subscriptionId(), now);
            } catch (RuntimeException e) {
                failed.add(period.subscriptionId());
                log.warn("Premium expiry: the notice for subscription {} failed; trying again on the next run",
                        period.subscriptionId(), e);
                throw e;
            }
        });
        return next;
    }
}
