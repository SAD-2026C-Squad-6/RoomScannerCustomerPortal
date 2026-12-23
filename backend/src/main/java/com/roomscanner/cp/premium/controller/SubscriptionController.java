package com.roomscanner.cp.premium.controller;

import com.roomscanner.cp.premium.dto.PurchaseResponse;
import com.roomscanner.cp.premium.dto.SubscriptionStatusResponse;
import com.roomscanner.cp.premium.service.PremiumInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.security.SignedIn;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Premium membership (contract 5a). The price is fixed, so buying sends no body. */
@RestController
class SubscriptionController {

    private static final String KEY = "Idempotency-Key";

    private final PremiumInternalApi premium;

    SubscriptionController(PremiumInternalApi premium) {
        this.premium = premium;
    }

    @GetMapping("/subscriptions/me")
    SubscriptionStatusResponse mine(Principal user) {
        return premium.statusOf(SignedIn.idOf(user));
    }

    @PostMapping("/subscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    PurchaseResponse buy(Principal user, @RequestHeader(name = KEY, required = false) String key) {
        return premium.startPurchase(SignedIn.idOf(user), parseKey(key));
    }

    private static UUID parseKey(String key) {
        if (key == null || key.isBlank()) {
            throw invalidKey("required");
        }
        try {
            return UUID.fromString(key.strip());
        } catch (IllegalArgumentException e) {
            throw invalidKey("invalid_format");
        }
    }

    private static ApiException invalidKey(String issue) {
        return new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                "The Idempotency-Key header must be a UUID.", List.of(new FieldIssue(KEY, issue)));
    }
}
