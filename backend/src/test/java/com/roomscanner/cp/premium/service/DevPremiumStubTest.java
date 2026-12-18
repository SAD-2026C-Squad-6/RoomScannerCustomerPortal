package com.roomscanner.cp.premium.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DevPremiumStubTest {

    private static final UUID A1 = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID A3 = UUID.fromString("10000000-0000-4000-8000-000000000003");

    private final DevPremiumStub premium = new DevPremiumStub();

    @Test
    void onlyTheSeededPremiumCustomerIsPremium() {
        Instant now = Instant.now();
        assertThat(premium.isActivePremium(DevPremiumStub.A2, now)).isTrue();
        assertThat(premium.isActivePremium(A1, now)).isFalse();
        assertThat(premium.isActivePremium(A3, now)).as("A3's period ended 35 days ago").isFalse();
        assertThat(premium.tierOf(DevPremiumStub.A2)).isEqualTo(MembershipTier.PREMIUM);
        assertThat(premium.tierOf(A1)).isEqualTo(MembershipTier.STANDARD);
    }

    @Test
    void activateIsIdempotentAndAPaidPurchaseNeverTurnsFailed() {
        UUID purchase = UUID.randomUUID();
        premium.activate(new PremiumPaymentSucceeded(purchase, "pi_1", Instant.now()));
        premium.activate(new PremiumPaymentSucceeded(purchase, "pi_1", Instant.now()));
        premium.recordFailure(new PremiumPaymentFailed(purchase, "checkout_expired"));

        assertThat(premium.isPaid(purchase)).isTrue();
        assertThat(premium.isFailed(purchase)).isFalse();
    }

    @Test
    void anUnpaidPurchaseCanFail() {
        UUID purchase = UUID.randomUUID();
        premium.recordFailure(new PremiumPaymentFailed(purchase, "checkout_not_opened"));
        assertThat(premium.isFailed(purchase)).isTrue();
    }

    @Test
    void noExpiryEmailIsDueBecauseTheSeedAlreadyMarkedIt() {
        assertThat(premium.claimExpiredPeriods(Instant.now(), 50)).isEmpty();
        assertThatThrownBy(() -> premium.claimExpiredPeriods(Instant.now(), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
