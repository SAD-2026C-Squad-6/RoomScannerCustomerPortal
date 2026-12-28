package com.roomscanner.cp.eventnotification.api;

import java.util.UUID;

/**
 * Asks whether an event notice may still be pushed (#35 §5.1), because the customer may have removed the favourite while
 * it waited. Asked before the notice is queued, and again by the WebSocket adapter right before sending.
 */
public interface NotificationPushEligibility {

    /** False means: don't push, the notice only stays in the inbox. Throws when the check itself can't be done. */
    boolean mayPush(UUID customerId, UUID notificationId);
}
