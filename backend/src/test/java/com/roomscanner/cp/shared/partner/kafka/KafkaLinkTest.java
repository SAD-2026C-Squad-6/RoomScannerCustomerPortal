package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.config.ConfigResource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** The link on a real broker, the same version as Team 11's, with automatic topic creation off as on theirs. */
@Testcontainers
@SpringBootTest(classes = KafkaLinkTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class KafkaLinkTest {

    @Container
    static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false")
            .withStartupAttempts(2);   // Testcontainers can start its script too early ("Text file busy")

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        registry.add("cp.kafka.enabled", () -> "true");
        registry.add("cp.kafka.bootstrap-servers", BROKER::getBootstrapServers);
    }

    @BeforeAll
    static void team11CreatesItsTopics() throws Exception {
        try (Admin admin = admin()) {
            admin.createTopics(List.of(new NewTopic(PartnerTopics.PP_REQUESTS, 1, (short) 1),
                    new NewTopic(PartnerTopics.PP_RESPONSES, 1, (short) 1))).all().get(20, TimeUnit.SECONDS);
        }
    }

    @Import({KafkaLinkConfig.class, PartnerMessages.class, PartnerSender.class, Replies.class})
    @ImportAutoConfiguration({KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
    @EnableConfigurationProperties(KafkaSettings.class)
    static class App {
    }

    static class Replies {
        final BlockingQueue<ConsumerRecord<String, String>> received = new LinkedBlockingQueue<>();

        @KafkaListener(topics = PartnerTopics.PP_REQUESTS)
        void on(ConsumerRecord<String, String> message) {
            received.add(message);
        }
    }

    @Autowired PartnerSender sender;
    @Autowired PartnerMessages messages;
    @Autowired Replies replies;

    @Test
    void aMessageIsSentWithItsKeyAndNoJavaTypeHeaders() throws Exception {
        String request = messages.request("m1", "c1", "catalogue.cities.list", Map.of());

        sender.send(PartnerTopics.PP_REQUESTS, "c1", request).get(10, TimeUnit.SECONDS);

        ConsumerRecord<String, String> got = replies.received.poll(20, TimeUnit.SECONDS);
        assertThat(got).isNotNull();
        assertThat(got.key()).isEqualTo("c1");
        assertThat(got.value()).isEqualTo(request);
        assertThat(got.headers()).isEmpty();
    }

    @Test
    void atStartUpCpCreatesCpEventsAndNoOtherTopic() throws Exception {
        try (Admin admin = admin()) {
            await().atMost(20, TimeUnit.SECONDS).until(() -> admin.listTopics().names().get().contains(PartnerTopics.CP_EVENTS));
            assertThat(admin.listTopics().names().get(20, TimeUnit.SECONDS))
                    .doesNotContain(PartnerTopics.CP_REQUESTS, PartnerTopics.CP_RESPONSES,
                            PartnerTopics.BOOKING_OUTCOME, PartnerTopics.PAYOUT_STATUS);
            var topic = new ConfigResource(ConfigResource.Type.TOPIC, PartnerTopics.CP_EVENTS);
            assertThat(admin.describeTopics(List.of(PartnerTopics.CP_EVENTS)).allTopicNames()
                    .get(20, TimeUnit.SECONDS).get(PartnerTopics.CP_EVENTS).partitions()).hasSize(1);
            assertThat(admin.describeConfigs(List.of(topic)).all().get(20, TimeUnit.SECONDS).get(topic)
                    .get("retention.ms").value()).isEqualTo(String.valueOf(Duration.ofDays(7).toMillis()));
        }
    }

    @Test
    void aBrokerThatIsDownFailsWithinTheScreensFiveSeconds() {
        var down = new KafkaSettings(true, "localhost:1", "sea-cp-local", "PLAINTEXT", "SCRAM-SHA-512", "", "", "");
        var factory = new KafkaLinkConfig().partnerProducerFactory(down);
        var toNowhere = new PartnerSender(new KafkaTemplate<>(factory));
        long start = System.nanoTime();

        assertThatThrownBy(() -> toNowhere.send(PartnerTopics.PP_REQUESTS, "k", "{}").get(10, TimeUnit.SECONDS))
                .isInstanceOf(java.util.concurrent.ExecutionException.class);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }

    private static Admin admin() {
        return Admin.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()));
    }
}
