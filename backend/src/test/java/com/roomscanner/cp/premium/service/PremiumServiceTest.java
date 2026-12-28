package com.roomscanner.cp.premium.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.premium.api.ExpiredPeriod;
import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import com.roomscanner.cp.premium.dto.PurchaseResponse;
import com.roomscanner.cp.premium.dto.PurchaseStatus;
import com.roomscanner.cp.premium.repository.PremiumSubscriptionRepository;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Premium's rules (#34 §4) on a real PostgreSQL, with a fake payment side and a clock the test moves.
 * Not @Transactional: startPurchase must commit by itself, so the rows are deleted after each test.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class PremiumServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-20T09:00:00Z");
    private static final Instant END = Instant.parse("2027-12-20T09:00:00Z"); // one year later

    @Autowired
    PremiumSubscriptionRepository subscriptions;
    @Autowired
    PlatformTransactionManager transactions;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PremiumApi premiumBean;

    private final UUID customer = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final BookingPaymentApi payments = mock(BookingPaymentApi.class);
    private final NotificationApi notifications = mock(NotificationApi.class);
    private final MovingClock clock = new MovingClock();
    private PremiumService premium;

    @BeforeEach
    void setUp() {
        // Countries and currencies come from the reference-data migration (#30); the test only adds its customers.
        insertCustomer(customer, "412000001");
        insertCustomer(other, "412000002");
        willAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse(); // #33 §4.3
            return new PremiumCheckout("https://pay.example/1", clock.instant().plus(Duration.ofMinutes(30)));
        }).given(payments).paySubscription(any());
        ObjectProvider<NotificationApi> provider = new ObjectProvider<>() {
            @Override
            public NotificationApi getObject() {
                return notifications;
            }
        };
        premium = new PremiumService(subscriptions, payments, provider, transactions, clock);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM premium_subscription WHERE customer_id IN (?, ?)", customer, other);
        jdbc.update("DELETE FROM customer WHERE customer_id IN (?, ?)", customer, other);
        jdbc.update("DELETE FROM account WHERE account_id IN (?, ?)", customer, other);
    }

    @Test
    void theSameKeyContinuesTheSamePurchase() {
        UUID key = UUID.randomUUID();
        PurchaseResponse first = premium.startPurchase(customer, key);
        PurchaseResponse again = premium.startPurchase(customer, key);

        assertThat(first.purchaseStatus()).isEqualTo(PurchaseStatus.PENDING_PAYMENT);
        assertThat(first.checkoutUrl()).isEqualTo("https://pay.example/1");
        assertThat(again.subscriptionId()).isEqualTo(first.subscriptionId());
        assertThat(premium.statusOf(customer).lastPurchase().purchaseStatus()).isEqualTo(PurchaseStatus.PENDING_PAYMENT);
        assertThat(premium.tierOf(customer)).isEqualTo(MembershipTier.STANDARD); // not paid yet
    }

    @Test
    void aDoubleClickStartsOnePurchase() throws Exception {
        UUID key = UUID.randomUUID();
        Callable<UUID> click = () -> premium.startPurchase(customer, key).subscriptionId();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Future<UUID>> clicks = pool.invokeAll(List.of(click, click, click, click));
            for (Future<UUID> result : clicks) {
                assertThat(result.get()).isEqualTo(clicks.getFirst().get());
            }
        }
    }

    @Test
    void aPurchaseWithoutAStripePageBlocksFor35Minutes() {
        BookingPaymentApi down = mock(BookingPaymentApi.class);
        given(down.paySubscription(any()))
                .willThrow(new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE", "Try again."));
        PremiumService whileDown = new PremiumService(subscriptions, down, null, transactions, clock);
        assertApiError(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE",
                () -> whileDown.startPurchase(customer, UUID.randomUUID()));
        UUID old = premium.statusOf(customer).lastPurchase().subscriptionId();

        clock.now = T0.plus(Duration.ofMinutes(35)).minusSeconds(1);
        assertApiError(HttpStatus.CONFLICT, "PAYMENT_IN_PROGRESS", () -> premium.startPurchase(customer, UUID.randomUUID()));

        clock.now = T0.plus(Duration.ofMinutes(35));
        assertThat(premium.startPurchase(customer, UUID.randomUUID()).subscriptionId()).isNotEqualTo(old);
        assertThat(jdbc.queryForObject("SELECT failure_reason FROM premium_subscription WHERE subscription_id = ?",
                String.class, old)).isEqualTo("checkout_not_opened");
    }

    // Minh's case on PR #70: paid at minute 29, the webhook comes at minute 36.
    @Test
    void aLateWebhookNeverLeadsToASecondCheckout() {
        UUID old = premium.startPurchase(customer, UUID.randomUUID()).subscriptionId();
        clock.now = T0.plus(Duration.ofMinutes(35));
        assertApiError(HttpStatus.CONFLICT, "PAYMENT_IN_PROGRESS", () -> premium.startPurchase(customer, UUID.randomUUID()));
        verify(payments, times(1)).paySubscription(any());

        clock.now = T0.plus(Duration.ofMinutes(36));
        premium.activate(new PremiumPaymentSucceeded(old, "pay_1", T0.plus(Duration.ofMinutes(29))));
        assertThat(premium.tierOf(customer)).isEqualTo(MembershipTier.PREMIUM);
    }

    @Test
    void anUnpaidStripePageStopsBlockingOncePaymentReportsIt() {
        UUID old = premium.startPurchase(customer, UUID.randomUUID()).subscriptionId();
        premium.recordFailure(new PremiumPaymentFailed(old, "checkout_expired"));
        assertThat(premium.startPurchase(customer, UUID.randomUUID()).subscriptionId()).isNotEqualTo(old);
    }

    @Test
    void aGatewayErrorKeepsThePurchaseForARetryWithTheSameKey() {
        UUID key = UUID.randomUUID();
        BookingPaymentApi down = mock(BookingPaymentApi.class);
        given(down.paySubscription(any()))
                .willThrow(new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE", "Try again."));
        PremiumService whileDown = new PremiumService(subscriptions, down, null, transactions, clock);

        assertApiError(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE", () -> whileDown.startPurchase(customer, key));
        UUID saved = premium.statusOf(customer).lastPurchase().subscriptionId();
        assertThat(premium.startPurchase(customer, key).subscriptionId()).isEqualTo(saved);
    }

    @Test
    void aKeyOfAnotherCustomerIsRefused() {
        UUID key = UUID.randomUUID();
        premium.startPurchase(customer, key);
        assertApiError(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", () -> premium.startPurchase(other, key));
    }

    @Test
    void activatingTwiceGivesOnePeriodAndOneNotice() {
        UUID key = UUID.randomUUID();
        UUID id = premium.startPurchase(customer, key).subscriptionId();
        premium.activate(new PremiumPaymentSucceeded(id, "pay_1", T0));
        premium.activate(new PremiumPaymentSucceeded(id, "pay_1", T0.plusSeconds(60)));

        var status = premium.statusOf(customer);
        assertThat(status.membershipTier()).isEqualTo(MembershipTier.PREMIUM);
        assertThat(status.activeFrom()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(status.activeTo()).isEqualTo(LocalDate.of(2027, 12, 20));
        assertThat(status.pricePaid()).isEqualTo(PremiumService.PRICE);
        assertThat(status.paymentRef()).isEqualTo("pay_1");
        verify(notifications, times(1)).notifyPremiumActivated(customer, id, LocalDate.of(2027, 12, 20));

        PurchaseResponse settled = premium.startPurchase(customer, key); // nothing left to pay
        assertThat(settled.purchaseStatus()).isEqualTo(PurchaseStatus.PAID);
        assertThat(settled.checkoutUrl()).isNull();
    }

    @Test
    void premiumStartsAtStartsAtAndEndsExactlyAtEndsAt() {
        buy(customer, T0);

        assertThat(premium.isActivePremium(customer, T0.minusMillis(1))).isFalse();
        assertThat(premium.isActivePremium(customer, T0)).isTrue();
        assertThat(premium.isActivePremium(customer, END.minusMillis(1))).isTrue();
        assertThat(premium.isActivePremium(customer, END)).isFalse();

        clock.now = END;
        var status = premium.statusOf(customer);
        assertThat(status.membershipTier()).isEqualTo(MembershipTier.STANDARD);
        assertThat(status.activeTo()).isEqualTo(LocalDate.of(2027, 12, 20)); // for "Expired on ..."
        assertThat(status.pricePaid()).isNull();
        assertThat(status.paymentRef()).isNull();
    }

    @Test
    void aRenewalStartsWhenTheCurrentPeriodEnds() {
        buy(customer, T0);
        clock.now = T0.plus(Duration.ofDays(300));
        buy(customer, clock.now);

        assertThat(premium.isActivePremium(customer, END)).isTrue(); // no gap
        assertThat(premium.isActivePremium(customer, Instant.parse("2028-12-20T08:59:59Z"))).isTrue();
        assertThat(premium.isActivePremium(customer, Instant.parse("2028-12-20T09:00:00Z"))).isFalse();
    }

    @Test
    void aPaymentExactlyAtTheEndStartsTheNextPeriodThen() {
        buy(customer, T0);
        clock.now = END;
        buy(customer, END);

        assertThat(premium.isActivePremium(customer, END.minusMillis(1))).isTrue();
        assertThat(premium.isActivePremium(customer, END)).isTrue();
        assertThat(premium.statusOf(customer).activeTo()).isEqualTo(LocalDate.of(2028, 12, 20));
        assertThat(premium.isActivePremium(customer, Instant.parse("2028-12-20T09:00:00Z"))).isFalse();
    }

    // Two tabs, two keys, the same moment: one purchase goes on (201), the other gets 409.
    @Test
    void twoTabsAtOnceStartOnePurchase() throws Exception {
        Callable<UUID> tab = () -> premium.startPurchase(customer, UUID.randomUUID()).subscriptionId();
        int started = 0;
        int refused = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (Future<UUID> result : pool.invokeAll(List.of(tab, tab))) {
                try {
                    result.get();
                    started++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOfSatisfying(ApiException.class, error -> {
                        assertThat(error.status()).isEqualTo(HttpStatus.CONFLICT);
                        assertThat(error.code()).isEqualTo("PAYMENT_IN_PROGRESS");
                    });
                    refused++;
                }
            }
        }
        assertThat(started).isEqualTo(1);
        assertThat(refused).isEqualTo(1);
    }

    // Tài's case on PR #112: a purchase failed as checkout_not_opened is paid late, while the new one is paid too.
    @Test
    void twoPaymentsOfOneCustomerAtOnceGiveTwoPeriodsInARow() throws Exception {
        BookingPaymentApi down = mock(BookingPaymentApi.class);
        given(down.paySubscription(any()))
                .willThrow(new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE", "Try again."));
        PremiumService whileDown = new PremiumService(subscriptions, down, null, transactions, clock);
        assertApiError(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE",
                () -> whileDown.startPurchase(customer, UUID.randomUUID()));
        UUID late = premium.statusOf(customer).lastPurchase().subscriptionId();
        clock.now = T0.plus(Duration.ofMinutes(35));
        UUID current = premium.startPurchase(customer, UUID.randomUUID()).subscriptionId(); // fails the late one
        Instant paidAt = clock.now;

        // Each webhook in its own transaction, like the Spring proxy does. The first one waits before it commits.
        TransactionTemplate tx = new TransactionTemplate(transactions);
        CountDownLatch firstActivated = new CountDownLatch(1);
        CountDownLatch commitFirst = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> first = pool.submit(() -> tx.executeWithoutResult(status -> {
                premium.activate(new PremiumPaymentSucceeded(late, "pay_late", paidAt));
                firstActivated.countDown();
                awaitQuietly(commitFirst);
            }));
            assertThat(firstActivated.await(10, TimeUnit.SECONDS)).isTrue();
            Future<?> second = pool.submit(() -> tx.executeWithoutResult(
                    status -> premium.activate(new PremiumPaymentSucceeded(current, "pay_now", paidAt))));
            awaitALockWait(); // the second one has read nothing yet, it waits for the first
            commitFirst.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }

        Instant firstEnd = paidAt.atZone(ZoneOffset.UTC).plusYears(1).toInstant();
        assertThat(jdbc.queryForObject("SELECT starts_at FROM premium_subscription WHERE subscription_id = ?",
                OffsetDateTime.class, current).toInstant()).isEqualTo(firstEnd);
        assertThat(premium.isActivePremium(customer, firstEnd)).isTrue();
    }

    private void awaitALockWait() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            Integer waiting = jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The second activation never waited for the first one");
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aFailureIsShownAndNeverOverridesAPayment() {
        UUID id = premium.startPurchase(customer, UUID.randomUUID()).subscriptionId();
        premium.recordFailure(new PremiumPaymentFailed(id, "card_declined: insufficient_funds"));
        assertThat(premium.statusOf(customer).lastPurchase().failureReason()).isEqualTo("card_declined: insufficient_funds");

        premium.activate(new PremiumPaymentSucceeded(id, "pay_1", T0)); // the money did arrive
        premium.recordFailure(new PremiumPaymentFailed(id, "checkout_expired"));
        assertThat(premium.statusOf(customer).membershipTier()).isEqualTo(MembershipTier.PREMIUM);
        assertThat(premium.statusOf(customer).lastPurchase().failureReason()).isNull();
    }

    @Test
    void anUnknownPurchaseIsAnErrorSoTheWebhookIsSentAgain() {
        assertThatThrownBy(() -> premium.activate(new PremiumPaymentSucceeded(UUID.randomUUID(), "pay_1", T0)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void onlyAnUnrenewedEndedPeriodGetsAnExpiryNoticeOnce() {
        UUID ended = buy(customer, T0);
        buy(other, T0);
        clock.now = T0.plus(Duration.ofDays(300));
        buy(other, clock.now); // renewed

        assertThat(claim(END.minusMillis(1))).isEmpty();
        assertThat(claim(END)).containsExactly(new ExpiredPeriod(ended, customer, LocalDate.of(2027, 12, 20)));
        premium.markExpiryNotified(ended, END);
        assertThat(claim(END)).isEmpty();
    }

    @Test
    void theClaimNeedsTheCallersTransactionSoThePeriodsStayLocked() {
        // The Spring bean, not this test's own PremiumService: only the bean applies @Transactional.
        assertThatThrownBy(() -> premiumBean.claimExpiredPeriods(END, 10))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void aPeriodLockedByOneTransactionIsSkippedByAnother() throws Exception {
        UUID ended = buy(customer, T0);
        CountDownLatch claimed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<List<ExpiredPeriod>> first = pool.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                List<ExpiredPeriod> mine = premium.claimExpiredPeriods(END, 10);
                claimed.countDown();
                await(release);
                return mine;
            }));
            assertThat(claimed.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(claim(END)).extracting(ExpiredPeriod::subscriptionId).doesNotContain(ended);
            release.countDown();
            assertThat(first.get()).extracting(ExpiredPeriod::subscriptionId).contains(ended);
        }
    }

    @Test
    void theExpiryJobNotifiesEachEndedPeriodOnce() {
        UUID ended = buy(customer, T0);
        UUID renewedFirst = buy(other, T0);
        clock.now = T0.plus(Duration.ofDays(300));
        buy(other, clock.now); // renewed: no notice
        clock.now = END;
        PremiumExpiryJob job = new PremiumExpiryJob(premium, notifications, transactions, clock);

        job.run();
        job.run(); // the next day, or after a restart

        verify(notifications, times(1)).notifyPremiumExpired(customer, ended, LocalDate.of(2027, 12, 20));
        verify(notifications, never()).notifyPremiumExpired(any(), eq(renewedFirst), any());
        assertThat(notifiedAt(ended)).isNotNull();
    }

    @Test
    void aFailedNoticeIsLeftForTheNextRunAndTheOthersGoOn() {
        UUID first = buy(customer, T0);
        UUID second = buy(other, T0.plusSeconds(60)); // ends a minute later, so it comes after the failing one
        clock.now = END.plusSeconds(60);
        willThrow(new IllegalStateException("mail down")).given(notifications).notifyPremiumExpired(any(), eq(first), any());
        PremiumExpiryJob job = new PremiumExpiryJob(premium, notifications, transactions, clock);

        job.run();
        assertThat(notifiedAt(first)).isNull(); // rolled back: sent on the next run
        assertThat(notifiedAt(second)).isNotNull();

        willDoNothing().given(notifications).notifyPremiumExpired(any(), eq(first), any());
        job.run();
        assertThat(notifiedAt(first)).isNotNull();
        verify(notifications, times(1)).notifyPremiumExpired(any(), eq(second), any());
    }

    @Test
    void twoJobsAtOnceNeverNotifyTheSamePeriod() throws Exception {
        UUID a = buy(customer, T0);
        UUID b = buy(other, T0);
        clock.now = END;
        List<UUID> notified = new CopyOnWriteArrayList<>();
        willAnswer(call -> {
            notified.add(call.getArgument(1));
            Thread.sleep(300); // holds the lock, so the other job has to skip this period
            return null;
        }).given(notifications).notifyPremiumExpired(any(), any(), any());
        PremiumExpiryJob job = new PremiumExpiryJob(premium, notifications, transactions, clock);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            pool.invokeAll(List.of(job::run, job::run));
        }
        assertThat(notified.stream().filter(List.of(a, b)::contains)).containsExactlyInAnyOrder(a, b);
    }

    private List<ExpiredPeriod> claim(Instant now) {
        return new TransactionTemplate(transactions).execute(status -> premium.claimExpiredPeriods(now, 10));
    }

    private Object notifiedAt(UUID subscriptionId) {
        return jdbc.queryForObject("SELECT expiry_notified_at FROM premium_subscription WHERE subscription_id = ?",
                Object.class, subscriptionId);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private UUID buy(UUID who, Instant paidAt) {
        UUID id = premium.startPurchase(who, UUID.randomUUID()).subscriptionId();
        premium.activate(new PremiumPaymentSucceeded(id, "pay_" + id, paidAt));
        return id;
    }

    private void insertCustomer(UUID id, String phone) {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, ?, '+61', ?, 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, id, id + "@example.com", phone);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')", id);
    }

    private static void assertApiError(HttpStatus status, String code, Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    private static final class MovingClock extends Clock {
        private volatile Instant now = T0;

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
