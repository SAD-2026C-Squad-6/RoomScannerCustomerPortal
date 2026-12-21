package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * True when the development payment stub should run: {@code dev} is the only active profile (the same rule as the dev
 * customer and the #73 stubs, so {@code dev,prod} or a default profile never matches) and {@code cp.payment.stub} is
 * not {@code false}. {@link Off} is the exact opposite, so exactly one {@code BookingPaymentApi} is registered.
 */
class DevPaymentStubCondition implements Condition {

    private final Condition onlyDev = new ConditionalOnDevCustomer.OnlyDev();

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return onlyDev.matches(context, metadata)
                && context.getEnvironment().getProperty("cp.payment.stub", Boolean.class, true);
    }

    /** Every other case: no stub, so the fallback answers instead. */
    static final class Off implements Condition {

        private final Condition on = new DevPaymentStubCondition();

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !on.matches(context, metadata);
        }
    }
}
