package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.repository.PendingRegistrations;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
@Profile("google")
@ConditionalOnProperty(name = "cp.google.cleanup-enabled", havingValue = "true")
@EnableScheduling
class PendingRegistrationCleanup {
    private final PendingRegistrations rows;
    private final TransactionTemplate tx;

    PendingRegistrationCleanup(PendingRegistrations rows, TransactionTemplate tx) {
        this.rows = rows;
        this.tx = tx;
    }

    @Scheduled(cron = "0 30 2 * * *", zone = "Asia/Ho_Chi_Minh")
    public void run() {
        java.util.UUID after = null;
        while (true) {
            var page = rows.candidates(after);
            if (page.isEmpty()) return;
            for (var id : page) retire(id);
            after = page.getLast();
        }
    }

    private void retire(java.util.UUID id) {
        try {
            tx.executeWithoutResult(status -> rows.retireIfExpired(id));
        } catch (DataIntegrityViolationException retained) {
            LoggerFactory.getLogger(getClass()).warn("Pending registration retained due to a reference");
        }
    }
}
