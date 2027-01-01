package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Without a socket endpoint the committed inbox is the delivery channel. Retrying cannot reach a browser. */
@Component
@Profile("!live-notifications")
final class InboxOnlyPusher implements NotificationPusher {
    @Override
    public PushResult pushToCustomer(UUID customerId, NotificationView notice) {
        return PushResult.OFFLINE;
    }
}
