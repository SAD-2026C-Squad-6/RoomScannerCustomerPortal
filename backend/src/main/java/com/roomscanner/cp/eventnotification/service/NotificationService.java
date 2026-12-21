package com.roomscanner.cp.eventnotification.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.BookingNoticeType;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.NotificationView.BookingInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.EventInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.SubscriptionInfo;
import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.InboxRow;
import com.roomscanner.cp.eventnotification.repository.NotificationRepository.NewNotice;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Notifications (#35): the inbox, and the real {@link NotificationApi} that saves the notices other modules ask for.
 * Sending comes with the rest of #88.
 */
@Service
class NotificationService implements NotificationInternalApi, NotificationApi {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    static final int PAGE_SIZE = 20;
    static final String NOTIFICATION_NOT_FOUND = "NOTIFICATION_NOT_FOUND";
    static final String IN_APP = "IN_APP";
    static final String EMAIL = "EMAIL";

    /**
     * The details saved in {@code content_snapshot}, already with the contract's field names (seed #30). Email rows
     * also keep the {@code email} data their template needs, so sending never has to ask the other module again.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record Snapshot(String title, String body, EventInfo event, String searchLink, BookingInfo booking,
            SubscriptionInfo subscription, Map<String, String> email) {
    }

    private final NotificationRepository notifications;
    // Through ObjectProvider: on dev only the dev profile has a PremiumApi until Edward's #84 lands, and a missing
    // bean must not stop the app. No PremiumApi counts as "not Premium", so event notices are hidden, never shown wrongly.
    private final ObjectProvider<PremiumApi> premium;
    // Also through ObjectProvider: on dev only the dev profile has an EventApi until Edward's #85 lands.
    private final ObjectProvider<EventApi> events;
    private final ObjectMapper json;

    NotificationService(NotificationRepository notifications, ObjectProvider<PremiumApi> premium,
            ObjectProvider<EventApi> events, ObjectMapper json) {
        this.notifications = notifications;
        this.premium = premium;
        this.events = events;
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

    @Override
    public void deliverPending(int limit) {
        // Sending comes next in #88. Until then saved notices wait as PENDING outbox rows and show in the inbox.
    }

    /** Premium has started: an inbox notice only. Saved in the caller's transaction. */
    @Override
    @Transactional
    public void notifyPremiumActivated(UUID customerId, UUID subscriptionId, LocalDate activeTo) {
        NotificationTexts.Text text = NotificationTexts.premiumActivated(activeTo);
        saveIfNew(subscriptionNotice(customerId, subscriptionId, IN_APP, "PREMIUM_ACTIVATED",
                new Snapshot(text.title(), text.body(), null, null, null, new SubscriptionInfo(activeTo), null)));
    }

    /** Premium has ended and was not renewed: an inbox notice and an email. Saved in the caller's transaction. */
    @Override
    @Transactional
    public void notifyPremiumExpired(UUID customerId, UUID subscriptionId, LocalDate activeTo) {
        NotificationTexts.Text text = NotificationTexts.premiumExpired(activeTo);
        SubscriptionInfo subscription = new SubscriptionInfo(activeTo);
        saveIfNew(subscriptionNotice(customerId, subscriptionId, IN_APP, "PREMIUM_EXPIRED",
                new Snapshot(text.title(), text.body(), null, null, null, subscription, null)));
        saveIfNew(subscriptionNotice(customerId, subscriptionId, EMAIL, "PREMIUM_EXPIRED",
                new Snapshot(text.title(), text.body(), null, null, null, subscription,
                        Map.of("endedOn", activeTo.toString()))));
    }

    /**
     * A booking has news: an inbox notice, and for {@code CONFIRMED} also the confirmation email. Each outcome version
     * of the order is one notice. Saved in the caller's transaction.
     */
    @Override
    @Transactional
    public void notifyBookingOutcome(BookingNotice notice) {
        NotificationTexts.Text text = NotificationTexts.booking(notice);
        BookingInfo booking = new BookingInfo(notice.orderId(), notice.bookingRef(), notice.bookingStatus(),
                notice.returnPayoutStatus());
        saveIfNew(bookingNotice(notice, IN_APP,
                new Snapshot(text.title(), text.body(), null, null, booking, null, null)));
        if (notice.type() == BookingNoticeType.CONFIRMED) {
            // What the BOOKING_CONFIRMED email shows (#35 §6).
            Map<String, String> email = Map.of(
                    "hotelName", notice.hotelName(), "roomName", notice.roomName(),
                    "checkIn", notice.checkIn().toString(), "checkOut", notice.checkOut().toString(),
                    "quantity", Integer.toString(notice.quantity()),
                    "total", NotificationTexts.money(notice.total()), "bookingRef", notice.bookingRef());
            saveIfNew(bookingNotice(notice, EMAIL,
                    new Snapshot(text.title(), text.body(), null, null, booking, null, email)));
        }
    }

    /**
     * The partner's places to stay for a favourited event: an inbox notice only. Saved only if Events still says this
     * favourite may be notified, for the same event version; otherwise the answer is late and dropped (#35 §4). The
     * customer and the event come from Events, never from the partner's message. Saved in the caller's transaction.
     *
     * @throws IllegalStateException when there is no {@code EventApi}, so the caller tries again later
     */
    @Override
    @Transactional
    public void notifyEventSuggestion(EventSuggestionNotice notice) {
        EventApi eventApi = events.getIfAvailable();
        if (eventApi == null) {
            throw new IllegalStateException("No EventApi yet: the event suggestion can't be checked, try again later.");
        }
        Optional<NotifiableFavorite> found = eventApi.findNotifiable(notice.favoriteId(), Instant.now());
        if (found.isEmpty() || found.get().eventVersion() != notice.eventVersion()) {
            log.info("Event suggestion for favourite {} dropped: no longer notifiable or a late answer",
                    notice.favoriteId());
            return;
        }
        NotifiableFavorite favorite = found.get();
        List<SuggestedProvider> providers = checkedSuggestions(notice.providers());
        NotificationTexts.Text text = NotificationTexts.eventSuggestion(favorite.name(), favorite.location(),
                providers.size());
        EventInfo event = new EventInfo(favorite.eventId(), favorite.name(), favorite.cityId(), favorite.location(),
                favorite.startsAt());
        Snapshot snapshot = new Snapshot(text.title(), text.body(), event, "/search?cityId=" + favorite.cityId(), null,
                null, null);
        NewNotice newNotice = new NewNotice(favorite.customerId(), NotificationKind.EVENT.name(), favorite.eventId(),
                null, null, favorite.favoriteId(), favorite.eventVersion(), IN_APP, json.writeValueAsString(snapshot),
                dedupeKey(favorite.customerId(), IN_APP,
                        "EVENT:" + favorite.favoriteId() + ":" + favorite.eventVersion()));
        saveIfNew(newNotice).ifPresent(id -> {
            for (int i = 0; i < providers.size(); i++) {
                notifications.insertSuggestion(id, i + 1, providers.get(i));
            }
        });
    }

    /**
     * The partner's suggestions that are safe to save, at most 2, in the partner's order. A bad one is skipped with a
     * warning instead of failing the table's checks, which would cancel the caller's whole transaction (Minh, PR #104).
     */
    private List<SuggestedProvider> checkedSuggestions(List<SuggestedProvider> fromPartner) {
        List<SuggestedProvider> checked = new ArrayList<>();
        for (SuggestedProvider p : fromPartner == null ? List.<SuggestedProvider>of() : fromPartner) {
            String problem = problemWith(p, checked);
            if (problem != null) {
                log.warn("Skipped a suggested place to stay from the partner: {}", problem);
            } else if (checked.size() < 2) {
                // Provider IDs are UUIDs: stored in the one lower-case form, so a repeat is always found.
                checked.add(new SuggestedProvider(UUID.fromString(p.providerId()).toString(), p.name(), p.logoUrl(),
                        p.type(), p.overallRating(), p.pricePerNight(), p.roomName(), p.roomType()));
            }
        }
        return checked;
    }

    /** What is wrong with this suggestion, or null when it can be saved. */
    private String problemWith(SuggestedProvider p, List<SuggestedProvider> alreadyChecked) {
        if (p == null || p.providerId() == null || !isUuid(p.providerId())) {
            return "the provider ID is not a UUID";
        }
        String id = UUID.fromString(p.providerId()).toString();
        if (alreadyChecked.stream().anyMatch(c -> c.providerId().equals(id))) {
            return "the provider is listed twice";
        }
        if (p.name() == null || p.name().isBlank() || p.type() == null) {
            return "the name or type is missing";
        }
        if (p.pricePerNight() == null || p.pricePerNight().amount() <= 0
                || !notifications.isKnownCurrency(p.pricePerNight().currency())) {
            return "the price is missing, not above zero, or in an unknown currency";
        }
        if (p.overallRating() != null && (p.overallRating().compareTo(BigDecimal.ONE) < 0
                || p.overallRating().compareTo(BigDecimal.valueOf(5)) > 0)) {
            return "the rating is not between 1 and 5";
        }
        return null;
    }

    private static boolean isUuid(String text) {
        try {
            UUID.fromString(text);
            return text.length() == 36; // UUID.fromString also accepts short forms such as "1-2-3-4-5"
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private NewNotice bookingNotice(BookingNotice notice, String channel, Snapshot snapshot) {
        return new NewNotice(notice.customerId(), NotificationKind.BOOKING.name(), null, notice.orderId(), null, null,
                null, channel, json.writeValueAsString(snapshot),
                dedupeKey(notice.customerId(), channel, "BOOKING:" + notice.orderId() + ":" + notice.version()));
    }

    private NewNotice subscriptionNotice(UUID customerId, UUID subscriptionId, String channel, String what,
            Snapshot snapshot) {
        return new NewNotice(customerId, NotificationKind.SUBSCRIPTION.name(), null, null, subscriptionId, null, null,
                channel, json.writeValueAsString(snapshot), dedupeKey(customerId, channel, what + ":" + subscriptionId));
    }

    /**
     * Saves the notice unless it was saved before, and then queues it for sending with one outbox row. A notice that
     * existed gets nothing more, so a repeated call never sends twice (#35 §7). Empty when it existed.
     */
    private Optional<UUID> saveIfNew(NewNotice notice) {
        Optional<UUID> id = notifications.insertIfNew(notice);
        id.ifPresent(saved -> notifications.insertOutbox(saved,
                IN_APP.equals(notice.channel()) ? "SEND_IN_APP" : "SEND_EMAIL"));
        return id;
    }

    /** Customer, channel and what happened: the same notice always gets the same key (#35 §4). */
    private static String dedupeKey(UUID customerId, String channel, String what) {
        return customerId + ":" + channel + ":" + what;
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
