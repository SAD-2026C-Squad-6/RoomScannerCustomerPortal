package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/**
 * A cold start where the broker is much later than the backend (Minh, #141 review). The broker is frozen, not stopped,
 * so it keeps its address: connections open, but nobody answers.
 */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(classes = KafkaLateBrokerTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class KafkaLateBrokerTest {

    @Container
    static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false")
            .withStartupAttempts(2);   // Testcontainers can start its script too early ("Text file busy")

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        registry.add("cp.kafka.enabled", () -> "true");
        registry.add("cp.kafka.bootstrap-servers", BROKER::getBootstrapServers);
    }

    /** Before the backend starts. */
    @BeforeAll
    static void theBrokerDoesNotAnswerYet() {
        BROKER.getDockerClient().pauseContainerCmd(BROKER.getContainerId()).exec();
    }

    @Import({KafkaLinkConfig.class, PartnerMessages.class, PartnerSender.class, Events.class})
    @ImportAutoConfiguration({KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
    @EnableConfigurationProperties(KafkaSettings.class)
    static class App {
    }

    static class Events {
        final BlockingQueue<String> received = new LinkedBlockingQueue<>();

        @KafkaListener(topics = PartnerTopics.CP_EVENTS)
        void on(String message) {
            received.add(message);
        }
    }

    @Autowired PartnerSender sender;
    @Autowired Events events;

    @Test
    void cpEventsIsCreatedAndReadOnceTheBrokerAnswers(CapturedOutput log) throws Exception {
        // The backend is up without the broker, and says what is missing.
        await().atMost(Duration.ofSeconds(30)).until(() -> log.getOut().contains("cp.events is not created yet"));

        BROKER.getDockerClient().unpauseContainerCmd(BROKER.getContainerId()).exec();

        try (Admin admin = Admin.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
            await().atMost(Duration.ofSeconds(40)).ignoreExceptions()
                    .until(() -> admin.listTopics().names().get(5, TimeUnit.SECONDS).contains(PartnerTopics.CP_EVENTS));
        }
        sender.send(PartnerTopics.CP_EVENTS, "k", "{}").get(10, TimeUnit.SECONDS);
        assertThat(events.received.poll(30, TimeUnit.SECONDS)).isEqualTo("{}");
    }
}
