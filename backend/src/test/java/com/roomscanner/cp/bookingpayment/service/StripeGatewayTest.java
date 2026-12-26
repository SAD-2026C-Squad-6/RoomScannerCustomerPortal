package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.service.PaymentGateway.GatewayUnavailable;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.Page;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageRequest;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageState;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.Status;
import com.roomscanner.cp.shared.money.Money;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What we send to Stripe and how we read its answers, against a small local server. Never calls the real Stripe. */
class StripeGatewayTest {

    private static final UUID KEY = UUID.fromString("0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e");
    private static final PageRequest REQUEST = new PageRequest(KEY, new Money(12_600, "USD"), "Double Bed at Bondi",
            "http://front/ok", "http://front/cancelled", Instant.ofEpochSecond(1_800_000_000),
            Map.of("purpose", "BOOKING", "cpOrderId", "o-1"));

    private record Call(String method, String path, String key, String body) {}

    private final List<Call> calls = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private StripeGateway gateway;
    private volatile int createStatus = 200;
    private volatile int expireStatus = 200;
    private volatile String session = session("open", "unpaid", null);

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            calls.add(new Call(exchange.getRequestMethod(), path,
                    exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                    URLDecoder.decode(query == null ? body : query, StandardCharsets.UTF_8)));
            int status = path.endsWith("/expire") ? expireStatus
                    : exchange.getRequestMethod().equals("POST") ? createStatus : 200;
            byte[] answer = (status == 200
                    ? path.endsWith("/expire") ? session("expired", "unpaid", null) : session
                    : "{\"error\":{\"type\":\"invalid_request_error\",\"message\":\"refused\"}}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        gateway = new StripeGateway("sk_test_dummy", "http://localhost:" + server.getAddress().getPort(),
                Duration.ofSeconds(2), 0);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void opensACardPageWithOurKeyAmountAndMetadataOnBothObjects() {
        Page page = gateway.open(REQUEST);

        assertThat(page).isEqualTo(new Page("cs_test_1", "https://checkout.stripe.example/cs_test_1"));
        Call call = calls.getFirst();
        assertThat(call.path()).isEqualTo("/v1/checkout/sessions");
        assertThat(call.key()).isEqualTo(KEY.toString());
        assertThat(call.body().split("&")).contains("mode=payment", "expires_at=1800000000",
                "success_url=http://front/ok", "cancel_url=http://front/cancelled",
                "line_items[0][quantity]=1", "line_items[0][price_data][unit_amount]=12600",
                "line_items[0][price_data][currency]=usd",
                "line_items[0][price_data][product_data][name]=Double Bed at Bondi",
                "metadata[purpose]=BOOKING", "metadata[cpOrderId]=o-1",
                "payment_intent_data[metadata][purpose]=BOOKING", "payment_intent_data[metadata][cpOrderId]=o-1");
        // Otherwise Stripe offers the visitor's own currency first: a customer in Vietnam saw dong instead of $100.
        assertThat(call.body().split("&")).contains("adaptive_pricing[enabled]=false");
        assertThat(call.body()).containsPattern("allowed_payment_method_types\\[0]=card");
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 409, 500, 503})
    void anyRefusalWhenOpeningIsUnavailable(int status) {
        createStatus = status;
        assertThatThrownBy(() -> gateway.open(REQUEST)).isInstanceOf(GatewayUnavailable.class);
    }

    @Test
    void anUnreachableStripeIsUnavailable() {
        server.stop(0);
        assertThatThrownBy(() -> gateway.open(REQUEST)).isInstanceOf(GatewayUnavailable.class);
        assertThatThrownBy(() -> gateway.read("cs_test_1")).isInstanceOf(GatewayUnavailable.class);
        assertThatThrownBy(() -> gateway.close("cs_test_1")).isInstanceOf(GatewayUnavailable.class);
    }

    @Test
    void readsAnOpenPageWithItsLink() {
        PageState state = gateway.read("cs_test_1");
        assertThat(state.status()).isEqualTo(Status.OPEN);
        assertThat(state.url()).isEqualTo("https://checkout.stripe.example/cs_test_1");
    }

    @Test
    void aPaidPageHasTheReferenceTheAmountAndTheTimeOfTheCharge() {
        session = session("complete", "paid", 1_799_999_000L);

        PageState state = gateway.read("cs_test_1");

        assertThat(calls.getFirst().body()).isEqualTo("expand[0]=payment_intent.latest_charge");
        assertThat(state).isEqualTo(new PageState(Status.PAID, null, "pi_1", new Money(12_600, "USD"),
                Instant.ofEpochSecond(1_799_999_000)));
    }

    @Test
    void closesAnOpenPage() {
        assertThat(gateway.close("cs_test_1").status()).isEqualTo(Status.EXPIRED);
        assertThat(calls).extracting(Call::path).containsExactly("/v1/checkout/sessions/cs_test_1/expire");
    }

    @Test
    void aPagePaidJustBeforeItIsClosedCountsAsPaid() {
        expireStatus = 400; // Stripe: only open pages can be expired
        session = session("complete", "paid", 1_799_999_000L);

        assertThat(gateway.close("cs_test_1").status()).isEqualTo(Status.PAID);
    }

    @Test
    void aPageOfThePretendGatewayIsNeverAskedAtStripe() {
        assertThat(gateway.read("cs_dev_x").status()).isEqualTo(Status.EXPIRED);
        assertThat(gateway.close("cs_dev_x").status()).isEqualTo(Status.EXPIRED);
        assertThat(calls).isEmpty();
    }

    private static String session(String status, String paymentStatus, Long chargedAt) {
        String intent = chargedAt == null ? "null" : """
                {"id":"pi_1","object":"payment_intent","latest_charge":{"id":"ch_1","object":"charge","created":%d}}
                """.formatted(chargedAt);
        String url = "open".equals(status) ? "\"https://checkout.stripe.example/cs_test_1\"" : "null";
        return """
                {"id":"cs_test_1","object":"checkout.session","status":"%s","payment_status":"%s","url":%s,
                 "amount_total":12600,"currency":"usd","payment_intent":%s}
                """.formatted(status, paymentStatus, url, intent);
    }
}
