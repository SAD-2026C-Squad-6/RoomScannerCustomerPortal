package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class LocalBrokerCheckTest {

    @Test
    void theLocalBrokerIsAllowed() {
        assertThatCode(() -> LocalBrokerCheck.check(environment("kafka-local:9092", Map.of()))).doesNotThrowAnyException();
        assertThatCode(() -> LocalBrokerCheck.check(environment("localhost:29092", Map.of()))).doesNotThrowAnyException();
        assertThatCode(() -> LocalBrokerCheck.check(environment("127.0.0.1:29092", Map.of())))
                .doesNotThrowAnyException();
    }

    @Test
    void anyOtherBrokerStopsIt() {
        assertThatThrownBy(() -> LocalBrokerCheck.check(environment("broker.team11.example:9092", Map.of())))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("broker.team11.example:9092");
        assertThatThrownBy(() -> LocalBrokerCheck.check(environment("localhost:29092,10.0.0.5:9092", Map.of())))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("10.0.0.5:9092");
    }

    @Test
    void aBrokerForOnlyTheConsumerOrTheProducerStopsItToo() {
        for (String key : List.of("spring.kafka.consumer.bootstrap-servers", "spring.kafka.producer.bootstrap-servers",
                "spring.kafka.properties.bootstrap.servers", "SPRING_KAFKA_PRODUCER_BOOTSTRAP_SERVERS")) {
            assertThatThrownBy(() -> LocalBrokerCheck.check(environment("localhost:29092",
                    Map.of(key, "broker.team11.example:9092"))))
                    .as(key).isInstanceOf(IllegalStateException.class).hasMessageContaining(key);
        }
        LocalBrokerCheck.check(environment("localhost:29092",
                Map.of("spring.kafka.consumer.bootstrap-servers", "kafka-local:9092")));
    }

    @Test
    void anyLoginSettingStopsIt() {
        assertThatThrownBy(() -> LocalBrokerCheck.check(environment("localhost:29092",
                Map.of("KAFKA_PASSWORD", "secret")))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KAFKA_PASSWORD");
        assertThatThrownBy(() -> LocalBrokerCheck.check(environment("localhost:29092",
                Map.of("spring.kafka.properties.sasl.jaas.config", "x")))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> LocalBrokerCheck.check(environment("localhost:29092",
                Map.of("spring.kafka.security.protocol", "SASL_SSL")))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cpsOrPpsConsumerGroupStopsIt() {
        assertThatThrownBy(() -> LocalBrokerCheck.check(environment("localhost:29092",
                Map.of("spring.kafka.consumer.group-id", "sea-cp")))).isInstanceOf(IllegalStateException.class);
    }

    private static StandardEnvironment environment(String servers, Map<String, Object> more) {
        Map<String, Object> properties = new HashMap<>(more);
        properties.put("spring.kafka.bootstrap-servers", servers);
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        return environment;
    }
}
