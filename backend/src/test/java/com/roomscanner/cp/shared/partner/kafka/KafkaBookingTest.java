package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.bookingpayment.service.CancelInternalApi;
import com.roomscanner.cp.bookingpayment.service.OrderInternalApi;
import com.roomscanner.cp.bookingpayment.service.PaymentInternalApi;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Inventory;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import com.roomscanner.cp.shared.partner.kafka.KafkaPartnerClientTest.PretendPp;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Paid bookings over a real broker, with a small pretend Provider Portal (#117 part 3). */
@Testcontainers
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka", "cp.payment.timers=false",
        "cp.search.city-fetch=false"})
@ActiveProfiles("dev")
@Import({TestcontainersConfiguration.class, PretendPp.class})
class KafkaBookingTest {

    private static final UUID LIV = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Container
    static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false")
            .withStartupAttempts(2);   // Testcontainers can start its script too early ("Text file busy")

    @DynamicPropertySource
    static void servers(DynamicPropertyRegistry registry) {
        registry.add("cp.kafka.bootstrap-servers", BROKER::getBootstrapServers);
        SeedBrowser.useTestRedis(registry);
    }

    @BeforeAll
    static void team11CreatesItsTopics() throws Exception {
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(PartnerTopics.PP_REQUESTS, PartnerTopics.PP_RESPONSES,
                            PartnerTopics.BOOKING_OUTCOME, PartnerTopics.PAYOUT_STATUS).stream()
                    .map(name -> new NewTopic(name, 1, (short) 1)).toList()).all().get(20, TimeUnit.SECONDS);
        }
    }

    @Autowired PartnerClient partner;
    @Autowired PretendPp pp;
    @Autowired JdbcClient jdbc;
    @Autowired ObjectMapper json;
    @Autowired PlatformTransactionManager transactions;
    @Autowired OrderInternalApi orders;
    @Autowired PaymentInternalApi payments;
    @Autowired BookingReadInternalApi pages;
    @Autowired CancelInternalApi cancels;
    @MockitoSpyBean BookingReplies replies;

    private final UUID order = UUID.randomUUID();

    @BeforeEach
    void clean() {
        jdbc.sql("UPDATE booking_command SET request_id = NULL").update();
        jdbc.sql("DELETE FROM kafka_request").update();
        pp.received.clear();
        pp.answer = request -> null;
        clearInvocations(replies);
    }

    /** From the quote to the page, with the pretend Stripe of {@code dev}. */
    @Test
    void aBookingGoesFromTheQuoteToTeam11AndBack() {
        String quoteId = "q-" + order;
        answerQuoteAndBooking(quoteId, "1", "1");

        UUID id = payForABooking();

        await().atMost(Duration.ofSeconds(15))
                .until(() -> "PENDING_APPROVAL".equals(pages.order(LIV, id.toString()).status()));
        assertThat(pages.order(LIV, id.toString()).bookingRef()).isEqualTo("17-" + quoteId);
        JsonNode sent = json.readTree(pp.received.getLast().value()).path("data");
        assertThat(sent.path("quoteId").asString()).isEqualTo(quoteId);
        assertThat(sent.path("customerId").asString()).isEqualTo(LIV.toString());
        assertThat(pp.received).as("one quote, one booking").hasSize(2);
    }

    /** PP answered, so its request is closed, but we couldn't use the answer. This runs the step of backend/README.md. */
    @Test
    void afterAnAnswerWeCouldNotUseTheSameMessageCanBeSentOnceMoreByHand() throws Exception {
        answerQuoteAndBooking("q-" + order, "99", "1"); // the wrong version: a new booking starts at 1
        UUID id = payForABooking();
        await().atMost(Duration.ofSeconds(15)).until(() -> "UNKNOWN".equals(orderStatus(id)));
        assertThat(bookingRequest(id)).isEqualTo("REPLIED");

        answerQuoteAndBooking("q-" + order, "1", "1"); // Team 11 repaired it
        assertThat(jdbc.sql(stepOfTheReadme("booking.create", id)).update()).isEqualTo(1);

        await().atMost(Duration.ofSeconds(10))
                .until(() -> "PENDING_APPROVAL".equals(pages.order(LIV, id.toString()).status()));
        assertThat(bookingRequest(id)).isEqualTo("REPLIED");
        assertThat(pp.received).as("one quote, the booking twice").hasSize(3);
        assertThat(pp.received.get(2).value()).isEqualTo(pp.received.get(1).value());
        assertThat(jdbc.sql(stepOfTheReadme("booking.create", id)).update()).as("a booked order is never sent again")
                .isZero();
    }

    /** Jackson turns 1.9 and "1" into 1, so the order would look booked (Minh's #151 recheck). */
    @ParameterizedTest(name = "version {0}, reserved {1}")
    @CsvSource(quoteCharacter = '`', value = {"1.9, 1", "1, 1.9", "\"1\", 1", "1, \"1\"", "1, 4294967297"})
    void aNumberThatIsNotAWholeNumberNeverCountsAsABooking(String version, String reserved) {
        answerQuoteAndBooking("q-" + order, version, reserved);

        UUID id = payForABooking();

        await().atMost(Duration.ofSeconds(15)).until(() -> "REPLIED".equals(bookingRequest(id)));
        assertThat(orderStatus(id)).isEqualTo("UNKNOWN");
        assertThat(jdbc.sql("SELECT count(*) FROM booking_mirror WHERE order_id = ?").param(id).query(Integer.class)
                .single()).isZero();
    }

    /** PostgreSQL can't save it, so the answer would be read again and again, and the order would never leave "open". */
    @Test
    void aBookingNumberWithAZeroCharacterNeverCountsAsABooking() {
        answerQuoteAndBooking("q-" + order, "1", "1");
        Function<JsonNode, String> good = pp.answer;
        pp.answer = request -> good.apply(request).replace("\"bookingRef\":\"17-", "\"bookingRef\":\"17\\u0000");

        UUID id = payForABooking();

        await().atMost(Duration.ofSeconds(15)).until(() -> "REPLIED".equals(bookingRequest(id)));
        assertThat(orderStatus(id)).isEqualTo("UNKNOWN");
    }

    /** The numbers as they stand in the JSON, so a test can send a wrong one. */
    private void answerQuoteAndBooking(String quoteId, String version, String reserved) {
        pp.answer = request -> switch (request.path("operation").asString()) {
            case "booking.quote.create" -> ok("""
                    {"quoteId":"%s","roomId":"r1","providerId":"p1","providerName":"Saigon Garden","roomName":"Twin",
                     "roomType":"SINGLE_TWIN","images":[],"timeZone":"Asia/Ho_Chi_Minh","nights":2,
                     "quantityAvailable":3,"price":{"subtotal":{"amount":12600,"currency":"USD"},
                     "discount":{"amount":0,"currency":"USD"},"total":{"amount":12600,"currency":"USD"}},
                     "discountPolicy":null,"expiresAt":"%s"}"""
                    .formatted(quoteId, Instant.now().plusSeconds(900)));
            case "booking.create" -> accepted("17-" + quoteId, request.path("data").path("cpOrderId").asString(),
                    request.path("data").path("payment").path("paymentRef").asString())
                    .replace("\"version\":1", "\"version\":" + version)
                    .replace("\"reserved\":1", "\"reserved\":" + reserved);
            default -> throw new AssertionError(request);
        };
    }

    private UUID payForABooking() {
        LocalDate checkIn = LocalDate.now().plusDays(30);
        UUID id = orders.create(LIV, new CreateOrderRequest("p1", "r1", checkIn, checkIn.plusDays(2), 1, 2, 0,
                "Lan Tran", null)).orderId();
        payments.payOrder(LIV, id.toString(), UUID.randomUUID());
        return id;
    }

    private String orderStatus(UUID id) {
        return jdbc.sql("SELECT status FROM booking_order WHERE order_id = ?").param(id).query(String.class).single();
    }

    private String cancelStatus(UUID id) {
        return jdbc.sql("SELECT status FROM booking_command WHERE kind = 'CANCEL' AND order_id = ?").param(id)
                .query(String.class).single();
    }

    private String bookingRequest(UUID id) {
        return jdbc.sql("SELECT status FROM kafka_request WHERE operation = 'booking.create' AND aggregate_key = ?")
                .param(id.toString()).query(String.class).optional().orElse("NOT PAID YET");
    }

    private static String stepOfTheReadme(String operation, UUID id) throws IOException {
        String readme = Files.readString(Path.of("README.md")).replace("\r\n", "\n");
        int start = readme.lastIndexOf("UPDATE kafka_request", readme.indexOf("operation = '" + operation + "'"));
        return readme.substring(start, readme.indexOf(';', start)).replace("<order id>", id.toString());
    }

    @Test
    void theMessageIsTheOneInTheContractAndIsSentOnce() {
        BookingRequest example = new BookingRequest(order, "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c",
                UUID.fromString("457dc4b2-c157-57ca-8516-15ec868bbb99"), Tier.PREMIUM, "Lan Tran",
                "9daf4ec4-f022-5c60-857c-7075316d9512", "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", 1, 2, 0,
                LocalDate.of(2027, 4, 12), LocalDate.of(2027, 4, 14),
                new PaymentProof("pay_01HQd90X", new Money(12_600, "USD"), Instant.parse("2027-03-05T03:59:12Z")));
        pp.answer = request -> accepted("bkg_1", order.toString(), "pay_01HQd90X");

        UUID message = send(example);

        verify(replies, timeout(5_000))
                .accepted(order, new BookingConfirmation("bkg_1", order, "PENDING_APPROVAL", "pay_01HQd90X", 1,
                        new Inventory(1)));
        var sent = pp.received.getFirst();
        JsonNode envelope = json.readTree(sent.value());
        assertThat(sent.key()).isEqualTo(order.toString());
        assertThat(envelope.path("operation").asString()).isEqualTo("booking.create");
        assertThat(envelope.path("correlationId").asString()).isEqualTo(message.toString());
        assertThat(envelope.path("messageId").asString()).isNotBlank().isNotEqualTo(message.toString());
        assertThat(envelope.path("data")).isEqualTo(json.readTree("""
                {"cpOrderId":"%s","quoteId":"e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c",
                 "customerId":"457dc4b2-c157-57ca-8516-15ec868bbb99","membershipTier":"PREMIUM",
                 "guestName":"Lan Tran","providerId":"9daf4ec4-f022-5c60-857c-7075316d9512",
                 "roomId":"5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d","quantity":1,"adults":2,"children":0,
                 "checkIn":"2027-04-12","checkOut":"2027-04-14",
                 "payment":{"paymentRef":"pay_01HQd90X","amount":{"amount":12600,"currency":"USD"},
                            "paidAt":"2027-03-05T03:59:12Z"}}""".formatted(order)));
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
        assertThat(pp.received).hasSize(1);
    }

    @Test
    void nothingIsSentWhenThePaymentIsNotSaved() {
        new TransactionTemplate(transactions).executeWithoutResult(payment -> {
            partner.sendBooking(booking());
            payment.setRollbackOnly();
        });

        await().during(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(4)).until(() -> pp.received.isEmpty());
        assertThat(jdbc.sql("SELECT count(*) FROM kafka_request").query(Integer.class).single()).isZero();
    }

    @Test
    void aLostAnswerIsAskedForAgainWithTheSameMessage() {
        UUID message = send(booking());
        await().atMost(Duration.ofSeconds(3)).until(() -> pp.received.size() == 1);

        pp.answer = request -> accepted("bkg_1", order.toString(), "pi_1");
        verify(replies, timeout(10_000)).accepted(eq(order), any());

        assertThat(pp.received).hasSize(2);
        assertThat(pp.received.get(1).value()).isEqualTo(pp.received.get(0).value());
        assertThat(pp.received.get(1).key()).isEqualTo(order.toString());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    /** INTERNAL is a fault on Team 11's side, not an answer: nobody knows yet if the paid booking can be made. */
    @Test
    void aFaultOnTeam11sSideIsNotAnAnswerSoTheSameMessageIsSentAgain() {
        pp.answer = request -> pp.received.size() == 1 ? failed("INTERNAL")
                : accepted("bkg_1", order.toString(), "pi_1");

        UUID message = send(booking());

        verify(replies, timeout(10_000)).accepted(eq(order), any());
        verify(replies, never()).refused(any(), any());
        assertThat(pp.received).hasSize(2);
        assertThat(pp.received.get(1).value()).isEqualTo(pp.received.get(0).value());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    @Test
    void aFaultOnTeam11sSideIsNotAnAnswerToACancellationEither() {
        pp.answer = request -> pp.received.size() == 1 ? failed("INTERNAL") : failed("CANCELLATION_CLOSED");

        UUID message = sendCancel(null);

        verify(replies, timeout(10_000)).cancelRefused(order, "CANCELLATION_CLOSED");
        verify(replies, never()).cancelRefused(order, "INTERNAL");
        assertThat(pp.received).hasSize(2);
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    @Test
    void aRefusalIsPassedOnWithItsCode() {
        pp.answer = request -> failed("INSUFFICIENT_AVAILABILITY");
        send(booking());
        verify(replies, timeout(5_000)).refused(order, "INSUFFICIENT_AVAILABILITY");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"yes\"", "{\"bookingRef\":\"b\",\"cpOrderId\":\"not-a-uuid\"}",
            "{\"bookingRef\":\"b\",\"version\":\"many\"}"})
    void anAnswerWeCannotReadIsUnclearAndNotAskedForAgain(String data) {
        pp.answer = request -> ok(data);
        UUID message = send(booking());
        verify(replies, timeout(5_000)).unclear(eq(order), anyString());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    /** Only {@code ok} is missing: it is still PP's answer to this booking, so a person has to ask what it means. */
    @Test
    void anAnswerWithoutOkIsUnclearAndNotAskedForAgain() {
        pp.answer = request -> accepted("bkg_1", order.toString(), "pi_1").replace("\"ok\":true,", "");
        UUID message = send(booking());
        verify(replies, timeout(5_000)).unclear(eq(order), anyString());
        verify(replies, never()).accepted(any(), any());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    @Test
    void afterTheLastSendWeStopButALateAnswerStillCounts() {
        UUID message = send(booking());
        await().atMost(Duration.ofSeconds(3)).until(() -> pp.received.size() == 1);
        jdbc.sql("UPDATE kafka_request SET attempt_count = 64, next_retry_at = now()").update();

        verify(replies, timeout(5_000)).unclear(eq(order), anyString());
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(message))); // once it is committed
        assertThat(pp.received).hasSize(1);

        pp.reply(message.toString(), "booking.create", accepted("bkg_1", order.toString(), "pi_1"));
        verify(replies, timeout(5_000)).accepted(eq(order), any());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    @Test
    void anAnswerWeCouldNotSaveIsReadAgain() {
        doThrow(new IllegalStateException("database down")).doNothing().when(replies).accepted(any(), any());
        pp.answer = request -> accepted("bkg_1", order.toString(), "pi_1");
        try {
            UUID message = send(booking());
            await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
            assertThat(pp.received).as("Kafka gave us the answer again, PP was not asked twice").hasSize(1);
        } finally {
            reset(replies);
        }
    }

    /** Kafka gives up after 10 tries, but the request is still open, so our next resend makes PP repeat its answer. */
    @Test
    void anAnswerWeCannotSaveForAWhileIsAskedForAgain() {
        doThrow(new IllegalStateException("database down")).when(replies).accepted(any(), any());
        pp.answer = request -> accepted("bkg_1", order.toString(), "pi_1");
        try {
            UUID message = send(booking());
            verify(replies, timeout(15_000).atLeast(10)).accepted(eq(order), any());
            assertThat(status(message)).isEqualTo("PENDING");

            doNothing().when(replies).accepted(any(), any());
            await().atMost(Duration.ofSeconds(10)).until(() -> "REPLIED".equals(status(message)));
            assertThat(pp.received).hasSizeGreaterThan(1);
        } finally {
            reset(replies);
        }
    }

    @Test
    void answersThatAreNotForOurBookingChangeNothing() {
        UUID message = send(booking());
        await().atMost(Duration.ofSeconds(3)).until(() -> pp.received.size() == 1);
        String yes = accepted("bkg_1", order.toString(), "pi_1");

        pp.reply(UUID.randomUUID().toString(), "booking.create", yes);
        pp.reply("not-one-of-our-ids", "booking.create", yes);
        pp.reply(message.toString(), "booking.cancel", yes); // our id, but another operation
        pp.reply(message.toString(), "booking.cancel", "\"data\":{}"); // the same without ok
        pp.reply(UUID.randomUUID().toString(), "booking.create", "\"data\":{}");
        pp.reply(message.toString(), "booking.create", failed("QUOTE_EXPIRED"));

        verify(replies, timeout(5_000)).refused(order, "QUOTE_EXPIRED"); // everything before it was read and ignored
        verify(replies, never()).accepted(any(), any());
        verify(replies, never()).unclear(any(), anyString());
    }

    @Test
    void aCancellationIsTheContractsMessageAndItsAnswerIsReadFieldByField() {
        pp.answer = request -> cancelled();

        UUID message = sendCancel(null);

        verify(replies, timeout(5_000)).cancelled(order, new CancelConfirmation("17-3f9a0b27c4e1", "CANCELLED",
                "CUSTOMER", Instant.parse("2027-03-20T02:10:00Z"), "pay_01HQd90X", 3, new ReturnPayout("po_01HQf3AB",
                        "FAILED", new Money(12_600, "USD"), "payout_failed: recipient_account_invalid")));
        var sent = pp.received.getFirst();
        assertThat(sent.key()).as("one order's messages stay in turn").isEqualTo(order.toString());
        JsonNode envelope = json.readTree(sent.value());
        assertThat(envelope.path("operation").asString()).isEqualTo("booking.cancel");
        assertThat(envelope.path("correlationId").asString()).isEqualTo(message.toString());
        assertThat(envelope.path("data")).isEqualTo(json.readTree("""
                {"bookingRef":"17-3f9a0b27c4e1","cpOrderId":"%s",
                 "customerId":"457dc4b2-c157-57ca-8516-15ec868bbb99","reason":null}""".formatted(order)));
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    @Test
    void aLostAnswerToACancellationIsAskedForAgain() {
        UUID message = sendCancel("Change of plans");
        await().atMost(Duration.ofSeconds(3)).until(() -> pp.received.size() == 1);
        pp.answer = request -> failed("CANCELLATION_CLOSED");
        verify(replies, timeout(10_000)).cancelRefused(order, "CANCELLATION_CLOSED");
        assertThat(pp.received).hasSize(2);
        assertThat(pp.received.get(1).value()).isEqualTo(pp.received.get(0).value());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    /** Otherwise the old "no" would close the customer's second request. */
    @Test
    void aRepeatedAnswerToAnOldCancellationIsNotUsedAgain() {
        UUID first = sendCancel(null);
        pp.reply(first.toString(), "booking.cancel", failed("CANCELLATION_CLOSED"));
        verify(replies, timeout(5_000)).cancelRefused(order, "CANCELLATION_CLOSED");
        UUID second = sendCancel(null);

        pp.reply(first.toString(), "booking.cancel", failed("CANCELLATION_CLOSED"));
        pp.reply(second.toString(), "booking.cancel", failed("NOT_FOUND"));

        verify(replies, timeout(5_000)).cancelRefused(order, "NOT_FOUND"); // everything before it was read
        verify(replies).cancelRefused(order, "CANCELLATION_CLOSED");
    }

    /** Not readable, not possible, or a code we don't know. We stop asking, but a better answer still counts. */
    @ParameterizedTest
    @ValueSource(strings = {"null", "{\"bookingRef\":\"b\",\"cancelledAt\":\"yesterday\"}",
            "{\"bookingRef\":\"b\",\"version\":0}", "a new code"})
    void aCancelAnswerWeCannotUseIsUnclearAndTheNextOneStillCounts(String data) {
        pp.answer = request -> "a new code".equals(data) ? failed("A_NEW_CODE") : ok(data);
        UUID message = sendCancel(null);
        verify(replies, timeout(5_000)).cancelUnclear(eq(order), anyString());
        verify(replies, never()).unclear(any(), anyString());
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(message)));

        pp.reply(message.toString(), "booking.cancel", failed("CANCELLATION_CLOSED"));
        verify(replies, timeout(5_000)).cancelRefused(order, "CANCELLATION_CLOSED");
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    /** Jackson turns 3.9 and "3" into 3, and without {@code ok} we can't know if PP cancelled it. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "version":3      | "version":3.9
            "version":3      | "version":"3"
            "amount":12600   | "amount":12600.9
            "amount":12600   | "amount":"12600"
            "po_01HQf3AB"    | "po_\\u0000"
            "ok":true,       | ''
            """)
    void aCancelAnswerOutsideTheContractIsUnclearAndTheNextOneStillCounts(String good, String bad) {
        String fine = cancelled();
        pp.answer = request -> fine.replace(good, bad);
        UUID message = sendCancel(null);
        verify(replies, timeout(5_000)).cancelUnclear(eq(order), anyString());
        verify(replies, never()).cancelled(any(), any());
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(message)));

        pp.reply(message.toString(), "booking.cancel", fine); // Team 11 repaired it
        verify(replies, timeout(5_000)).cancelled(eq(order), any());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    /** 7d always has the money in it. If the half answer closed the request, the complete one would never be read. */
    @ParameterizedTest
    @ValueSource(strings = {"left out", "null"})
    void aCancelAnswerWithoutTheMoneyIsUnclearAndTheCompleteOneStillCounts(String returnPayout) {
        String complete = cancelled();
        String start = complete.substring(0, complete.indexOf("\"version\":3")) + "\"version\":3";
        pp.answer = request -> start + ("null".equals(returnPayout) ? ",\"returnPayout\":null" : "") + "},\"error\":null";
        UUID message = sendCancel(null);
        verify(replies, timeout(5_000)).cancelUnclear(eq(order), anyString());
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(message)));
        verify(replies, never()).cancelled(any(), any());

        pp.reply(message.toString(), "booking.cancel", complete); // Team 11 repaired it
        verify(replies, timeout(5_000)).cancelled(eq(order), argThat(answer -> answer.returnPayout()
                .equals(new ReturnPayout("po_01HQf3AB", "FAILED", new Money(12_600, "USD"),
                        "payout_failed: recipient_account_invalid"))));
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));

        pp.reply(message.toString(), "booking.cancel", complete); // a repeat cancels nothing twice
        pp.reply(UUID.randomUUID().toString(), "booking.cancel", complete);
        UUID next = sendCancel(null);
        pp.reply(next.toString(), "booking.cancel", failed("NOT_FOUND"));
        verify(replies, timeout(5_000)).cancelRefused(order, "NOT_FOUND"); // everything before it was read
        verify(replies).cancelled(any(), any());
    }

    /** The same for a field inside it: a payout that failed without its reason would never get one (Minh, #152 review). */
    @ParameterizedTest
    @ValueSource(strings = {"payoutRef", "failureReason"})
    void aCancelAnswerThatLeavesOutAFieldOfTheMoneyIsUnclearAndTheCompleteOneStillCounts(String field) {
        String complete = cancelled();
        String half = complete.replaceAll("\\s*\n\\s*", "").replaceFirst(",?\"" + field + "\":\"[^\"]*\"", "")
                .replace("{,", "{");
        pp.answer = request -> half;
        UUID message = sendCancel(null);
        verify(replies, timeout(5_000)).cancelUnclear(eq(order), contains("returnPayout." + field));
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(message)));
        verify(replies, never()).cancelled(any(), any());

        pp.reply(message.toString(), "booking.cancel", complete); // Team 11 repaired it, with the same correlationId
        verify(replies, timeout(5_000)).cancelled(eq(order), argThat(answer -> answer.returnPayout()
                .equals(new ReturnPayout("po_01HQf3AB", "FAILED", new Money(12_600, "USD"),
                        "payout_failed: recipient_account_invalid"))));
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status(message)));
    }

    /** The second step of backend/README.md: the customer's request goes out once more, and only while it is open. */
    @Test
    void afterACancelAnswerWeCouldNotUseTheSameMessageCanBeSentOnceMoreByHand() throws Exception {
        answerQuoteAndBooking("q-" + order, "1", "1");
        UUID id = payForABooking();
        await().atMost(Duration.ofSeconds(15))
                .until(() -> "PENDING_APPROVAL".equals(pages.order(LIV, id.toString()).status()));
        String fine = cancelled().replace("17-3f9a0b27c4e1", "17-q-" + order).replace("pay_01HQd90X",
                json.readTree(pp.received.getLast().value()).at("/data/payment/paymentRef").asString());
        pp.answer = request -> fine.replace("\"version\":3", "\"version\":3.9");
        cancels.cancel(LIV, id.toString(), null);
        await().atMost(Duration.ofSeconds(10)).until(() -> "UNKNOWN".equals(cancelStatus(id)));

        pp.answer = request -> fine; // Team 11 repaired it
        assertThat(jdbc.sql(stepOfTheReadme("booking.cancel", id)).update()).isEqualTo(1);

        await().atMost(Duration.ofSeconds(10))
                .until(() -> "CANCELLED".equals(pages.order(LIV, id.toString()).status()));
        assertThat(cancelStatus(id)).isEqualTo("ACCEPTED");
        assertThat(pp.received).as("one quote, one booking, the cancellation twice").hasSize(4);
        assertThat(pp.received.get(3).value()).isEqualTo(pp.received.get(2).value());
        assertThat(jdbc.sql(stepOfTheReadme("booking.cancel", id)).update()).as("it is settled").isZero();
    }

    @Test
    void afterTheLastSendOfACancellationWeStopButALateAnswerStillCounts() {
        UUID message = sendCancel(null);
        await().atMost(Duration.ofSeconds(3)).until(() -> pp.received.size() == 1);
        jdbc.sql("UPDATE kafka_request SET attempt_count = 64, next_retry_at = now()").update();
        verify(replies, timeout(5_000)).cancelUnclear(eq(order), anyString());
        verify(replies, never()).unclear(any(), anyString());
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(message)));

        pp.reply(message.toString(), "booking.cancel", failed("CANCELLATION_CLOSED"));
        verify(replies, timeout(5_000)).cancelRefused(order, "CANCELLATION_CLOSED");
    }

    private UUID sendCancel(String reason) {
        CancelRequest request = new CancelRequest("17-3f9a0b27c4e1", order,
                UUID.fromString("457dc4b2-c157-57ca-8516-15ec868bbb99"), reason);
        return new TransactionTemplate(transactions).execute(open -> partner.sendCancel(request).orElseThrow());
    }

    private UUID send(BookingRequest booking) {
        return new TransactionTemplate(transactions).execute(payment -> partner.sendBooking(booking).orElseThrow());
    }

    private BookingRequest booking() {
        return new BookingRequest(order, "q1", LIV, Tier.STANDARD, "Lan Tran", "p1", "r1", 1, 2, 0, LocalDate.of(2027, 4, 12),
                LocalDate.of(2027, 4, 14), new PaymentProof("pi_1", new Money(12_600, "USD"), Instant.now()));
    }

    private String status(UUID message) {
        return jdbc.sql("SELECT status FROM kafka_request WHERE request_id = ?").param(message).query(String.class)
                .single();
    }

    private static String accepted(String bookingRef, String orderId, String paymentRef) {
        return ok("""
                {"bookingRef":"%s","cpOrderId":"%s","bookingStatus":"PENDING_APPROVAL","paymentRef":"%s","version":1,
                 "inventory":{"reserved":1}}""".formatted(bookingRef, orderId, paymentRef));
    }

    private static String cancelled() {
        return ok("""
                {"bookingRef":"17-3f9a0b27c4e1","bookingStatus":"CANCELLED","cancelledBy":"CUSTOMER",
                 "cancelledAt":"2027-03-20T02:10:00Z","originalPaymentRef":"pay_01HQd90X","version":3,
                 "returnPayout":{"payoutRef":"po_01HQf3AB","status":"FAILED",
                                 "amount":{"amount":12600,"currency":"USD"},
                                 "failureReason":"payout_failed: recipient_account_invalid"}}""");
    }

    private static String ok(String data) {
        return "\"ok\":true,\"data\":" + data + ",\"error\":null";
    }

    private static String failed(String code) {
        return "\"ok\":false,\"data\":null,\"error\":{\"code\":\"%s\",\"message\":\"no\",\"details\":[]}".formatted(code);
    }
}
