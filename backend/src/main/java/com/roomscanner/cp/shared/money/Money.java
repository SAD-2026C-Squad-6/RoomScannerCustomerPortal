package com.roomscanner.cp.shared.money;

/**
 * The contract's {@code Money}: whole minor units (VND has none, AUD and USD have cents) and an ISO currency code.
 * Never a decimal number, so no rounding errors.
 */
public record Money(long amount, String currency) {
}
