package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willReturn;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.BookingNoticeType;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.CancellationRefusedNotice;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PayoutStatus;
import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.dto.ProviderType;
import com.roomscanner.cp.shared.dto.RoomType;
import com.roomscanner.cp.shared.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Saving notices on a real PostgreSQL (#35 §4, §7 and §9): one row per channel, one outbox row each, never twice, and
 * nothing when the caller's transaction is rolled back.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class NotificationSavingTest {

    private static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final LocalDate ACTIVE_TO = LocalDate.parse("2028-03-20");

    @Autowired
    NotificationService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    ApplicationContext context;

    @MockitoSpyBean // wraps the real service, so Premium's own controller still finds it
    PremiumApi premium;

    @MockitoSpyBean // wraps the real service, so the event controllers still find it
    EventApi events;

    private static final UUID FAVORITE = UUID.fromString("31000000-0000-4000-8000-000000000001");
    private static final String PROVIDER_1 = "a0000000-0000-4000-8000-00000000000a";
    private static final String PROVIDER_2 = "a0000000-0000-4000-8000-000000000002";

    private UUID subscription;

    @BeforeEach
    void insertCustomerAndSubscription() {
        subscription = insertCustomerWithSubscription(A2, "a2@example.com", "412345602");
        willReturn(false).given(premium).isActivePremium(any(), any());
    }

    @Test
    void theAppHasExactlyOneNotificationApiAndItIsTheRealService() {
        assertThat(context.getBeansOfType(NotificationApi.class)).hasSize(1).containsValue(service);
    }

    @Test
    void theAppHasExactlyOneEmailSenderAndItIsTheMailtrapOne() {
        assertThat(context.getBeansOfType(EmailSender.class).values()).singleElement()
                .satisfies(sender -> assertThat(sender.getClass().getSimpleName()).isEqualTo("MailtrapEmailSender"));
    }

    @Test
    void premiumActivatedSavesOneInboxNoticeAndQueuesIt() {
        service.notifyPremiumActivated(A2, subscription, ACTIVE_TO);

        List<Map<String, Object>> rows = notices(subscription);
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.get("channel")).isEqualTo("IN_APP");
            assertThat(row.get("delivery_status")).isEqualTo("PENDING");
            assertThat(row.get("published_at")).isNotNull();
            assertThat(row.get("dedupe_key")).isEqualTo(A2 + ":IN_APP:PREMIUM_ACTIVATED:" + subscription);
        });
        assertThat(outboxTypes(subscription)).containsExactly("SEND_IN_APP");

        NotificationView notice = service.list(A2, false, null).items().get(0);
        assertThat(notice.kind()).isEqualTo(NotificationKind.SUBSCRIPTION);
        assertThat(notice.title()).isEqualTo("Your Premium membership is active");
        assertThat(notice.body()).contains("20 Mar 2028");
        assertThat(notice.subscription().activeTo()).isEqualTo(ACTIVE_TO);
    }

    @Test
    void premiumExpiredSavesAnInboxNoticeAndAnUnpublishedEmailRow() {
        service.notifyPremiumExpired(A2, subscription, ACTIVE_TO);

        assertThat(notices(subscription)).extracting(row -> row.get("channel"))
                .containsExactlyInAnyOrder("IN_APP", "EMAIL");
        assertThat(jdbc.queryForObject("""
                SELECT published_at IS NULL AND content_snapshot -> 'email' ->> 'endedOn' = '2028-03-20'
                  FROM notification WHERE subscription_id = ? AND channel = 'EMAIL'
                """, Boolean.class, subscription)).isTrue();
        assertThat(outboxTypes(subscription)).containsExactlyInAnyOrder("SEND_IN_APP", "SEND_EMAIL");
        assertThat(service.list(A2, false, null).items()).hasSize(1);
    }

    @Test
    void theSameCallTwiceSavesAndQueuesEveryRowOnce() {
        service.notifyPremiumExpired(A2, subscription, ACTIVE_TO);
        service.notifyPremiumExpired(A2, subscription, ACTIVE_TO);
        service.notifyPremiumActivated(A2, subscription, ACTIVE_TO);
        service.notifyPremiumActivated(A2, subscription, ACTIVE_TO);

        assertThat(notices(subscription)).hasSize(3);
        assertThat(outboxTypes(subscription)).hasSize(3);
    }

    @Test
    void aRolledBackCallerLeavesNoNotice() {
        // Its own transaction, so it can be rolled back while this test's transaction stays open.
        TransactionTemplate caller = new TransactionTemplate(transactions);
        caller.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        UUID other = UUID.fromString("10000000-0000-4000-8000-000000000008");

        UUID otherSubscription = caller.execute(status -> {
            UUID saved = insertCustomerWithSubscription(other, "other@example.com", "412345608");
            service.notifyPremiumExpired(other, saved, ACTIVE_TO);
            assertThat(notices(saved)).hasSize(2);
            status.setRollbackOnly(); // e.g. the caller's own update failed after asking for the notice
            return saved;
        });

        assertThat(notices(otherSubscription)).isEmpty();
        assertThat(outboxTypes(otherSubscription)).isEmpty();
    }

    @Test
    void aConfirmedBookingSavesAnInboxNoticeAndTheConfirmationEmail() {
        UUID order = insertOrder();
        service.notifyBookingOutcome(booking(order, 2, BookingNoticeType.CONFIRMED, BookingStatus.CONFIRMED, null));

        assertThat(bookingNotices(order)).extracting(row -> row.get("channel"))
                .containsExactlyInAnyOrder("IN_APP", "EMAIL");
        assertThat(jdbc.queryForObject("""
                SELECT content_snapshot -> 'email' FROM notification WHERE order_id = ? AND channel = 'EMAIL'
                """, String.class, order)).contains("\"total\": \"360.00 AUD\"", "\"bookingRef\": \"bkg_test_1\"",
                "\"checkIn\": \"2027-03-01\"", "\"quantity\": \"1\"");

        NotificationView notice = service.list(A2, false, null).items().get(0);
        assertThat(notice.title()).isEqualTo("Your booking is confirmed");
        assertThat(notice.body()).isEqualTo("Harbour Inn confirmed your booking from 1 Mar 2027 to 3 Mar 2027.");
        assertThat(notice.booking().bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void otherOutcomesAreInboxOnlyAndEachNewVersionIsANewNotice() {
        UUID order = insertOrder();
        BookingNotice cancelled = booking(order, 3, BookingNoticeType.CANCELLED, BookingStatus.CANCELLED,
                PayoutStatus.PENDING);
        service.notifyBookingOutcome(cancelled);
        service.notifyBookingOutcome(cancelled);
        service.notifyBookingOutcome(booking(order, 4, BookingNoticeType.PAYOUT_SUCCEEDED, BookingStatus.CANCELLED,
                PayoutStatus.SUCCEEDED));

        assertThat(bookingNotices(order)).hasSize(2).allSatisfy(row -> assertThat(row.get("channel")).isEqualTo("IN_APP"));
        List<NotificationView> inbox = service.list(A2, false, null).items();
        assertThat(inbox).extracting(NotificationView::body).containsExactlyInAnyOrder(
                "Your booking at Harbour Inn was cancelled. Your money is on its way back.",
                "We returned 360.00 AUD for your booking at Harbour Inn.");
    }

    /** The booking did not change, so its confirmation must stay and the refusal needs its own identity (contract 7h). */
    @Test
    void aRefusedCancellationIsOneInboxNoticeNextToTheConfirmation() {
        UUID order = insertOrder();
        UUID command = UUID.randomUUID();
        service.notifyBookingOutcome(booking(order, 2, BookingNoticeType.CONFIRMED, BookingStatus.CONFIRMED, null));
        CancellationRefusedNotice refused = new CancellationRefusedNotice(A2, order, command, "bkg_test_1",
                BookingStatus.CONFIRMED, "Harbour Inn");

        service.notifyCancellationRefused(refused);
        service.notifyCancellationRefused(refused);

        assertThat(jdbc.queryForList("SELECT channel || ' ' || delivery_status FROM notification WHERE dedupe_key = ?",
                String.class, A2 + ":IN_APP:CANCEL_REFUSED:" + command)).containsExactly("IN_APP PENDING");
        assertThat(bookingNotices(order)).as("the confirmation, its email and the refusal").hasSize(3);
        NotificationView notice = service.list(A2, false, null).items().stream()
                .filter(n -> n.title().equals("Your booking was not cancelled")).findFirst().orElseThrow();
        assertThat(notice.kind()).isEqualTo(NotificationKind.BOOKING);
        assertThat(notice.body())
                .isEqualTo("Harbour Inn could not cancel your booking any more, so it stays as it is.");
        assertThat(notice.booking()).isEqualTo(new NotificationView.BookingInfo(order, "bkg_test_1",
                BookingStatus.CONFIRMED, null, "REJECTED"));

        service.notifyCancellationRefused(new CancellationRefusedNotice(A2, order, UUID.randomUUID(), "bkg_test_1",
                BookingStatus.CONFIRMED, "Harbour Inn"));
        assertThat(bookingNotices(order)).as("a second request refused is a second notice").hasSize(4);
    }

    /** One message of the partner's can say both: cancelled, and what happened to the money. */
    @Test
    void aCancellationSaysWhatHappenedToTheMoney() {
        UUID order = insertOrder();
        service.notifyBookingOutcome(booking(order, 3, BookingNoticeType.CANCELLED, BookingStatus.CANCELLED,
                PayoutStatus.FAILED));
        service.notifyBookingOutcome(booking(order, 4, BookingNoticeType.CANCELLED, BookingStatus.CANCELLED,
                PayoutStatus.SUCCEEDED));
        service.notifyBookingOutcome(booking(order, 5, BookingNoticeType.REJECTED, BookingStatus.REJECTED, null));
        assertThat(service.list(A2, false, null).items()).extracting(NotificationView::body).containsExactlyInAnyOrder(
                "Your booking at Harbour Inn was cancelled. Returning your money failed. Our team will look into it.",
                "Your booking at Harbour Inn was cancelled. Your money has been returned.",
                "Harbour Inn could not accept your booking.");
    }

    @Test
    void moneyIsWrittenWithTheCurrencysOwnDecimals() {
        assertThat(NotificationTexts.money(new Money(1_500_000, "VND"))).isEqualTo("1,500,000 VND");
        assertThat(NotificationTexts.money(new Money(18_900, "AUD"))).isEqualTo("189.00 AUD");
    }

    @Test
    void twoSuggestionsSaveOneNoticeWithTwoRowsAndOneOutboxRowEvenWhenTheAnswerComesTwice() {
        UUID event = insertEvent();
        willReturn(Optional.of(favorite(event, 1))).given(events).findNotifiable(eq(FAVORITE), any());
        EventSuggestionNotice answer = new EventSuggestionNotice(FAVORITE, 1, List.of(
                provider(PROVIDER_1, new Money(9_500, "AUD"), null), provider(PROVIDER_2, new Money(18_900, "AUD"), "4.25")));

        service.notifyEventSuggestion(answer);
        service.notifyEventSuggestion(answer);

        assertThat(eventNotices(event)).singleElement().satisfies(row -> {
            assertThat(row.get("favorite_instance_id")).isEqualTo(FAVORITE);
            assertThat(row.get("dedupe_key")).isEqualTo(A2 + ":IN_APP:EVENT:" + FAVORITE + ":1");
        });
        assertThat(suggestionIds(event)).containsExactly(PROVIDER_1, PROVIDER_2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM core_outbox o JOIN notification n ON o.aggregate_key = n.notification_id::text
                 WHERE n.event_id = ?
                """, Integer.class, event)).isEqualTo(1);

        willReturn(true).given(premium).isActivePremium(eq(A2), any());
        NotificationView notice = service.list(A2, false, null).items().get(0);
        assertThat(notice.title()).isEqualTo("Harbour Lights Festival is coming up");
        assertThat(notice.body()).isEqualTo("Two top-rated places to stay near Circular Quay.");
        assertThat(notice.searchLink()).isEqualTo("/search?cityId=AU-SYD");
        assertThat(notice.suggestions()).extracting(SuggestedProvider::providerId).containsExactly(PROVIDER_1, PROVIDER_2);
    }

    @Test
    void aLateAnswerOrAFavouriteThatMayNoLongerBeNotifiedSavesNothing() {
        UUID event = insertEvent();
        EventSuggestionNotice forVersion1 = new EventSuggestionNotice(FAVORITE, 1, List.of());

        willReturn(Optional.empty()).given(events).findNotifiable(eq(FAVORITE), any());
        service.notifyEventSuggestion(forVersion1);
        willReturn(Optional.of(favorite(event, 2))).given(events).findNotifiable(eq(FAVORITE), any());
        service.notifyEventSuggestion(forVersion1);
        assertThat(eventNotices(event)).isEmpty();

        service.notifyEventSuggestion(new EventSuggestionNotice(FAVORITE, 2, List.of()));
        assertThat(eventNotices(event)).singleElement()
                .satisfies(row -> assertThat(row.get("event_version")).isEqualTo(2L));
        assertThat(suggestionIds(event)).isEmpty();
    }

    @Test
    void badSuggestionsFromThePartnerAreSkippedAndTheRestSavedLowerCase() {
        UUID event = insertEvent();
        willReturn(Optional.of(favorite(event, 1))).given(events).findNotifiable(eq(FAVORITE), any());
        Money price = new Money(9_500, "AUD");

        service.notifyEventSuggestion(new EventSuggestionNotice(FAVORITE, 1, List.of(
                provider("provider-1", price, null),                       // not a UUID
                provider(PROVIDER_1, new Money(0, "AUD"), null),           // no price
                provider(PROVIDER_1, new Money(9_500, "EUR"), null),       // unknown currency
                provider(PROVIDER_1, price, "6"),                          // rating above 5
                provider(PROVIDER_1.toUpperCase(), price, "4.5"),          // fine: saved lower-case
                provider(PROVIDER_1, price, null),                         // the same provider again
                provider(PROVIDER_2, price, null),                         // fine
                provider("a0000000-0000-4000-8000-000000000003", price, null))));  // fine, but only 2 are kept

        assertThat(suggestionIds(event)).containsExactly(PROVIDER_1, PROVIDER_2);
    }

    private NotifiableFavorite favorite(UUID event, long version) {
        return new NotifiableFavorite(FAVORITE, A2, event, version, "Harbour Lights Festival", "AU-SYD", "Circular Quay",
                Instant.parse("2027-03-01T09:00:00Z"));
    }

    private static SuggestedProvider provider(String id, Money price, String rating) {
        return new SuggestedProvider(id, "Harborview Hostel", null, ProviderType.MOTEL_HOSTEL,
                rating == null ? null : new BigDecimal(rating), price, "Bunk Bed", RoomType.BUNK);
    }

    private UUID insertEvent() {
        return jdbc.queryForObject("""
                INSERT INTO regional_event (city_id, created_by_account_id, name, description, location, starts_at, ends_at)
                VALUES ('AU-SYD', ?, 'Harbour Lights Festival', 'Test event.', 'Circular Quay', now(), now() + interval '1 day')
                RETURNING event_id
                """, UUID.class, A2);
    }

    private List<Map<String, Object>> eventNotices(UUID eventId) {
        return jdbc.queryForList("SELECT * FROM notification WHERE event_id = ?", eventId);
    }

    private List<String> suggestionIds(UUID eventId) {
        return jdbc.queryForList("""
                SELECT s.provider_id FROM notification_suggestion s JOIN notification n USING (notification_id)
                 WHERE n.event_id = ? ORDER BY s.rank
                """, String.class, eventId);
    }

    private BookingNotice booking(UUID order, long version, BookingNoticeType type, BookingStatus status,
            PayoutStatus payout) {
        return new BookingNotice(A2, order, version, type, "bkg_test_1", status, payout, "Harbour Inn", "Double Room",
                LocalDate.parse("2027-03-01"), LocalDate.parse("2027-03-03"), 1, new Money(36_000, "AUD"));
    }

    private UUID insertOrder() {
        return jdbc.queryForObject("""
                INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in, check_out,
                                           property_time_zone, quantity, adults, children, membership_at_quote,
                                           subtotal_minor, total_minor, currency, room_snapshot)
                VALUES (?, 'a0000000-0000-4000-8000-000000000001', 'room-1', 'qte_test_1', now(), DATE '2027-03-01',
                        DATE '2027-03-03', 'Australia/Sydney', 1, 2, 0, 'STANDARD', 36000, 36000, 'AUD', '{}')
                RETURNING order_id
                """, UUID.class, A2);
    }

    private List<Map<String, Object>> bookingNotices(UUID orderId) {
        return jdbc.queryForList("SELECT * FROM notification WHERE order_id = ?", orderId);
    }

    private UUID insertCustomerWithSubscription(UUID id, String email, String phone) {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, ?, '+61', ?, 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, id, email, phone);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')",
                id);
        return jdbc.queryForObject("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PENDING_PAYMENT') RETURNING subscription_id
                """, UUID.class, id);
    }

    private List<Map<String, Object>> notices(UUID subscriptionId) {
        return jdbc.queryForList("SELECT * FROM notification WHERE subscription_id = ?", subscriptionId);
    }

    private List<String> outboxTypes(UUID subscriptionId) {
        return jdbc.queryForList("""
                SELECT o.event_type FROM core_outbox o
                  JOIN notification n ON o.aggregate_type = 'NOTIFICATION' AND o.aggregate_key = n.notification_id::text
                 WHERE n.subscription_id = ?
                """, String.class, subscriptionId);
    }
}
