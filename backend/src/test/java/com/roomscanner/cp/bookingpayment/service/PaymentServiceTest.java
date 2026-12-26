package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.bookingpayment.dto.PaymentResponse;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** Opening a payment page: {@code POST /payments} (contract 7b) and Premium's {@code paySubscription} (#33 §7). */
class PaymentServiceTest extends PaymentTestBase {

    private final UUID key = UUID.randomUUID();

    @Autowired
    PaymentInternalApi payments;

    @Autowired
    BookingPaymentApi premiumPayments;

    @MockitoSpyBean
    PaymentResults results;

    @MockitoSpyBean
    PaymentAttemptRepository attempts;

    @Autowired
    TransactionTemplate transaction;

    // ---- Bookings

    @Test
    void opensAPageForTheOrdersTotalUntilTheQuoteEnds() {
        PaymentResponse response = pay(key);

        assertThat(response.orderId()).isEqualTo(order);
        assertThat(response.paymentStatus()).isEqualTo("PENDING");
        assertThat(response.amount()).isEqualTo(new Money(12_600, "USD"));
        assertThat(response.checkoutUrl()).isEqualTo("https://stripe.example/cs_test_" + key);
        assertThat(response.checkoutExpiresAt()).isBetween(
                Instant.now().plus(Duration.ofMinutes(14)), Instant.now().plus(Duration.ofMinutes(15)));

        PaymentGateway.PageRequest sent = stripe.opened.getFirst();
        assertThat(sent.idempotencyKey()).isEqualTo(key);
        assertThat(sent.successUrl()).isEqualTo("http://localhost:5173/payment/result?orderId=" + order);
        assertThat(sent.cancelUrl()).isEqualTo("http://localhost:5173/payment/result?orderId=" + order + "&cancelled=true");
        assertThat(sent.metadata()).containsOnly(entry("system", "cp"), entry("purpose", "BOOKING"),
                entry("cpOrderId", order.toString()), entry("customerId", LIV.toString()),
                entry("quoteId", quoteOf(order)), entry("idempotencyKey", key.toString()));
        // Stripe wants at least 30 minutes, also on a retry 3 minutes later.
        assertThat(sent.expiresAt()).isBetween(
                Instant.now().plus(Duration.ofMinutes(33)), Instant.now().plus(Duration.ofMinutes(34)));
        assertThat(attempt(key)).isEqualTo("PENDING");
    }

    @Test
    void theSameKeyGivesTheSamePageWithoutASecondOne() {
        PaymentResponse first = pay(key);
        assertThat(pay(key)).isEqualTo(first);
        assertThat(stripe.opened).hasSize(1);
    }

    @Test
    void anotherKeyIsRefusedWhileThePageIsOpenAndAllowedAfterAFailure() {
        pay(key);
        assertCode(409, "PAYMENT_IN_PROGRESS", () -> pay(UUID.randomUUID()));

        results.failed(paymentId(key), "checkout_expired");
        assertThat(pay(UUID.randomUUID()).paymentStatus()).isEqualTo("PENDING");
    }

    @Test
    void theKeyOfAFailedAttemptShowsTheFailureAndOpensNothing() {
        pay(key);
        results.failed(paymentId(key), "checkout_expired");

        PaymentResponse response = pay(key);

        assertThat(response.paymentStatus()).isEqualTo("FAILED");
        assertThat(response.checkoutUrl()).isNull();
        assertThat(response.checkoutExpiresAt()).isNull();
        assertThat(stripe.opened).hasSize(1);
    }

    @Test
    void aPaidOrderIsNeverPaidAgain() {
        pay(key);
        results.paid(paymentId(key), "pi_t_1", new Money(12_600, "USD"), Instant.now());

        assertCode(409, "ALREADY_PAID", () -> pay(key));
        assertCode(409, "ALREADY_PAID", () -> pay(UUID.randomUUID()));
        quoteEnded(order);
        assertCode(409, "ALREADY_PAID", () -> pay(UUID.randomUUID()));
    }

    @Test
    void anExpiredQuoteCannotBePaid() {
        order = draft(Duration.ofSeconds(-1));
        assertCode(409, "ORDER_EXPIRED", () -> pay(key));
        assertThat(stripe.opened).isEmpty();
    }

    @Test
    void anUnknownForeignOrMalformedOrderIs404() {
        assertCode(404, "ORDER_NOT_FOUND", () -> payments.payOrder(LIV, UUID.randomUUID().toString(), key));
        assertCode(404, "ORDER_NOT_FOUND", () -> payments.payOrder(LIV, "abc", key));
        assertCode(404, "ORDER_NOT_FOUND", () -> payments.payOrder(UUID.randomUUID(), order.toString(), key));
    }

    @Test
    void aKeyOfAnotherOrderIs400() {
        pay(key);
        order = draft(Duration.ofMinutes(15));
        assertCode(400, "VALIDATION_FAILED", () -> pay(key));
    }

