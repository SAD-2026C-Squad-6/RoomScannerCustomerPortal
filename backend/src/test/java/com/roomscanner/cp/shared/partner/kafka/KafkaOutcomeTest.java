package com.roomscanner.cp.shared.partner.kafka;

import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.BookingOutcomes.BookingOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.PayoutOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.kafka.KafkaOutcomeTest.Team11;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Team 11's news over a real broker: read, saved once and answered (#120, contract 7e). */
@Testcontainers
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka", "cp.payment.timers=false",
        "cp.notifications.delivery-timer=false"})
@ActiveProfiles("dev")
@Import({TestcontainersConfiguration.class, Team11.class})
@ExtendWith(OutputCaptureExtension.class)
class KafkaOutcomeTest {

    private static final UUID LIV = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID EXAMPLE = UUID.fromString("89105267-fc78-5eed-98e4-85e09ed719ae");
    private static final String CONFIRMED = """
            {"outcomeId":"%s","bookingRef":"17-3f9a0b27c4e1","cpOrderId":"89105267-fc78-5eed-98e4-85e09ed719ae",
             "version":2,"bookingStatus":"CONFIRMED","cancelledBy":null,"rejectionReason":null,
             "originalPaymentRef":"pay_01HQd90X","occurredAt":"2027-03-05T06:30:00Z"}""";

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
                            PartnerTopics.BOOKING_OUTCOME, PartnerTopics.PAYOUT_STATUS, PartnerTopics.CP_RESPONSES).stream()
                    .map(name -> new NewTopic(name, 1, (short) 1)).toList()).all().get(20, TimeUnit.SECONDS);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Team11 {
        final List<ConsumerRecord<String, String>> answers = new CopyOnWriteArrayList<>();
        @Autowired KafkaTemplate<Object, Object> kafka;

        @KafkaListener(topics = PartnerTopics.CP_RESPONSES, groupId = "pretend-pp")
        void on(ConsumerRecord<String, String> answer) {
            answers.add(answer);
        }

        /** @return the messageId; the correlationId is the same with "c-" before it */
        String tell(String topic, String operation, String data) {
            String messageId = UUID.randomUUID().toString();
            tell(topic, operation, data, messageId);
            return messageId;
        }

        void tell(String topic, String operation, String data, String messageId) {
            raw(topic, """
                    {"schemaVersion":"1.0","messageId":"%s","correlationId":"c-%s","operation":"%s","source":"sea:pp",
                     "target":"sea:cp","sentAt":"2027-01-10T09:00:01Z","data":%s}"""
                    .formatted(messageId, messageId, operation, data));
        }

        void raw(String topic, String text) {
            kafka.send(topic, "k", text);
        }
    }

    @Autowired Team11 team11;
    @Autowired JdbcClient jdbc;
    @Autowired ObjectMapper json;
    @Autowired BookingReadInternalApi pages;
    @MockitoSpyBean BookingOutcomes outcomesInTheApp;

    /** The spy itself, without the check for an open transaction that Spring puts around it. */
    private BookingOutcomes outcomes;
    private final String outcomeId = "out_" + UUID.randomUUID();

    @BeforeEach
    void clean() {
        outcomes = AopTestUtils.getUltimateTargetObject(outcomesInTheApp);
        reset(outcomes);
        jdbc.sql("DELETE FROM inbox_message").update();
        team11.answers.clear();
    }

    /** The whole way: B6 of the seed waits for its receptionist, who confirms it. */
    @Test
    void aConfirmationReachesTheCustomerAndIsRecordedOnce() {
        String b6 = "40000000-0000-4000-8000-000000000006";
        assertThat(pages.order(LIV, b6).status()).isEqualTo("PENDING_APPROVAL");
        String paidWith = jdbc.sql("SELECT original_payment_ref FROM booking_mirror WHERE order_id = ?::uuid").param(b6)
                .query(String.class).single();
        String news = """
                {"outcomeId":"%s","bookingRef":"bkg_seed_b06","cpOrderId":"%s","version":2,"bookingStatus":"CONFIRMED",
                 "cancelledBy":null,"rejectionReason":null,"originalPaymentRef":"%s","occurredAt":"%s"}"""
                .formatted(outcomeId, b6, paidWith, Instant.now());

        // On the wrong topic first, and with one id for both the message and the news (Minh's #152 recheck).
        team11.tell(PartnerTopics.PAYOUT_STATUS, "booking.outcome.record", news, outcomeId);
        assertRefused(outcomeId, "INVALID_REQUEST", "operation");
        assertThat(pages.order(LIV, b6).status()).isEqualTo("PENDING_APPROVAL");

        String first = booking(news);
        ConsumerRecord<String, String> answer = answerTo(first);
        assertThat(pages.order(LIV, b6).status()).isEqualTo("CONFIRMED");
        assertThat(answer.key()).as("the key of our answers on cp.responses (7e)").isEqualTo("c-" + first);
        JsonNode envelope = json.readTree(answer.value());
        assertThat(envelope.path("operation").asString()).isEqualTo("booking.outcome.record");
        assertThat(envelope.path("messageId").asString()).isNotEqualTo(first);
        assertThat(envelope.path("ok").asBoolean()).isTrue();
        assertThat(envelope.path("data")).isEqualTo(json.readTree("{\"recorded\":true,\"duplicate\":false}"));
        assertThat(envelope.path("error").isNull()).isTrue();

        // Once more with the same envelope, and once with a new one and the fields in another order.
        team11.answers.clear();
        team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.outcome.record", news, first);
        assertThat(dataOf(first)).isEqualTo("{\"recorded\":true,\"duplicate\":true}");
        String shuffled = "{\"version\":2," + news.strip().substring(1).replace("\"version\":2,", "");
        assertThat(dataOf(booking(shuffled))).isEqualTo("{\"recorded\":true,\"duplicate\":true}");

        assertThat(jdbc.sql("SELECT channel FROM notification WHERE order_id = ?::uuid AND dedupe_key LIKE '%:2'")
                .param(b6).query(String.class).list()).as("once each").containsExactlyInAnyOrder("IN_APP", "EMAIL");
        verify(outcomes).booking(any());
        assertThat(savedOutcome()).isEqualTo("PROCESSED v2");
        assertThat(savedAside(outcomeId)).as("still there for a person to look at").isEqualTo("QUARANTINED v2");
    }

    /** B3 of the seed is paid but has no answer yet. Its payout is faster than the booking it belongs to. */
    @Test
    void aPayoutThatIsTooEarlyIsRecordedAndCountsOnceItsBookingIsKnown() {
        String b3 = "40000000-0000-4000-8000-000000000003";
        String paidWith = jdbc.sql("SELECT gateway_payment_ref FROM payment_attempt WHERE order_id = ?::uuid "
                + "AND status = 'SUCCEEDED'").param(b3).query(String.class).single();
        String money = """
                {"outcomeId":"%s","bookingRef":"17-b3","cpOrderId":"%s","version":3,"originalPaymentRef":"%s",
                 "returnPayout":{"payoutRef":"tr_b3","status":"SUCCEEDED","amount":{"amount":12600,"currency":"USD"},
                                 "failureReason":null},"occurredAt":"2027-03-21T09:00:00Z","new":"field"}"""
                .formatted(outcomeId, b3.toUpperCase(), paidWith);

        assertThat(dataOf(payout(money))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(dataOf(payout(money))).isEqualTo("{\"recorded\":true,\"duplicate\":true}");
        assertThat(savedOutcome()).isEqualTo("RECEIVED v3");
        assertThat(pages.order(LIV, b3).returnPayoutStatus()).isNull();

        String cancelled = booking("""
                {"outcomeId":"%s-2","bookingRef":"17-b3","cpOrderId":"%s","version":2,"bookingStatus":"CANCELLED",
                 "cancelledBy":"RECEPTIONIST","rejectionReason":null,"originalPaymentRef":"%s",
                 "occurredAt":"2027-03-21T08:00:00Z"}""".formatted(outcomeId, b3, paidWith));

        assertThat(dataOf(cancelled)).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(savedOutcome()).isEqualTo("PROCESSED v3");
        assertThat(pages.order(LIV, b3).status()).isEqualTo("CANCELLED");
        assertThat(pages.order(LIV, b3).returnPayoutStatus()).hasToString("SUCCEEDED");
        assertThat(jdbc.sql("SELECT booking_ref FROM return_payout WHERE payout_ref = 'tr_b3'").query(String.class)
                .single()).isEqualTo("17-b3");
    }

    @Test
    void theContractsExamplesAreReadFieldByField() {
        doReturn(true).when(outcomes).booking(any());
        doReturn(true).when(outcomes).payout(any());

        booking(CONFIRMED.formatted("out_01HQe001"));
        verify(outcomes, timeout(5_000)).booking(new BookingOutcome("out_01HQe001", "17-3f9a0b27c4e1", EXAMPLE, 2,
                "CONFIRMED", null, null, "pay_01HQd90X", Instant.parse("2027-03-05T06:30:00Z")));

        booking("""
                {"outcomeId":"out_01HQd9R1","bookingRef":null,"cpOrderId":"87c52a68-3bbc-50a3-b472-cfaa296d47d3",
                 "version":1,"bookingStatus":"REJECTED","cancelledBy":null,
                 "rejectionReason":"INSUFFICIENT_AVAILABILITY","originalPaymentRef":"pay_01HQd92Z",
                 "occurredAt":"2027-03-05T04:00:03Z"}""");
        verify(outcomes, timeout(5_000)).booking(new BookingOutcome("out_01HQd9R1", null,
                UUID.fromString("87c52a68-3bbc-50a3-b472-cfaa296d47d3"), 1, "REJECTED", null,
                "INSUFFICIENT_AVAILABILITY", "pay_01HQd92Z", Instant.parse("2027-03-05T04:00:03Z")));

        String payout = payout("""
                {"outcomeId":"out_01HQf9ZZ","bookingRef":"17-3f9a0b27c4e1",
                 "cpOrderId":"89105267-fc78-5eed-98e4-85e09ed719ae","version":5,"originalPaymentRef":"pay_01HQd90X",
                 "returnPayout":{"payoutRef":"po_01HQf3AB","status":"SUCCEEDED",
                                 "amount":{"amount":12600,"currency":"USD"},"failureReason":null},
                 "occurredAt":"2027-03-21T09:00:00Z"}""");
        verify(outcomes, timeout(5_000)).payout(new PayoutOutcome("out_01HQf9ZZ", "17-3f9a0b27c4e1", EXAMPLE, 5,
                "pay_01HQd90X", new ReturnPayout("po_01HQf3AB", "SUCCEEDED", new Money(12_600, "USD"), null),
                Instant.parse("2027-03-21T09:00:00Z")));
        assertThat(json.readTree(answerTo(payout).value()).path("operation").asString())
                .isEqualTo("payout.status.record");
        assertThat(dataOf(payout)).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
    }

    /** The same table also has rows under names of our own. Team 11 chooses its ids freely, so one may look like that. */
    @ParameterizedTest
    @ValueSource(strings = {"set-aside:", "rating:"})
    void anIdThatLooksLikeOneOfOurOwnNamesStillCounts(String ourPrefix) {
        doReturn(true).when(outcomes).booking(any());
        String messageId = "msg_" + UUID.randomUUID();
        jdbc.sql("INSERT INTO inbox_message (source_system, source_event_id, payload_hash, payload, status, "
                + "processed_at) VALUES ('PP', ?, 'other', '{}', 'PROCESSED', now())").param("rating:" + messageId).update();
        String news = CONFIRMED.formatted(ourPrefix + messageId);
        team11.tell(PartnerTopics.PAYOUT_STATUS, "booking.outcome.record", news, messageId);
        assertRefused(messageId, "INVALID_REQUEST", "operation");

        assertThat(dataOf(booking(news))).as("the correct one").isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(dataOf(booking(news))).isEqualTo("{\"recorded\":true,\"duplicate\":true}");

        verify(outcomes).booking(any());
        assertThat(savedAside(messageId)).isEqualTo("QUARANTINED v2");
    }

    @Test
    void theSameIdWithOtherDataIsSetAsideAndTheFirstOneStays(CapturedOutput log) {
        doReturn(true).when(outcomes).booking(any());
        answerTo(booking(CONFIRMED.formatted(outcomeId)));

        String other = booking(CONFIRMED.formatted(outcomeId).replace("\"version\":2", "\"version\":3"));

        assertRefused(other, "INVALID_REQUEST", "outcomeId");
        verify(outcomes).booking(any());
        assertThat(savedOutcome()).isEqualTo("PROCESSED v2");
        assertThat(savedAside(other)).isEqualTo("QUARANTINED v3");
        assertThat(log.getOut().lines()).anyMatch(line -> line.contains(" ERROR ") && line.contains(other));
    }

    @Test
    void anOrderWeDoNotHaveIsNotSaved() {
        String message = booking(CONFIRMED.formatted(outcomeId)); // the contract's order is not in our seed
        assertRefused(message, "NOT_FOUND", null);
        assertThat(jdbc.sql("SELECT count(*) FROM inbox_message").query(Integer.class).single()).isZero();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "outcomeId":"%s"                                   | "outcomeId":" "             | outcomeId
            "outcomeId":"%s"                                   | "outcomeId":7               | outcomeId
            "cpOrderId":"89105267-fc78-5eed-98e4-85e09ed719ae" | "cpOrderId":"1-2-3-4-5"     | cpOrderId
            "cpOrderId":"89105267-fc78-5eed-98e4-85e09ed719ae" | "cpOrderId":null            | cpOrderId
            "version":2                                        | "version":"2"               | version
            "version":2                                        | "version":2.5               | version
            "version":2,                                       | ''                          | version
            "bookingRef":"17-3f9a0b27c4e1"                     | "bookingRef":17             | bookingRef
            "occurredAt":"2027-03-05T06:30:00Z"                | "occurredAt":"5 March 2027" | occurredAt
            """)
    void aWrongFieldIsNamedAndTheMessageIsSetAside(String good, String bad, String field) {
        String message = booking(CONFIRMED.replace(good, bad).formatted(outcomeId));
        assertRefused(message, "INVALID_REQUEST", field);
        assertThat(savedAside(message)).startsWith("QUARANTINED");
        verify(outcomes, never()).booking(any());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "gone"                                                            | returnPayout
            {%s,"status":"PENDING","amount":126}                              | returnPayout.amount
            {%s,"status":"PENDING","amount":{"amount":"126","currency":"USD"}} | returnPayout.amount
            {%s,"status":"PENDING","amount":{"amount":12600}}                 | returnPayout.amount
            {%s,"status":7,"amount":{"amount":12600,"currency":"USD"}}        | returnPayout.status
            """)
    void aWrongPayoutFieldIsNamedToo(String returnPayout, String field) {
        String message = payout("""
                {"outcomeId":"%s","bookingRef":null,"cpOrderId":"%s","version":5,"originalPaymentRef":"p",
                 "returnPayout":%s,"occurredAt":"2027-03-21T09:00:00Z"}""".formatted(outcomeId, EXAMPLE,
                returnPayout.replace("%s", "\"payoutRef\":null,\"failureReason\":null")));
        assertRefused(message, "INVALID_REQUEST", field);
        verify(outcomes, never()).payout(any());
    }

    /** Every field of 7e must be there. One that has nothing to say is null, never left out. */
    @ParameterizedTest
    @ValueSource(strings = {"outcomeId", "bookingRef", "cpOrderId", "version", "bookingStatus", "cancelledBy",
            "rejectionReason", "originalPaymentRef", "occurredAt"})
    void aFieldThatIsLeftOutIsNamed(String field) {
        ObjectNode news = (ObjectNode) json.readTree(CONFIRMED.formatted(outcomeId));
        news.remove(field);
        assertRefused(booking(news.toString()), "INVALID_REQUEST", field);
        verify(outcomes, never()).booking(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"outcomeId", "bookingRef", "cpOrderId", "version", "originalPaymentRef", "returnPayout",
            "occurredAt", "returnPayout.payoutRef", "returnPayout.status", "returnPayout.amount",
            "returnPayout.failureReason"})
    void aPayoutFieldThatIsLeftOutIsNamedToo(String field) {
        ObjectNode news = (ObjectNode) json.readTree("""
                {"outcomeId":"%s","bookingRef":null,"cpOrderId":"%s","version":5,"originalPaymentRef":"p",
                 "returnPayout":{"payoutRef":null,"status":"PENDING","amount":{"amount":12600,"currency":"USD"},
                                 "failureReason":null},"occurredAt":"2027-03-21T09:00:00Z"}"""
                .formatted(outcomeId, EXAMPLE));
        String name = field.substring(field.indexOf('.') + 1);
        (field.contains(".") ? (ObjectNode) news.path("returnPayout") : news).remove(name);
        assertRefused(payout(news.toString()), "INVALID_REQUEST", field);
        verify(outcomes, never()).payout(any());
    }

    /** Each kind of news has its own topic. On the wrong one it changes nothing, also when all of it is right (7e). */
    @ParameterizedTest
    @CsvSource({"payout.status, booking.outcome.record, booking.outcome",
            "booking.outcome, payout.status.record, payout.status"})
    void newsOnTheTopicOfTheOtherKindIsSetAside(String wrongTopic, String operation, String rightTopic) {
        doReturn(true).when(outcomes).booking(any());
        doReturn(true).when(outcomes).payout(any());
        String news = operation.startsWith("booking") ? CONFIRMED.formatted(outcomeId) : """
                {"outcomeId":"%s","bookingRef":"17-3f9a0b27c4e1","cpOrderId":"%s","version":5,
                 "originalPaymentRef":"pay_01HQd90X","returnPayout":{"payoutRef":"tr_1","status":"SUCCEEDED",
                 "amount":{"amount":12600,"currency":"USD"},"failureReason":null},
                 "occurredAt":"2027-03-21T09:00:00Z"}""".formatted(outcomeId, EXAMPLE);

        String message = team11.tell(wrongTopic, operation, news);

        assertRefused(message, "INVALID_REQUEST", "operation");
        assertThat(savedAside(message)).startsWith("QUARANTINED");
        verify(outcomes, never()).booking(any());
        verify(outcomes, never()).payout(any());

        // The id isn't used up: the same news counts on its own topic.
        assertThat(dataOf(team11.tell(rightTopic, operation, news))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
    }

    /** News is a request, so it has no ok. An answer must not use up the id of the real news (Minh, 30 Dec). */
    @ParameterizedTest
    @CsvSource({"booking.outcome, booking.outcome.record", "payout.status, payout.status.record"})
    void anAnswerIsNoNewsAndDoesNotTakeItsId(String topic, String operation) {
        doReturn(true).when(outcomes).booking(any());
        doReturn(true).when(outcomes).payout(any());
        String news = topic.startsWith("booking") ? CONFIRMED.formatted(outcomeId) : """
                {"outcomeId":"%s","bookingRef":null,"cpOrderId":"%s","version":2,"originalPaymentRef":"p",
                 "returnPayout":{"payoutRef":null,"status":"PENDING","amount":{"amount":12600,"currency":"USD"},
                                 "failureReason":null},"occurredAt":"2027-03-21T09:00:00Z"}""".formatted(outcomeId, EXAMPLE);
        String answer = """
                {"schemaVersion":"1.0","messageId":"%s","correlationId":"c","operation":"%s","source":"sea:pp",
                 "target":"sea:cp","sentAt":"2027-01-10T09:00:01Z","ok":%s,"data":%s,"error":%s}""";

        team11.raw(topic, answer.formatted("yes", operation, true, news.replace("\"version\":2", "\"version\":3"), null));
        team11.raw(topic, answer.formatted("no", operation, false, null,
                "{\"code\":\"NOT_FOUND\",\"message\":\"\",\"details\":[]}"));
        team11.raw(topic, answer.formatted("twice", operation, true,
                news.replace("\"version\":2", "\"version\":2,\"version\":2"), null));

        assertThat(dataOf(team11.tell(topic, operation, news))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(team11.answers).as("nobody waits for an answer to an answer").hasSize(1);
        assertThat(jdbc.sql("SELECT source_event_id FROM inbox_message").query(String.class).list())
                .containsExactly("outcome:" + outcomeId);
    }

    /** What the booking module finds wrong is answered the same way, and a corrected message may use the same id. */
    @Test
    void newsThatDoesNotFitTheOrderIsSetAsideAndCanBeCorrected() {
        String b8 = "40000000-0000-4000-8000-000000000008";
        String wrong = """
                {"outcomeId":"%s","bookingRef":"bkg_seed_b07","cpOrderId":"%s","version":3,"bookingStatus":"CONFIRMED",
                 "cancelledBy":null,"rejectionReason":null,"originalPaymentRef":"%s","occurredAt":"2027-03-05T06:30:00Z"}"""
                .formatted(outcomeId, b8, jdbc.sql("SELECT original_payment_ref FROM booking_mirror "
                        + "WHERE order_id = ?::uuid").param(b8).query(String.class).single());

        String message = booking(wrong);
        assertRefused(message, "INVALID_REQUEST", "bookingRef");
        assertThat(jdbc.sql("SELECT last_error FROM inbox_message").query(String.class).single())
                .startsWith("bookingRef ");
        // Team 11 sends it again, because our answer got lost: the same answer, still one row.
        team11.answers.clear();
        team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.outcome.record", wrong, message);
        assertRefused(message, "INVALID_REQUEST", "bookingRef");
        assertThat(jdbc.sql("SELECT count(*) FROM inbox_message").query(Integer.class).single()).isEqualTo(1);

        assertThat(dataOf(booking(wrong.replace("bkg_seed_b07", "bkg_seed_b08"))))
                .isEqualTo("{\"recorded\":true,\"duplicate\":false}");
    }

    /** PostgreSQL can't keep a zero character, not in a text and not in JSON (28 Dec, Minh's review). */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "payoutRef":"tr_1"         | "payoutRef":"tr_\\u0000"           | returnPayout.payoutRef
            "failureReason":null       | "failureReason":"\\u0000"          | returnPayout.failureReason
            "outcomeId":"%s"           | "outcomeId":"%s\\u0000"            | outcomeId
            "bookingRef":"17-b3"       | "bookingRef":"\\u000017-b3"        | bookingRef
            "version":3                | "version":3,"new":[{"a":"\\u0000"}] | new.a
            "version":3                | "version":3,"n\\u0000w":1          | n\\u0000w
            """)
    void newsWithAZeroCharacterIsSetAsideAndCanBeCorrected(String good, String bad, String field) {
        doReturn(true).when(outcomes).payout(any());
        String correct = """
                {"outcomeId":"%s","bookingRef":"17-b3","cpOrderId":"40000000-0000-4000-8000-000000000003","version":3,
                 "originalPaymentRef":"pi_b3","returnPayout":{"payoutRef":"tr_1","status":"SUCCEEDED",
                 "amount":{"amount":12600,"currency":"USD"},"failureReason":null},
                 "occurredAt":"2027-03-21T09:00:00Z"}""";
        assertThat(correct).contains(good);
        String wrong = correct.replace(good, bad).formatted(outcomeId);

        String message = payout(wrong);
        assertRefused(message, "INVALID_REQUEST", field);
        verify(outcomes, never()).payout(any());
        // Team 11 sends it again, because our answer got lost: the same answer, still one row.
        team11.answers.clear();
        team11.tell(PartnerTopics.PAYOUT_STATUS, "payout.status.record", wrong, message);
        assertRefused(message, "INVALID_REQUEST", field);
        Map<String, Object> aside = jdbc.sql("SELECT source_event_id, status, last_error, payload ->> 'text' AS text "
                + "FROM inbox_message").query().singleRow();
        assertThat(aside).containsEntry("source_event_id", "set-aside:" + message).containsEntry("status", "QUARANTINED")
                .containsEntry("last_error", field + " has a zero character");
        assertThat(json.readTree((String) aside.get("text"))).as("a person sees all of it").isEqualTo(json.readTree(wrong));

        assertThat(dataOf(payout(correct.formatted(outcomeId)))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(savedOutcome()).isEqualTo("PROCESSED v3");
    }

    /** JSON allows a field twice. We can't know which value counts, but Team 11 can (29 Dec, Minh's review of #154). */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "version":2                 | "version":1,"version":2                                 | version
            "version":2                 | "version":2,"version":2                                 | version
            "outcomeId":"%s"            | "outcomeId":"other","outcomeId":"%s"                    | outcomeId
            "bookingStatus":"CONFIRMED" | "bookingStatus":"REJECTED","bookingStatus":"CONFIRMED"  | bookingStatus
            "version":2                 | "version":2,"new":[{"a":1},{"a":1,"a":"\\u0000"}]        | new.a
            "version":2                 | "version":2,"n\\u0000":1,"n\\u0000":1                   | n?
            """)
    void newsWithAFieldTwiceIsSetAsideAndCanBeCorrected(String good, String bad, String field) {
        doReturn(true).when(outcomes).booking(any());
        assertThat(CONFIRMED).contains(good);
        String wrong = CONFIRMED.replace(good, bad).formatted(outcomeId);

        String message = booking(wrong);
        assertRefused(message, "INVALID_REQUEST", field);
        // Team 11 sends it again, because our answer got lost: the same answer, still one row.
        team11.answers.clear();
        team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.outcome.record", wrong, message);
        assertRefused(message, "INVALID_REQUEST", field);
        verify(outcomes, never()).booking(any());
        Map<String, Object> aside = jdbc.sql("SELECT source_event_id, status, last_error, payload ->> 'text' AS text "
                + "FROM inbox_message").query().singleRow();
        assertThat(aside).containsEntry("source_event_id", "set-aside:" + message).containsEntry("status", "QUARANTINED")
                .containsEntry("last_error", field + " is there twice");
        assertThat((String) aside.get("text")).as("a person sees both values").contains(wrong);

        String correct = CONFIRMED.formatted(outcomeId);
        assertThat(dataOf(booking(correct))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(dataOf(booking(correct))).isEqualTo("{\"recorded\":true,\"duplicate\":true}");
        verify(outcomes).booking(any());
        assertThat(savedOutcome()).isEqualTo("PROCESSED v2");
    }

    @Test
    void aPayoutWithAFieldTwiceIsSetAsideToo() {
        String message = payout("""
                {"outcomeId":"%s","bookingRef":"17-b3","cpOrderId":"40000000-0000-4000-8000-000000000003","version":3,
                 "originalPaymentRef":"pi_b3","returnPayout":{"payoutRef":"tr_1","status":"FAILED","status":"SUCCEEDED",
                 "amount":{"amount":12600,"currency":"USD"},"failureReason":null},
                 "occurredAt":"2027-03-21T09:00:00Z"}""".formatted(outcomeId));
        assertRefused(message, "INVALID_REQUEST", "returnPayout.status");
        assertThat(savedAside(message)).startsWith("QUARANTINED");
        verify(outcomes, never()).payout(any());
    }

    /** With two correlationIds nobody knows which message we would answer, whatever else is wrong with it. */
    @Test
    void anEnvelopeFieldThatIsThereTwiceGetsNoAnswer() {
        doReturn(true).when(outcomes).booking(any());
        String twice = """
                {"schemaVersion":"1.0","messageId":"m-%s","correlationId":"a","operation":"booking.outcome.record",
                 "source":"sea:pp","target":"sea:cp","sentAt":"2027-01-10T09:00:01Z","data":%s,"correlationId":"b"}""";
        String news = CONFIRMED.formatted(outcomeId);
        team11.raw(PartnerTopics.BOOKING_OUTCOME, twice.formatted(1, news));
        team11.raw(PartnerTopics.BOOKING_OUTCOME, twice.formatted(2, news.replace("\"version\":2", "\"version\":1,\"version\":2")));

        assertThat(dataOf(booking(news))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertThat(team11.answers).hasSize(1);
        assertThat(jdbc.sql("SELECT count(*) FROM inbox_message").query(Integer.class).single()).isEqualTo(1);
    }

    /** Our key is made of it, and PostgreSQL's keys have a limit. Random, because PostgreSQL shortens repeated text. */
    @Test
    void anOutcomeIdMayHave512Characters() {
        doReturn(true).when(outcomes).booking(any());
        String longest = Stream.generate(() -> UUID.randomUUID().toString()).limit(200).collect(joining());

        String message = booking(CONFIRMED.formatted(longest));
        assertRefused(message, "INVALID_REQUEST", "outcomeId");
        assertThat(savedAside(message)).isEqualTo("QUARANTINED v2");

        assertThat(dataOf(booking(CONFIRMED.formatted(longest.substring(0, 512)))))
                .isEqualTo("{\"recorded\":true,\"duplicate\":false}");
    }

    /** The longest key we can get: 512 characters of 4 bytes each. */
    @Test
    void anOutcomeIdOf512RareCharactersIsSaved() {
        doReturn(true).when(outcomes).booking(any());
        String rare = new Random().ints(512, 0x20000, 0x2A6DF).mapToObj(Character::toString).collect(joining());

        assertThat(dataOf(booking(CONFIRMED.formatted(rare)))).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertRefused(booking(CONFIRMED.formatted("x" + rare)), "INVALID_REQUEST", "outcomeId");
    }

    /** Set aside for another reason, and still it has to be saved. */
    @Test
    void newsOnTheWrongTopicWithAZeroCharacterIsAnsweredToo() {
        String message = team11.tell(PartnerTopics.PAYOUT_STATUS, "booking.outcome.record",
                CONFIRMED.formatted(outcomeId).replace("17-3f9a0b27c4e1", "17-\\u0000"));
        assertRefused(message, "INVALID_REQUEST", "operation");
        assertThat(savedAside(message)).startsWith("QUARANTINED");
    }

    /** Review Focus 2: nothing is saved and nothing answered, so Team 11 sends it again and then it counts. */
    @Test
    void whenTheDatabaseFailsTheNextDeliveryIsApplied() {
        doThrow(new IllegalStateException("database down")).when(outcomes).booking(any());
        String message = booking(CONFIRMED.formatted(outcomeId));
        verify(outcomes, timeout(10_000).times(10)).booking(any()); // Kafka tries ten times, then goes on
        assertThat(jdbc.sql("SELECT count(*) FROM inbox_message").query(Integer.class).single()).isZero();
        assertThat(team11.answers).isEmpty();

        doReturn(true).when(outcomes).booking(any());
        team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.outcome.record", CONFIRMED.formatted(outcomeId), message);
        assertThat(dataOf(message)).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
    }

    @Test
    void aBrokenMessageDoesNotStopTheNextOne() {
        doReturn(true).when(outcomes).booking(any());
        team11.raw(PartnerTopics.BOOKING_OUTCOME, "not json");
        team11.raw(PartnerTopics.BOOKING_OUTCOME, "{\"schemaVersion\":\"1.0\"}");
        team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.outcome.record", CONFIRMED.formatted("a"), "m\\u0000");
        String unknown = team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.surprise", "{}");
        String noData = booking("null");
        String good = booking(CONFIRMED.formatted(outcomeId));

        assertThat(dataOf(good)).isEqualTo("{\"recorded\":true,\"duplicate\":false}");
        assertRefused(unknown, "INVALID_REQUEST", "operation");
        assertRefused(noData, "INVALID_REQUEST", "outcomeId");
        assertThat(team11.answers).hasSize(3);
    }

    private String booking(String data) {
        return team11.tell(PartnerTopics.BOOKING_OUTCOME, "booking.outcome.record", data);
    }

    private String payout(String data) {
        return team11.tell(PartnerTopics.PAYOUT_STATUS, "payout.status.record", data);
    }

    private ConsumerRecord<String, String> answerTo(String messageId) {
        return await().atMost(Duration.ofSeconds(5)).until(() -> team11.answers.stream()
                .filter(a -> json.readTree(a.value()).path("correlationId").asString().equals("c-" + messageId))
                .findFirst().orElse(null), found -> found != null);
    }

    private String dataOf(String messageId) {
        return json.readTree(answerTo(messageId).value()).path("data").toString();
    }

    private void assertRefused(String messageId, String code, String field) {
        ConsumerRecord<String, String> sent = answerTo(messageId);
        assertThat(sent.key()).isEqualTo("c-" + messageId);
        JsonNode answer = json.readTree(sent.value());
        assertThat(answer.path("ok").asBoolean()).isFalse();
        assertThat(answer.path("data").isNull()).isTrue();
        assertThat(answer.path("error").path("code").asString()).isEqualTo(code);
        assertThat(answer.path("error").path("details").path(0).path("field").asString(null)).isEqualTo(field);
    }

    private String savedOutcome() {
        return saved("outcome:" + outcomeId);
    }

    private String savedAside(String messageId) {
        return saved("set-aside:" + messageId);
    }

    private String saved(String id) {
        return jdbc.sql("SELECT concat(status, ' v', payload ->> 'version') FROM inbox_message "
                + "WHERE source_system = 'PP' AND source_event_id = ?").param(id).query(String.class).single();
    }
}
