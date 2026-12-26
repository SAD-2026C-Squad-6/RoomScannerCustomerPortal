package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Chooses the one {@link PaymentGateway}, and refuses a key that could move real money. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class PaymentGatewayConfig {

    private final String secretKey;

    PaymentGatewayConfig(@Value("${cp.stripe.secret-key:}") String secretKey) {
        this.secretKey = secretKey.strip();
        if (!this.secretKey.isEmpty() && !this.secretKey.startsWith("sk_test_")
                && !this.secretKey.startsWith("rk_test_")) {
            // Never print the key itself.
            throw new IllegalStateException("STRIPE_SECRET_KEY must be a Stripe test key (sk_test_... or rk_test_...)");
        }
    }

    @Bean
    @Conditional(DevPaymentStubCondition.class)
    PaymentGateway pretendGateway(PaymentAttemptRepository attempts, PaymentResults results, TaskScheduler scheduler,
            @Value("${cp.payment.stub-outcome:PAID}") DevGateway.Outcome outcome, Clock clock) {
        return new DevGateway(attempts, results, scheduler, outcome, clock);
    }

    @Bean
    @Conditional(DevPaymentStubCondition.Off.class)
    PaymentGateway realGateway() {
        return secretKey.isEmpty() ? new UnavailableGateway() : new StripeGateway(secretKey);
    }
}
