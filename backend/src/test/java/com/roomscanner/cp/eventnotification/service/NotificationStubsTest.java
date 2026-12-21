package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.BookingNoticeType;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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

/** The notification, push and email stubs (#74): always there, and they log no private data. No database needed. */
@ExtendWith(OutputCaptureExtension.class)
class NotificationStubsTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.roomscanner.cp", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                    pattern = ".*\\.(NotificationApiStub|NotificationLoggingPusher|LoggingEmailSender)"))
    static class Stubs {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Stubs.class);

    @ParameterizedTest
    @ValueSource(strings = {"", "dev", "prod"})
    void everyProfileHasTheStubs(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile).run(ctx -> assertThat(ctx)
                .hasSingleBean(NotificationApi.class)
                .hasSingleBean(NotificationPusher.class)
                .hasSingleBean(EmailSender.class));
    }

    @Test
    void everyNoticeIsAcceptedAndLoggedWithoutBookingDetails(CapturedOutput output) {
        UUID customer = UUID.randomUUID();
        UUID order = UUID.randomUUID();
        UUID favorite = UUID.randomUUID();
        UUID subscription = UUID.randomUUID();
        LocalDate day = LocalDate.of(2027, 12, 19);

        runner.run(ctx -> {
            NotificationApi notifications = ctx.getBean(NotificationApi.class);
            notifications.notifyBookingOutcome(new BookingNotice(customer, order, 1, BookingNoticeType.CONFIRMED,
                    "bkg_1", BookingStatus.CONFIRMED, null, "Secret Hotel", "Secret Room", day, day.plusDays(2), 1,
                    new Money(12000, "AUD")));
            notifications.notifyEventSuggestion(new EventSuggestionNotice(favorite, 1, List.of()));
            notifications.notifyPremiumActivated(customer, subscription, day);
            notifications.notifyPremiumExpired(customer, subscription, day);
            notifications.deliverPending(50);
        });

        assertThat(output)
                .contains("booking CONFIRMED, order " + order)
                .contains("0 suggestion(s) for favourite " + favorite)
                .contains("Premium activated, subscription " + subscription + ", until 2027-12-19")
                .contains("Premium expired, subscription " + subscription + ", on 2027-12-19")
                .doesNotContain("Secret");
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
