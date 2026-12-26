package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.service.EventInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Kafka is switched on, but no broker answers. */
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka",
        "cp.kafka.bootstrap-servers=localhost:1"})
@Import(TestcontainersConfiguration.class)
class PartnerCallsDownTest {

    @Autowired PartnerClient partner;
    @Autowired JdbcClient jdbc;
    @Autowired EventInternalApi events;

    @Test
    void theAppStartsAndACallFailsBeforeTheFiveSecondsAndStaysSavedForAResend() {
        long start = System.nanoTime();

        ApiException error = catchThrowableOfType(ApiException.class, partner::cities);

        assertThat(error.code()).isEqualTo("PARTNER_UNAVAILABLE");
        assertThat(error.status().value()).isEqualTo(502);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        assertThat(jdbc.sql("SELECT status FROM kafka_request").query(String.class).single()).isEqualTo("PENDING");
    }

    /** Saving an event reads its city's time zone inside a transaction. Asking PP there is refused, so it must be local. */
    @Test
    @Transactional
    void anEventNeedsNoAnswerFromTeam11() {
        UUID admin = jdbc.sql("""
                INSERT INTO account (email_normalized, calling_code, national_number, auth_method, password_hash, role,
                                     status, activated_at)
                VALUES ('kafka-events@example.com', '+84', '912345699', 'LOCAL', '$argon2id$test-only', 'ADMIN',
                        'ACTIVE', now())
                RETURNING account_id""")
                .query(UUID.class).single();

        EventResponse event = events.create(admin, new CreateEventRequest("Tet market", "VN-HCM", "Le Loi",
                Instant.parse("2027-02-01T02:00:00Z"), Instant.parse("2027-02-01T12:00:00Z"), null));

        assertThat(event.timeZone()).isEqualTo("Asia/Ho_Chi_Minh");
    }

    @Test
    void theKafkaClientWithoutKafkaNamesTheMissingSetting() {
        var noKafka = new StaticListableBeanFactory().getBeanProvider(PartnerCalls.class);

        assertThatThrownBy(() -> new KafkaPartnerClient(noKafka, null, null)).hasMessageContaining("CP_KAFKA_ENABLED");
    }
}
