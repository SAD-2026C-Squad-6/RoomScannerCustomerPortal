package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.shared.error.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReviewEligibilityFacadeTest {
    private final UUID owner = UUID.randomUUID();
    private final PaymentService payments = mock(PaymentService.class);
    private final ReviewEligibilityService eligibility = mock(ReviewEligibilityService.class);
    private final BookingPaymentService api = new BookingPaymentService(payments, Optional.of(eligibility));

    @Test
    void paymentOnlyProfileCannotAuthorizeReviews() {
        var disabled = new BookingPaymentService(payments, Optional.empty());
        assertThatThrownBy(() -> disabled.checkReviewEligibility(owner, "ref"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code())
                        .isEqualTo("REVIEW_ELIGIBILITY_UNAVAILABLE"));
        verifyNoInteractions(payments);
    }

    @Test
    void routesOnlyStorableReferencesAndCountsUnicodeCodePoints() {
        String limit = "🏨".repeat(64);
        for (String invalid : new String[] {null, " ", "a\0b", "bkg_7\n", "ab\tcd", "ab\u007f", limit + "a"}) {
            assertThatThrownBy(() -> api.checkReviewEligibility(owner, invalid))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code())
                            .isEqualTo("NOT_FOUND"));
        }
        verifyNoInteractions(eligibility);
        api.checkReviewEligibility(owner, limit);
        verify(eligibility).check(owner, limit);
        verifyNoInteractions(payments);
    }
}
