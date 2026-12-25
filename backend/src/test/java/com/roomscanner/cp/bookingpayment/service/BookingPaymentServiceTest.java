package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

/** "May this customer review this booking?", as Review asks it. */
class BookingPaymentServiceTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID HOTEL = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final LocalDate CHECK_IN = LocalDate.of(2027, 4, 12);
    private static final Instant NOW = Instant.parse("2027-04-10T08:00:00Z");

    private final List<String> asked = new ArrayList<>();
    private final BookingPaymentService service = new BookingPaymentService(null, new FakePartner() {
        @Override
        public Eligibility reviewEligibility(UUID customerId, String bookingRef) {
            asked.add(customerId + " " + bookingRef);
            return new Eligibility(bookingRef, customerId, HOTEL, false, CHECK_IN, "Asia/Ho_Chi_Minh",
                    "STAY_NOT_STARTED", NOW);
        }
    });

    @Test
    void theAnswerIsPassedOnUnchanged() {
        assertThat(service.checkReviewEligibility(CUSTOMER, "bkg_7")).isEqualTo(new ReviewEligibility("bkg_7",
                CUSTOMER, HOTEL, false, CHECK_IN, "Asia/Ho_Chi_Minh", "STAY_NOT_STARTED", NOW));
        assertThat(asked).containsExactly(CUSTOMER + " bkg_7");
    }

    /** The number comes from the customer's request. PostgreSQL refuses a NUL character, which would be a 500. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "a\u0000b", "bkg_7\n",
            "12345678901234567890123456789012345678901234567890123456789012345"})
    void aBookingNumberThatCannotExistIs404WithoutAsking(String bookingRef) {
        assertThatThrownBy(() -> service.checkReviewEligibility(CUSTOMER, bookingRef))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.code()).isEqualTo("NOT_FOUND");
                });
        assertThat(asked).isEmpty();
    }

    @Test
    void theLongestBookingNumberIsAsked() {
        String longest = "b".repeat(64);

        assertThat(service.checkReviewEligibility(CUSTOMER, longest).bookingRef()).isEqualTo(longest);
    }
}
