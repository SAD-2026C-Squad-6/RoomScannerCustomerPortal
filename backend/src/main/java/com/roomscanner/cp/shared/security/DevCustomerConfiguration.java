package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.account.service.DevCustomerLookup;
import java.util.Arrays;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@Conditional(DevCustomerConfiguration.OnlyDev.class)
@ConditionalOnProperty(name = "cp.dev-customer.enabled", havingValue = "true", matchIfMissing = true)
class DevCustomerConfiguration {

    // @Profile alone also matches a default profile or dev alongside another active profile.
    static class OnlyDev implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return Arrays.equals(context.getEnvironment().getActiveProfiles(), new String[] {"dev"});
        }
    }

    @Bean
    DevCustomerFilter devCustomerFilter(DevCustomerLookup customers, ObjectMapper mapper) {
        LoggerFactory.getLogger(DevCustomerConfiguration.class)
                .warn("Dev customer A1 enabled for loopback. Disable before testing real login.");
        return new DevCustomerFilter(customers, mapper);
    }
}
