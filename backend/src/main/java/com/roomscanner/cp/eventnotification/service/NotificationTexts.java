package com.roomscanner.cp.eventnotification.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The title and text of every notice, in one place so the wording is easy to change. Plain text: the frontend never
 * shows it as HTML (#35 §3.1).
 */
final class NotificationTexts {

    /** What the customer reads in the inbox. */
    record Text(String title, String body) {
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private NotificationTexts() {
    }

    static Text premiumActivated(LocalDate activeTo) {
        return new Text("Your Premium membership is active",
                "You can now see regional events and get Premium discounts, until " + DATE.format(activeTo) + ".");
    }

    static Text premiumExpired(LocalDate activeTo) {
        return new Text("Your Premium membership has ended",
                "It ended on " + DATE.format(activeTo) + ". Renew for USD 100 a year to see regional events again.");
    }
}
