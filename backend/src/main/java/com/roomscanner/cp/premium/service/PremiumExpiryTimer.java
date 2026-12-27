package com.roomscanner.cp.premium.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link PremiumExpiryJob} every hour, at five past, so the notice arrives on the day Premium ends (#34 §4.5): a
 * period ends one year after the payment, at the same time of day, and one run a day could be almost a day late. Time
 * the app was down is caught up by the next run, because the job takes every period that has ended.
 * {@code cp.premium.expiry-cron} changes the time; tests switch it off with {@code cp.premium.expiry-job=false}.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "cp.premium.expiry-job", havingValue = "true", matchIfMissing = true)
class PremiumExpiryTimer {

    private final PremiumExpiryJob job;

    PremiumExpiryTimer(PremiumExpiryJob job) {
        this.job = job;
    }

    @Scheduled(cron = "${cp.premium.expiry-cron:0 5 * * * *}", zone = "UTC")
    void hourly() {
        job.run();
    }
}
