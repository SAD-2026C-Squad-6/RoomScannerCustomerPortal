package com.roomscanner.cp.shared.email;

/** The emails we send, with the {@code data} each one needs (#35 §6). */
public enum EmailTemplate {
    /** Hotel, room, check-in, check-out, number of rooms, total, booking reference. */
    BOOKING_CONFIRMED,
    /** The date Premium ended, link to the Premium page. */
    PREMIUM_EXPIRED,
    /** Account supplies activationUrl. Never log the URL or its one-use credential. */
    ACCOUNT_ACTIVATION
}
