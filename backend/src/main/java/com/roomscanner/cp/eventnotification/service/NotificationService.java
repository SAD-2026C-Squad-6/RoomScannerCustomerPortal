package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.NotificationView.BookingInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.EventInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.SubscriptionInfo;
import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.InboxRow;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** The notification inbox (#35 §3 and §7). Saving and sending notices come with the rest of #88. */
@Service
class NotificationService implements NotificationInternalApi {

    static final int PAGE_SIZE = 20;
    static final String NOTIFICATION_NOT_FOUND = "NOTIFICATION_NOT_FOUND";

    /** The details saved in {@code content_snapshot}, already with the contract's field names (seed #30). */
    private record Snapshot(String title, String body, EventInfo event, String searchLink, BookingInfo booking,
            SubscriptionInfo subscription) {
    }

    private final NotificationRepository notifications;
    // Through ObjectProvider: on dev only the dev profile has a PremiumApi until Edward's #84 lands, and a missing
    // bean must not stop the app. No PremiumApi counts as "not Premium", so event notices are hidden, never shown wrongly.
    private final ObjectProvider<PremiumApi> premium;
    private final ObjectMapper json;

    NotificationService(NotificationRepository notifications, ObjectProvider<PremiumApi> premium, ObjectMapper json) {
        this.notifications = notifications;
        this.premium = premium;
        this.json = json;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPage list(UUID customerId, boolean unreadOnly, String cursor) {
        NotificationCursor.After after = NotificationCursor.decode(cursor, customerId, unreadOnly);
        boolean withEvents = isPremium(customerId);

        // One row more than a page tells us whether there is a next page.
        List<InboxRow> rows = notifications.findPage(customerId, unreadOnly, withEvents,
                after == null ? null : after.createdAt(), after == null ? null : after.notificationId(), PAGE_SIZE + 1);
        boolean hasMore = rows.size() > PAGE_SIZE;
        List<InboxRow> page = hasMore ? rows.subList(0, PAGE_SIZE) : rows;

        Map<UUID, List<SuggestedProvider>> suggestions = notifications.findSuggestions(page.stream()
                .filter(row -> NotificationKind.EVENT.name().equals(row.kind())).map(InboxRow::notificationId).toList());
        List<NotificationView> items = page.stream().map(row -> toView(row, suggestions)).toList();

        String nextCursor = null;
        if (hasMore) {
            InboxRow last = page.get(page.size() - 1);
            nextCursor = NotificationCursor.encode(customerId, unreadOnly,
                    new NotificationCursor.After(last.createdAt(), last.notificationId()));
        }
        return new NotificationPage(items, nextCursor, notifications.count(customerId, unreadOnly, withEvents));
    }

    @Override
    @Transactional
    public void markRead(UUID customerId, UUID notificationId) {
        if (!notifications.markRead(customerId, notificationId, isPremium(customerId))) {
            throw new ApiException(HttpStatus.NOT_FOUND, NOTIFICATION_NOT_FOUND, "This notification was not found.");
        }
    }

    private boolean isPremium(UUID customerId) {
        PremiumApi api = premium.getIfAvailable();
        return api != null && api.isActivePremium(customerId, Instant.now());
    }

    /** Builds the contract's notice from the row, its saved details and (for an event) its 0 to 2 suggestions. */
    private NotificationView toView(InboxRow row, Map<UUID, List<SuggestedProvider>> suggestions) {
        NotificationKind kind = NotificationKind.valueOf(row.kind());
        Snapshot details = json.readValue(row.contentSnapshot(), Snapshot.class);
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
