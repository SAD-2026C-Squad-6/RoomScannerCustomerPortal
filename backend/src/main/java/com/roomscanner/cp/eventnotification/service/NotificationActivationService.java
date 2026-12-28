package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.account.api.ActivationMailApi;
import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import com.roomscanner.cp.eventnotification.repository.NotificationActivationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationActivationRepository.Job;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class NotificationActivationService implements ActivationQueueApi {
    private static final Logger log = LoggerFactory.getLogger(NotificationActivationService.class);
    private static final int[] DELAYS = {1, 5, 15, 60};
    private static final int MAX_ATTEMPTS = DELAYS.length + 1;
    private final NotificationActivationRepository outbox;
    private final ActivationMailApi mail;

    NotificationActivationService(NotificationActivationRepository outbox, ActivationMailApi mail) {
        this.outbox = outbox;
        this.mail = mail;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(UUID activationId) {
        outbox.enqueue(activationId);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public void deliverPending(int limit) {
        for (int i = 0; i < limit; i++) {
            var job = outbox.claim().orElse(null);
            if (job == null) return;
            if (job.attempt() > MAX_ATTEMPTS) {
                finishUnconfirmed(job, "last lease expired");
                continue;
            }
            boolean sent;
            try {
                sent = mail.sendIfCurrent(job.activationId());
            } catch (RuntimeException failure) {
                if (job.attempt() == MAX_ATTEMPTS) {
                    // SMTP exception messages and causes may include the recipient or link.
                    finishUnconfirmed(job, failure.getClass().getSimpleName());
                } else {
                    outbox.retry(job, DELAYS[job.attempt() - 1]);
                }
                continue;
            }
            outbox.finish(job, sent ? null : "LINK_INACTIVE");
        }
    }

    private void finishUnconfirmed(Job job, String reason) {
        if (outbox.finish(job, "DELIVERY_UNCONFIRMED")) {
            log.warn("Activation email delivery unconfirmed for job {} after {} attempts ({})",
                    job.messageId(), MAX_ATTEMPTS, reason);
        }
    }
}
