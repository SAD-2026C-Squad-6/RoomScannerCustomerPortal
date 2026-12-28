package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventFavoritedSender;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.UpdateEventRequest;
import com.roomscanner.cp.eventnotification.repository.EventFavoriteRepository;
import com.roomscanner.cp.eventnotification.repository.RegionalEventRepository;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.search.api.SearchApi;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** The 2-month reminder (#136) with the real Events code on a real PostgreSQL; the sender is a fake here (the Kafka one is tested in KafkaEventTest, #132). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class ReminderSchedulerTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z");
    private static final UUID CUSTOMER = UUID.fromString("13600000-0000-4000-8000-000000000002");

    @Autowired
    RegionalEventRepository eventRows;
    @Autowired
    EventFavoriteRepository favoriteRows;
    @Autowired
    JdbcTemplate jdbc;

    private final PremiumApi premium = mock(PremiumApi.class);
    private final SearchApi search = mock(SearchApi.class);
    private final Clock clock = mock(Clock.class);
    private final List<UUID> sent = new ArrayList<>(); // the events a reminder was sent for
    private EventService events;

    @BeforeEach
    void setUp() {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, 'reminder@example.com', '+61', '412345637', 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, CUSTOMER);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", CUSTOMER);
        given(premium.isActivePremium(eq(CUSTOMER), any())).willReturn(true);
        given(search.timeZoneOf("VN-HCM")).willReturn(ZoneId.of("Asia/Ho_Chi_Minh"));
        given(clock.instant()).willReturn(NOW);
        events = new EventService(eventRows, favoriteRows, premium, search, clock);
    }

    @Test
    void aFavouriteThatIsAlreadyDueGoesOutInTheNextRoundAndOnlyOnce() {
        UUID event = favouriteStartingIn(10);
        ReminderScheduler scheduler = scheduler(this::record);

        scheduler.sendDueReminders();
        assertThat(sent).containsExactly(event);

        given(clock.instant()).willReturn(NOW.plus(Duration.ofDays(1)));
        scheduler.sendDueReminders();
        assertThat(sent).containsExactly(event);
    }

    @Test
    void anEventFarAwayWaitsForItsDay() {
        UUID event = favourite(Instant.parse("2027-04-11T17:00:00Z")); // 12 April in Vietnam, the SRS example
        ReminderScheduler scheduler = scheduler(this::record);

        given(clock.instant()).willReturn(Instant.parse("2027-02-10T16:59:59Z"));
        scheduler.sendDueReminders();
        assertThat(sent).isEmpty();

        given(clock.instant()).willReturn(Instant.parse("2027-02-10T17:00:00Z")); // 11 February, 00:00
        scheduler.sendDueReminders();
        assertThat(sent).containsExactly(event);
    }

    @Test
    void aCustomerWhosePremiumHasEndedGetsNoReminder() {
        favouriteStartingIn(10);
        given(premium.isActivePremium(eq(CUSTOMER), any())).willReturn(false);

        scheduler(this::record).sendDueReminders();

        assertThat(sent).isEmpty();
        assertThat(notified()).isZero();
    }

    // All three are claimed together; while the first is being sent, the other two change.
    @Test
    void aFavouriteThatWasRemovedOrCancelledAfterTheClaimIsNotSent() {
        UUID first = favouriteStartingIn(10);
        UUID removed = favouriteStartingIn(11);
        UUID cancelled = favouriteStartingIn(12);
        sortDueTimes(first, removed, cancelled);

        scheduler(favorite -> {
            record(favorite);
            events.unfavorite(CUSTOMER, removed);
            events.update(cancelled, edit(null, EventStatus.CANCELLED));
        }).sendDueReminders();

        assertThat(sent).containsExactly(first);
    }

    @Test
    void anEventEditedAfterTheClaimIsSentWithItsNewVersionInTheNextRound() {
        UUID first = favouriteStartingIn(10);
        UUID edited = favouriteStartingIn(11);
        sortDueTimes(first, edited);
        List<Long> versions = new ArrayList<>();
        ReminderScheduler scheduler = scheduler(favorite -> {
            record(favorite);
            versions.add(favorite.eventVersion());
            if (favorite.eventId().equals(first)) {
                events.update(edited, edit("Main gate", null));
            }
        });

        scheduler.sendDueReminders();
        assertThat(sent).containsExactly(first);
        scheduler.sendDueReminders();
        assertThat(sent).containsExactly(first, edited);
        assertThat(versions).containsExactly(1L, 2L);
    }

    @Test
    void aFailedSendIsTriedAgainAfterFiveMinutesAndDoesNotStopTheOthers() {
        UUID failing = favouriteStartingIn(10);
        UUID other = favouriteStartingIn(11);
        sortDueTimes(failing, other);
        ReminderScheduler broken = scheduler(favorite -> {
            if (favorite.eventId().equals(failing)) {
                throw new IllegalStateException("broker down");
            }
            record(favorite);
        });

        broken.sendDueReminders();
        assertThat(sent).containsExactly(other);
        assertThat(notified()).isEqualTo(1);

        ReminderScheduler working = scheduler(this::record);
        given(clock.instant()).willReturn(NOW.plusSeconds(299));
        working.sendDueReminders();
        assertThat(sent).containsExactly(other);

        given(clock.instant()).willReturn(NOW.plusSeconds(300));
        working.sendDueReminders();
        assertThat(sent).containsExactly(other, failing);
    }

    // EventClaimTest covers the same moment in the database, with two real transactions.
    @Test
    void aSecondSchedulerRunningDuringTheSendingSendsNothingTwice() {
        UUID event = favouriteStartingIn(10);
        ReminderScheduler second = scheduler(this::record);

        scheduler(favorite -> {
            second.sendDueReminders();
            record(favorite);
        }).sendDueReminders();

        assertThat(sent).containsExactly(event);
    }

    @Test
    void withoutASenderNothingIsClaimedSoNoReminderIsLost() {
        UUID event = favouriteStartingIn(10);

        new ReminderScheduler(events, Optional.empty(), clock).sendDueReminders();

        assertThat(events.claimDueFavorites(NOW, 10)).extracting(DueFavorite::eventId).containsExactly(event);
    }

    private ReminderScheduler scheduler(EventFavoritedSender sender) {
        return new ReminderScheduler(events, Optional.of(sender), clock);
    }

    private void record(DueFavorite favorite) {
        sent.add(favorite.eventId());
    }

    private UUID favouriteStartingIn(int days) {
        return favourite(NOW.plus(Duration.ofDays(days)));
    }

    private UUID favourite(Instant startsAt) {
        UUID event = events.create(CUSTOMER, new CreateEventRequest("Festival", "VN-HCM", "Somewhere", startsAt,
                startsAt.plus(Duration.ofDays(1)), null)).eventId();
        events.favorite(CUSTOMER, event);
        return event;
    }

    /** Gives the favourites different due times, so they are sent in this order. */
    private void sortDueTimes(UUID... eventIds) {
        for (int i = 0; i < eventIds.length; i++) {
            jdbc.update("""
                    UPDATE event_favorite SET created_at = created_at - interval '1 hour',
                           notify_at = notify_at - interval '1 hour' + ? * interval '1 minute'
                     WHERE event_id = ?
                    """, i, eventIds[i]);
        }
    }

    private int notified() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM event_favorite WHERE customer_id = ? AND notified_at IS NOT NULL", Integer.class, CUSTOMER);
    }

    private static UpdateEventRequest edit(String location, EventStatus status) {
        return new UpdateEventRequest(1L, null, null, location, null, null, null, status);
    }
}
