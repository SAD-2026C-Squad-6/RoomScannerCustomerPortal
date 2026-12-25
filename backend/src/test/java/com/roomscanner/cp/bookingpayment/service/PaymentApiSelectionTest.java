package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.shared.error.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Exactly one {@link BookingPaymentApi} exists in every profile: the development stub only when {@code dev} is the
 * only active profile and the stub is not switched off, the refusing fallback otherwise (#72 review).
 */
class PaymentApiSelectionTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.roomscanner.cp.bookingpayment.service", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                    pattern = ".*\\.(DevBookingPaymentApiStub|DevPaymentStubConfiguration|UnavailableBookingPaymentApi)"))
    static class PaymentBeans {

        @Bean
        TaskScheduler taskScheduler() {
            ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
            scheduler.initialize();
            return scheduler;
        }
    }

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(PaymentBeans.class);

    @Test
    void devAloneGetsTheStub() {
        runner.withPropertyValues("spring.profiles.active=dev").run(ctx -> assertThat(ctx)
                .hasSingleBean(BookingPaymentApi.class)
                .getBean(BookingPaymentApi.class).isInstanceOf(DevBookingPaymentApiStub.class));
    }

    @ParameterizedTest(name = "profiles \"{0}\" get the fallback")
    @ValueSource(strings = {"", "prod", "dev,prod", "prod,dev", "test"})
    void everyOtherProfileGetsTheFallback(String profiles) {
        runner.withPropertyValues("spring.profiles.active=" + profiles).run(ctx -> assertThat(ctx)
                .hasSingleBean(BookingPaymentApi.class)
                .getBean(BookingPaymentApi.class).isInstanceOf(UnavailableBookingPaymentApi.class));
    }

    @Test
    void devWithTheStubSwitchedOffGetsTheFallback() {
        runner.withPropertyValues("spring.profiles.active=dev", "cp.payment.stub=false").run(ctx -> assertThat(ctx)
                .hasSingleBean(BookingPaymentApi.class)
                .getBean(BookingPaymentApi.class).isInstanceOf(UnavailableBookingPaymentApi.class));
    }

    @Test
    void theFallbackRefusesWithTheContractError() {
        BookingPaymentApi fallback = new UnavailableBookingPaymentApi(java.util.Optional.empty());
        PaySubscriptionRequest request =
                new PaySubscriptionRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> fallback.paySubscription(request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.code()).isEqualTo("PAYMENT_GATEWAY_UNAVAILABLE");
                });
    }
}
