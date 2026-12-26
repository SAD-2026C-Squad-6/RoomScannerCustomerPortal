package com.roomscanner.cp.bookingpayment.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs {@link PaymentSweeps}. Tests switch it off with {@code cp.payment.timers=false}. */
@Component
@ConditionalOnProperty(name = "cp.payment.timers", havingValue = "true", matchIfMissing = true)
class PaymentTimers {

    private final PaymentSweeps sweeps;

    PaymentTimers(PaymentSweeps sweeps) {
        this.sweeps = sweeps;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    void everyMinute() {
        sweeps.closeOverdue();
    }

    @Scheduled(initialDelay = 300_000, fixedDelay = 300_000)
    void everyFiveMinutes() {
        sweeps.failNeverOpened();
    }
}
