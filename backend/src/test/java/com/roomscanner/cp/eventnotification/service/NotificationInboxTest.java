package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willReturn;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

/** The inbox list on a real PostgreSQL (#35 §3, §7 and §9): who sees what, the order and the pages. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class NotificationInboxTest {

    private static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID OTHER = UUID.fromString("10000000-0000-4000-8000-000000000009");
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    NotificationInternalApi inbox;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoSpyBean // wraps the real service, so Premium's own controller still finds it
    PremiumApi premium;

    private UUID event;
    private UUID order;

    @BeforeEach
    void insertCustomersEventAndOrder() {
        insertCustomer(A2, "a2@example.com", "412345602");
        insertCustomer(OTHER, "other@example.com", "412345609");
        event = jdbc.queryForObject("""
                INSERT INTO regional_event (city_id, created_by_account_id, name, description, location, starts_at, ends_at)
                VALUES ('AU-SYD', ?, 'Harbour Lights Festival', 'Test event.', 'Circular Quay', now(), now() + interval '1 day')
                RETURNING event_id
                """, UUID.class, A2);
        order = jdbc.queryForObject("""
                INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in, check_out,
                                           property_time_zone, quantity, adults, children, membership_at_quote,
                                           subtotal_minor, total_minor, currency, room_snapshot)
                VALUES (?, 'a0000000-0000-4000-8000-000000000001', 'room-1', 'qte_test_1', now(), DATE '2027-03-01',
                        DATE '2027-03-03', 'Australia/Sydney', 1, 2, 0, 'STANDARD', 36000, 36000, 'AUD', '{}')
                RETURNING order_id
                """, UUID.class, A2);
        willReturn(false).given(premium).isActivePremium(any(), any());
    }

    @Test
    void newestFirstAndNoticesWithTheSameTimeAreNeverSkippedBetweenPages() {
        List<UUID> saved = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            // Ten of them share one time, so only the ID keeps their order.
            saved.add(insertBooking(A2, "IN_APP", i < 10 ? NOW : NOW.minusSeconds(i), null));
        }

        NotificationPage first = inbox.list(A2, false, null);
        NotificationPage second = inbox.list(A2, false, first.nextCursor());

        assertThat(first.items()).hasSize(NotificationService.PAGE_SIZE);
        assertThat(first.nextCursor()).isNotNull();
        assertThat(second.items()).hasSize(5);
        assertThat(second.nextCursor()).isNull();
        assertThat(first.total()).isEqualTo(25);

        List<NotificationView> all = new ArrayList<>(first.items());
        all.addAll(second.items());
        assertThat(new HashSet<>(all.stream().map(NotificationView::notificationId).toList()))
                .containsExactlyInAnyOrderElementsOf(saved);
        // IDs compared as text, as PostgreSQL does: Java's UUID.compareTo reads them as signed numbers.
        assertThat(all).isSortedAccordingTo(Comparator.comparing(NotificationView::createdAt)
                .thenComparing(n -> n.notificationId().toString()).reversed());
    }

    @Test
    void unreadOnlyShowsTheUnreadOnesAndTotalIsTheBellNumber() {
        insertBooking(A2, "IN_APP", NOW.minusSeconds(3), NOW.minusSeconds(1));
        insertBooking(A2, "IN_APP", NOW.minusSeconds(2), null);
        insertBooking(A2, "IN_APP", NOW.minusSeconds(1), null);

        NotificationPage unread = inbox.list(A2, true, null);

        assertThat(unread.items()).hasSize(2).allSatisfy(n -> assertThat(n.readAt()).isNull());
        assertThat(unread.total()).isEqualTo(2);
        assertThat(inbox.list(A2, false, null).total()).isEqualTo(3);
    }

    @Test
    void anotherCustomersNoticesAndEmailRowsNeverAppear() {
        insertBooking(OTHER, "IN_APP", NOW, null);
        insertBooking(A2, "EMAIL", NOW, null);

        NotificationPage page = inbox.list(A2, false, null);

        assertThat(page.items()).isEmpty();
        assertThat(page.total()).isZero();
    }

    @Test
    void aBookingNoticeCarriesItsSavedDetailsAndNoOtherKind() {
        insertBooking(A2, "IN_APP", NOW, null);

        NotificationView notice = inbox.list(A2, false, null).items().get(0);

        assertThat(notice.kind()).isEqualTo(NotificationKind.BOOKING);
        assertThat(notice.title()).isEqualTo("Your booking is confirmed");
        assertThat(notice.createdAt()).isEqualTo(NOW);
        assertThat(notice.booking().orderId()).isEqualTo(order);
        assertThat(notice.booking().bookingRef()).isEqualTo("bkg_test_1");
        assertThat(notice.booking().bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(notice.booking().cancellationStatus()).as("not in a notice saved before this field").isNull();
        assertThat(notice.event()).isNull();
        assertThat(notice.suggestions()).isNull();
        assertThat(notice.subscription()).isNull();
    }

    @Test
    void anEventNoticeIsHiddenWithoutPremiumAndComesBackWithIt() {
        UUID id = insertEvent(A2, NOW);

        assertThat(inbox.list(A2, false, null).items()).isEmpty();
        assertThat(inbox.list(A2, false, null).total()).isZero();

        willReturn(true).given(premium).isActivePremium(eq(A2), any());
        NotificationView notice = inbox.list(A2, false, null).items().get(0);

        assertThat(notice.notificationId()).isEqualTo(id);
        assertThat(notice.event().eventId()).isEqualTo(event);
        assertThat(notice.searchLink()).isEqualTo("/search?cityId=AU-SYD");
        assertThat(notice.suggestions()).singleElement().satisfies(s -> {
            assertThat(s.name()).isEqualTo("Harborview Hostel");
            assertThat(s.pricePerNight()).isEqualTo(new Money(9500, "AUD"));
            assertThat(s.overallRating()).isNull();
        });
    }

    @Test
    void aChangedCursorOrOneMadeForAnotherFilterIsRefused() {
        for (int i = 0; i < 21; i++) {
            insertBooking(A2, "IN_APP", NOW.minusSeconds(i), null);
        }
        String cursor = inbox.list(A2, false, null).nextCursor();

        assertThatThrownBy(() -> inbox.list(A2, false, "not-a-cursor")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> inbox.list(A2, true, cursor)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> inbox.list(OTHER, false, cursor)).isInstanceOf(ApiException.class);
    }

    @Test
    void markAsReadSetsReadAtAndASecondCallKeepsTheFirstTime() {
        UUID unread = insertBooking(A2, "IN_APP", NOW.minusSeconds(2), null);
        UUID alreadyRead = insertBooking(A2, "IN_APP", NOW.minusSeconds(1), NOW.minusSeconds(60));

        inbox.markRead(A2, unread);
        inbox.markRead(A2, alreadyRead);

        assertThat(readAt(unread)).isNotNull();
        assertThat(readAt(alreadyRead)).isEqualTo(NOW.minusSeconds(60));
        assertThat(inbox.list(A2, true, null).total()).isZero();
    }

    @Test
    void aNoticeTheCustomerCantSeeIsNotFoundForEveryReason() {
        UUID othersNotice = insertBooking(OTHER, "IN_APP", NOW, null);
        UUID emailRow = insertBooking(A2, "EMAIL", NOW, null);
        UUID hiddenEvent = insertEvent(A2, NOW);

        for (UUID id : List.of(othersNotice, emailRow, hiddenEvent, UUID.randomUUID())) {
            assertThatThrownBy(() -> inbox.markRead(A2, id))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code())
                            .isEqualTo(NotificationService.NOTIFICATION_NOT_FOUND));
        }
        assertThat(readAt(othersNotice)).isNull();
        assertThat(readAt(hiddenEvent)).isNull();
    }

    @Test
    void anEventNoticeCanBeMarkedReadWhilePremiumIsActive() {
        UUID id = insertEvent(A2, NOW);
        willReturn(true).given(premium).isActivePremium(eq(A2), any());

        inbox.markRead(A2, id);

        assertThat(readAt(id)).isNotNull();
    }

    private Instant readAt(UUID notificationId) {
        java.time.OffsetDateTime value = jdbc.queryForObject("SELECT read_at FROM notification WHERE notification_id = ?",
                java.time.OffsetDateTime.class, notificationId);
        return value == null ? null : value.toInstant();
    }

    private void insertCustomer(UUID id, String email, String phone) {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, ?, '+61', ?, 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, id, email, phone);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')",
                id);
    }

    /** A sent booking notice; only in-app rows are published. */
    private UUID insertBooking(UUID customer, String channel, Instant createdAt, Instant readAt) {
        return jdbc.queryForObject("""
                INSERT INTO notification (customer_id, kind, order_id, channel, content_snapshot, dedupe_key,
                                          delivery_status, published_at, created_at, delivered_at, read_at)
                VALUES (?, 'BOOKING', ?, ?, jsonb_build_object('title', 'Your booking is confirmed', 'body', 'Confirmed.',
                        'booking', jsonb_build_object('orderId', ?::text, 'bookingRef', 'bkg_test_1',
                                                      'bookingStatus', 'CONFIRMED', 'returnPayoutStatus', null)),
                        gen_random_uuid()::text, 'SENT', CASE WHEN ?::text = 'IN_APP' THEN ?::timestamptz END,
                        ?::timestamptz, ?::timestamptz, ?::timestamptz)
                RETURNING notification_id
                """, UUID.class, customer, order, channel, order, channel, utc(createdAt), utc(createdAt),
                utc(createdAt), utc(readAt));
    }

    /** A sent event notice with one suggested place to stay. */
    private UUID insertEvent(UUID customer, Instant createdAt) {
        UUID id = jdbc.queryForObject("""
                INSERT INTO notification (customer_id, kind, event_id, favorite_instance_id, event_version, channel,
                                          content_snapshot, dedupe_key, delivery_status, published_at, created_at,
                                          delivered_at)
                VALUES (?, 'EVENT', ?, gen_random_uuid(), 1, 'IN_APP',
                        jsonb_build_object('title', 'Harbour Lights Festival is coming up', 'body', 'Places to stay.',
                            'event', jsonb_build_object('eventId', ?::text, 'name', 'Harbour Lights Festival',
                                'cityId', 'AU-SYD', 'location', 'Circular Quay', 'startsAt', '2027-03-01T09:00:00Z'),
                            'searchLink', '/search?cityId=AU-SYD'),
                        gen_random_uuid()::text, 'SENT', ?, ?, ?)
                RETURNING notification_id
                """, UUID.class, customer, event, event, utc(createdAt), utc(createdAt), utc(createdAt));
        jdbc.update("""
                INSERT INTO notification_suggestion (notification_id, rank, provider_id, provider_name, provider_type,
                                                     room_name, room_type, nightly_amount_minor, currency)
                VALUES (?, 1, 'a0000000-0000-4000-8000-000000000001', 'Harborview Hostel', 'MOTEL_HOSTEL',
                        'Bunk Bed', 'BUNK', 9500, 'AUD')
                """, id);
        return id;
    }

    private static java.time.OffsetDateTime utc(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
