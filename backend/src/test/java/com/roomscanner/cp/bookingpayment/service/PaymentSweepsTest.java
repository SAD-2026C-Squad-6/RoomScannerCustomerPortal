package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.shared.error.ApiException;
import com.stripe.net.Webhook;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** The two jobs: closing overdue pages (and catching a lost webhook), and giving up attempts without a page. */
class PaymentSweepsTest extends PaymentTestBase {

    private final UUID key = UUID.randomUUID();

    @Autowired
    PaymentSweeps sweeps;

    @Autowired
    PaymentInternalApi payments;

    @Autowired
    BookingPaymentApi premiumPayments;

    @Autowired
    StripeWebhookInternalApi webhook;

    @Test
    void anOpenPageIsClosedOnlyWhenItsTimeIsUp() {
        pay(order, key);
        sweeps.closeOverdue();
        assertThat(attempt(key)).isEqualTo("PENDING");

        quoteEnded(order);
        sweeps.closeOverdue();
        assertThat(attempt(key)).isEqualTo("FAILED | checkout_expired");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(commands(order)).isZero();
    }

    @Test
    void aLostWebhookIsCaughtWithTheTimeStripeWasPaid() {
        pay(order, key);
        Instant paidAt = Instant.now().minus(Duration.ofMinutes(20)).truncatedTo(ChronoUnit.SECONDS);
        stripe.pay("cs_test_" + key, "pi_t_1", 12_600, paidAt);
        quoteEnded(order);

        sweeps.closeOverdue();

        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
        assertThat(jdbc.queryForObject("SELECT succeeded_at FROM payment_attempt WHERE idempotency_key = ?",
                OffsetDateTime.class, key).toInstant()).isEqualTo(paidAt);
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(commands(order)).isEqualTo(1);
    }

    /**
     * PP takes a booking paid before the quote ended and rejects one paid after it, so the time may not depend on who
     * tells us first: the webhook or this job (Minh, #150 review). Stripe's message is written after the quote ended.
     */
    @ParameterizedTest
    @CsvSource({"true, -2", "false, -2", "true, 2", "false, 2"})
    void theTimePaidIsTheSameWhoeverComesFirst(boolean webhookFirst, int secondsAfterTheQuoteEnded) throws Exception {
        pay(order, key);
        Instant quoteEnd = Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
        jdbc.update("UPDATE booking_order SET quote_expires_at = ? WHERE order_id = ?", utc(quoteEnd), order);
        jdbc.update("UPDATE payment_attempt SET checkout_expires_at = ? WHERE order_id = ?", utc(quoteEnd), order);
        Instant charged = quoteEnd.plusSeconds(secondsAfterTheQuoteEnded);
        stripe.pay("cs_test_" + key, "pi_t_1", 12_600, charged);

        if (webhookFirst) {
            completed(quoteEnd.plusSeconds(10));
            sweeps.closeOverdue();
        } else {
            sweeps.closeOverdue();
            completed(quoteEnd.plusSeconds(10));
        }

        assertThat(jdbc.queryForObject("SELECT succeeded_at FROM payment_attempt WHERE idempotency_key = ?",
                OffsetDateTime.class, key).toInstant()).isEqualTo(charged);
        assertThat(commands(order)).isEqualTo(1);
    }

    @Test
    void aCustomerWhoPaysWhileThePageIsBeingClosedHasPaid() {
        pay(order, key);
        quoteEnded(order);
        stripe.whileClosing = () -> stripe.pay("cs_test_" + key, "pi_t_1", 12_600, Instant.now());

        sweeps.closeOverdue();

        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
    }

    @Test
    void whenStripeIsDownNothingChangesUntilTheNextRun() {
        pay(order, key);
        quoteEnded(order);
        stripe.down = true;
        sweeps.closeOverdue();
        assertThat(attempt(key)).isEqualTo("PENDING");

        stripe.down = false;
        sweeps.closeOverdue();
        assertThat(attempt(key)).isEqualTo("FAILED | checkout_expired");
    }

    @Test
    void oneBrokenPaymentDoesNotStopTheOthers() {
        pay(order, key);
        stripe.pay("cs_test_" + key, "pi_t_1", 1, Instant.now()); // the wrong amount: refused
        UUID secondOrder = draft(Duration.ofMinutes(15));
        UUID secondKey = UUID.randomUUID();
        pay(secondOrder, secondKey);
        quoteEnded(order);
        quoteEnded(secondOrder);
        // The broken one comes first.
        jdbc.update("UPDATE payment_attempt SET checkout_expires_at = now() - interval '1 hour' WHERE idempotency_key = ?", key);

        sweeps.closeOverdue();

        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(attempt(secondKey)).isEqualTo("FAILED | checkout_expired");
    }

    @Test
    void anOverduePremiumPageEndsThePurchase() {
        UUID subscription = pendingPurchase(key);
        premiumPayments.paySubscription(new PaySubscriptionRequest(LIV, subscription, key));
        jdbc.update("UPDATE payment_attempt SET checkout_expires_at = now() - interval '1 minute' "
                + "WHERE subscription_id = ?", subscription);

        sweeps.closeOverdue();

        assertThat(purchase(subscription)).isEqualTo("FAILED | checkout_expired");
    }

    @Test
    void anAttemptWithoutAPageIsGivenUpAfterThirtyFiveMinutes() {
        UUID subscription = pendingPurchase(key);
        stripe.down = true;
        try {
            premiumPayments.paySubscription(new PaySubscriptionRequest(LIV, subscription, key));
        } catch (ApiException expected) {
            assertThat(expected.code()).isEqualTo("PAYMENT_GATEWAY_UNAVAILABLE");
        }

        age(subscription, 34);
        sweeps.failNeverOpened();
        assertThat(purchase(subscription)).isEqualTo("PENDING_PAYMENT");

        age(subscription, 36);
        sweeps.failNeverOpened();
        assertThat(purchase(subscription)).isEqualTo("FAILED | checkout_not_opened");
    }

    private void age(UUID subscription, int minutes) {
        jdbc.update("UPDATE payment_attempt SET created_at = now() - make_interval(mins => ?) WHERE subscription_id = ?",
                minutes, subscription);
    }

    /** Stripe's signed message that the page was paid. */
    private void completed(Instant written) throws Exception {
        String body = """
                {"id":"evt_order_of_arrival","type":"checkout.session.completed","created":%d,"data":{"object":
                 {"id":"cs_test_%s","payment_intent":"pi_t_1","payment_status":"paid","amount_total":12600,"currency":"usd",
                  "metadata":{"system":"cp","purpose":"BOOKING","cpOrderId":"%s","idempotencyKey":"%s"}}}}
                """.formatted(written.getEpochSecond(), key, order, key);
        webhook.receive(body.getBytes(StandardCharsets.UTF_8),
                Webhook.Signature.generateSignatureHeader(body, WEBHOOK_SECRET));
    }

    private void pay(UUID orderId, UUID withKey) {
        payments.payOrder(LIV, orderId.toString(), withKey);
    }
}
