package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * "May this customer review this booking?", as Review asks it. Which booking numbers are asked at all is in
 * {@link ReviewEligibilityFacadeTest}; a yes against our own booking is in the review module's {@code ReviewFlowTest}.
 */
class BookingPaymentServiceTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID HOTEL = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final LocalDate CHECK_IN = LocalDate.of(2027, 4, 12);
    private static final Instant NOW = Instant.parse("2027-04-10T08:00:00Z");

    private final List<String> asked = new ArrayList<>();
    private final PartnerClient partner = new FakePartner() {
        @Override
        public Eligibility reviewEligibility(UUID customerId, String bookingRef) {
            asked.add(customerId + " " + bookingRef);
            return new Eligibility(bookingRef, customerId, HOTEL, false, CHECK_IN, "Asia/Ho_Chi_Minh",
                    "STAY_NOT_STARTED", NOW);
        }
    };
    private final BookingPaymentService service =
            new BookingPaymentService(null, Optional.of(new ReviewEligibilityService(partner, null)));

    @Test
    void aNoIsPassedOnUnchanged() {
        assertThat(service.checkReviewEligibility(CUSTOMER, "bkg_7")).isEqualTo(new ReviewEligibility("bkg_7",
                CUSTOMER, HOTEL, false, CHECK_IN, "Asia/Ho_Chi_Minh", "STAY_NOT_STARTED", NOW));
        assertThat(asked).containsExactly(CUSTOMER + " bkg_7");
    }
}
