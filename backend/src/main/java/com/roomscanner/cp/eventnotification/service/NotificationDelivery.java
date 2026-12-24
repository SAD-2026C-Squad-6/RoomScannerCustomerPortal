package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.account.api.AccountApi;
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
import com.roomscanner.cp.eventnotification.service.NotificationSnapshots.Snapshot;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends the saved notices (#35 §7): takes the due {@code core_outbox} rows one by one and pushes or emails them. Each
 * row has its own short transaction, never the one of the module that asked for the notice. A failure is tried again after 1, 5,
 * 15 and 60 seconds; the fifth failure marks the notice FAILED. The inbox row always stays.
 *
 * <p>A failed attempt is saved in a new transaction: the one that failed is undone as a whole, so an attempt saved there
 * would be lost and the notice tried forever (Minh, PR #111).
 */
@Component
class NotificationDelivery {

    private static final Logger log = LoggerFactory.getLogger(NotificationDelivery.class);

    /** Seconds to wait after the 1st, 2nd, 3rd and 4th failure. The 5th failure is final. */
    static final int[] RETRY_DELAYS = {1, 5, 15, 60};
    static final String SEND_IN_APP = "SEND_IN_APP";
    static final String SEND_EMAIL = "SEND_EMAIL";

    private final NotificationRepository notifications;
    private final NotificationSnapshots snapshots;
    private final NotificationPusher pusher;
    private final NotificationPushEligibility eligibility;
    private final EmailSender emails;
    private final AccountApi accounts;
    private final String frontendUrl;
    private final TransactionTemplate transaction;

    NotificationDelivery(NotificationRepository notifications, NotificationSnapshots snapshots,
            NotificationPusher pusher, NotificationPushEligibility eligibility, EmailSender emails,
            AccountApi accounts, @Value("${cp.frontend-url}") String frontendUrl,
            PlatformTransactionManager transactions) {
        this.notifications = notifications;
        this.snapshots = snapshots;
        this.pusher = pusher;
        this.eligibility = eligibility;
        this.emails = emails;
        this.accounts = accounts;
        this.frontendUrl = frontendUrl;
        this.transaction = new TransactionTemplate(transactions);
    }

    /**
     * Sends up to {@code limit} due notices; stops early when none is left. Refuses to run inside a transaction that
     * is still open: a notice pushed or emailed there could be rolled back afterwards (Minh, PR #111).
     */
    void deliverPending(int limit) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("deliverPending must be called outside a transaction, after the commit.");
        }
        for (int i = 0; i < limit; i++) {
            AtomicReference<OutboxJob> taken = new AtomicReference<>(); // still known after the transaction is undone
            try {
                Boolean sentOne = transaction.execute(status -> deliverNext(taken));
                if (!Boolean.TRUE.equals(sentOne)) {
                    return;
                }
            } catch (RuntimeException e) {
                OutboxJob job = taken.get();
                if (job == null) {
                    throw e; // no row was taken, so there is no attempt to count
                }
                transaction.executeWithoutResult(status -> saveFailure(job, e));
            }
        }
    }

    /** Takes one due row, remembers it in {@code taken} and works on it. False when nothing is due. */
    private boolean deliverNext(AtomicReference<OutboxJob> taken) {
        OutboxJob job = notifications.claimDueJob(List.of(SEND_IN_APP, SEND_EMAIL)).orElse(null);
        if (job == null) {
            return false;
        }
        taken.set(job);
        if (SEND_EMAIL.equals(job.eventType())) {
            sendEmail(job);
        } else {
            pushInApp(job);
        }
        return true;
    }

    /** Counts the failed attempt, unless another sender took the row after our transaction was undone. */
    private void saveFailure(OutboxJob job, RuntimeException e) {
        if (notifications.lockForRetry(job)) {
            // Only the kind of error is kept: a message could contain private data.
            failed(job, e.getClass().getSimpleName());
        }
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

    /**
     * Emails the notice to the address Account has now (#35 §6): it is never stored in our tables and never logged.
     * No address fails at once, because trying again wouldn't help. Account failing to answer throws, so it is tried
     * again.
     */
    private void sendEmail(OutboxJob job) {
        PushSubject subject = notifications.findPushSubject(job.notificationId()).orElseThrow();
        InboxRow row = notifications.findInboxRow(job.notificationId()).orElseThrow();
        Optional<String> address = accounts.emailOf(subject.customerId());
        if (address.isEmpty()) {
            notifications.finishJob(job, "FAILED", "no email address");
            return;
        }
        Snapshot saved = snapshots.read(row.contentSnapshot());
        Map<String, String> data = new HashMap<>(saved.email() == null ? Map.of() : saved.email());
        EmailTemplate template = switch (NotificationKind.valueOf(row.kind())) {
            case BOOKING -> EmailTemplate.BOOKING_CONFIRMED;
            case SUBSCRIPTION -> {
                data.put("premiumUrl", frontendUrl + "/premium");
                yield EmailTemplate.PREMIUM_EXPIRED;
            }
            case EVENT -> throw new IllegalStateException("Event notices are never emailed (decision E7)");
        };
        emails.send(address.get(), template, data);
        notifications.finishJob(job, "SENT", null);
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
