package com.roomscanner.cp.bookingpayment.controller;

import com.roomscanner.cp.bookingpayment.dto.PayOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.PaymentResponse;
import com.roomscanner.cp.bookingpayment.service.PaymentInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.security.SignedIn;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Paying for an order (contract 7b). */
@RestController
class PaymentController {

    private static final String KEY = "Idempotency-Key";

    private final PaymentInternalApi payments;

    PaymentController(PaymentInternalApi payments) {
        this.payments = payments;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    PaymentResponse pay(Principal user, @RequestHeader(name = KEY, required = false) String key,
            @Valid @RequestBody PayOrderRequest request) {
        return payments.payOrder(SignedIn.idOf(user), request.orderId(), parseKey(key));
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
