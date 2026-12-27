package com.roomscanner.cp.shared.security;

import java.security.Principal;
import java.util.UUID;

public record CurrentPrincipal(UUID accountId, String role, UUID familyId) implements Principal {
    @Override
    public String getName() {
        return accountId.toString();
    }
}
