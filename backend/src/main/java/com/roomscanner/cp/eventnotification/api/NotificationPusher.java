package com.roomscanner.cp.eventnotification.api;

import java.util.UUID;

/** Shows a notice in the customer's open browser (#35 §5). The WebSocket adapter (#42) implements it. */
public interface NotificationPusher {

    /** Hands the notice to the customer's open connections and says what happened. */
    PushResult pushToCustomer(UUID customerId, NotificationView notice);
}
