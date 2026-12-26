package com.roomscanner.cp.bookingpayment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.bookingpayment.service.PaymentInternalApi;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.stripe.net.Webhook;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** {@code POST /webhooks/stripe} (contract 7i) with bodies signed like Stripe's: no sign-in, no CSRF, no Origin. */
class StripeWebhookFlowTest extends PaymentTestBase {

    private static final long PAID_AT = Instant.now().getEpochSecond() - 10;
    /** Stripe writes its message a little after the charge. Only the charge's time may be kept. */
    private static final long SENT_AT = PAID_AT + 5;

    @Autowired
    MockMvc mvc;

    @Autowired
    PaymentInternalApi payments;

    @MockitoSpyBean
    PremiumApi premium;

    private UUID key;
    private String session;
    private UUID subscription; // null: the payment is for the order

    @BeforeEach
    void anOpenPage() {
        key = openPage(order, null, 12_600);
        session = "cs_test_" + key;
    }

    @Test
    void aPaidBookingIsQueuedForThePartner() throws Exception {
        send(pays("evt_1", 12_600)).andExpect(status().isOk());

        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
        assertThat(jdbc.queryForObject("SELECT succeeded_at FROM payment_attempt WHERE idempotency_key = ?",
                OffsetDateTime.class, key).toInstant().getEpochSecond()).isEqualTo(PAID_AT);
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(commands(order)).isEqualTo(1);
    }

    @Test
    void aBadSignatureChangesNothing() throws Exception {
        String body = completed("evt_1", 12_600);
        long now = Instant.now().getEpochSecond();
        for (String signature : new String[] {null, "", "nonsense", "t=abc,v1=00", "t=,v1=",
                Webhook.Signature.generateSignatureHeader(body, "whsec_other"),
                Webhook.Signature.generateSignatureHeader(body + " ", WEBHOOK_SECRET),
                Webhook.Signature.generateSignatureHeader(body, WEBHOOK_SECRET, now - 360)}) {
            send(body, signature).andExpect(status().isBadRequest());
        }
        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(events()).isZero();
    }

    @Test
    void aHugeBodyIsRefusedBeforeItIsRead() throws Exception {
        String body = "x".repeat(300_000);
        send(body).andExpect(status().isBadRequest());
    }

    @Test
    void theSameEventTwiceIsAppliedOnce() throws Exception {
        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        assertThat(commands(order)).isEqualTo(1);
        assertThat(events()).isEqualTo(1);
    }

