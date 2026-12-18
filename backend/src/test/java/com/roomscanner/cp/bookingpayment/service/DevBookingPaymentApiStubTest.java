package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.premium.api.PremiumPaymentFailed;
import com.roomscanner.cp.premium.api.PremiumPaymentSucceeded;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.TaskScheduler;

class DevBookingPaymentApiStubTest {

    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");
    private static final PaySubscriptionRequest REQUEST = new PaySubscriptionRequest(UUID.randomUUID(),
            UUID.randomUUID(), UUID.fromString("abcdef12-0000-4000-8000-000000000001"));

    private final PremiumApi premium = mock(PremiumApi.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<PremiumApi> premiumProvider = mock(ObjectProvider.class);

    @Test
    void sendsTheBrowserToTheResultPageAndPaysThreeSecondsLater() {
        when(premiumProvider.getIfAvailable()).thenReturn(premium);

        PremiumCheckout checkout = stub(DevBookingPaymentApiStub.Outcome.PAID).paySubscription(REQUEST);

        assertThat(checkout.checkoutUrl()).isEqualTo("http://front/premium/result");
        assertThat(checkout.checkoutExpiresAt()).isEqualTo(NOW.plusSeconds(30 * 60));
        // Nothing is paid yet: run the task the stub asked the scheduler to run later.
        verifyNoInteractions(premium);
        scheduledTask(NOW.plusSeconds(3)).run();
        verify(premium).activate(new PremiumPaymentSucceeded(REQUEST.subscriptionId(), "dev_pay_abcdef12", NOW));
    }

    @Test
    void canBeSetToFail() {
        when(premiumProvider.getIfAvailable()).thenReturn(premium);

        stub(DevBookingPaymentApiStub.Outcome.FAILED).paySubscription(REQUEST);
        scheduledTask(NOW.plusSeconds(3)).run();

        verify(premium).recordFailure(
                new PremiumPaymentFailed(REQUEST.subscriptionId(), "card_declined: insufficient_funds"));
    }

    @Test
    void theSameKeyGivesTheSamePageAndPaysOnlyOnce() {
        BookingPaymentApi stub = stub(DevBookingPaymentApiStub.Outcome.PAID);

        assertThat(stub.paySubscription(REQUEST)).isEqualTo(stub.paySubscription(REQUEST));
        verify(scheduler, times(1)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void withoutPremiumTheTaskDoesNothing() {
        when(premiumProvider.getIfAvailable()).thenReturn(null);

        stub(DevBookingPaymentApiStub.Outcome.PAID).paySubscription(REQUEST);
        scheduledTask(NOW.plusSeconds(3)).run();

        verifyNoInteractions(premium);
    }

    @Test
    void existsOnlyUnderTheDevProfileAndWhileSwitchedOn() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withBean(TaskScheduler.class, () -> scheduler)
                .withUserConfiguration(DevBookingPaymentApiStub.class);

        runner.run(context -> assertThat(context).doesNotHaveBean(BookingPaymentApi.class));
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(context -> assertThat(context).hasSingleBean(BookingPaymentApi.class));
        runner.withPropertyValues("spring.profiles.active=dev", "cp.payment.stub=false")
                .run(context -> assertThat(context).doesNotHaveBean(BookingPaymentApi.class));
    }

    private DevBookingPaymentApiStub stub(DevBookingPaymentApiStub.Outcome outcome) {
        return new DevBookingPaymentApiStub(premiumProvider, scheduler, "http://front", outcome,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Runnable scheduledTask(Instant when) {
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).schedule(task.capture(), org.mockito.ArgumentMatchers.eq(when));
        return task.getValue();
    }
}
