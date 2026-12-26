package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;

/** Compose without the broker: its name doesn't exist yet. A listener must not take the whole backend down with it. */
class KafkaUnknownHostTest {

    @Import({KafkaLinkConfig.class, PartnerMessages.class, PartnerSender.class, Listener.class})
    @ImportAutoConfiguration({KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
    @EnableConfigurationProperties(KafkaSettings.class)
    static class App {
    }

    static class Listener {
        @KafkaListener(topics = PartnerTopics.CP_EVENTS)
        void on(String message) {
        }
    }

    @Test
    void theBackendStartsWhileTheBrokersNameIsUnknown() {
        assertThatCode(() -> new SpringApplicationBuilder(App.class).web(WebApplicationType.NONE)
                .run("--cp.kafka.enabled=true", "--cp.kafka.bootstrap-servers=kafka-local:9092").close())
                .doesNotThrowAnyException();
    }
}
