package com.roomscanner.cp.eventnotification.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.NotificationView.BookingInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.EventInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.SubscriptionInfo;
import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.InboxRow;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads and writes a notice's {@code content_snapshot} JSON and turns a saved notice into the contract's
 * {@link NotificationView}. Shared by the inbox and the sender, so a listed and a pushed notice always look the same.
 */
@Component
class NotificationSnapshots {

    /**
     * The details saved in {@code content_snapshot}, already with the contract's field names (seed #30). Email rows
     * also keep the {@code email} data their template needs, so sending never has to ask the other module again.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Snapshot(String title, String body, EventInfo event, String searchLink, BookingInfo booking,
            SubscriptionInfo subscription, Map<String, String> email) {
    }

    private final ObjectMapper json;

    NotificationSnapshots(ObjectMapper json) {
        this.json = json;
    }

    String write(Snapshot snapshot) {
        return json.writeValueAsString(snapshot);
    }

    Snapshot read(String contentSnapshot) {
        return json.readValue(contentSnapshot, Snapshot.class);
    }

    /** Builds the contract's notice from the row, its saved details and (for an event) its 0 to 2 suggestions. */
    NotificationView toView(InboxRow row, Map<UUID, List<SuggestedProvider>> suggestions) {
        NotificationKind kind = NotificationKind.valueOf(row.kind());
        Snapshot details = read(row.contentSnapshot());
        boolean event = kind == NotificationKind.EVENT;
        return new NotificationView(row.notificationId(), kind, details.title(), details.body(), row.createdAt(),
                row.readAt(),
                event ? details.event() : null,
                event ? suggestions.getOrDefault(row.notificationId(), List.of()) : null,
                event ? details.searchLink() : null,
                kind == NotificationKind.BOOKING ? details.booking() : null,
                kind == NotificationKind.SUBSCRIPTION ? details.subscription() : null);
    }
}
