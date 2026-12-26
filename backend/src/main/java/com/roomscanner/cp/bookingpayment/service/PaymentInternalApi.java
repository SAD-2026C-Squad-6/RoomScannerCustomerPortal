package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.PaymentResponse;
import java.util.UUID;

/** What this module's controllers may ask about payments (BE-M04). */
public interface PaymentInternalApi {

    /** Opens the payment page of an order, or gives the same page back for the same key (contract 7b). */
    PaymentResponse payOrder(UUID customerId, String orderId, UUID idempotencyKey);
}
