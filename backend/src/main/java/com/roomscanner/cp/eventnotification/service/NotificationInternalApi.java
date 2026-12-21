package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import java.util.UUID;

/** What the inbox controller calls (#35 §3.2). The customer always comes from the sign-in, never from the request. */
public interface NotificationInternalApi {

    /** One page of the customer's inbox, newest first. {@code cursor} is null for the first page. */
    NotificationPage list(UUID customerId, boolean unreadOnly, String cursor);
}
