package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.premium.api.PremiumApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** The Events dev stub (#73) exists only when dev is the sole active profile, until #85 replaces it. */
class DevEventStubConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(PremiumApi.class, () -> mock(PremiumApi.class))
            .withUserConfiguration(DevEventStub.class);

    @Test
    void devAloneRegistersTheStub() {
        runner.withPropertyValues("spring.profiles.active=dev").run(ctx -> assertThat(ctx).hasSingleBean(EventApi.class));
    }

    @ParameterizedTest(name = "profiles \"{0}\" have no stub")
    @ValueSource(strings = {"", "prod", "dev,prod"})
    void anyOtherProfileHasNoStub(String profiles) {
        runner.withPropertyValues("spring.profiles.active=" + profiles)
                .run(ctx -> assertThat(ctx).doesNotHaveBean(EventApi.class));
    }
}
