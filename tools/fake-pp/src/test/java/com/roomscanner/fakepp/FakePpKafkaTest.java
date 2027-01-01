package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import tools.jackson.databind.JsonNode;

/**
 * The whole fake on a real broker: CP's request on pp.requests, PP's reply on pp.responses; and the messages PP starts
 * itself (#119): outcomes with CP's acknowledgement on cp.responses, event notifications, rating requests.
 */
@SpringBootTest
@Testcontainers
class FakePpKafkaTest {

    @Container
    static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false")   // as on the local broker and Team 11's
            .withStartupAttempts(2);

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", BROKER::getBootstrapServers);
        registry.add("fake-pp.seed-date", () -> "2027-01-10");
        registry.add("fake-pp.receptionist-delay", () -> "1s");
        registry.add("fake-pp.payout-delay", () -> "1s");
    }

    @BeforeAll
    static void topics() throws Exception {
        try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(RequestListener.REQUESTS, RequestListener.RESPONSES, Outcomes.BOOKING_TOPIC,
                    Outcomes.PAYOUT_TOPIC, Outbox.CP_REQUESTS, ResponseListener.TOPIC, EventSuggestions.TOPIC).stream()
                    .map(name -> new NewTopic(name, 1, (short) 1)).toList()).all().get(20, TimeUnit.SECONDS);
        }
    }

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    Modes modes;

    @Autowired
    Bookings bookings;

    @Autowired
    Outcomes outcomes;

    @Autowired
    Outbox outbox;

    @Autowired
    RatingAsks ratings;

    private KafkaConsumer<String, String> responses;

    @AfterEach
    void close() {
        modes.setReply(Modes.Reply.NORMAL);
        modes.setReceptionist("confirm");
        if (responses != null) {
            responses.close();
        }
    }

    @Test
    void aRequestIsAnsweredOnPpResponsesKeyedByItsCorrelationIdAndAResentReadIsAnsweredAgain() throws Exception {
        listen();
        String correlationId = UUID.randomUUID().toString();
        String request = RequestsTest.request(UUID.randomUUID().toString(), correlationId, "catalogue.cities.list",
                "{}");

        kafka.send(RequestListener.REQUESTS, correlationId, request).get(10, TimeUnit.SECONDS);
        ConsumerRecord<String, String> reply = next(Duration.ofSeconds(30));
        kafka.send(RequestListener.REQUESTS, correlationId, request).get(10, TimeUnit.SECONDS);
        ConsumerRecord<String, String> again = next(Duration.ofSeconds(30));

        assertThat(reply.key()).isEqualTo(correlationId);
        JsonNode body = TestData.JSON.readTree(reply.value());
        assertThat(body.path("correlationId").asString()).isEqualTo(correlationId);
        assertThat(body.path("data").path("cities")).hasSize(20);
        // A read is not saved: the resend gets a new reply (new messageId) with the same data.
        JsonNode second = TestData.JSON.readTree(again.value());
        assertThat(again.key()).isEqualTo(correlationId);
        assertThat(second.path("messageId").asString()).isNotEqualTo(body.path("messageId").asString());
        assertThat(second.path("data")).isEqualTo(body.path("data"));
    }

    @Test
    void dropFirstIgnoresTheFirstCopyAndAnswersTheResend() throws Exception {
        listen();
        modes.setReply(Modes.Reply.DROP_FIRST);
        String correlationId = UUID.randomUUID().toString();
        String request = RequestsTest.request(UUID.randomUUID().toString(), correlationId, "catalogue.cities.list",
                "{}");

        kafka.send(RequestListener.REQUESTS, correlationId, request).get(10, TimeUnit.SECONDS);
        assertThat(poll(Duration.ofSeconds(3))).isEmpty();
        kafka.send(RequestListener.REQUESTS, correlationId, request).get(10, TimeUnit.SECONDS);

        assertThat(next(Duration.ofSeconds(30)).key()).isEqualTo(correlationId);
    }

    @Test
    void aBookingReplyIsKeyedByItsOrderAndB4sLostReplyComesBack() throws Exception {
        listen();
        String orderId = "40000000-0000-4000-8000-000000000004";
        String data = """
                {"cpOrderId":"%s","quoteId":"qte_seed_b04","customerId":"10000000-0000-4000-8000-000000000001",
                 "membershipTier":"STANDARD","guestName":"Liv Parker",
                 "providerId":"a0000000-0000-4000-8000-000000000001",
                 "roomId":"b0000000-0000-4000-8000-000000000001","quantity":1,
                 "adults":2,"children":0,"checkIn":"2027-02-04","checkOut":"2027-02-06",
                 "payment":{"paymentRef":"pi_seed_b04","amount":{"amount":14000,"currency":"USD"},
                            "paidAt":"2027-01-09T00:05:00Z"}}""".formatted(orderId);

        kafka.send(RequestListener.REQUESTS, orderId,
                RequestsTest.request(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "booking.create",
                        data)).get(10, TimeUnit.SECONDS);
        ConsumerRecord<String, String> reply = next(Duration.ofSeconds(30));

        assertThat(reply.key()).isEqualTo(orderId);
        JsonNode body = TestData.JSON.readTree(reply.value()).path("data");
        assertThat(body.path("bookingRef").asString()).isEqualTo("bkg_seed_b04");
        assertThat(body.path("bookingStatus").asString()).isEqualTo("PENDING_APPROVAL");
        assertThat(body.path("inventory").path("reserved").asInt()).isEqualTo(1);
    }

    // ---- #119: what PP sends by itself

    @Test
    void anOutcomeIsSentAgainWithTheSameMessageIdUntilCpAcknowledgesIt() throws Exception {
        listen(Outcomes.BOOKING_TOPIC);
        modes.setReceptionist("manual");
        Bookings.Booking b6 = bookings.find("bkg_seed_b06").orElseThrow();

        outcomes.confirm(b6);
        ConsumerRecord<String, String> first = next(Duration.ofSeconds(30));
        ConsumerRecord<String, String> again = next(Duration.ofSeconds(15));   // no acknowledgement within 5 s

        JsonNode outcome = TestData.JSON.readTree(first.value());
        String outcomeId = outcome.path("data").path("outcomeId").asString();
        assertThat(first.key()).isEqualTo(b6.cpOrderId);
        assertThat(outcome.path("operation").asString()).isEqualTo("booking.outcome.record");
        assertThat(outcome.path("correlationId").asString()).isEqualTo(outcomeId);
        assertThat(outcome.path("data").path("version").asLong()).isEqualTo(2);
        assertThat(outcome.path("data").path("bookingStatus").asString()).isEqualTo("CONFIRMED");
        assertThat(again.value()).isEqualTo(first.value());
        assertThat(outbox.unacknowledged()).anyMatch(row -> outcomeId.equals(row.get("outcomeId")));

        kafka.send(ResponseListener.TOPIC, b6.cpOrderId, cpAnswer(outcomeId, "booking.outcome.record",
                "{\"recorded\":true,\"duplicate\":false}")).get(10, TimeUnit.SECONDS);

        await(() -> "ACKNOWLEDGED".equals(outbox.find(outcomeId).orElseThrow().state));
        assertThat(outbox.unacknowledged()).noneMatch(row -> outcomeId.equals(row.get("outcomeId")));
    }

    @Test
    void anOutcomeCpRefusesIsShownWithItsErrorAndNotSentAgain() throws Exception {
        String outcomeId = "out_fake_refused01";
        outbox.outcome(Outcomes.BOOKING_TOPIC, "no-such-order", Outcomes.BOOKING_OPERATION, outcomeId,
                java.util.Map.of("outcomeId", outcomeId, "cpOrderId", "no-such-order"));
        String refusal = """
                {"schemaVersion":"1.0","messageId":"%s","correlationId":"%s","operation":"booking.outcome.record",
                 "source":"sea:cp","target":"sea:pp","sentAt":"2027-01-10T00:00:00Z","ok":false,"data":null,
                 "error":{"code":"NOT_FOUND","message":"No CP order with this cpOrderId.","details":[]}}"""
                .formatted(UUID.randomUUID(), outcomeId);

        kafka.send(ResponseListener.TOPIC, "no-such-order", refusal).get(10, TimeUnit.SECONDS);

        await(() -> outbox.refused().stream().anyMatch(row -> outcomeId.equals(row.get("outcomeId"))));
        assertThat(outbox.refused().stream().filter(row -> outcomeId.equals(row.get("outcomeId"))).findFirst()
                .orElseThrow().get("error").toString()).contains("NOT_FOUND");
        assertThat(outbox.unacknowledged()).noneMatch(row -> outcomeId.equals(row.get("outcomeId")));
    }

    @Test
    void anEventFavoritedIsAnsweredOnCpEventsKeyedByTheEvent() throws Exception {
        listen(EventSuggestions.TOPIC);
        String correlationId = UUID.randomUUID().toString();

        kafka.send(RequestListener.REQUESTS, "evt_9", RequestsTest.request(UUID.randomUUID().toString(),
                correlationId, "event.favorited", """
                        {"eventId":"evt_9","cityId":"VN-HCM","customerId":"u1","event":{"name":"Test festival",
                         "location":"District 1","startsAt":"2027-01-20T10:00:00Z","endsAt":"2027-01-21T10:00:00Z"}}"""))
                .get(10, TimeUnit.SECONDS);
        ConsumerRecord<String, String> notification = next(Duration.ofSeconds(30));

        assertThat(notification.key()).isEqualTo("evt_9");
        JsonNode body = TestData.JSON.readTree(notification.value());
        assertThat(body.path("operation").asString()).isEqualTo("event.notification");
        assertThat(body.path("correlationId").asString()).isEqualTo(correlationId);
        assertThat(body.path("data").path("providers")).hasSize(2);
    }

    @Test
    void aRatingRequestForFiftyProvidersGoesOnCpRequestsAndItsReplyIsMatched() throws Exception {
        listen(Outbox.CP_REQUESTS);

        String correlationId = ratings.many(List.of(), 50);
        ConsumerRecord<String, String> request = next(Duration.ofSeconds(30));

        JsonNode body = TestData.JSON.readTree(request.value());
        assertThat(body.path("operation").asString()).isEqualTo("rating.stats.get");
        assertThat(body.path("source").asString()).isEqualTo("sea:pp");
        assertThat(body.path("correlationId").asString()).isEqualTo(correlationId);
        assertThat(body.path("data").path("providerIds")).hasSize(50);
        assertThat(body.path("data").path("scope").get(0).asString()).isEqualTo("OVERALL");

        kafka.send(ResponseListener.TOPIC, correlationId, cpAnswer(correlationId, "rating.stats.get",
                "{\"providers\":[]}")).get(10, TimeUnit.SECONDS);

        await(() -> ratings.recent().stream().anyMatch(
                row -> correlationId.equals(row.get("correlationId")) && "OK".equals(row.get("result"))));
    }

    private static String cpAnswer(String correlationId, String operation, String data) {
        return """
                {"schemaVersion":"1.0","messageId":"%s","correlationId":"%s","operation":"%s",
                 "source":"sea:cp","target":"sea:pp","sentAt":"2027-01-10T00:00:00Z","ok":true,"data":%s,
                 "error":null}""".formatted(UUID.randomUUID(), correlationId, operation, data);
    }

    private static void await(java.util.function.BooleanSupplier done) throws InterruptedException {
        long until = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!done.getAsBoolean() && System.nanoTime() < until) {
            Thread.sleep(100);
        }
        assertThat(done.getAsBoolean()).as("done within 30 s").isTrue();
    }

    /** Reads pp.responses from its end, as CP would. */
    private void listen() {
        listen(RequestListener.RESPONSES);
    }

    /** Reads these topics from their end, as CP would. */
    private void listen(String... topics) {
        responses = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BROKER.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest"),
                new StringDeserializer(), new StringDeserializer());
        responses.subscribe(List.of(topics));
        long until = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (responses.assignment().isEmpty() && System.nanoTime() < until) {
            responses.poll(Duration.ofMillis(200));
        }
        responses.seekToEnd(responses.assignment());
        responses.assignment().forEach(responses::position);   // fixes "the end" now, before anything is sent
    }

    private ConsumerRecord<String, String> next(Duration wait) {
        List<ConsumerRecord<String, String>> got = poll(wait);
        assertThat(got).as("a message").isNotEmpty();
        return got.getFirst();
    }

    /** Stops at the first record, so each call reads one reply. */
    private List<ConsumerRecord<String, String>> poll(Duration wait) {
        List<ConsumerRecord<String, String>> got = new ArrayList<>();
        long until = System.nanoTime() + wait.toNanos();
        while (got.isEmpty() && System.nanoTime() < until) {
            responses.poll(Duration.ofMillis(200)).forEach(got::add);
        }
        if (got.size() > 1) {
            // Put the rest back: seek to the second record so the next call reads it.
            ConsumerRecord<String, String> second = got.get(1);
            responses.seek(new org.apache.kafka.common.TopicPartition(second.topic(), second.partition()),
                    second.offset());
        }
        return got.isEmpty() ? got : List.of(got.getFirst());
    }
}
