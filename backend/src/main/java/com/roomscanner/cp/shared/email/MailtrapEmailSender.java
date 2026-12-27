package com.roomscanner.cp.shared.email;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends our emails through Mailtrap's test inbox with Spring Mail (#35 §6). The host and login come from environment
 * variables (application.yml {@code spring.mail}), never from Git. Plain text, one subject and text per template.
 * It logs nothing: the address and the data are private. A failure is thrown, so the sender of the notice retries.
 */
@Component
class MailtrapEmailSender implements EmailSender {

    private final JavaMailSender mail;
    private final String from;
    private final boolean missingSettings;

    MailtrapEmailSender(JavaMailSender mail, @Value("${cp.mail.from}") String from,
                        @Value("${spring.mail.host:}") String host,
                        @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean authentication,
                        @Value("${spring.mail.username:}") String username,
                        @Value("${spring.mail.password:}") String password) {
        this.mail = mail;
        this.from = from;
        missingSettings = host.isBlank() || from.isBlank()
                || (authentication && (username.isBlank() || password.isBlank()));
    }

    @Override
    public boolean deliveryUnconfigured() {
        return missingSettings;
    }

    @Override
    public void send(String to, EmailTemplate template, Map<String, String> data) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        Content content = contentOf(template, data);
        message.setSubject(content.subject());
        message.setText(content.text());
        mail.send(message);
    }

    /** An email's subject line and text. */
    private record Content(String subject, String text) {
    }

    // A switch *expression* must cover every template, so a new one doesn't compile until it has its text here.
    // A switch statement would compile and send an empty email.
    private static Content contentOf(EmailTemplate template, Map<String, String> data) {
        return switch (template) {
            case BOOKING_CONFIRMED -> new Content(
                    "Your booking at " + need(data, "hotelName") + " is confirmed",
                    """
                    Good news: %s confirmed your booking.

                    Booking reference: %s
                    Room: %s (%s room(s))
                    Check-in: %s
                    Check-out: %s
                    Total paid: %s

                    You can see it any time under My Bookings.
                    """.formatted(need(data, "hotelName"), need(data, "bookingRef"), need(data, "roomName"),
                            need(data, "quantity"), need(data, "checkIn"), need(data, "checkOut"), need(data, "total")));
            case PREMIUM_EXPIRED -> new Content(
                    "Your RoomScanner Premium membership has ended",
                    """
                    Your Premium membership ended on %s.

                    Renew for USD 100 a year to see regional events and get Premium discounts again:
                    %s
                    """.formatted(need(data, "endedOn"), need(data, "premiumUrl")));
            case ACCOUNT_ACTIVATION -> new Content(
                    "Activate your RoomScanner account",
                    """
                    Welcome to RoomScanner. Open this link to activate your account:
                    %s

                    The link works once. If you didn't register, you can ignore this email.
                    """.formatted(need(data, "activationUrl")));
        };
    }

    /** A value the template needs; a missing one is a bug in the caller, so it fails instead of sending "null". */
    private static String need(Map<String, String> data, String key) {
        String value = data.get(key);
        if (value == null) {
            throw new IllegalArgumentException("Email data is missing " + key);
        }
        return value;
    }
}
