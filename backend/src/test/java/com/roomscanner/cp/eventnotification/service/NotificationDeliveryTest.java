package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.account.api.AccountApi;
import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.BookingNoticeType;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationPushEligibility;
import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.OutboxJob;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sending saved notices on a real PostgreSQL (#35 §5 to §7): the push check, the outbox, retries and emails. Not one
 * rolled-back transaction per test: sending refuses to run inside an open transaction, so the test data is committed
 * and deleted after each test. The 5 s timer is off, so it can't send that data in the middle of a test. For the same
 * reason the two tests with two transactions at once are here: a favourite removed while its notice is saved.
 */
@SpringBootTest(properties = "cp.notifications.delivery-timer=false")
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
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

    @Autowired
    PlatformTransactionManager transactions;

    @MockitoSpyBean // wraps the real service, so the event controllers still find it
    EventApi events;

    @Autowired
    EventInternalApi customerEvents; // the same service, with the customer's own actions

    @MockitoBean
    NotificationPusher pusher;

    @MockitoBean
    EmailSender emails;

    @MockitoBean
    AccountApi accounts;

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

    @AfterEach
    void deleteTestData() {
        jdbc.update("""
                DELETE FROM core_outbox WHERE aggregate_key IN
                    (SELECT CAST(notification_id AS text) FROM notification WHERE customer_id IN (?, ?))
                """, A2, OTHER);
        jdbc.update("""
                DELETE FROM notification_suggestion WHERE notification_id IN
                    (SELECT notification_id FROM notification WHERE customer_id IN (?, ?))
                """, A2, OTHER);
        jdbc.update("DELETE FROM notification WHERE customer_id IN (?, ?)", A2, OTHER);
        jdbc.update("DELETE FROM premium_subscription WHERE customer_id IN (?, ?)", A2, OTHER);
        jdbc.update("DELETE FROM booking_order WHERE customer_id IN (?, ?)", A2, OTHER);
        jdbc.update("DELETE FROM event_favorite WHERE customer_id IN (?, ?)", A2, OTHER);
        jdbc.update("DELETE FROM regional_event WHERE created_by_account_id IN (?, ?)", A2, OTHER);
        jdbc.update("DELETE FROM customer WHERE customer_id IN (?, ?)", A2, OTHER);
        jdbc.update("DELETE FROM account WHERE account_id IN (?, ?)", A2, OTHER);
    }

    @Test
    void insideAnOpenTransactionNothingIsSentAndTheSavedNoticesRollBackWithTheCaller() {
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.ACCEPTED);
        given(accounts.emailOf(A2)).willReturn(Optional.of("a2@example.com"));
        TransactionTemplate caller = new TransactionTemplate(transactions);

        assertThatThrownBy(() -> caller.executeWithoutResult(status -> {
            saveConfirmedBooking();
            service.deliverPending(10);
        })).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(pusher, emails);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE customer_id = ?", Long.class, A2))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM booking_order WHERE customer_id = ?", Long.class, A2))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core_outbox", Long.class)).isZero();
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

        willReturn(Optional.of(favorite(2))).given(events).findNotifiable(eq(FAVORITE), any());
        assertThat(eligibility.mayPush(A2, notice)).as("the event changed since").isFalse();

        willReturn(Optional.empty()).given(events).findNotifiable(eq(FAVORITE), any());
        assertThat(eligibility.mayPush(A2, notice)).as("the favourite was removed").isFalse();
    }

    @Test
    void anOfflineCustomerCountsAsSentAndTheOutboxRowIsClosed() {
        UUID notice = saveBookingNotice();
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.OFFLINE);

        service.deliverPending(10);

        ArgumentCaptor<NotificationView> pushed = ArgumentCaptor.forClass(NotificationView.class);
        verify(pusher).pushToCustomer(eq(A2), pushed.capture());
        assertThat(pushed.getValue().notificationId()).isEqualTo(notice);
        assertThat(pushed.getValue().title()).isEqualTo("Your booking was cancelled");
        assertThat(status(notice)).isEqualTo("SENT");
        assertThat(jdbc.queryForObject("SELECT delivered_at IS NOT NULL FROM notification WHERE notification_id = ?",
                Boolean.class, notice)).isTrue();
        assertThat(outbox(notice)).containsEntry("attempt_count", 0).containsEntry("last_error", null)
                .extractingByKey("delivered_at").isNotNull();
    }

    @Test
    void anEventNoticeTheCustomerMayNoLongerGetIsSuppressedNotPushedAndStaysInTheInbox() {
        UUID notice = saveEventNotice();
        willReturn(Optional.empty()).given(events).findNotifiable(eq(FAVORITE), any()); // favourite removed meanwhile

        service.deliverPending(10);

        verifyNoInteractions(pusher);
        assertThat(status(notice)).isEqualTo("SUPPRESSED");
        assertThat(outbox(notice).get("delivered_at")).isNotNull();
    }

    @Test
    void whenTheEventCheckFailsTheAttemptIsSavedForALaterTryAndTheNextNoticeIsSent() {
        UUID eventNotice = saveEventNotice();
        UUID bookingNotice = saveBookingNotice();
        // The error goes through the real service's @Transactional, which joined our transaction: all of it is undone.
        willThrow(new IllegalStateException("database down")).given(events).findNotifiable(eq(FAVORITE), any());
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.ACCEPTED);

        service.deliverPending(10);

        assertThat(status(eventNotice)).isEqualTo("PENDING");
        assertThat(outbox(eventNotice)).containsEntry("attempt_count", 1)
                .containsEntry("last_error", "IllegalStateException").containsEntry("delivered_at", null);
        assertThat(secondsUntilDue(eventNotice)).isCloseTo(1.0, within(0.5));
        assertThat(status(bookingNotice)).as("the notice behind it").isEqualTo("SENT");
        ArgumentCaptor<NotificationView> pushed = ArgumentCaptor.forClass(NotificationView.class);
        verify(pusher).pushToCustomer(eq(A2), pushed.capture());
        assertThat(pushed.getValue().notificationId()).as("the only notice pushed").isEqualTo(bookingNotice);
    }

    @Test
    void whenAQueryFailsWhileSendingTheAttemptIsStillSaved() {
        UUID notice = saveBookingNotice();
        // After a failed query PostgreSQL refuses every further statement in that transaction.
        given(pusher.pushToCustomer(eq(A2), any()))
                .willAnswer(call -> jdbc.queryForObject("SELECT 1 / 0", Integer.class));

        service.deliverPending(10);

        assertThat(status(notice)).isEqualTo("PENDING");
        assertThat(outbox(notice)).containsEntry("attempt_count", 1).containsEntry("delivered_at", null);
        assertThat(secondsUntilDue(notice)).isCloseTo(1.0, within(0.5));
    }

    @Test
    void aFailureIsNotCountedWhenAnotherSenderHasHandledTheNoticeMeanwhile() {
        UUID notice = saveBookingNotice();
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        OutboxJob job = transaction.execute(status -> repository.claimDueJob(List.of("SEND_IN_APP")).orElseThrow());

        assertThat(lockForRetry(transaction, job)).as("untouched").isTrue();

        jdbc.update("UPDATE core_outbox SET attempt_count = 1 WHERE aggregate_key = ?", notice.toString());
        assertThat(lockForRetry(transaction, job)).as("already counted").isFalse();

        jdbc.update("UPDATE core_outbox SET attempt_count = 0, delivered_at = now() WHERE aggregate_key = ?",
                notice.toString());
        assertThat(lockForRetry(transaction, job)).as("already closed").isFalse();
    }

    @Test
    void afterFiveFailedPushesTheNoticeIsFailedAndNoLongerTried() {
        UUID notice = saveBookingNotice();
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.RETRY);
        List<Double> waits = new ArrayList<>();

        for (int round = 1; round <= 5; round++) {
            service.deliverPending(10);
            if (round < 5) {
                waits.add(secondsUntilDue(notice));
                jdbc.update("UPDATE core_outbox SET available_at = now() WHERE aggregate_key = ?", notice.toString());
            }
        }
        service.deliverPending(10);

        assertThat(waits).hasSize(4);
        assertThat(waits.get(0)).isCloseTo(1.0, within(0.5));
        assertThat(waits.get(1)).isCloseTo(5.0, within(0.5));
        assertThat(waits.get(2)).isCloseTo(15.0, within(0.5));
        assertThat(waits.get(3)).isCloseTo(60.0, within(0.5));
        verify(pusher, times(5)).pushToCustomer(eq(A2), any());
        assertThat(status(notice)).isEqualTo("FAILED");
        assertThat(outbox(notice)).containsEntry("attempt_count", 5).extractingByKey("delivered_at").isNotNull();
        assertThat(service.list(A2, false, null).items()).extracting(NotificationView::notificationId)
                .containsExactly(notice);
    }

    @Test
    void aSlowFailureStillWaitsTheFullSecondFromWhenItFailed() {
        UUID notice = saveBookingNotice();
        List<String> failedAt = new ArrayList<>();
        given(pusher.pushToCustomer(eq(A2), any())).willAnswer(call -> {
            Thread.sleep(1250); // the push takes longer than the first wait
            failedAt.add(jdbc.queryForObject("SELECT CAST(clock_timestamp() AS text)", String.class));
            return PushResult.RETRY;
        });

        service.deliverPending(1);

        // Both times come from PostgreSQL, so the PC's clock and Docker's clock can't disagree.
        double wait = jdbc.queryForObject(
                "SELECT extract(epoch FROM available_at - CAST(? AS timestamptz)) FROM core_outbox WHERE aggregate_key = ?",
                Double.class, failedAt.get(0), notice.toString());
        assertThat(wait).as("seconds from the failure to the next try").isCloseTo(1.0, within(0.25));
    }

    @Test
    void aRowThatIsNotDueYetIsLeftAloneAndTheLimitIsKept() {
        UUID later = saveBookingNotice();
        jdbc.update("UPDATE core_outbox SET available_at = now() + interval '1 hour' WHERE aggregate_key = ?",
                later.toString());
        saveBookingNotice();
        saveBookingNotice();
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.ACCEPTED);

        service.deliverPending(1);

        verify(pusher, times(1)).pushToCustomer(eq(A2), any());
        assertThat(status(later)).isEqualTo("PENDING");
    }

    @Test
    void aConfirmedBookingIsPushedAndEmailedToTheAddressAccountHasNow() {
        UUID order = saveConfirmedBooking();
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.OFFLINE);
        given(accounts.emailOf(A2)).willReturn(Optional.of("a2@example.com"));

        service.deliverPending(10);

        verify(emails).send(eq("a2@example.com"), eq(EmailTemplate.BOOKING_CONFIRMED), eq(Map.of(
                "hotelName", "Harbour Inn", "roomName", "Double Room", "checkIn", "2027-03-01",
                "checkOut", "2027-03-03", "quantity", "1", "total", "360.00 AUD", "bookingRef", "bkg_test_1")));
        assertThat(status(notice(order, "IN_APP"))).isEqualTo("SENT");
        assertThat(status(notice(order, "EMAIL"))).isEqualTo("SENT");
    }

    @Test
    void thePremiumExpiryEmailGetsTheEndDateAndTheLinkToThePremiumPage() {
        UUID subscription = jdbc.queryForObject("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PENDING_PAYMENT') RETURNING subscription_id
                """, UUID.class, A2);
        service.notifyPremiumExpired(A2, subscription, LocalDate.parse("2028-03-20"));
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.OFFLINE);
        given(accounts.emailOf(A2)).willReturn(Optional.of("a2@example.com"));

        service.deliverPending(10);

        verify(emails).send("a2@example.com", EmailTemplate.PREMIUM_EXPIRED,
                Map.of("endedOn", "2028-03-20", "premiumUrl", "http://localhost:5173/premium"));
    }

    @Test
    void withoutAnAddressTheEmailFailsAtOnceAndTheInAppNoticeIsStillSent() {
        UUID order = saveConfirmedBooking();
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.OFFLINE);
        given(accounts.emailOf(A2)).willReturn(Optional.empty());

        service.deliverPending(10);

        verifyNoInteractions(emails);
        assertThat(status(notice(order, "EMAIL"))).isEqualTo("FAILED");
        assertThat(outbox(notice(order, "EMAIL"))).containsEntry("last_error", "no email address")
                .extractingByKey("delivered_at").isNotNull();
        assertThat(status(notice(order, "IN_APP"))).isEqualTo("SENT");
    }

    @Test
    void whenAccountOrTheMailServerFailsTheEmailIsTriedAgainLater() {
        UUID order = saveConfirmedBooking();
        given(pusher.pushToCustomer(eq(A2), any())).willReturn(PushResult.OFFLINE);
        given(accounts.emailOf(A2)).willThrow(new IllegalStateException("Account database down"));

        service.deliverPending(10);
        assertThat(outbox(notice(order, "EMAIL"))).containsEntry("attempt_count", 1)
                .containsEntry("last_error", "IllegalStateException");

        willReturn(Optional.of("a2@example.com")).given(accounts).emailOf(A2);
        willThrow(new MailSendException("connection refused")).given(emails).send(any(), any(), any());
        jdbc.update("UPDATE core_outbox SET available_at = now() WHERE aggregate_key = ?", notice(order, "EMAIL").toString());
        service.deliverPending(10);

        assertThat(status(notice(order, "EMAIL"))).isEqualTo("PENDING");
        assertThat(outbox(notice(order, "EMAIL"))).containsEntry("attempt_count", 2)
                .containsEntry("last_error", "MailSendException");
        assertThat(status(notice(order, "IN_APP"))).isEqualTo("SENT");
    }

    private boolean lockForRetry(TransactionTemplate transaction, OutboxJob job) {
        return Boolean.TRUE.equals(transaction.execute(status -> repository.lockForRetry(job)));
    }

    private UUID saveConfirmedBooking() {
        UUID order = insertOrder();
        service.notifyBookingOutcome(new BookingNotice(A2, order, 1, BookingNoticeType.CONFIRMED, "bkg_test_1",
                BookingStatus.CONFIRMED, null, "Harbour Inn", "Double Room", LocalDate.parse("2027-03-01"),
                LocalDate.parse("2027-03-03"), 1, new Money(36_000, "AUD")));
        return order;
    }

    // Minh's case on PR #111, both orders: the removal and the notice each have their own transaction.
    @Test
    void aFavouriteRemovedFirstGetsNoNotice() throws Exception {
        insertPremiumAndFavourite();
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        CountDownLatch removed = new CountDownLatch(1);
        CountDownLatch commitRemoval = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> removal = pool.submit(() -> transaction.executeWithoutResult(status -> {
                customerEvents.unfavorite(A2, event);
                removed.countDown();
                awaitQuietly(commitRemoval);
            }));
            assertThat(removed.await(10, TimeUnit.SECONDS)).isTrue();
            Future<?> saving = pool.submit(
                    () -> service.notifyEventSuggestion(new EventSuggestionNotice(FAVORITE, 1, List.of())));
            awaitWaitingOrDone(saving);
            commitRemoval.countDown();
            removal.get(10, TimeUnit.SECONDS);
            saving.get(10, TimeUnit.SECONDS);
        }

        assertThat(count("event_favorite")).isZero();
        assertThat(count("notification")).as("notices for an event the customer no longer follows").isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core_outbox", Long.class)).isZero();
    }

    @Test
    void aFavouriteLockedFirstIsRemovedOnlyAfterItsNoticeIsSaved() throws Exception {
        insertPremiumAndFavourite();
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        CountDownLatch saved = new CountDownLatch(1);
        CountDownLatch commitNotice = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> saving = pool.submit(() -> transaction.executeWithoutResult(status -> {
                service.notifyEventSuggestion(new EventSuggestionNotice(FAVORITE, 1, List.of()));
                saved.countDown();
                awaitQuietly(commitNotice);
            }));
            assertThat(saved.await(10, TimeUnit.SECONDS)).isTrue();
            Future<?> removal = pool.submit(() -> customerEvents.unfavorite(A2, event));
            awaitWaitingOrDone(removal);
            boolean removedTooEarly = removal.isDone();
            commitNotice.countDown();
            saving.get(10, TimeUnit.SECONDS);
            removal.get(10, TimeUnit.SECONDS);
            assertThat(removedTooEarly).as("removed before the notice was saved").isFalse();
        }

        assertThat(count("event_favorite")).isZero();
        assertThat(count("notification")).as("saved while the customer still followed the event").isEqualTo(1);
    }

    /** Until the call waits for a lock on the favourite, or has finished without waiting. */
    private void awaitWaitingOrDone(Future<?> call) throws InterruptedException {
        for (int i = 0; i < 200 && !call.isDone(); i++) {
            Long waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                     WHERE wait_event_type = 'Lock' AND query LIKE '%event_favorite%'
                    """, Long.class);
            if (waiting > 0) {
                return;
            }
            Thread.sleep(50);
        }
        assertThat(call.isDone()).as("the call neither waited for the favourite nor finished").isTrue();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private void insertPremiumAndFavourite() {
        jdbc.update("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status,
                                                  starts_at, ends_at, payment_ref)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PAID', now() - interval '1 day', now() + interval '1 year', 'pi_test')
                """, A2);
        jdbc.update("""
                INSERT INTO event_favorite (favorite_id, customer_id, event_id, notify_at, scheduled_event_version)
                VALUES (?, ?, ?, now(), 1)
                """, FAVORITE, A2, event);
    }

    /** How many rows customer A2 has in this table. */
    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE customer_id = ?", Long.class, A2);
    }

    private UUID notice(UUID order, String channel) {
        return jdbc.queryForObject("SELECT notification_id FROM notification WHERE order_id = ? AND channel = ?",
                UUID.class, order, channel);
    }

    private String status(UUID notice) {
        return jdbc.queryForObject("SELECT delivery_status FROM notification WHERE notification_id = ?", String.class,
                notice);
    }

    private Map<String, Object> outbox(UUID notice) {
        return jdbc.queryForMap("SELECT attempt_count, last_error, delivered_at FROM core_outbox WHERE aggregate_key = ?",
                notice.toString());
    }

    private double secondsUntilDue(UUID notice) {
        return jdbc.queryForObject("SELECT extract(epoch FROM available_at - clock_timestamp()) FROM core_outbox WHERE aggregate_key = ?",
                Double.class, notice.toString());
    }

    private UUID saveBookingNotice() {
        UUID order = insertOrder();
        service.notifyBookingOutcome(new BookingNotice(A2, order, 1, BookingNoticeType.CANCELLED, "bkg_test_1",
                BookingStatus.CANCELLED, null, "Harbour Inn", "Double Room", LocalDate.parse("2027-03-01"),
                LocalDate.parse("2027-03-03"), 1, new Money(36_000, "AUD")));
        return jdbc.queryForObject("SELECT notification_id FROM notification WHERE order_id = ?", UUID.class, order);
    }

    private UUID insertOrder() {
        return jdbc.queryForObject("""
                INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in, check_out,
                                           property_time_zone, quantity, adults, children, membership_at_quote,
                                           subtotal_minor, total_minor, currency, room_snapshot)
                VALUES (?, 'a0000000-0000-4000-8000-000000000001', 'room-1', 'qte_' || gen_random_uuid(), now(), DATE '2027-03-01',
                        DATE '2027-03-03', 'Australia/Sydney', 1, 2, 0, 'STANDARD', 36000, 36000, 'AUD', '{}')
                RETURNING order_id
                """, UUID.class, A2);
    }

    private UUID saveEventNotice() {
        willReturn(Optional.of(favorite(1))).given(events).findNotifiable(eq(FAVORITE), any());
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
