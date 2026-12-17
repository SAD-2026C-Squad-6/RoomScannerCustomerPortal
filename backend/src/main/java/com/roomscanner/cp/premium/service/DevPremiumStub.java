package com.roomscanner.cp.premium.service;

import com.roomscanner.cp.premium.api.ExpiredPeriod;
import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

/**
 * Development stand-in for {@link PremiumApi} (#73), so Booking &amp; payment, Events, Notifications and the seed can
 * compile and run before the real Premium service (#84). It answers like the #32 seed and touches no database:
 *
 * <ul>
 *   <li>A2 ({@code premium@example.com}, period S1) is Premium; everyone else, including A3 whose period ended, is
 *       Standard.
 *   <li>{@code activate} and {@code recordFailure} only remember the outcome (idempotent); granting Premium to a new
 *       buyer needs the purchase rows, which come with #84.
 *   <li>No expiry email is due: S2 (A3) is already marked as notified in the seed.
 * </ul>
 *
 * <p>Registered only when {@code dev} is the sole active profile, so it can never grant Premium in a deployed build.
 * #84 replaces it.
 */
@Service
@Conditional(ConditionalOnDevCustomer.OnlyDev.class)
class DevPremiumStub implements PremiumApi {

    static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");

    private static final Logger log = LoggerFactory.getLogger(DevPremiumStub.class);
    private static final Set<UUID> PREMIUM_CUSTOMERS = Set.of(A2);

    private final Map<UUID, String> paid = new ConcurrentHashMap<>();
    private final Map<UUID, String> failed = new ConcurrentHashMap<>();

    @Override
    public boolean isActivePremium(UUID customerId, Instant at) {
        Objects.requireNonNull(at, "at");
        return PREMIUM_CUSTOMERS.contains(Objects.requireNonNull(customerId, "customerId"));
    }

    @Override
    public MembershipTier tierOf(UUID customerId) {
        return isActivePremium(customerId, Instant.now()) ? MembershipTier.PREMIUM : MembershipTier.STANDARD;
    }

    @Override
    public void activate(PremiumPaymentSucceeded payment) {
        // A second webhook for the same purchase changes nothing (idempotent), as in the real service.
        if (paid.putIfAbsent(payment.subscriptionId(), payment.paymentRef()) == null) {
            failed.remove(payment.subscriptionId());
            log.info("Dev Premium stub: purchase {} paid ({})", payment.subscriptionId(), payment.paymentRef());
        }
    }

    @Override
    public void recordFailure(PremiumPaymentFailed payment) {
        // A paid purchase never turns FAILED.
        if (!paid.containsKey(payment.subscriptionId())
                && failed.putIfAbsent(payment.subscriptionId(), payment.failureReason()) == null) {
            log.info("Dev Premium stub: purchase {} failed ({})", payment.subscriptionId(), payment.failureReason());
        }
    }

    @Override
    public List<ExpiredPeriod> claimExpiredPeriods(Instant now, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return List.of();
    }

    @Override
    public void markExpiryNotified(UUID subscriptionId, Instant notifiedAt) {
        // Nothing is ever claimed by the stub, so there is nothing to mark.
    }

    boolean isPaid(UUID subscriptionId) {
        return paid.containsKey(subscriptionId);
    }

    boolean isFailed(UUID subscriptionId) {
        return failed.containsKey(subscriptionId);
    }
}
