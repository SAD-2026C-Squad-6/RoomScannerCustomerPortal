package com.roomscanner.cp.shared.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.OrderDetail;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.bookingpayment.service.CancelInternalApi;
import com.roomscanner.cp.bookingpayment.service.OrderInternalApi;
import com.roomscanner.cp.bookingpayment.service.PaymentInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Eligibility;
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

/**
 * Without Kafka the stub answers bookings too, through the same code as the real partner (#117 part 3, D6), and decides
 * like the provider's receptionist (#120, D6).
 */
@SpringBootTest(properties = {"cp.payment.timers=false", "cp.notifications.delivery-timer=false",
        "cp.partner.stub.confirm-after=3s", "cp.partner.stub.payout-after=1s"})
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
    @Autowired CancelInternalApi cancelling;
    @MockitoSpyBean BookingReplies replies;
    @MockitoSpyBean BookingOutcomes outcomes;

    @BeforeEach
    void clean() {
        clearInvocations(replies, outcomes);
    }

    @Test
    void aPaidBookingGetsItsAnswerAndIsConfirmedLater() {
        String id = paidBooking();
        assertThat(pages.order(LIV, id).bookingRef()).startsWith("bkg_");

        await().atMost(Duration.ofSeconds(10)).until(() -> "CONFIRMED".equals(pages.order(LIV, id).status()));
    }

    @Test
    void aCancelledBookingGetsItsMoneyBackAndIsNotConfirmedAnyMore() {
        String id = paidBooking();

        cancelling.cancel(LIV, id, null);

        OrderDetail cancelled = pages.order(LIV, id);
        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(cancelled.returnPayoutStatus()).isEqualTo("PENDING");
        await().atMost(Duration.ofSeconds(5))
                .until(() -> "SUCCEEDED".equals(pages.order(LIV, id).returnPayoutStatus()));
        verify(outcomes, after(3_000).never()).booking(any());
    }

    @Test
    void aConfirmedBookingCanStillBeCancelled() {
        String id = paidBooking();
        await().atMost(Duration.ofSeconds(10)).until(() -> "CONFIRMED".equals(pages.order(LIV, id).status()));

        cancelling.cancel(LIV, id, "Change of plans");

        assertThat(pages.order(LIV, id).status()).isEqualTo("CANCELLED");
        await().atMost(Duration.ofSeconds(5))
                .until(() -> "SUCCEEDED".equals(pages.order(LIV, id).returnPayoutStatus()));
    }

    /** Also for bookings this stub never made: B8 is past, B7 still to come, B11 cancelled, B6 not confirmed (seed). */
    @Test
    void theSeededBookingsCanBeAskedAbout() {
        Eligibility b8 = partner.reviewEligibility(LIV, "bkg_seed_b08");

        assertThat(b8.eligible()).isTrue();
        assertThat(b8.providerId()).hasToString("a0000000-0000-4000-8000-000000000001");
        assertThat(b8.timeZone()).isEqualTo("Asia/Ho_Chi_Minh");
        assertThat(b8.eligibleFrom()).isEqualTo(
                pages.myBookings(LIV).notReviewed().stream().filter(b -> "bkg_seed_b08".equals(b.bookingRef()))
                        .findFirst().orElseThrow().checkIn());
        assertThat(whyNot("bkg_seed_b07")).isEqualTo("STAY_NOT_STARTED");
        assertThat(whyNot("bkg_seed_b11")).isEqualTo("BOOKING_CANCELLED");
        assertThat(whyNot("bkg_seed_b06")).isEqualTo("NOT_CONFIRMED");
        assertThat(whyNot("bkg_seed_b13")).as("the Premium customer's").isEqualTo("NOT_OWNER");
        assertThatThrownBy(() -> partner.reviewEligibility(LIV, "bkg_unknown"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }

    private String whyNot(String bookingRef) {
        return partner.reviewEligibility(LIV, bookingRef).reason();
    }

    /** For example a booking of the seed, or one from before a restart. */
    @Test
    void aBookingTheStubDoesNotKnowIsNotCancelled() {
        CancelRequest unknown = new CancelRequest("bkg_seed_b07", UUID.randomUUID(), LIV, null);
        new TransactionTemplate(transactions).executeWithoutResult(request -> {
            assertThat(partner.sendCancel(unknown)).isEmpty();
            verifyNoInteractions(replies);
        });
        verify(replies).cancelRefused(unknown.cpOrderId(), "NOT_FOUND");
        verify(replies, never()).cancelled(any(), any());
    }

    /** Pays a new order and waits until the stub has answered. */
    private String paidBooking() {
        String id = orders.create(LIV, new CreateOrderRequest("a0000000-0000-4000-8000-000000000001",
                "b0000000-0000-4000-8000-000000000001", CHECK_IN, CHECK_IN.plusDays(2), 1, 2, 0, "Lan Tran", null))
                .orderId().toString();
        payments.payOrder(LIV, id, UUID.randomUUID()); // the pretend Stripe pays after 3 s
        await().atMost(Duration.ofSeconds(10))
                .until(() -> "PENDING_APPROVAL".equals(pages.order(LIV, id).status()));
        return id;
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
        return new BookingRequest(UUID.randomUUID(), "unknown", LIV, Tier.STANDARD, "Lan Tran", "p1", "r1", 1, 2, 0,
                CHECK_IN, CHECK_IN.plusDays(1), new PaymentProof("pi_1", new Money(12_600, "USD"), Instant.now()));
    }
}
