package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.NotificationPusher;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.PushResult;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Stand-in for {@link NotificationPusher} until the WebSocket adapter (#42) replaces it. It logs the notice's id and
 * kind, never its text, and answers {@code OFFLINE}: nobody can be connected yet.
 */
@Component
class NotificationLoggingPusher implements NotificationPusher {

    private static final Logger log = LoggerFactory.getLogger(NotificationLoggingPusher.class);

    @Override
    public PushResult pushToCustomer(UUID customerId, NotificationView notice) {
        log.info("Push stub: {} notice {}", notice.kind(), notice.notificationId());
        return PushResult.OFFLINE;
    }
}
