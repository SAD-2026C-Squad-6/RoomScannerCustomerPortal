package com.roomscanner.cp.account.api;

import java.util.UUID;

/** Outbox callback. No account data or link material crosses the module boundary. */
public interface ActivationMailApi {
    /** False if the link has expired, been used or been replaced. Delivery failures throw. */
    boolean sendIfCurrent(UUID activationId);
}