    @Test
    void theSameEventTwiceAtOnceIsAppliedOnce() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            var task = (java.util.concurrent.Callable<Integer>) () -> {
                start.await();
                return send(pays("evt_1", 12_600)).andReturn().getResponse().getStatus();
            };
            Future<Integer> one = threads.submit(task);
            Future<Integer> two = threads.submit(task);
            assertThat(one.get()).isEqualTo(200);
            assertThat(two.get()).isEqualTo(200);
        }
        assertThat(commands(order)).isEqualTo(1);
    }

    @Test
    void paidAfterTheQuoteEndedStillCounts() throws Exception { // Minh, #70 review: paid at 29, webhook at 36
        createdMinutesAgo(key, 36);
        quoteEnded(order);
        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
        assertThat(orderStatus(order)).isEqualTo("PAID");
    }

    @Test
    void aLateWebhookAfterThePaymentWasRecordedIsAccepted() throws Exception {
        // The customer comes back first, so Stripe is asked directly and the payment is recorded.
        stripe.pay(session, "pi_t_1", 12_600, Instant.now());
        assertThatThrownBy(() -> payments.payOrder(LIV, order.toString(), key)).hasMessageContaining("already paid");
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");

        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        assertThat(commands(order)).isEqualTo(1);
    }

    @Test
    void nothingChangesAPaidPaymentAgain() throws Exception {
        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        send(expired("evt_2")).andExpect(status().isOk());
        send(declined("evt_3", "card_declined", "insufficient_funds")).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
    }

    @Test
    void anotherCardAfterADeclineWorks() throws Exception {
        send(declined("evt_1", "card_declined", "insufficient_funds")).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("PENDING | card_declined: insufficient_funds");

        send(pays("evt_2", 12_600)).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
    }

    @Test
    void anExpiredPageKeepsTheLastDeclineAsItsCause() throws Exception {
        send(declined("evt_1", "expired_card", null)).andExpect(status().isOk());
        send(expired("evt_2")).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("FAILED | expired_card");
        assertThat(commands(order)).isZero();
    }

    @Test
    void anExpiredPageWithoutADeclineSaysSo() throws Exception {
        send(expired("evt_1")).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("FAILED | checkout_expired");
    }

    @Test
    void aLostOrStolenCardIsNotNamed() throws Exception {
        for (String hidden : new String[] {"lost_card", "stolen_card", "fraudulent"}) {
            send(declined("evt_" + hidden, "card_declined", hidden)).andExpect(status().isOk());
            assertThat(attempt(key)).isEqualTo("PENDING | card_declined");
        }
    }

    @Test
    void theWrongAmountIs500AndNothingIsSaved() throws Exception {
        send(pays("evt_1", 100)).andExpect(status().isInternalServerError());
        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(events()).isZero(); // so Stripe's repeat is tried again
    }

    @Test
    void completedButNotPaidChangesNothing() throws Exception {
        send(completed("evt_1", 12_600).replace("\"paid\"", "\"unpaid\"")).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("PENDING");
    }

    @Test
    void messagesThatAreNotOursAreAccepted() throws Exception {
        send(completed("evt_1", 12_600).replace("cs_test_", "cs_other_").replaceAll("\"metadata\":\\{[^}]*}", "\"metadata\":{}"))
                .andExpect(status().isOk());
        send("{\"id\":\"evt_2\",\"type\":\"customer.created\",\"created\":1,\"data\":{\"object\":{\"id\":\"cus_1\"}}}")
                .andExpect(status().isOk());
        // A teammate's payment on the same Stripe account: not in this database.
        send(completed("evt_3", 12_600).replace(key.toString(), UUID.randomUUID().toString())).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("PENDING");
    }

    /** Both teams use one Stripe account, so we get Team 11's messages too (contract 7i). */
    @Test
    void aMessageAboutTeam11sOwnPaymentChangesNothing() throws Exception {
        for (String message : new String[] {pays("evt_1", 12_600), expired("evt_2"), declined("evt_3", "card_declined", null)}) {
            // Even one that names our own page and order.
            send(message.replace("\"system\":\"cp\"", "\"system\":\"pp\"")).andExpect(status().isOk());
        }
        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(commands(order)).isZero();
        assertThat(events()).isZero();
    }

    @Test
    void norWhenOurPageWasNeverSavedAndOnlyTheKeyMatches() throws Exception {
        pageNeverSaved();
        for (String message : new String[] {pays("evt_1", 12_600), expired("evt_2"), declined("evt_3", "card_declined", null)}) {
            send(message.replace("\"system\":\"cp\"", "\"system\":\"pp\"")).andExpect(status().isOk());
        }
        assertThat(attempt(key)).isEqualTo("CREATED");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(events()).isZero();
    }

    /** Pages opened before 26 Dec have no {@code system} label. Their saved id is enough. */
    @Test
    void anOlderPageWithoutTheLabelIsStillFoundByItsId() throws Exception {
        send(pays("evt_1", 12_600).replace("\"system\":\"cp\",", "")).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
        assertThat(orderStatus(order)).isEqualTo("PAID");
    }

    @Test
    void anAttemptWhosePageWasNeverSavedIsFoundByItsKey() throws Exception {
        pageNeverSaved();
        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
    }

    @Test
    void premiumStartsWhenPaidAndFailsWhenExpired() throws Exception {
        UUID paid = premiumPage();
        send(pays("evt_1", 10_000)).andExpect(status().isOk());
        assertThat(purchase(paid)).isEqualTo("PAID | pi_t_1");

        UUID unpaid = premiumPage();
        send(expired("evt_2")).andExpect(status().isOk());
        assertThat(purchase(unpaid)).isEqualTo("FAILED | checkout_expired");
    }

    @Test
    void whenPremiumFailsNothingIsSavedAndTheRepeatWorks() throws Exception {
        premiumPage();
        doThrow(new IllegalStateException("database down")).when(premium).activate(any());

        send(pays("evt_1", 10_000)).andExpect(status().isInternalServerError());
        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(events()).isZero();

        reset(premium);
        send(pays("evt_1", 10_000)).andExpect(status().isOk());
        assertThat(purchase(subscription)).isEqualTo("PAID | pi_t_1");
    }

    // ---- The time paid, and Stripe's own answer (Minh, #150 review)

    @Test
    void anAlreadyRecordedPaymentNeedsNoAnswerFromStripe() throws Exception {
        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        stripe.down = true;
        send(pays("evt_2", 12_600)).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
    }

    @Test
    void whenStripeDoesNotAnswerNothingIsSavedAndTheRepeatWorks() throws Exception {
        String message = pays("evt_1", 12_600);
        stripe.down = true;
        send(message).andExpect(status().isInternalServerError());
        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(events()).isZero();

        stripe.down = false;
        send(message).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("SUCCEEDED | pi_t_1");
    }

    @Test
    void aPaidMessageThatStripesPageDoesNotConfirmIsNotApplied() throws Exception {
        stripe.openPage(session);
        send(completed("evt_1", 12_600)).andExpect(status().isInternalServerError());
        assertThat(attempt(key)).isEqualTo("PENDING");
        assertThat(events()).isZero();
    }

    // ---- A message found by its key must also name the same order or purchase (Minh, #150 review)

    @Test
    void aBookingsMessageNeverSettlesAPremiumPurchase() throws Exception {
        UUID purchase = premiumPage();
        pageNeverSaved();
        subscription = null; // the message says: a booking, this order

        send(pays("evt_1", 10_000)).andExpect(status().isOk());
        send(declined("evt_2", "card_declined", null)).andExpect(status().isOk());
        send(expired("evt_3")).andExpect(status().isOk());

        assertThat(purchase(purchase)).isEqualTo("PENDING_PAYMENT");
        assertThat(attempt(key)).isEqualTo("CREATED");
        assertThat(events()).isZero();
    }

    @Test
    void aPremiumMessageNeverSettlesABooking() throws Exception {
        pageNeverSaved();
        subscription = UUID.randomUUID();

        send(pays("evt_1", 12_600)).andExpect(status().isOk());
        send(expired("evt_2")).andExpect(status().isOk());

        assertThat(attempt(key)).isEqualTo("CREATED");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(commands(order)).isZero();
    }

    @Test
    void aMessageAboutAnotherOrderSettlesNothing() throws Exception {
        pageNeverSaved();
        String message = pays("evt_1", 12_600).replace(order.toString(), UUID.randomUUID().toString());
        send(message).andExpect(status().isOk());
        assertThat(attempt(key)).isEqualTo("CREATED");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
    }

    // ---- What Stripe sends (only the fields we read, plus one we don't)

    /** The customer pays: Stripe's page says so from now on, and this is the message Stripe sends. */
    private String pays(String id, long amount) {
        stripe.pay(session, "pi_t_1", amount, Instant.ofEpochSecond(PAID_AT));
        return completed(id, amount);
    }

    private String completed(String id, long amount) {
        return event(id, "checkout.session.completed", """
                {"id":"%s","payment_intent":"pi_t_1","payment_status":"paid","amount_total":%d,"currency":"usd",
                 "customer_details":{"email":"someone@example.com"},"metadata":%s}
                """.formatted(session, amount, metadata()));
    }

    private String expired(String id) {
        return event(id, "checkout.session.expired", """
                {"id":"%s","payment_intent":null,"payment_status":"unpaid","amount_total":12600,"currency":"usd",
                 "metadata":%s}
                """.formatted(session, metadata()));
    }

    private String declined(String id, String code, String declineCode) {
        return event(id, "payment_intent.payment_failed", """
                {"id":"pi_t_1","metadata":%s,
                 "last_payment_error":{"code":"%s","decline_code":%s,"message":"Your card was declined."}}
                """.formatted(metadata(), code, declineCode == null ? "null" : "\"" + declineCode + "\""));
    }

    /** As {@code PaymentService} gives it to Stripe, which sends it back in every message about the payment. */
    private String metadata() {
        return subscription == null
                ? """
                {"system":"cp","purpose":"BOOKING","cpOrderId":"%s","customerId":"%s","quoteId":"%s","idempotencyKey":"%s"}\
                """.formatted(order, LIV, quoteOf(order), key)
                : """
                {"system":"cp","purpose":"PREMIUM","subscriptionId":"%s","idempotencyKey":"%s"}\
                """.formatted(subscription, key);
    }

    private static String event(String id, String type, String object) {
        return "{\"id\":\"%s\",\"type\":\"%s\",\"created\":%d,\"api_version\":\"2020-01-01\",\"data\":{\"object\":%s}}"
                .formatted(id, type, SENT_AT, object);
    }

    private ResultActions send(String body) throws Exception {
        return send(body, Webhook.Signature.generateSignatureHeader(body, WEBHOOK_SECRET));
    }

    private ResultActions send(String body, String signature) throws Exception {
        var request = MockMvcRequestBuilders.post("/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(signature == null ? request : request.header("Stripe-Signature", signature));
    }

    private int events() {
        return jdbc.queryForObject("SELECT count(*) FROM inbox_message", Integer.class);
    }

    private UUID premiumPage() {
        subscription = pendingPurchase(UUID.randomUUID());
        key = openPage(null, subscription, 10_000);
        session = "cs_test_" + key;
        return subscription;
    }

    /** The page was opened, but we stopped before saving its id. */
    private void pageNeverSaved() {
        jdbc.update("UPDATE payment_attempt SET status = 'CREATED', checkout_session_id = NULL, "
                + "checkout_expires_at = NULL WHERE idempotency_key = ?", key);
    }

    private UUID openPage(UUID orderId, UUID subscriptionId, long amount) {
        UUID newKey = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO payment_attempt (order_id, subscription_id, gateway, idempotency_key, amount_minor, currency,
                       status, checkout_session_id, checkout_expires_at)
                VALUES (?::uuid, ?::uuid, 'STRIPE_SANDBOX', ?, ?, 'USD', 'PENDING', ?, now() + interval '15 minutes')
                """, orderId, subscriptionId, newKey, amount, "cs_test_" + newKey);
        return newKey;
    }
}
