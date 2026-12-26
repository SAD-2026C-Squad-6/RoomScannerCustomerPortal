package com.roomscanner.cp.shared.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.bookingpayment.service.OrderInternalApi;
import com.roomscanner.cp.bookingpayment.service.PaymentInternalApi;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Without Kafka the stub answers bookings too, through the same code as the real partner (#117 part 3, D6). */
@SpringBootTest(properties = "cp.payment.timers=false")
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class StubBookingTest {

    private static final UUID LIV = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final LocalDate CHECK_IN = LocalDate.now().plusDays(30);

    @DynamicPropertySource
    static void authRedis(DynamicPropertyRegistry registry) {
        SeedBrowser.useTestRedis(registry);
    }

    @Autowired PartnerClient partner;
    @Autowired PlatformTransactionManager transactions;
    @Autowired OrderInternalApi orders;
    @Autowired PaymentInternalApi payments;
    @Autowired BookingReadInternalApi pages;
    @MockitoSpyBean BookingReplies replies;

    @BeforeEach
    void clean() {
        clearInvocations(replies);
    }

    @Test
    void aPaidBookingGetsItsAnswer() {
        UUID id = orders.create(LIV, new CreateOrderRequest("a0000000-0000-4000-8000-000000000001",
                "b0000000-0000-4000-8000-000000000001", CHECK_IN, CHECK_IN.plusDays(2), 1, 2, 0)).orderId();
        payments.payOrder(LIV, id.toString(), UUID.randomUUID()); // the pretend Stripe pays after 3 s

        await().atMost(Duration.ofSeconds(10))
                .until(() -> "PENDING_APPROVAL".equals(pages.order(LIV, id.toString()).status()));
        assertThat(pages.order(LIV, id.toString()).bookingRef()).startsWith("bkg_");
    }

    @Test
    void theAnswerComesOnlyAfterThePaymentIsSaved() {
        BookingRequest unknownQuote = booking();
        new TransactionTemplate(transactions).executeWithoutResult(payment -> {
            assertThat(partner.sendBooking(unknownQuote)).isEmpty();
            verifyNoInteractions(replies);
        });
        verify(replies).refused(unknownQuote.cpOrderId(), "NOT_FOUND");
    }

    @Test
    void noPaymentNoAnswer() {
        new TransactionTemplate(transactions).executeWithoutResult(payment -> {
            partner.sendBooking(booking());
            payment.setRollbackOnly();
        });
        verifyNoInteractions(replies);
        assertThatThrownBy(() -> partner.sendBooking(booking())).isInstanceOf(IllegalStateException.class);
    }

    /** The payment is already saved then, so whoever reported it must not get an error. */
    @Test
    void aFailingAnswerDoesNotBreakThePayment() {
        doThrow(new IllegalStateException("database down")).when(replies).refused(any(), eq("NOT_FOUND"));
        try {
            assertThatCode(() -> new TransactionTemplate(transactions)
                    .executeWithoutResult(payment -> partner.sendBooking(booking()))).doesNotThrowAnyException();
        } finally {
            reset(replies);
        }
    }

    private static BookingRequest booking() {
        return new BookingRequest(UUID.randomUUID(), "unknown", LIV, Tier.STANDARD, "r1", 1, 2, 0, CHECK_IN,
                CHECK_IN.plusDays(1), new PaymentProof("pi_1", new Money(12_600, "USD"), Instant.now()));
    }
}
