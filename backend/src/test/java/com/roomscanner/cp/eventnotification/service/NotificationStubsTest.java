package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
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
 * The push and email stubs (#74): always there, and they log no private data. No database needed. The
 * {@code NotificationApi} stub was replaced by the real service in #88.
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificationStubsTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.roomscanner.cp", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                    pattern = ".*\\.(NotificationLoggingPusher|LoggingEmailSender)"))
    static class Stubs {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Stubs.class);

    @ParameterizedTest
    @ValueSource(strings = {"", "dev", "prod"})
    void everyProfileHasTheStubs(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile).run(ctx -> assertThat(ctx)
                .hasSingleBean(NotificationPusher.class)
                .hasSingleBean(EmailSender.class));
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

    @Test
    void theEmailSenderLogsOnlyWhichEmailItWas(CapturedOutput output) {
        runner.run(ctx -> ctx.getBean(EmailSender.class)
                .send("secret@example.com", EmailTemplate.PREMIUM_EXPIRED, Map.of("date", "secret-date")));

        assertThat(output).contains("PREMIUM_EXPIRED not sent").doesNotContain("secret");
    }
}
