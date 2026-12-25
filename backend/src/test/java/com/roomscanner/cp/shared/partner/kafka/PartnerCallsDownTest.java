package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Kafka is switched on, but no broker answers. */
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka",
        "cp.kafka.bootstrap-servers=localhost:1"})
@Import(TestcontainersConfiguration.class)
class PartnerCallsDownTest {

    @Autowired PartnerClient partner;
    @Autowired JdbcClient jdbc;

    @Test
    void theAppStartsAndACallFailsBeforeTheFiveSecondsAndStaysSavedForAResend() {
        long start = System.nanoTime();

        ApiException error = catchThrowableOfType(ApiException.class, partner::cities);

        assertThat(error.code()).isEqualTo("PARTNER_UNAVAILABLE");
        assertThat(error.status().value()).isEqualTo(502);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        assertThat(jdbc.sql("SELECT status FROM kafka_request").query(String.class).single()).isEqualTo("PENDING");
    }

    @Test
    void theKafkaClientWithoutKafkaNamesTheMissingSetting() {
        var noKafka = new StaticListableBeanFactory().getBeanProvider(PartnerCalls.class);

        assertThatThrownBy(() -> new KafkaPartnerClient(noKafka, null, null)).hasMessageContaining("CP_KAFKA_ENABLED");
    }
}
