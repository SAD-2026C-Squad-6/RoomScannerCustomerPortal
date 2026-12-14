package com.roomscanner.cp.account.service;

import java.util.Optional;
import java.util.UUID;

/** Account's development-only lookup. A missing or inactive seed must never grant an identity. */
public interface DevCustomerLookup {
    Optional<UUID> activeCustomerId();
}
