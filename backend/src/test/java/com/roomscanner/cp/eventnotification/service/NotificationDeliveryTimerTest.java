package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.roomscanner.cp.eventnotification.api.NotificationApi;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** The 5-second timer that sends saved notices until Tài's job runner exists (#88). */
class NotificationDeliveryTimerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(NotificationApi.class, () -> mock(NotificationApi.class))
            .withUserConfiguration(NotificationDeliveryTimer.class);

    @Test
    void theTimerIsOnWhenNothingIsSet() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(NotificationDeliveryTimer.class));
    }

    @Test
    void theSettingSwitchesTheTimerOff() {
        runner.withPropertyValues("cp.notifications.delivery-timer=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(NotificationDeliveryTimer.class));
    }

    @Test
    void eachRoundSendsAtMostFiftyNotices() {
        NotificationApi notifications = mock(NotificationApi.class);

        new NotificationDeliveryTimer(notifications).sendDueNotices();

        verify(notifications).deliverPending(50);
    }
}
