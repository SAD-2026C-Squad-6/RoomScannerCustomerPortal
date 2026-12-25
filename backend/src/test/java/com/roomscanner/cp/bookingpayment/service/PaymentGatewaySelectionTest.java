package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.GatewayUnavailable;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.TaskScheduler;

/**
 * Exactly one {@link PaymentGateway} exists in every profile: the pretend one only when {@code dev} is the only active
 * profile and it is not switched off (#72 review), so a deployed build can never give anything away.
 */
class PaymentGatewaySelectionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PaymentGatewayConfig.class)
            .withBean(TaskScheduler.class, () -> mock(TaskScheduler.class))
            .withBean(PaymentAttemptRepository.class, () -> mock(PaymentAttemptRepository.class))
            .withBean(PaymentResults.class, () -> mock(PaymentResults.class))
            .withBean(Clock.class, Clock::systemUTC);

    @Test
    void devAloneGetsThePretendOneEvenWithAKey() {
        runner.withPropertyValues("spring.profiles.active=dev", "cp.stripe.secret-key=sk_test_x")
                .run(ctx -> assertThat(ctx).getBean(PaymentGateway.class).isInstanceOf(DevGateway.class));
    }

    @ParameterizedTest(name = "profiles \"{0}\"")
    @ValueSource(strings = {"", "prod", "dev,prod", "prod,dev", "test"})
    void everyOtherProfileUsesStripeWhenThereIsATestKey(String profiles) {
        runner.withPropertyValues("spring.profiles.active=" + profiles, "cp.stripe.secret-key=sk_test_x")
                .run(ctx -> assertThat(ctx).getBean(PaymentGateway.class).isInstanceOf(StripeGateway.class));
        runner.withPropertyValues("spring.profiles.active=" + profiles)
                .run(ctx -> assertThat(ctx).getBean(PaymentGateway.class).isInstanceOf(UnavailableGateway.class));
    }

    @Test
    void devWithThePretendOneSwitchedOffUsesStripe() {
        runner.withPropertyValues("spring.profiles.active=dev", "cp.payment.stub=false", "cp.stripe.secret-key=rk_test_x")
                .run(ctx -> assertThat(ctx).getBean(PaymentGateway.class).isInstanceOf(StripeGateway.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sk_live_hidden", "rk_live_hidden", "pk_test_hidden", "hidden"})
    void theAppRefusesToStartWithAnythingButATestKeyAndDoesNotPrintIt(String key) {
        for (String profile : new String[] {"dev", "prod"}) {
            runner.withPropertyValues("spring.profiles.active=" + profile, "cp.stripe.secret-key=" + key)
                    .run(ctx -> assertThat(ctx).getFailure().rootCause()
                            .hasMessageContaining("STRIPE_SECRET_KEY")
                            .hasMessageNotContaining(key));
        }
    }

    @Test
    void withoutAKeyEveryCallIsRefused() {
        PaymentGateway none = new UnavailableGateway();
        assertThatThrownBy(() -> none.open(null)).isInstanceOf(GatewayUnavailable.class);
        assertThatThrownBy(() -> none.read("cs_1")).isInstanceOf(GatewayUnavailable.class);
        assertThatThrownBy(() -> none.close("cs_1")).isInstanceOf(GatewayUnavailable.class);
    }
}
