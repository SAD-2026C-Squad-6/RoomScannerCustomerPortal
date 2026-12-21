package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every row of the status and payment tables in docs/backend/79-orders-and-bookings.md §5. */
class BookingStatusTest {

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "DRAFT, null, DRAFT",
            "PAID, null, AWAITING_PP",
            "SENT, null, AWAITING_PP",
            "UNKNOWN, null, AWAITING_PP",
            "REJECTED, null, REJECTED",
            "ACCEPTED, PENDING_APPROVAL, PENDING_APPROVAL",
            "ACCEPTED, CONFIRMED, CONFIRMED",
            "ACCEPTED, CANCELLED, CANCELLED",
            // PP accepted but our copy of its booking is not stored yet.
            "ACCEPTED, null, AWAITING_PP"})
    void storedStatusBecomesTheContractStatus(String orderStatus, String mirrorStatus, String expected) {
        assertThat(BookingStatus.of(orderStatus, mirrorStatus)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"SHIPPED", "''"})
    void anUnknownStoredStatusIsABug(String orderStatus) {
        assertThatThrownBy(() -> BookingStatus.of(orderStatus, null)).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "null, NOT_STARTED",
            "CREATED, PENDING",
            "PENDING, PENDING",
            "UNKNOWN, PENDING",
            "SUCCEEDED, SUCCEEDED",
            "FAILED, FAILED"})
    void latestAttemptBecomesThePaymentStatus(String attemptStatus, String expected) {
        assertThat(BookingStatus.payment(attemptStatus)).isEqualTo(expected);
    }
}
