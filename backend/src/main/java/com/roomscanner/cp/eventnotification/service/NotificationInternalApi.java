package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import java.util.UUID;

/** What the inbox controller calls (#35 §3.2). The customer always comes from the sign-in, never from the request. */
public interface NotificationInternalApi {

    /** One page of the customer's inbox, newest first. {@code cursor} is null for the first page. */
    NotificationPage list(UUID customerId, boolean unreadOnly, String cursor);

    /**
     * Marks one of the customer's notices as read; again keeps the first time.
     *
     * @throws com.roomscanner.cp.shared.error.ApiException 404 {@code NOTIFICATION_NOT_FOUND} when the customer can't
     *         see it, the same answer for every reason, so nobody can find out which IDs exist
     */
    void markRead(UUID customerId, UUID notificationId);
}
