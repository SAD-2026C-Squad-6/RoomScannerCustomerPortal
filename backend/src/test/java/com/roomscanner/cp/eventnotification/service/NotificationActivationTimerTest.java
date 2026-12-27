package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import com.roomscanner.cp.shared.email.EmailSender;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class NotificationActivationTimerTest {
    private final ActivationQueueApi queue = mock(ActivationQueueApi.class);
    private final EmailSender sender = mock(EmailSender.class);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(ActivationQueueApi.class, () -> queue)
            .withBean(EmailSender.class, () -> sender)
            .withUserConfiguration(NotificationActivationTimer.class);

    @Test
    void staysOffUnlessEnabled(CapturedOutput output) {
        runner.run(context -> assertThat(context).doesNotHaveBean(NotificationActivationTimer.class));
        assertThat(output).doesNotContain("Activation email worker");
        verifyNoInteractions(sender, queue);
    }

    @Test
    void missingMailSettingsDoNotStartAWorker(CapturedOutput output) {
        when(sender.deliveryUnconfigured()).thenReturn(true);
        runner.withPropertyValues("cp.notifications.activation-enabled=true").run(context -> {
            assertThat(context).hasSingleBean(NotificationActivationTimer.class);
            verify(sender).deliveryUnconfigured();
            verifyNoInteractions(queue);
        });
        assertThat(output.getAll()).containsOnlyOnce("Activation email worker disabled because required SMTP settings are missing");
    }

    @Test
    void slowDeliveryHasItsOwnThread(CapturedOutput output) {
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
        assertThat(output).doesNotContain("Activation email worker disabled");
    }
}
