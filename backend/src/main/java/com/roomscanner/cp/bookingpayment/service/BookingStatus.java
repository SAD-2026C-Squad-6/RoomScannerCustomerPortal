package com.roomscanner.cp.bookingpayment.service;

/**
 * Turns what CP stores into the statuses the contract shows (7f, 7j). The tables are in
 * docs/backend/79-orders-and-bookings.md §5.
 */
final class BookingStatus {

    private BookingStatus() {
    }

    /**
     * @param orderStatus  {@code booking_order.status}
     * @param mirrorStatus {@code booking_mirror.booking_status}, or null when CP has no copy of PP's booking
     */
    static String of(String orderStatus, String mirrorStatus) {
        return switch (orderStatus) {
            case "DRAFT" -> "DRAFT";
            case "PAID", "SENT", "UNKNOWN" -> "AWAITING_PP";
            case "REJECTED" -> "REJECTED";
            // PP accepted; until its booking copy is stored the customer still waits for PP.
            case "ACCEPTED" -> mirrorStatus == null ? "AWAITING_PP" : mirrorStatus;
            default -> throw new IllegalStateException("Unknown order status: " + orderStatus);
        };
    }

    /** @param latestAttemptStatus the newest {@code payment_attempt.status}, or null when there is none */
    static String payment(String latestAttemptStatus) {
        if (latestAttemptStatus == null) {
            return "NOT_STARTED";
        }
        return switch (latestAttemptStatus) {
            case "CREATED", "PENDING", "UNKNOWN" -> "PENDING";
            case "SUCCEEDED", "FAILED" -> latestAttemptStatus;
            default -> throw new IllegalStateException("Unknown payment status: " + latestAttemptStatus);
        };
    }
}
