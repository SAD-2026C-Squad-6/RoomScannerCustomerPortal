package com.roomscanner.cp.eventnotification.api;

import java.util.UUID;

/** Activation email is independent of a signed-in customer's notification inbox. */
public interface ActivationQueueApi {
    /** Must join the transaction creating the activation row. */
    void enqueue(UUID activationId);

    void deliverPending(int limit);
}
