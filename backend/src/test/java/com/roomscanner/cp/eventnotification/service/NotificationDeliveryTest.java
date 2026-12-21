package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.BookingNoticeType;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationPushEligibility;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** Sending saved notices on a real PostgreSQL (#35 §5 to §7): the push check, the outbox, retries and emails. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class NotificationDeliveryTest {

    private static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID OTHER = UUID.fromString("10000000-0000-4000-8000-000000000009");
    private static final UUID FAVORITE = UUID.fromString("31000000-0000-4000-8000-000000000001");

    @Autowired
    NotificationService service;

    @Autowired
    NotificationPushEligibility eligibility;

    @Autowired
    NotificationRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    PremiumApi premium;

    @MockitoBean
    EventApi events;

    private UUID event;

    @BeforeEach
    void insertCustomerAndEvent() {
        insertCustomer(A2, "a2@example.com", "412345602");
        insertCustomer(OTHER, "other@example.com", "412345609");
        event = jdbc.queryForObject("""
                INSERT INTO regional_event (city_id, created_by_account_id, name, description, location, starts_at, ends_at)
                VALUES ('AU-SYD', ?, 'Harbour Lights Festival', 'Test event.', 'Circular Quay', now(), now() + interval '1 day')
                RETURNING event_id
                """, UUID.class, A2);
    }

    @Test
    void aBookingNoticeMayBePushedToItsOwnerOnly() {
        UUID notice = saveBookingNotice();

        assertThat(eligibility.mayPush(A2, notice)).isTrue();
        assertThat(eligibility.mayPush(OTHER, notice)).isFalse();
        assertThat(eligibility.mayPush(A2, UUID.randomUUID())).isFalse();
    }

    @Test
    void anEventNoticeMayBePushedOnlyWhileItsFavouriteStillCountsForTheSameVersion() {
        UUID notice = saveEventNotice();

        assertThat(eligibility.mayPush(A2, notice)).isTrue();

        given(events.findNotifiable(eq(FAVORITE), any())).willReturn(Optional.of(favorite(2)));
        assertThat(eligibility.mayPush(A2, notice)).as("the event changed since").isFalse();

        given(events.findNotifiable(eq(FAVORITE), any())).willReturn(Optional.empty());
        assertThat(eligibility.mayPush(A2, notice)).as("the favourite was removed").isFalse();
    }

    @Test
    void withoutAnEventApiTheCheckOfAnEventNoticeFailsInsteadOfAnswering() {
        UUID notice = saveEventNotice();
        NotificationPushEligibility withoutEvents = new NotificationPushEligibilityService(repository,
                new StaticListableBeanFactory().getBeanProvider(EventApi.class));

        assertThatThrownBy(() -> withoutEvents.mayPush(A2, notice)).isInstanceOf(IllegalStateException.class);
        assertThat(withoutEvents.mayPush(A2, saveBookingNotice())).isTrue();
    }

    private UUID saveBookingNotice() {
        UUID order = jdbc.queryForObject("""
                INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in, check_out,
                                           property_time_zone, quantity, adults, children, membership_at_quote,
                                           subtotal_minor, total_minor, currency, room_snapshot)
                VALUES (?, 'a0000000-0000-4000-8000-000000000001', 'room-1', 'qte_test_1', now(), DATE '2027-03-01',
                        DATE '2027-03-03', 'Australia/Sydney', 1, 2, 0, 'STANDARD', 36000, 36000, 'AUD', '{}')
                RETURNING order_id
                """, UUID.class, A2);
        service.notifyBookingOutcome(new BookingNotice(A2, order, 1, BookingNoticeType.CANCELLED, "bkg_test_1",
                BookingStatus.CANCELLED, null, "Harbour Inn", "Double Room", LocalDate.parse("2027-03-01"),
                LocalDate.parse("2027-03-03"), 1, new Money(36_000, "AUD")));
        return jdbc.queryForObject("SELECT notification_id FROM notification WHERE order_id = ?", UUID.class, order);
    }

    private UUID saveEventNotice() {
        given(events.findNotifiable(eq(FAVORITE), any())).willReturn(Optional.of(favorite(1)));
        service.notifyEventSuggestion(new EventSuggestionNotice(FAVORITE, 1, List.of()));
        return jdbc.queryForObject("SELECT notification_id FROM notification WHERE event_id = ?", UUID.class, event);
    }

    private NotifiableFavorite favorite(long version) {
        return new NotifiableFavorite(FAVORITE, A2, event, version, "Harbour Lights Festival", "AU-SYD", "Circular Quay",
                Instant.parse("2027-03-01T09:00:00Z"));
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
}
