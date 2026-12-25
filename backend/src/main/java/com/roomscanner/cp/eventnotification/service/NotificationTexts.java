package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.shared.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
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

    /** A favourited event is coming up, with 0 to 2 places to stay. */
    static Text eventSuggestion(String eventName, String location, int places) {
        String body = switch (places) {
            case 0 -> "Search for places to stay near " + location + ".";
            case 1 -> "A top-rated place to stay near " + location + ".";
            default -> "Two top-rated places to stay near " + location + ".";
        };
        return new Text(eventName + " is coming up", body);
    }

    /** The partner did not cancel the booking the customer wanted to cancel. */
    static Text cancellationRefused(String hotel) {
        return new Text("Your booking was not cancelled",
                hotel + " could not cancel your booking any more, so it stays as it is.");
    }

    /** One text per booking outcome. A cancelled or rejected paid booking also says what happens to the money. */
    static Text booking(BookingNotice notice) {
        String hotel = notice.hotelName();
        String moneyBack = switch (notice.returnPayoutStatus()) {
            case null -> "";
            case PENDING -> " Your money is on its way back.";
            case SUCCEEDED -> " Your money has been returned.";
            case FAILED -> " Returning your money failed. Our team will look into it.";
        };
        return switch (notice.type()) {
            case CONFIRMED -> new Text("Your booking is confirmed", hotel + " confirmed your booking from "
                    + DATE.format(notice.checkIn()) + " to " + DATE.format(notice.checkOut()) + ".");
            case CANCELLED -> new Text("Your booking was cancelled",
                    "Your booking at " + hotel + " was cancelled." + moneyBack);
            case REJECTED -> new Text("Your booking was not accepted",
                    hotel + " could not accept your booking." + moneyBack);
            case PAYOUT_SUCCEEDED -> new Text("Your money has been returned",
                    "We returned " + money(notice.total()) + " for your booking at " + hotel + ".");
            case PAYOUT_FAILED -> new Text("We could not return your money",
                    "Returning the money for your booking at " + hotel + " failed. Our team will look into it.");
        };
    }

    /** "1,500,000 VND" or "189.00 AUD": the amount in minor units, with the currency's own number of decimals. */
    static String money(Money money) {
        int decimals = Currency.getInstance(money.currency()).getDefaultFractionDigits();
        BigDecimal amount = BigDecimal.valueOf(money.amount(), decimals);
        return String.format(Locale.ENGLISH, "%,." + decimals + "f %s", amount, money.currency());
    }
}
