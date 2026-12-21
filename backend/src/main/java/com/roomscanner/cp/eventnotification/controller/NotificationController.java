package com.roomscanner.cp.eventnotification.controller;

import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import com.roomscanner.cp.eventnotification.service.NotificationInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The notification inbox for the signed-in customer (contract §9a, #35 §3). The rules are in the service. */
@RestController
public class NotificationController {

    private final NotificationInternalApi notifications;

    public NotificationController(NotificationInternalApi notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/notifications")
    public NotificationPage list(Principal user,
            @RequestParam(name = "unreadOnly", defaultValue = "false") boolean unreadOnly,
            @RequestParam(name = "cursor", required = false) String cursor) {
        return notifications.list(customerId(user), unreadOnly, cursor);
    }

    @PostMapping("/notifications/{notificationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(Principal user, @PathVariable("notificationId") UUID notificationId) {
        notifications.markRead(customerId(user), notificationId);
    }

    // The principal's name is the customer's ID (dev customer #29, real sign-in #82). To be replaced by the shared
    // SignedIn helper once Edward's #85 is on dev.
    private static UUID customerId(Principal user) {
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_TOKEN_INVALID", "Please sign in.");
        }
        return UUID.fromString(user.getName());
    }
}
