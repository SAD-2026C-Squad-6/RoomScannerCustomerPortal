package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.account.api.AccountApi;
import com.roomscanner.cp.account.api.DevCustomerLookup;
import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class DevCustomerConfigurationTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.roomscanner.cp", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(ConditionalOnDevCustomer.class))
    static class FixtureComponents {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> {
                // Cover the missing-property default even on a machine set up for real login.
                var sources = context.getEnvironment().getPropertySources();
                sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            })
            .withBean(JdbcClient.class, () -> JdbcClient.create(new DriverManagerDataSource()))
            .withBean(ObjectMapper.class, JsonMapper::new)
            .withUserConfiguration(FixtureComponents.class);

    @Test
    void onlyExplicitDevEnablesTheFilter() {
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(ctx -> assertThat(ctx)
                        .hasSingleBean(DevCustomerFilter.class)
                        .hasSingleBean(DevCustomerLookup.class)
                        .hasSingleBean(AccountApi.class));
        expectDisabled(runner.withPropertyValues("spring.profiles.active=dev", "cp.dev-customer.enabled=false"));
    }

    @Test
    void emailStubWorksBeforeAccountMigrationsAndSeedLoading() {
        // The runner has no database connection. A1 is the only address in the dev fixture.
        runner.withPropertyValues("spring.profiles.active=dev").run(ctx -> {
            AccountApi accounts = ctx.getBean(AccountApi.class);
            UUID a1 = UUID.fromString("10000000-0000-4000-8000-000000000001");
            UUID a2 = UUID.fromString("10000000-0000-4000-8000-000000000002");

            assertThat(accounts.emailOf(a1)).contains("liv.parker@example.com");
            assertThat(accounts.emailOf(a2)).isEmpty();
        });
    }

    @Test
    void documentedEnvironmentSwitchDisablesTheWholeFixture() {
        expectDisabled(runner.withPropertyValues("spring.profiles.active=dev")
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("fixture-env", Map.of("CP_DEV_CUSTOMER_ENABLED", "false")))));
    }

    @Test
    void neitherDefaultDevNorMixedOrDeployedProfilesCanEnableIt() {
        expectDisabled(runner);
        for (String profiles : new String[] {"default=dev", "active=prod", "active=dev,prod",
                "active=staging,dev", "active=test"}) {
            expectDisabled(runner.withPropertyValues("spring.profiles." + profiles, "cp.dev-customer.enabled=true"));
        }
    }

    private void expectDisabled(ApplicationContextRunner context) {
        context.run(ctx -> assertThat(ctx)
                .doesNotHaveBean(DevCustomerFilter.class)
                .doesNotHaveBean(DevCustomerLookup.class)
                .doesNotHaveBean(AccountApi.class)
                .doesNotHaveBean("devCustomerRepository"));
    }
}
