package com.roomscanner.cp.shared.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.BDDMockito.willThrow;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** The emails as Mailtrap gets them (#35 §6), with Spring's mail sender mocked: no account or network needed. */
@ExtendWith(OutputCaptureExtension.class)
class MailtrapEmailSenderTest {

    private static final String FROM = "RoomScanner <no-reply@roomscanner.example>";

    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final EmailSender sender = new MailtrapEmailSender(mail, FROM, "mail.test", true, "user", "fixture");

    @Test
    void detectsMissingSmtpSettingsWithoutContactingTheServer() {
        assertThat(sender.deliveryUnconfigured()).isFalse();
        assertThat(new MailtrapEmailSender(mail, FROM, "mail.test", true, "", "fixture").deliveryUnconfigured()).isTrue();
        assertThat(new MailtrapEmailSender(mail, FROM, "mail.test", true, "user", " ").deliveryUnconfigured()).isTrue();
        assertThat(new MailtrapEmailSender(mail, FROM, "", false, "", "").deliveryUnconfigured()).isTrue();
        assertThat(new MailtrapEmailSender(mail, FROM, "mailpit", false, "", "").deliveryUnconfigured()).isFalse();
        verifyNoInteractions(mail);
    }

    @Test
    void theBookingConfirmationHasTheHotelReferenceDatesAndTotal() {
        sender.send("liv@example.com", EmailTemplate.BOOKING_CONFIRMED, Map.of(
                "hotelName", "Harbour Inn", "roomName", "Double Room", "checkIn", "2027-03-01",
                "checkOut", "2027-03-03", "quantity", "1", "total", "360.00 AUD", "bookingRef", "bkg_test_1"));

        SimpleMailMessage message = sent();
        assertThat(message.getFrom()).isEqualTo(FROM);
        assertThat(message.getTo()).containsExactly("liv@example.com");
        assertThat(message.getSubject()).isEqualTo("Your booking at Harbour Inn is confirmed");
        assertThat(message.getText()).contains("Booking reference: bkg_test_1", "Room: Double Room (1 room(s))",
                "Check-in: 2027-03-01", "Check-out: 2027-03-03", "Total paid: 360.00 AUD");
    }

    @Test
    void thePremiumExpiryEmailHasTheEndDateAndTheLinkToRenew() {
        sender.send("a3@example.com", EmailTemplate.PREMIUM_EXPIRED,
                Map.of("endedOn", "2028-03-20", "premiumUrl", "http://localhost:5173/premium"));

        SimpleMailMessage message = sent();
        assertThat(message.getSubject()).isEqualTo("Your RoomScanner Premium membership has ended");
        assertThat(message.getText()).contains("ended on 2028-03-20", "http://localhost:5173/premium");
    }

    @Test
    void theActivationEmailHasTheExactLinkAndNothingIsLogged(CapturedOutput output) {
        String link = "http://localhost:5173/activate?token=k3Jx-9_QmZ";

        sender.send("new@example.com", EmailTemplate.ACCOUNT_ACTIVATION, Map.of("activationUrl", link));

        SimpleMailMessage message = sent();
        assertThat(message.getTo()).containsExactly("new@example.com");
        assertThat(message.getSubject()).isEqualTo("Activate your RoomScanner account");
        assertThat(message.getText().lines()).contains(link); // alone on its line, unchanged
        assertThat(output.getAll()).doesNotContain("k3Jx-9_QmZ", "new@example.com");
    }

    @Test
    void missingDataIsRefusedInsteadOfSendingNull() {
        assertThatThrownBy(() -> sender.send("a3@example.com", EmailTemplate.PREMIUM_EXPIRED,
                Map.of("endedOn", "2028-03-20")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("premiumUrl");
        verifyNoInteractions(mail);
    }

    @Test
    void aMailServerFailureReachesTheCallerSoItCanRetry() {
        willThrow(new MailSendException("connection refused")).given(mail).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> sender.send("a3@example.com", EmailTemplate.PREMIUM_EXPIRED,
                Map.of("endedOn", "2028-03-20", "premiumUrl", "http://localhost:5173/premium")))
                .isInstanceOf(MailSendException.class);
    }

    private SimpleMailMessage sent() {
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        return message.getValue();
    }
}
