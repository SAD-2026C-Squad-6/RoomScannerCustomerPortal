package com.roomscanner.cp.premium.api;

import java.time.LocalDate;
import java.util.UUID;

/** A Premium period that has ended, for the expiry email ({@code NotificationApi.notifyPremiumExpired}). */
public record ExpiredPeriod(UUID subscriptionId, UUID customerId, LocalDate activeTo) {}
