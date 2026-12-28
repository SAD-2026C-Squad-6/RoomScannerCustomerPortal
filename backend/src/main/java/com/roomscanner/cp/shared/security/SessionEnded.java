package com.roomscanner.cp.shared.security;

import java.util.UUID;

/** The SQL session revocation has already committed. */
public record SessionEnded(UUID accountId, UUID familyId) {}
