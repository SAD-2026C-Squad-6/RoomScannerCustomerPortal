package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.service.EventInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Kafka is switched on, but no broker answers. */
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka",
        "cp.kafka.bootstrap-servers=localhost:1", "cp.search.city-fetch=false"})
@Import(TestcontainersConfiguration.class)
class PartnerCallsDownTest {

    @Autowired PartnerClient partner;
    @Autowired JdbcClient jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EventInternalApi events;

    @Test
    void theAppStartsAndACallFailsBeforeTheFiveSecondsAndStaysSavedForAResend() {
        long start = System.nanoTime();

        ApiException error = catchThrowableOfType(ApiException.class, partner::cities);

        assertThat(error.code()).isEqualTo("PARTNER_UNAVAILABLE");
        assertThat(error.status().value()).isEqualTo(502);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        assertThat(jdbc.sql("SELECT status FROM kafka_request WHERE operation = 'catalogue.cities.list'")
                .query(String.class).single()).isEqualTo("PENDING");
    }

    /** A send that never reached Kafka costs no try, or a long outage would use up all 64 and give up on a paid booking. */
    @Test
    void aBookingKeepsItsLastTryWhileTheBrokerIsDown() {
        UUID id = new TransactionTemplate(transactions).execute(payment -> partner.sendBooking(new BookingRequest(
                UUID.randomUUID(), "q1", UUID.randomUUID(), Tier.STANDARD, "Lan Tran", "p1", "r1", 1, 2, 0,
                LocalDate.of(2027, 4, 12), LocalDate.of(2027, 4, 14),
                new PaymentProof("pi_1", new Money(12_600, "USD"), Instant.now()))))
                .orElseThrow();
        jdbc.sql("UPDATE kafka_request SET attempt_count = 63, next_retry_at = now() WHERE request_id = ?").param(id)
                .update();

        await().atMost(Duration.ofSeconds(20)).until(() -> jdbc.sql(
                "SELECT last_error IS NOT NULL FROM kafka_request WHERE request_id = ?").param(id).query(Boolean.class)
                .single());

        assertThat(jdbc.sql("SELECT status || ' ' || attempt_count FROM kafka_request WHERE request_id = ?").param(id)
                .query(String.class).single()).isEqualTo("PENDING 63");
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
