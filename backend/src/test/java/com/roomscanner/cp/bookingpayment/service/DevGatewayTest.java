package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttempt;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageRequest;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageState;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.Status;
import com.roomscanner.cp.shared.money.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.scheduling.TaskScheduler;

/** The pretend Stripe in {@code dev}. */
class DevGatewayTest {

    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");
    private static final UUID KEY = UUID.randomUUID();
    private static final UUID PAYMENT = UUID.randomUUID();
    private static final Money PRICE = new Money(12_600, "USD");
    private static final PageRequest REQUEST =
            new PageRequest(KEY, PRICE, "Room", "http://front/ok", "http://front/no", NOW, Map.of());

    private final PaymentAttemptRepository attempts = mock(PaymentAttemptRepository.class);
    private final PaymentResults results = mock(PaymentResults.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);

    @Test
    void sendsTheBrowserToTheResultPageAndPaysThreeSecondsLaterOnce() {
        DevGateway gateway = gateway(DevGateway.Outcome.PAID);

        PaymentGateway.Page page = gateway.open(REQUEST);

        assertThat(page.url()).isEqualTo("http://front/ok");
        assertThat(gateway.open(REQUEST)).isEqualTo(page);
        assertThat(gateway.read(page.sessionId()).status()).isEqualTo(Status.OPEN);
        verifyNoInteractions(results);

        threeSecondsLater();
        verify(results).apply(PAYMENT, PageState.paid("dev_pay_" + KEY, PRICE, NOW));
        assertThat(gateway.close(page.sessionId()).status()).isEqualTo(Status.PAID);
    }

    @Test
    void canBeSetToFail() {
        DevGateway gateway = gateway(DevGateway.Outcome.FAILED);
        gateway.open(REQUEST);
        threeSecondsLater();

        InOrder order = inOrder(results);
        order.verify(results).declined(PAYMENT, "card_declined", "insufficient_funds");
        order.verify(results).apply(PAYMENT, PageState.expired());
    }

    @Test
    void aClosedPageIsNotPaidAfterwards() {
        DevGateway gateway = gateway(DevGateway.Outcome.PAID);
        String session = gateway.open(REQUEST).sessionId();
        assertThat(gateway.close(session).status()).isEqualTo(Status.EXPIRED);
        threeSecondsLater();
        verifyNoInteractions(results);
    }

    @Test
    void aPageFromBeforeARestartIsExpired() {
        assertThat(gateway(DevGateway.Outcome.PAID).read("cs_dev_old").status()).isEqualTo(Status.EXPIRED);
        assertThat(gateway(DevGateway.Outcome.PAID).close("cs_dev_old").status()).isEqualTo(Status.EXPIRED);
    }

    /** The database still has a page of the real Stripe: only Stripe knows whether it was paid (Minh, #150 review). */
    @Test
    void aPageOfTheRealStripeIsNeverCalledExpired() {
        DevGateway gateway = gateway(DevGateway.Outcome.PAID);
        assertThatThrownBy(() -> gateway.read("cs_test_1")).isInstanceOf(PaymentGateway.GatewayUnavailable.class);
        assertThatThrownBy(() -> gateway.close("cs_test_1")).isInstanceOf(PaymentGateway.GatewayUnavailable.class);
    }

    private DevGateway gateway(DevGateway.Outcome outcome) {
        given(attempts.findByKey(KEY)).willReturn(Optional.of(new PaymentAttempt(PAYMENT, UUID.randomUUID(), null, null,
                null, KEY, PRICE, "PENDING", null, NOW)));
        return new DevGateway(attempts, results, scheduler, outcome, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void threeSecondsLater() {
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler, times(1)).schedule(task.capture(), eq(NOW.plusSeconds(3)));
        task.getValue().run();
    }
}
