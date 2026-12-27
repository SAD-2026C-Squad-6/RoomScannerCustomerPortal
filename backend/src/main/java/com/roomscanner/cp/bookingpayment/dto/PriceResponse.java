package com.roomscanner.cp.bookingpayment.dto;

import com.roomscanner.cp.shared.money.Money;

/** The order's price (contract 7g): {@code total} is exactly what the payment charges. */
public record PriceResponse(Money subtotal, Money discount, Money total) {
}
