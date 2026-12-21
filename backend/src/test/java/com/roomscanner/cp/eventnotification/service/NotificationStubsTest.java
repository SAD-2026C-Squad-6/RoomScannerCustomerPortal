package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * The push stub (#74): always there until the WebSocket adapter (#42), and it logs no private data. No database
 * needed. The {@code NotificationApi} and email stubs were replaced by the real classes in #88.
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificationStubsTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.roomscanner.cp", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                    pattern = ".*\\.NotificationLoggingPusher"))
    static class Stubs {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Stubs.class);

    @ParameterizedTest
    @ValueSource(strings = {"", "dev", "prod"})
    void everyProfileHasThePushStub(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile).run(ctx -> assertThat(ctx)
                .hasSingleBean(NotificationPusher.class));
    }

    @Test
    void thePusherAnswersOfflineAndNeverLogsTheText(CapturedOutput output) {
        UUID id = UUID.randomUUID();
        NotificationView notice = new NotificationView(id, NotificationKind.SUBSCRIPTION, "Secret title", "Secret body",
                Instant.parse("2026-12-19T03:00:00Z"), null, null, null, null, null,
                new NotificationView.SubscriptionInfo(LocalDate.of(2027, 12, 19)));

        runner.run(ctx -> assertThat(ctx.getBean(NotificationPusher.class).pushToCustomer(UUID.randomUUID(), notice))
                .isEqualTo(PushResult.OFFLINE));

        assertThat(output).contains("SUBSCRIPTION notice " + id).doesNotContain("Secret");
    }
}
