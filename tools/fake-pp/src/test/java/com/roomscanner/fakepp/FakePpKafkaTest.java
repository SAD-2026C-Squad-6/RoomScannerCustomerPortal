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

/** The whole fake on a real broker: CP's request on pp.requests, PP's reply on pp.responses. */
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
    }

    @BeforeAll
    static void topics() throws Exception {
        try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(RequestListener.REQUESTS, 1, (short) 1),
                    new NewTopic(RequestListener.RESPONSES, 1, (short) 1))).all().get(20, TimeUnit.SECONDS);
        }
    }

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    Modes modes;

    private KafkaConsumer<String, String> responses;

    @AfterEach
    void close() {
        modes.setReply(Modes.Reply.NORMAL);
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
        assertThat(body.path("data").path("cities")).hasSize(4);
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
                 "membershipTier":"STANDARD","roomId":"b0000000-0000-4000-8000-000000000001","quantity":1,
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

    /** Reads pp.responses from its end, as CP would. */
    private void listen() {
        responses = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BROKER.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest"),
                new StringDeserializer(), new StringDeserializer());
        responses.subscribe(List.of(RequestListener.RESPONSES));
        long until = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (responses.assignment().isEmpty() && System.nanoTime() < until) {
            responses.poll(Duration.ofMillis(200));
        }
        responses.seekToEnd(responses.assignment());
        responses.assignment().forEach(responses::position);   // fixes "the end" now, before anything is sent
    }

    private ConsumerRecord<String, String> next(Duration wait) {
        List<ConsumerRecord<String, String>> got = poll(wait);
        assertThat(got).as("a reply on pp.responses").isNotEmpty();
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
