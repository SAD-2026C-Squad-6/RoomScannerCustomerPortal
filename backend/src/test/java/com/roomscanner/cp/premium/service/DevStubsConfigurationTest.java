package com.roomscanner.cp.premium.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.premium.api.PremiumApi;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/** The Premium and Events dev stubs (#73) exist only when dev is the sole active profile. */
class DevStubsConfigurationTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.roomscanner.cp", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*\\.Dev(Premium|Event)Stub"))
    static class Stubs {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Stubs.class);

    @Test
    void devRegistersBothStubs() {
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(ctx -> assertThat(ctx).hasSingleBean(PremiumApi.class).hasSingleBean(EventApi.class));
    }

    @Test
    void anyOtherProfileRegistersNeither() {
        for (String profiles : new String[] {"", "prod", "dev,prod"}) {
            runner.withPropertyValues("spring.profiles.active=" + profiles)
                    .run(ctx -> assertThat(ctx).doesNotHaveBean(PremiumApi.class).doesNotHaveBean(EventApi.class));
        }
    }
}
