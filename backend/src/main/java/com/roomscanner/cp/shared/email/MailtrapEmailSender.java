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

    MailtrapEmailSender(JavaMailSender mail, @Value("${cp.mail.from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public void send(String to, EmailTemplate template, Map<String, String> data) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        // A new template must get its text here before it compiles (e.g. Account's activation email from #96).
        switch (template) {
            case BOOKING_CONFIRMED -> {
                message.setSubject("Your booking at " + need(data, "hotelName") + " is confirmed");
                message.setText("""
                        Good news: %s confirmed your booking.

                        Booking reference: %s
                        Room: %s (%s room(s))
                        Check-in: %s
                        Check-out: %s
                        Total paid: %s

                        You can see it any time under My Bookings.
                        """.formatted(need(data, "hotelName"), need(data, "bookingRef"), need(data, "roomName"),
                        need(data, "quantity"), need(data, "checkIn"), need(data, "checkOut"), need(data, "total")));
            }
            case PREMIUM_EXPIRED -> {
                message.setSubject("Your RoomScanner Premium membership has ended");
                message.setText("""
                        Your Premium membership ended on %s.

                        Renew for USD 100 a year to see regional events and get Premium discounts again:
                        %s
                        """.formatted(need(data, "endedOn"), need(data, "premiumUrl")));
            }
        }
        mail.send(message);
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
