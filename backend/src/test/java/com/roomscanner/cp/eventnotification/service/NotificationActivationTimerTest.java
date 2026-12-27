package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import com.roomscanner.cp.shared.email.EmailSender;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class NotificationActivationTimerTest {
    private final ActivationQueueApi queue = mock(ActivationQueueApi.class);
    private final EmailSender sender = mock(EmailSender.class);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(ActivationQueueApi.class, () -> queue)
            .withBean(EmailSender.class, () -> sender)
            .withUserConfiguration(NotificationActivationTimer.class);

    @Test
    void staysOffUnlessEnabled() {
        runner.run(context -> assertThat(context).doesNotHaveBean(NotificationActivationTimer.class));
    }

    @Test
    void missingMailSettingsDoNotStartAWorker() {
        when(sender.deliveryUnconfigured()).thenReturn(true);
        runner.withPropertyValues("cp.notifications.activation-enabled=true").run(context -> {
            assertThat(context).hasSingleBean(NotificationActivationTimer.class);
            verify(sender).deliveryUnconfigured();
            verifyNoInteractions(queue);
        });
    }

    @Test
    void slowDeliveryHasItsOwnThread() {
        var deliveryThread = new CompletableFuture<String>();
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            deliveryThread.complete(Thread.currentThread().getName());
            release.await(10, TimeUnit.SECONDS);
            return null;
        }).when(queue).deliverPending(10);
        runner.withPropertyValues("cp.notifications.activation-enabled=true").run(context -> {
            try {
                assertThat(deliveryThread.get(15, TimeUnit.SECONDS)).startsWith("activation-mail-");
            } finally {
                release.countDown();
            }
        });
    }
}
