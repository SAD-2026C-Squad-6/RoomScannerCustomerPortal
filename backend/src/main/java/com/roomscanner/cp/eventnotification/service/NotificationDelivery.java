package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationPushEligibility;
import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.InboxRow;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.OutboxJob;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.PushSubject;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends the saved notices (#35 §7): takes the due {@code core_outbox} rows one by one and pushes them. Each row has its
 * own short transaction, never the one of the module that asked for the notice. A failure is tried again after 1, 5,
 * 15 and 60 seconds; the fifth failure marks the notice FAILED. The inbox row always stays.
 */
@Component
class NotificationDelivery {

    private static final Logger log = LoggerFactory.getLogger(NotificationDelivery.class);

    /** Seconds to wait after the 1st, 2nd, 3rd and 4th failure. The 5th failure is final. */
    static final int[] RETRY_DELAYS = {1, 5, 15, 60};
    static final String SEND_IN_APP = "SEND_IN_APP";

    private final NotificationRepository notifications;
    private final NotificationSnapshots snapshots;
    private final NotificationPusher pusher;
    private final NotificationPushEligibility eligibility;
    private final TransactionTemplate transaction;

    NotificationDelivery(NotificationRepository notifications, NotificationSnapshots snapshots,
            NotificationPusher pusher, NotificationPushEligibility eligibility, PlatformTransactionManager transactions) {
        this.notifications = notifications;
        this.snapshots = snapshots;
        this.pusher = pusher;
        this.eligibility = eligibility;
        this.transaction = new TransactionTemplate(transactions);
    }

    /** Sends up to {@code limit} due notices; stops early when none is left. */
    void deliverPending(int limit) {
        for (int i = 0; i < limit; i++) {
            Boolean sentOne = transaction.execute(status -> deliverNext());
            if (!Boolean.TRUE.equals(sentOne)) {
                return;
            }
        }
    }

    /** Takes one due row and works on it. False when nothing is due. */
    private boolean deliverNext() {
        OutboxJob job = notifications.claimDueJob(List.of(SEND_IN_APP)).orElse(null);
        if (job == null) {
            return false;
        }
        try {
            pushInApp(job);
        } catch (RuntimeException e) {
            // Only the kind of error is kept: a message could contain private data.
            failed(job, e.getClass().getSimpleName());
        }
        return true;
    }

    /** An event notice is pushed only while the customer may still get it; the others always (#35 §5.1). */
    private void pushInApp(OutboxJob job) {
        PushSubject subject = notifications.findPushSubject(job.notificationId()).orElseThrow();
        InboxRow row = notifications.findInboxRow(job.notificationId()).orElseThrow();
        if (NotificationKind.EVENT.name().equals(row.kind())
                && !eligibility.mayPush(subject.customerId(), job.notificationId())) {
            notifications.finishJob(job, "SUPPRESSED", null);
            return;
        }
        Map<UUID, List<SuggestedProvider>> suggestions =
                notifications.findSuggestions(List.of(job.notificationId()));
        NotificationView view = snapshots.toView(row, suggestions);
        PushResult result = pusher.pushToCustomer(subject.customerId(), view);
        if (result == PushResult.RETRY) {
            failed(job, "push answered RETRY");
        } else {
            // ACCEPTED, or OFFLINE: nobody is connected, the notice waits in the inbox. Both count as sent.
            notifications.finishJob(job, "SENT", null);
        }
    }

    /** Try again later, or give up after the fifth failure. */
    private void failed(OutboxJob job, String error) {
        int failures = job.attempts() + 1;
        if (failures > RETRY_DELAYS.length) {
            log.warn("Notification {} not sent after {} tries: {}", job.notificationId(), failures, error);
            notifications.finishJob(job, "FAILED", error);
        } else {
            notifications.retryJobLater(job, RETRY_DELAYS[failures - 1], error);
        }
    }
}
