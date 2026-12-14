package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.account.service.DevCustomerLookup;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class DevCustomerConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(DevCustomerLookup.class, () -> Optional::empty)
            .withBean(ObjectMapper.class, JsonMapper::new)
            .withUserConfiguration(DevCustomerConfiguration.class);

    @Test
    void onlyExplicitDevEnablesTheFilter() {
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(ctx -> assertThat(ctx).hasSingleBean(DevCustomerFilter.class));
        runner.withPropertyValues("spring.profiles.active=dev", "cp.dev-customer.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(DevCustomerFilter.class));
    }

    @Test
    void neitherDefaultDevNorMixedOrDeployedProfilesCanEnableIt() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(DevCustomerFilter.class));
        for (String profiles : new String[] {"default=dev", "active=prod", "active=dev,prod",
                "active=staging,dev", "active=test"}) {
            runner.withPropertyValues("spring.profiles." + profiles, "cp.dev-customer.enabled=true")
                    .run(ctx -> assertThat(ctx).doesNotHaveBean(DevCustomerFilter.class));
        }
    }
}
