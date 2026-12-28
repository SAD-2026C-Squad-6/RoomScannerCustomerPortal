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
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class InboxOnlyPusherTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(InboxOnlyPusher.class);

    @ParameterizedTest
    @ValueSource(strings = {"", "dev", "prod"})
    void ordinaryProfilesUseTheInbox(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile).run(ctx -> assertThat(ctx)
                .hasSingleBean(NotificationPusher.class));
    }

    @Test
    void theFullStackExcludesTheInboxOnlyPusher() {
        runner.withPropertyValues("spring.profiles.active=reviews,live-notifications,test-data")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(NotificationPusher.class));
    }

    @Test
    void thePusherAnswersOfflineWithoutLoggingTheNotice(CapturedOutput output) {
        UUID id = UUID.randomUUID();
        NotificationView notice = new NotificationView(id, NotificationKind.SUBSCRIPTION, "Secret title", "Secret body",
                Instant.parse("2026-12-19T03:00:00Z"), null, null, null, null, null,
                new NotificationView.SubscriptionInfo(LocalDate.of(2027, 12, 19)));

        runner.run(ctx -> assertThat(ctx.getBean(NotificationPusher.class).pushToCustomer(UUID.randomUUID(), notice))
                .isEqualTo(PushResult.OFFLINE));

        assertThat(output).doesNotContain(id.toString(), "Secret");
    }
}
