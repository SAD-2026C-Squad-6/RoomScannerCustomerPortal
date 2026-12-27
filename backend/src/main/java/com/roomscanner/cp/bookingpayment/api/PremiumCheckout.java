package com.roomscanner.cp.bookingpayment.api;

import java.time.Instant;

/**
 * @param checkoutUrl       where to send the browser
 * @param checkoutExpiresAt unpaid by this time means the purchase fails
 */
public record PremiumCheckout(String checkoutUrl, Instant checkoutExpiresAt) {
}
