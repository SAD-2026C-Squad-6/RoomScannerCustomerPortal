package com.roomscanner.cp.shared.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Arrays;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Register the complete A1 fixture only when dev is the sole explicitly active profile. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Conditional(ConditionalOnDevCustomer.OnlyDev.class)
@ConditionalOnProperty(name = "cp.dev-customer.enabled", havingValue = "true", matchIfMissing = true)
public @interface ConditionalOnDevCustomer {

    // @Profile("dev") also matches a default profile or dev alongside another active profile.
    final class OnlyDev implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return Arrays.equals(context.getEnvironment().getActiveProfiles(), new String[] {"dev"});
        }
    }
}