    /** Prices are only in USD since 24 Dec; an order from before, or a wrong one, never reaches Stripe. */
    @Test
    void anOrderInAnotherCurrencyCannotBePaid() {
        jdbc.update("UPDATE booking_order SET currency = 'AUD' WHERE order_id = ?", order);
        assertCode(409, "ORDER_EXPIRED", () -> pay(key));
        assertThat(attemptsOf(order)).isZero();

        attempts.insertForOrder(order, key, new Money(12_600, "AUD"), Instant.now()); // saved before this check
        assertCode(409, "ORDER_EXPIRED", () -> pay(key));
        assertThat(stripe.opened).isEmpty();
    }

    @Test
    void stripeDownIs502AndTheSameKeyWorksLater() {
        stripe.down = true;
        assertCode(502, "PAYMENT_GATEWAY_UNAVAILABLE", () -> pay(key));
        assertThat(attempt(key)).isEqualTo("CREATED");

        stripe.down = false;
        assertThat(pay(key).paymentStatus()).isEqualTo("PENDING");
    }

    @Test
    void aRetryTooLateForStripesThirtyMinutesFailsTheAttempt() {
        stripe.down = true;
        assertCode(502, "PAYMENT_GATEWAY_UNAVAILABLE", () -> pay(key));
        stripe.down = false;
        createdMinutesAgo(key, 4);

        assertThat(pay(key).paymentStatus()).isEqualTo("FAILED");
        assertThat(attempt(key)).isEqualTo("FAILED | checkout_not_opened");
        assertThat(stripe.opened).isEmpty();
    }

    @Test
    void aSlowFirstRequestThatOpensThePageJustBeforeWeGiveUpKeepsItsPage() {
        stripe.down = true;
        assertCode(502, "PAYMENT_GATEWAY_UNAVAILABLE", () -> pay(key));
        stripe.down = false;
        jdbc.update("UPDATE payment_attempt SET created_at = now() - interval '4 minutes' WHERE idempotency_key = ?", key);
        // The first request gets its page from Stripe after the second one has read the attempt.
        String session = "cs_test_" + key;
        stripe.openPage(session);
        doAnswer(call -> {
            attempts.markOpened(paymentId(key), session, Instant.now().plus(Duration.ofMinutes(10)));
            return call.callRealMethod();
        }).when(results).neverOpened(any());

        PaymentResponse response = pay(key);

        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(response.checkoutUrl()).isEqualTo("https://stripe.example/" + session);
    }

    @Test
    void aPagePaidWhileTheWebhookIsLateIsRecordedWhenTheCustomerComesBack() {
        pay(key);
        stripe.pay("cs_test_" + key, "pi_t_1", 12_600, Instant.now());

        assertCode(409, "ALREADY_PAID", () -> pay(key));
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
        assertThat(orderStatus(order)).isEqualTo("PAID");
    }

    @Test
    void aDoubleClickMakesOneAttemptWithOnePage() throws Exception {
        List<Object> answers = together(() -> pay(key), () -> pay(key));

        assertThat(answers).allSatisfy(a -> assertThat(a).isInstanceOf(PaymentResponse.class));
        assertThat(answers.get(0)).isEqualTo(answers.get(1));
        assertThat(attemptsOf(order)).isEqualTo(1);
    }

