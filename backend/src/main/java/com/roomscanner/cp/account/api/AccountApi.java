package com.roomscanner.cp.account.api;

import java.util.Optional;
import java.util.UUID;

/** Account operations available to other modules. */
public interface AccountApi {

    /**
     * Looks up the recipient at delivery time. An empty result means there is no address to send to.
     * If the lookup fails, the exception must reach the caller so it can retry delivery.
     */
    Optional<String> emailOf(UUID customerId);
}
