package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.bookingpayment.repository.ReviewBookingRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@Profile("reviews")
class ReviewEligibilityService {
    private final PartnerClient partner;
    private final ReviewBookingRepository bookings;

    ReviewEligibilityService(PartnerClient partner, ReviewBookingRepository bookings) {
        this.partner = partner;
        this.bookings = bookings;
    }

    ReviewEligibility check(UUID owner, String ref) {
        // Wait for PP before opening a local transaction or touching either review shard.
        var answer = partner.reviewEligibility(owner, ref);
        if (answer == null || !owner.equals(answer.customerId()) || !ref.equals(answer.bookingRef())
                || Boolean.TRUE.equals(answer.eligible()) && (answer.providerId() == null
                || !bookings.matches(owner, ref, answer.providerId(), answer.eligibleFrom(), answer.timeZone()))) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REVIEW_ELIGIBILITY_UNAVAILABLE",
                    "Cannot confirm eligibility.");
        }
        return new ReviewEligibility(ref, owner, answer.providerId(), answer.eligible(),
                answer.eligibleFrom(), answer.timeZone(), answer.reason(), answer.checkedAt());
    }
}
