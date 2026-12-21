package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.shared.error.ApiException;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** The signed-in customer's id: from the dev customer filter today, from Spring Security after #82. */
final class CurrentCustomer {

    private CurrentCustomer() {
    }

    static UUID of(Principal principal) {
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_TOKEN_INVALID", "Please log in.");
        }
        return UUID.fromString(principal.getName());
    }
}
