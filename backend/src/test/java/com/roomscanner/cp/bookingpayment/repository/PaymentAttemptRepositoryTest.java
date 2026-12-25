package com.roomscanner.cp.bookingpayment.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository.OrderToPay;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** The payment queries on a real PostgreSQL with the seed. Rolled back after each test. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
@Transactional
class PaymentAttemptRepositoryTest {

    private static final UUID LIV = UUID.fromString("10000000-0000-4000-8000-000000000001");
    /** B1: Liv's draft whose first payment failed. */
    private static final UUID B1 = UUID.fromString("40000000-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    PaymentAttemptRepository payments;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void anOrderIsFoundOnlyForItsOwnCustomer() {
        OrderToPay order = payments.lockOrder(B1, LIV).orElseThrow();

        assertThat(order.status()).isEqualTo("DRAFT");
        assertThat(order.total().amount()).isPositive();
        assertThat(order.total().currency()).isEqualTo("USD");
        assertThat(order.roomName()).isNotBlank();
        assertThat(order.providerName()).isNotBlank();
        assertThat(payments.lockOrder(B1, UUID.randomUUID())).isEmpty();
    }

    @Test
    void aNewAttemptIsOpenedOnceAndFoundByItsKeyAndPage() {
        UUID key = UUID.randomUUID();
        PaymentAttempt created = payments.insertForOrder(B1, key, new Money(12_600, "USD"), NOW);

        assertThat(created.status()).isEqualTo("CREATED");
        assertThat(created.createdAt()).isEqualTo(NOW);
        assertThat(payments.findByKey(key)).contains(created);
        assertThat(payments.findLiveForOrder(B1)).contains(created);

        assertThat(payments.markOpened(created.paymentId(), "cs_test_1", NOW.plusSeconds(900))).isTrue();
        assertThat(payments.markOpened(created.paymentId(), "cs_test_2", NOW.plusSeconds(900))).isFalse();

        PaymentAttempt open = payments.findBySession("cs_test_1").orElseThrow();
        assertThat(open.status()).isEqualTo("PENDING");
        assertThat(open.checkoutExpiresAt()).isEqualTo(NOW.plusSeconds(900));
    }

    @Test
    void aFailedAttemptIsNoLongerLiveAndASecondLiveOneIsRefused() {
        UUID first = insert().paymentId();
        payments.markFailed(first, "checkout_expired");
        assertThat(payments.findLiveForOrder(B1)).isEmpty();
        assertThat(payments.lockById(first).orElseThrow().failureReason()).isEqualTo("checkout_expired");

        insert();
        assertThatThrownBy(this::insert).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void aPaidAttemptKeepsItsReferenceAndTimeAndTheOrderIsQueuedOnce() {
        UUID payment = insert().paymentId();
        payments.markSucceeded(payment, "pi_1", NOW);

        assertThat(payments.markOrderPaid(B1)).isTrue();
        payments.queueCreateCommand(B1);
        assertThat(payments.markOrderPaid(B1)).isFalse(); // only a DRAFT becomes PAID

        assertThat(jdbc.queryForObject("SELECT status || ' ' || gateway_payment_ref FROM payment_attempt WHERE payment_id = ?",
                String.class, payment)).isEqualTo("SUCCEEDED pi_1");
        assertThat(jdbc.queryForObject("SELECT status FROM booking_order WHERE order_id = ?", String.class, B1))
                .isEqualTo("PAID");
        assertThat(jdbc.queryForObject("SELECT kind || ' ' || status FROM booking_command WHERE order_id = ?",
                String.class, B1)).isEqualTo("CREATE QUEUED");
    }

    @Test
    void theJobsFindOnlyWhatIsDue() {
        PaymentAttempt attempt = insert();
        assertThat(payments.findNeverOpened(NOW.minusSeconds(1), 50)).isEmpty();
        assertThat(payments.findNeverOpened(NOW, 50)).containsExactly(attempt);

        payments.markOpened(attempt.paymentId(), "cs_test_1", NOW.plusSeconds(900));
        assertThat(payments.findNeverOpened(NOW, 50)).isEmpty();
        assertThat(payments.findOverdue(NOW.plusSeconds(899), 50)).isEmpty();
        assertThat(payments.findOverdue(NOW.plusSeconds(900), 50)).extracting(PaymentAttempt::paymentId)
                .containsExactly(attempt.paymentId());
    }

    @Test
    void theSameStripeEventIsRecordedOnce() {
        byte[] hash = new byte[] {1, 2, 3};
        assertThat(payments.recordStripeEvent("evt_1", hash, "{\"type\":\"x\"}", NOW)).isTrue();
        assertThat(payments.recordStripeEvent("evt_1", hash, "{\"type\":\"x\"}", NOW)).isFalse();
    }

    private PaymentAttempt insert() {
        return payments.insertForOrder(B1, UUID.randomUUID(), new Money(12_600, "USD"), NOW);
    }
}