    @Test
    void twoTabsWithDifferentKeysMakeOneAttempt() throws Exception {
        List<Object> answers = together(() -> pay(UUID.randomUUID()), () -> pay(UUID.randomUUID()));

        assertThat(answers).filteredOn(PaymentResponse.class::isInstance).hasSize(1);
        assertThat(answers).filteredOn(ApiException.class::isInstance).singleElement()
                .satisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("PAYMENT_IN_PROGRESS"));
        assertThat(attemptsOf(order)).isEqualTo(1);
    }

    // ---- Premium

    @Test
    void premiumCostsExactlyOneHundredDollarsForThirtyMinutes() {
        UUID subscription = pendingPurchase(key);

        PremiumCheckout checkout = payPremium(subscription);

        PaymentGateway.PageRequest sent = stripe.opened.getFirst();
        assertThat(sent.amount()).isEqualTo(new Money(10_000, "USD"));
        assertThat(sent.successUrl()).isEqualTo("http://localhost:5173/premium/result");
        assertThat(sent.cancelUrl()).isEqualTo("http://localhost:5173/premium/result?cancelled=true");
        assertThat(sent.metadata()).containsOnly(entry("system", "cp"), entry("purpose", "PREMIUM"),
                entry("subscriptionId", subscription.toString()),
                entry("idempotencyKey", sent.idempotencyKey().toString()));
        assertThat(checkout.checkoutUrl()).startsWith("https://stripe.example/");
        assertThat(checkout.checkoutExpiresAt()).isBetween(
                Instant.now().plus(Duration.ofMinutes(29)), Instant.now().plus(Duration.ofMinutes(30)));
        // Its key can never be a booking's key, even if the browser sent the same one.
        assertThat(sent.idempotencyKey()).isNotEqualTo(key);

        assertThat(payPremium(subscription)).isEqualTo(checkout);
        assertThat(stripe.opened).hasSize(1);
    }

    @Test
    void premiumKeepsBothRowsWhenStripeIsDownAndTheRetryWorks() {
        UUID subscription = pendingPurchase(key);
        stripe.down = true;
        assertCode(502, "PAYMENT_GATEWAY_UNAVAILABLE", () -> payPremium(subscription));
        assertThat(purchase(subscription)).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.queryForObject("SELECT status FROM payment_attempt WHERE subscription_id = ?", String.class,
                subscription)).isEqualTo("CREATED");

        stripe.down = false;
        assertThat(payPremium(subscription).checkoutUrl()).isNotNull();
    }

    @Test
    void aPremiumPageThatIsPaidInTheMeantimeStartsTheMembershipInstead() {
        UUID subscription = pendingPurchase(key);
        payPremium(subscription);
        stripe.pay("cs_test_" + stripe.opened.getFirst().idempotencyKey(), "pi_t_2", 10_000, Instant.now());

        assertThat(payPremium(subscription)).isEqualTo(new PremiumCheckout(null, null));
        assertThat(purchase(subscription)).isEqualTo("PAID | pi_t_2");
    }

    // ---- A booking and a purchase never share a page (Minh, #150 review)

    @Test
    void aPurchaseCannotUseThePageOfABooking() {
        UUID subscription = pendingPurchase(key);
        pay(premiumKey()); // a browser that sends exactly the key Premium will make from its own

        assertAlreadyUsed(() -> payPremium(subscription));

        // The booking's page is paid: only the order is settled.
        stripe.pay("cs_test_" + premiumKey(), "pi_t_1", 12_600, Instant.now());
        assertCode(409, "ALREADY_PAID", () -> pay(premiumKey()));
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertAlreadyUsed(() -> payPremium(subscription));
        assertThat(purchase(subscription)).isEqualTo("PENDING_PAYMENT");
        assertThat(stripe.opened).hasSize(1);
    }

    @Test
    void aBookingCannotUseThePageOfAPurchase() {
        UUID subscription = pendingPurchase(key);
        payPremium(subscription);

        assertAlreadyUsed(() -> pay(premiumKey()));

        stripe.pay("cs_test_" + premiumKey(), "pi_t_1", 10_000, Instant.now());
        assertThat(payPremium(subscription)).isEqualTo(new PremiumCheckout(null, null));
        assertThat(purchase(subscription)).isEqualTo("PAID | pi_t_1");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(attemptsOf(order)).isZero();
    }

    @Test
    void aPurchaseCannotUseThePageOfAnotherPurchase() {
        payPremium(pendingPurchase(key));
        assertAlreadyUsed(() -> payPremium(UUID.randomUUID()));
        assertThat(stripe.opened).hasSize(1);
    }

    @Test
    void aPurchaseThatLosesTheRaceForItsKeyToABookingIsRefusedToo() {
        UUID subscription = pendingPurchase(key);
        pay(premiumKey());
        // The booking is saved between our first look and our insert, so only the second look finds it.
        doReturn(Optional.empty()).doCallRealMethod().when(attempts).findByKey(premiumKey());

        assertAlreadyUsed(() -> payPremium(subscription));
        assertThat(stripe.opened).hasSize(1);
    }

    @Test
    void neitherMayRunInsideATransaction() {
        assertThatThrownBy(() -> transaction.execute(s -> pay(key)))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> transaction.execute(s -> payPremium(UUID.randomUUID())))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private PaymentResponse pay(UUID withKey) {
        return payments.payOrder(LIV, order.toString(), withKey);
    }

    private PremiumCheckout payPremium(UUID subscription) {
        return premiumPayments.paySubscription(new PaySubscriptionRequest(LIV, subscription, key));
    }

    /** The key Premium makes from the customer's (#33 §4.2). */
    private UUID premiumKey() {
        return UUID.nameUUIDFromBytes(("PREMIUM:" + key).getBytes(StandardCharsets.UTF_8));
    }

    private UUID paymentId(UUID ofKey) {
        return jdbc.queryForObject("SELECT payment_id FROM payment_attempt WHERE idempotency_key = ?", UUID.class, ofKey);
    }

    private int attemptsOf(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_attempt WHERE order_id = ?", Integer.class, orderId);
    }

    private static List<Object> together(Callable<?> one, Callable<?> two) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> running = Stream.of(one, two).map(call -> threads.submit(() -> {
                start.await();
                try {
                    return (Object) call.call();
                } catch (ApiException e) {
                    return e;
                }
            })).toList();
            return List.of(running.get(0).get(), running.get(1).get());
        }
    }

    private static void assertAlreadyUsed(Callable<?> call) {
        assertThatThrownBy(call::call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status().value()).isEqualTo(400);
            assertThat(e.details().toString()).contains("already_used");
        });
    }

    private static void assertCode(int status, String code, Callable<?> call) {
        assertThatThrownBy(call::call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.code()).isEqualTo(code);
            assertThat(e.status().value()).isEqualTo(status);
        });
    }
}
