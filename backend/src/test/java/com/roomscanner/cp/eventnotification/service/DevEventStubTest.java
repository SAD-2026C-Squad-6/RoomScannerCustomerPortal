package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.premium.api.ExpiredPeriod;
import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DevEventStubTest {

    private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");

    @Test
    void returnsTheSeededFavouritesWithTheirEvents() {
        DevEventStub events = new DevEventStub(premium(true));

        NotifiableFavorite f1 = events.findNotifiable(DevEventStub.F1, NOW).orElseThrow();
        assertThat(f1.customerId()).isEqualTo(DevEventStub.A2);
        assertThat(f1.cityId()).isEqualTo("VN-HCM");
        assertThat(f1.startsAt()).isEqualTo(ZonedDateTime.of(2027, 1, 6, 18, 0, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());

        NotifiableFavorite f2 = events.findNotifiable(DevEventStub.F2, NOW).orElseThrow();
        assertThat(f2.name()).isEqualTo("Harbour Lights Festival");
        assertThat(f2.startsAt()).isEqualTo(ZonedDateTime.of(2027, 3, 27, 18, 0, 0, 0, ZoneId.of("Australia/Sydney")).toInstant());
    }

    @Test
    void anUnknownFavouriteOrAStandardOwnerMeansDoNotNotify() {
        assertThat(new DevEventStub(premium(true)).findNotifiable(UUID.randomUUID(), NOW)).isEmpty();
        assertThat(new DevEventStub(premium(false)).findNotifiable(DevEventStub.F1, NOW)).isEmpty();
    }

    @Test
    void noReminderIsDue() {
        assertThat(new DevEventStub(premium(true)).claimDueFavorites(NOW, 50)).isEmpty();
    }

    private static PremiumApi premium(boolean active) {
        return new PremiumApi() {
            @Override public boolean isActivePremium(UUID customerId, Instant at) { return active; }
            @Override public MembershipTier tierOf(UUID customerId) { return active ? MembershipTier.PREMIUM : MembershipTier.STANDARD; }
            @Override public void activate(PremiumPaymentSucceeded payment) {}
            @Override public void recordFailure(PremiumPaymentFailed payment) {}
            @Override public List<ExpiredPeriod> claimExpiredPeriods(Instant now, int limit) { return List.of(); }
            @Override public void markExpiryNotified(UUID subscriptionId, Instant notifiedAt) {}
        };
    }
}
