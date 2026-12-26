package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.account.api.ActivationMailApi;
import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import com.roomscanner.cp.eventnotification.repository.NotificationActivationRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class NotificationActivationService implements ActivationQueueApi {
    private static final int[] DELAYS = {1, 5, 15, 60};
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
            if (job.attempt() > DELAYS.length + 1) {
                // The last lease expired without acknowledgement.
                outbox.finish(job, "DELIVERY_UNCONFIRMED");
                continue;
            }
            boolean sent;
            try {
                sent = mail.sendIfCurrent(job.activationId());
            } catch (RuntimeException failure) {
                if (job.attempt() > DELAYS.length) outbox.finish(job, "DELIVERY_UNCONFIRMED");
                else outbox.retry(job, DELAYS[job.attempt() - 1]);
                continue;
            }
            outbox.finish(job, sent ? null : "LINK_INACTIVE");
        }
    }
}
