package com.roomscanner.cp.account.api;

import java.util.UUID;

/** Security reads current authorization through an account-owned boundary. */
public interface SessionLookup {
    boolean canRefresh(UUID accountId, UUID familyId, String cookie);
    boolean active(UUID accountId, UUID familyId, String role, long version);
}
