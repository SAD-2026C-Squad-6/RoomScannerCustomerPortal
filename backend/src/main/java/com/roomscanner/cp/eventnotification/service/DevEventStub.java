package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

/**
 * Development stand-in for {@link EventApi} (#73), so the Reminder scheduler and Notifications can compile and run
 * before the real Events service (#85). It knows A2's two favourites from the #32 seed and touches no database:
 *
 * <ul>
 *   <li>F1 → E2 "Saigon Street Music Nights" (Ho Chi Minh City, in 20 days) and F2 → E3 "Harbour Lights Festival"
 *       (Sydney, in 100 days). Their start is counted from {@code now}, as the seed counts from its load time.
 *   <li>{@code findNotifiable} still asks {@link PremiumApi}, as the real one does, so a Standard owner gets empty.
 *   <li>No reminder is due: F1 was notified when it was added and F2 is more than two months away.
 * </ul>
 *
 * <p>Registered only when {@code dev} is the sole active profile. #85 replaces it.
 */
@Service
@Conditional(ConditionalOnDevCustomer.OnlyDev.class)
class DevEventStub implements EventApi {

    static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");
    static final UUID F1 = UUID.fromString("31000000-0000-4000-8000-000000000001");
    static final UUID F2 = UUID.fromString("31000000-0000-4000-8000-000000000002");
    private static final UUID E2 = UUID.fromString("30000000-0000-4000-8000-000000000002");
    private static final UUID E3 = UUID.fromString("30000000-0000-4000-8000-000000000003");

    private final PremiumApi premium;

    DevEventStub(PremiumApi premium) {
        this.premium = premium;
    }

    @Override
    public List<DueFavorite> claimDueFavorites(Instant now, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return List.of();
    }

    @Override
    public void markNotified(UUID favoriteId, Instant notifiedAt) {
        // Nothing is ever claimed by the stub, so there is nothing to mark.
    }

    @Override
    public Optional<NotifiableFavorite> findNotifiable(UUID favoriteId, Instant now) {
        Objects.requireNonNull(favoriteId, "favoriteId");
        Objects.requireNonNull(now, "now");
        if (!premium.isActivePremium(A2, now)) {
            return Optional.empty();
        }
        if (F1.equals(favoriteId)) {
            return Optional.of(new NotifiableFavorite(F1, A2, E2, 1, "Saigon Street Music Nights", "VN-HCM",
                    "Nguyen Hue Walking Street", startsAt(now, "Asia/Ho_Chi_Minh", 20)));
        }
        if (F2.equals(favoriteId)) {
            return Optional.of(new NotifiableFavorite(F2, A2, E3, 1, "Harbour Lights Festival", "AU-SYD",
                    "Circular Quay", startsAt(now, "Australia/Sydney", 100)));
        }
        return Optional.empty();
    }

    // 18:00 local time, a number of days after today in the event's city (seed §6.2).
    private static Instant startsAt(Instant now, String zone, int days) {
        ZoneId city = ZoneId.of(zone);
        return LocalDate.ofInstant(now, city).plusDays(days).atTime(LocalTime.of(18, 0)).atZone(city).toInstant();
    }
}
