package com.roomscanner.cp.eventnotification.api;

/** What happened to the booking. Only {@code CONFIRMED} also sends an email (#35 §4). */
public enum BookingNoticeType {
    CONFIRMED,
    CANCELLED,
    REJECTED,
    PAYOUT_SUCCEEDED,
    PAYOUT_FAILED
}
