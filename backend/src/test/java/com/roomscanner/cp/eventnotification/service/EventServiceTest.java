package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.EventPage;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.dto.UpdateEventRequest;
import com.roomscanner.cp.eventnotification.repository.EventFavoriteRepository;
import com.roomscanner.cp.eventnotification.repository.RegionalEventRepository;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.annotation.Transactional;

/** The events rules (#34 §5.3 - §5.5) on a real PostgreSQL; Premium and Search are fakes. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class EventServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z");
    private static final UUID PREMIUM = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID STANDARD = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID ADMIN = UUID.fromString("10000000-0000-4000-8000-000000000008");

    @Autowired
    RegionalEventRepository eventRows;
    @Autowired
    EventFavoriteRepository favoriteRows;
    @Autowired
    JdbcTemplate jdbc;

    private final PremiumApi premium = mock(PremiumApi.class);
    private final SearchApi search = mock(SearchApi.class);
    private EventService events;

    @BeforeEach
    void setUp() {
        // Countries and the cities AU-SYD and VN-HCM come from the reference-data migration (#30).
        account(PREMIUM, "412345602", "CUSTOMER");
        account(STANDARD, "412345601", "CUSTOMER");
        account(ADMIN, "412345608", "ADMIN");
        given(premium.isActivePremium(eq(PREMIUM), any())).willReturn(true);
        given(search.timeZoneOf("AU-SYD")).willReturn(ZoneId.of("Australia/Sydney"));
        given(search.timeZoneOf("VN-HCM")).willReturn(ZoneId.of("Asia/Ho_Chi_Minh"));
        given(search.timeZoneOf("nowhere")).willThrow(new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Unknown city."));
        events = new EventService(eventRows, favoriteRows, premium, search, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void listsOngoingAndComingEventsSoonestFirstUntilTheMomentTheyEnd() {
        create("Later", "VN-HCM", NOW.plus(Duration.ofDays(30)), NOW.plus(Duration.ofDays(31)));
        create("Ongoing", "AU-SYD", NOW.minus(Duration.ofHours(1)), NOW.plusSeconds(1));
        create("Just ended", "AU-SYD", NOW.minus(Duration.ofHours(1)), NOW);
        UUID cancelled = create("Cancelled", "AU-SYD", NOW.plusSeconds(1), NOW.plusSeconds(2)).eventId();
        events.update(cancelled, edit(1, null, null, EventStatus.CANCELLED));

        EventPage all = events.listPublished(PREMIUM, null, null, null);
        assertThat(all.items()).extracting(EventResponse::name).containsExactly("Ongoing", "Later");
        assertThat(all.items()).extracting(EventResponse::timeZone).containsExactly("Australia/Sydney", "Asia/Ho_Chi_Minh");
        assertThat(all.nextCursor()).isNull();
        assertThat(events.listPublished(PREMIUM, "VN-HCM", null, null).items()).extracting(EventResponse::name).containsExactly("Later");
        assertThat(events.listPublished(PREMIUM, null, NOW.plusSeconds(1), null).items()).extracting(EventResponse::name).containsExactly("Later");
    }

    /** The admin page (#134): what can still be edited, cancelled ones too, and no isFavorite. No Premium involved. */
    @Test
    void theAdminListHasEveryEventThatHasNotEndedAlsoCancelledOnes() {
        create("Later", "VN-HCM", NOW.plus(Duration.ofDays(30)), NOW.plus(Duration.ofDays(31)));
        create("Just ended", "AU-SYD", NOW.minus(Duration.ofHours(1)), NOW);
        UUID cancelled = create("Cancelled", "AU-SYD", NOW.plusSeconds(1), NOW.plusSeconds(2)).eventId();
        events.update(cancelled, edit(1, null, null, EventStatus.CANCELLED));

        EventPage all = events.listForAdmin(null);
        assertThat(all.items()).extracting(EventResponse::name).containsExactly("Cancelled", "Later");
        assertThat(all.items()).extracting(EventResponse::status).containsExactly(EventStatus.CANCELLED, EventStatus.PUBLISHED);
        assertThat(all.items()).extracting(EventResponse::isFavorite).containsOnlyNulls();
        assertError(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", () -> events.listForAdmin("changed"));
    }

    @Test
    void theCursorContinuesWithoutRepeatingOrMissingEventsThatStartTogether() {
        for (int i = 0; i < EventService.PAGE_SIZE + 3; i++) {
            create("Event " + i, "AU-SYD", NOW.plusSeconds(60), NOW.plusSeconds(120));
        }
        EventPage first = events.listPublished(PREMIUM, null, null, null);
        EventPage second = events.listPublished(PREMIUM, null, null, first.nextCursor());

        assertThat(first.items()).hasSize(EventService.PAGE_SIZE);
        assertThat(second.items()).hasSize(3).doesNotContainAnyElementsOf(first.items());
        assertThat(second.nextCursor()).isNull();
        assertError(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", () -> events.listPublished(PREMIUM, null, null, "changed"));
    }

    @Test
    void everythingButRemovingAFavouriteNeedsPremium() {
        UUID id = coming().eventId();
        assertError(HttpStatus.FORBIDDEN, "PREMIUM_REQUIRED", () -> events.listPublished(STANDARD, null, null, null));
        assertError(HttpStatus.FORBIDDEN, "PREMIUM_REQUIRED", () -> events.listFavorites(STANDARD, null));
        assertError(HttpStatus.FORBIDDEN, "PREMIUM_REQUIRED", () -> events.favorite(STANDARD, id));
        events.unfavorite(STANDARD, id); // nothing to remove is fine too
    }

    @Test
    void favouritingTwiceKeepsTheFirstFavourite() {
        UUID id = coming().eventId();
        var first = events.favorite(PREMIUM, id);
        var again = events.favorite(PREMIUM, id);

        assertThat(first.isNew()).isTrue();
        assertThat(again.isNew()).isFalse();
        assertThat(again.favorite()).isEqualTo(first.favorite());
        assertThat(first.favorite().notifyAt()).isEqualTo(Instant.parse("2027-02-10T17:00:00Z")); // the SRS example
        assertThat(events.listFavorites(PREMIUM, null).items()).extracting(EventResponse::eventId).containsExactly(id);
        assertThat(events.listPublished(PREMIUM, null, null, null).items().getFirst().isFavorite()).isTrue();

        events.unfavorite(PREMIUM, id);
        assertThat(events.listPublished(PREMIUM, null, null, null).items().getFirst().isFavorite()).isFalse();
    }

    @Test
    void anUnknownOrCancelledEventCannotBeFavourited() {
        UUID id = coming().eventId();
        events.update(id, edit(1, null, null, EventStatus.CANCELLED));
        assertError(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", () -> events.favorite(PREMIUM, id));
        assertError(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", () -> events.favorite(PREMIUM, UUID.randomUUID()));
    }

    @Test
    void anOldVersionIsRefusedAndOnlySentFieldsChange() {
        EventResponse event = coming();
        EventResponse moved = events.update(event.eventId(), edit(1, "Main gate", null, null));

        assertThat(moved.version()).isEqualTo(2);
        assertThat(moved.location()).isEqualTo("Main gate");
        assertThat(moved.name()).isEqualTo(event.name());
        assertError(HttpStatus.CONFLICT, "VERSION_CONFLICT", () -> events.update(event.eventId(), edit(1, "Back gate", null, null)));
        assertError(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", () -> events.update(UUID.randomUUID(), edit(1, null, null, null)));
        assertError(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", () -> events.update(event.eventId(), edit(2, " ", null, null)));
        assertError(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", () -> create("Bad city", "nowhere", NOW, NOW.plusSeconds(1)));
        assertError(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", () -> create("No length", "AU-SYD", NOW, NOW));
    }

    @Test
    void anEditMovesUnsentRemindersAndKeepsThemValid() {
        UUID event = coming().eventId();
        UUID favorite = events.favorite(PREMIUM, event).favorite().favoriteId();

        events.update(event, edit(1, "Main gate", null, null)); // not the date: the reminder must survive
        assertThat(events.findNotifiable(favorite, NOW)).get().extracting(f -> f.location()).isEqualTo("Main gate");

        events.update(event, edit(2, null, Instant.parse("2027-04-12T17:00:00Z"), null)); // one day later
        assertThat(events.claimDueFavorites(Instant.parse("2027-02-11T16:59:59Z"), 10)).isEmpty();
        assertThat(events.claimDueFavorites(Instant.parse("2027-02-11T17:00:00Z"), 10)).singleElement()
                .satisfies(due -> assertThat(due.eventVersion()).isEqualTo(due.scheduledEventVersion()).isEqualTo(3));

        events.markNotified(favorite, NOW);
        assertThat(events.claimDueFavorites(Instant.parse("2027-03-01T00:00:00Z"), 10)).isEmpty();
        events.update(event, edit(3, "Moved again", null, null)); // after it was claimed: the old notice is out of date
        assertThat(events.findNotifiable(favorite, NOW)).isEmpty();
    }

    @Test
    void aFavouriteIsNotNotifiedAfterPremiumTheEventOrTheFavouriteIsGone() {
        EventResponse event = coming();
        UUID favorite = events.favorite(PREMIUM, event.eventId()).favorite().favoriteId();
        assertThat(events.findNotifiable(favorite, NOW)).isPresent();
        assertThat(events.findNotifiable(favorite, event.endsAt())).isEmpty();

        given(premium.isActivePremium(eq(PREMIUM), any())).willReturn(false);
        assertThat(events.findNotifiable(favorite, NOW)).isEmpty();
        given(premium.isActivePremium(eq(PREMIUM), any())).willReturn(true);

        events.update(event.eventId(), edit(1, null, null, EventStatus.CANCELLED));
        assertThat(events.findNotifiable(favorite, NOW)).isEmpty();
        events.unfavorite(PREMIUM, event.eventId());
        assertThat(events.findNotifiable(favorite, NOW)).isEmpty();
    }

    @Test
    void aClaimedReminderIsFreeAgainAfterFiveMinutesUnlessItWasSent() {
        UUID favorite = events.favorite(PREMIUM, soon("Soon").eventId()).favorite().favoriteId();

        assertThat(events.claimDueFavorites(NOW, 10)).singleElement() // already due, so at once
                .satisfies(due -> assertThat(due.favoriteId()).isEqualTo(favorite));
        assertThat(events.claimDueFavorites(NOW.plusSeconds(299), 10)).isEmpty();
        assertThat(events.claimDueFavorites(NOW.plusSeconds(300), 10)).hasSize(1);

        events.markNotified(favorite, NOW.plusSeconds(301));
        assertThat(events.claimDueFavorites(NOW.plusSeconds(900), 10)).isEmpty();
    }

    @Test
    void anEditEndsTheClaimSoTheReminderForTheNewTimeStillGoesOut() {
        UUID event = soon("Soon").eventId();
        UUID favorite = events.favorite(PREMIUM, event).favorite().favoriteId();
        assertThat(events.claimDueFavorites(NOW, 10)).hasSize(1);

        events.update(event, edit(1, "Main gate", null, null)); // while the first reminder is being sent
        events.markNotified(favorite, NOW);

        assertThat(events.claimDueFavorites(NOW, 10)).singleElement()
                .satisfies(due -> assertThat(due.eventVersion()).isEqualTo(due.scheduledEventVersion()).isEqualTo(2));
    }

    @Test
    void cancelledAndEndedEventsAreNotClaimed() {
        EventResponse cancelled = soon("Cancelled");
        events.favorite(PREMIUM, cancelled.eventId());
        events.update(cancelled.eventId(), edit(1, null, null, EventStatus.CANCELLED));
        EventResponse ending = soon("Ending");
        events.favorite(PREMIUM, ending.eventId());

        assertThat(events.claimDueFavorites(ending.endsAt(), 10)).isEmpty();
        assertThat(events.claimDueFavorites(ending.endsAt().minusSeconds(1), 10)).singleElement()
                .satisfies(due -> assertThat(due.eventId()).isEqualTo(ending.eventId()));
    }

    // A favourite that is never sent (Premium has ended) must not take the place of the others in every round.
    @Test
    void neverClaimedRemindersComeBeforeTheOnesThatWereTriedAlready() {
        UUID tried = events.favorite(PREMIUM, soon("Tried").eventId()).favorite().favoriteId();
        assertThat(events.claimDueFavorites(NOW, 1)).hasSize(1);
        UUID fresh = events.favorite(PREMIUM, soon("Fresh").eventId()).favorite().favoriteId();

        Instant later = NOW.plusSeconds(300);
        assertThat(events.claimDueFavorites(later, 1)).extracting(DueFavorite::favoriteId).containsExactly(fresh);
        assertThat(events.claimDueFavorites(later, 1)).extracting(DueFavorite::favoriteId).containsExactly(tried);
    }

    // #111: Notifications calls this inside its save transaction, so an admin edit must wait until the notice is saved.
    @Test
    void aNotifiableFavouriteKeepsTheEventLockedAgainstEdits() {
        UUID event = coming().eventId();
        UUID favorite = events.favorite(PREMIUM, event).favorite().favoriteId();
        RegionalEventRepository watched = spy(AopTestUtils.<RegionalEventRepository>getUltimateTargetObject(eventRows));
        EventService checking = new EventService(watched, favoriteRows, premium, search, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(checking.findNotifiable(favorite, NOW)).isPresent();
        verify(watched).findForShare(event);
        verify(watched, never()).find(event);
    }

    // Starts in 10 days, so the reminder of a new favourite is due at once.
    private EventResponse soon(String name) {
        return create(name, "VN-HCM", NOW.plus(Duration.ofDays(10)), NOW.plus(Duration.ofDays(11)));
    }

    // 12 April 2027, 00:00 in Vietnam.
    private EventResponse coming() {
        return create("Temple Festival", "VN-HCM", Instant.parse("2027-04-11T17:00:00Z"), Instant.parse("2027-04-14T17:00:00Z"));
    }

    private EventResponse create(String name, String cityId, Instant startsAt, Instant endsAt) {
        return events.create(ADMIN, new CreateEventRequest(name, cityId, "Somewhere", startsAt, endsAt, null));
    }

    private static UpdateEventRequest edit(long version, String location, Instant startsAt, EventStatus status) {
        return new UpdateEventRequest(version, null, null, location, startsAt, null, null, status);
    }

    private void account(UUID id, String phone, String role) {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, ?, '+61', ?, 'LOCAL', '$argon2id$test-only', ?, 'ACTIVE', now())
                """, id, id + "@example.com", phone, role);
        if (role.equals("CUSTOMER")) {
            jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", id);
        }
    }

    private static void assertError(HttpStatus status, String code, Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }
}
