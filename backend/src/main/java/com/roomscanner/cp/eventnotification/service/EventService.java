package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.EventPage;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.dto.FavoriteResponse;
import com.roomscanner.cp.eventnotification.dto.UpdateEventRequest;
import com.roomscanner.cp.eventnotification.repository.EventFavorite;
import com.roomscanner.cp.eventnotification.repository.EventFavoriteRepository;
import com.roomscanner.cp.eventnotification.repository.RegionalEvent;
import com.roomscanner.cp.eventnotification.repository.RegionalEventRepository;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regional events and favourites (#34 §5): the Premium list, favourites, the admin edits and the reminder data. */
@Service
class EventService implements EventInternalApi, EventApi {

    static final int PAGE_SIZE = 20;
    /** How long a claimed reminder belongs to one scheduler. After a crash or a failed send it is free again. */
    static final Duration CLAIM_TIME = Duration.ofMinutes(5);

    private final RegionalEventRepository events;
    private final EventFavoriteRepository favorites;
    private final PremiumApi premium;
    private final SearchApi search;
    private final Clock clock;

    @Autowired
    EventService(RegionalEventRepository events, EventFavoriteRepository favorites, PremiumApi premium,
            SearchApi search) {
        this(events, favorites, premium, search, Clock.systemUTC());
    }

    EventService(RegionalEventRepository events, EventFavoriteRepository favorites, PremiumApi premium,
            SearchApi search, Clock clock) {
        this.events = events;
        this.favorites = favorites;
        this.premium = premium;
        this.search = search;
        this.clock = clock;
    }

    // ---- Customers

    @Override
    @Transactional(readOnly = true)
    public EventPage listPublished(UUID customerId, String cityId, Instant from, String cursor) {
        Instant now = clock.instant();
        requirePremium(customerId, now);
        String city = cityId == null || cityId.isBlank() ? null : cityId;
        List<RegionalEvent> found = events.findPublished(city, from == null ? now : from,
                EventCursor.decode(cursor), PAGE_SIZE + 1);
        Set<UUID> mine = favorites.favoritesAmong(customerId, found.stream().map(RegionalEvent::eventId).toList());
        return page(found, event -> mine.contains(event.eventId()));
    }

    @Override
    @Transactional(readOnly = true)
    public EventPage listForAdmin(String cursor) {
        // null: admin answers have no isFavorite (contract 5b)
        return page(events.findNotEnded(clock.instant(), EventCursor.decode(cursor), PAGE_SIZE + 1), event -> null);
    }

    @Override
    @Transactional(readOnly = true)
    public EventPage listFavorites(UUID customerId, String cursor) {
        requirePremium(customerId, clock.instant());
        return page(events.findFavorites(customerId, EventCursor.decode(cursor), PAGE_SIZE + 1), event -> true);
    }

    @Override
    @Transactional
    public SavedFavorite favorite(UUID customerId, UUID eventId) {
        // The database keeps microseconds; cut here, so this answer and a later read show the same time.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        requirePremium(customerId, now);
        // The lock keeps the event's version and start the same until the favourite is saved.
        RegionalEvent event = events.findForShare(eventId)
                .filter(e -> e.status() == EventStatus.PUBLISHED)
                .orElseThrow(EventService::eventNotFound);
        Instant notifyAt = NotifyAtCalculator.notifyAt(event.startsAt(), search.timeZoneOf(event.cityId()), now);
        return favorites.insertIfAbsent(customerId, eventId, now, notifyAt, event.version())
                .map(saved -> new SavedFavorite(true, toResponse(saved)))
                .orElseGet(() -> new SavedFavorite(false,
                        toResponse(favorites.find(customerId, eventId).orElseThrow())));
    }

    @Override
    @Transactional
    public void unfavorite(UUID customerId, UUID eventId) {
        favorites.delete(customerId, eventId);
    }

    // ---- Admin

    @Override
    @Transactional
    public EventResponse create(UUID adminAccountId, CreateEventRequest request) {
        checkTimes(request.startsAt(), request.endsAt());
        ZoneId zone = zoneOfRequested(request.cityId());
        RegionalEvent saved = events.insert(adminAccountId, request.cityId(), request.name().strip(),
                request.description() == null ? "" : request.description(), request.location().strip(),
                request.startsAt(), request.endsAt());
        return toResponse(saved, zone, null);
    }

    @Override
    @Transactional
    public EventResponse update(UUID eventId, UpdateEventRequest request) {
        RegionalEvent current = events.find(eventId).orElseThrow(EventService::eventNotFound);
        RegionalEvent edited = new RegionalEvent(eventId,
                text("cityId", request.cityId(), current.cityId()),
                text("name", request.name(), current.name()),
                request.description() == null ? current.description() : request.description(),
                text("location", request.location(), current.location()),
                request.startsAt() == null ? current.startsAt() : request.startsAt(),
                request.endsAt() == null ? current.endsAt() : request.endsAt(),
                request.status() == null ? current.status() : request.status(),
                request.version());
        checkTimes(edited.startsAt(), edited.endsAt());
        ZoneId zone = zoneOfRequested(edited.cityId());

        RegionalEvent saved = events.update(edited).orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                "VERSION_CONFLICT", "Someone else changed this event. Reload it and try again."));
        // Every edit raises the version, and a notice is only sent when the favourite's version matches. So the
        // unsent favourites follow on every edit, not only when the start changes: else fixing a typo would silently
        // cancel their reminders.
        for (EventFavorite favorite : favorites.findUnsent(eventId)) {
            favorites.reschedule(favorite.favoriteId(),
                    NotifyAtCalculator.notifyAt(saved.startsAt(), zone, favorite.createdAt()), saved.version());
        }
        return toResponse(saved, zone, null);
    }

    // ---- Other modules (Reminder scheduler, Notifications)

    @Override
    @Transactional // finding and claiming together, so no other scheduler can take the same favourites in between
    public List<DueFavorite> claimDueFavorites(Instant now, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        List<DueFavorite> due = favorites.findDue(now, limit);
        favorites.claim(due.stream().map(DueFavorite::favoriteId).toList(), now.plus(CLAIM_TIME));
        return due;
    }

    @Override
    @Transactional
    public void markNotified(UUID favoriteId, Instant notifiedAt) {
        favorites.markNotified(favoriteId, notifiedAt);
    }

    @Override
    @Transactional // not readOnly: PostgreSQL refuses row locks in a read-only transaction
    public Optional<NotifiableFavorite> findNotifiable(UUID favoriteId, Instant now) {
        EventFavorite found = favorites.find(favoriteId).orElse(null);
        if (found == null || !premium.isActivePremium(found.customerId(), now)) {
            return Optional.empty();
        }
        // Called inside Notifications' save transaction: both locks last until the notice is saved, so an admin edit
        // or a removal waits. The event first, then the favourite, as in update(), so the two can't block each other.
        RegionalEvent event = events.findForShare(found.eventId()).orElse(null);
        // Read again: while we waited, the customer may have removed the favourite, or an edit may have rescheduled it.
        EventFavorite favorite = favorites.findForUpdate(favoriteId).orElse(null);
        if (event == null || favorite == null || event.status() != EventStatus.PUBLISHED
                || !event.endsAt().isAfter(now) || event.version() != favorite.scheduledEventVersion()) {
            return Optional.empty();
        }
        return Optional.of(new NotifiableFavorite(favoriteId, favorite.customerId(), event.eventId(), event.version(),
                event.name(), event.cityId(), event.location(), event.startsAt()));
    }

    // ---- Helpers

    private void requirePremium(UUID customerId, Instant now) {
        if (!premium.isActivePremium(customerId, now)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PREMIUM_REQUIRED", "Regional events need Premium.");
        }
    }

    // The repository was asked for one event more than a page: if it is there, there is a next page.
    private EventPage page(List<RegionalEvent> found, Function<RegionalEvent, Boolean> isFavorite) {
        boolean hasMore = found.size() > PAGE_SIZE;
        List<RegionalEvent> shown = hasMore ? found.subList(0, PAGE_SIZE) : found;
        Map<String, ZoneId> zones = new HashMap<>(); // ask once per city, not once per event
        List<EventResponse> items = shown.stream()
                .map(e -> toResponse(e, zones.computeIfAbsent(e.cityId(), search::timeZoneOf), isFavorite.apply(e)))
                .toList();
        RegionalEvent last = hasMore ? shown.getLast() : null;
        return new EventPage(items, last == null ? null
                : EventCursor.encode(new RegionalEventRepository.After(last.startsAt(), last.eventId())), null);
    }

    private ZoneId zoneOfRequested(String cityId) {
        try {
            return search.timeZoneOf(cityId);
        } catch (ApiException e) {
            if (e.status() != HttpStatus.NOT_FOUND) {
                throw e;
            }
            throw invalid("cityId", "unknown_city"); // the admin's input is wrong, not the URL
        }
    }

    private static void checkTimes(Instant startsAt, Instant endsAt) {
        if (!endsAt.isAfter(startsAt)) {
            throw invalid("endsAt", "must_be_after_startsAt");
        }
    }

    private static String text(String field, String requested, String current) {
        if (requested == null) {
            return current;
        }
        if (requested.isBlank()) {
            throw invalid(field, "required");
        }
        return requested.strip();
    }

    private static ApiException invalid(String field, String issue) {
        return new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                "Some fields are not valid.", List.of(new FieldIssue(field, issue)));
    }

    private static ApiException eventNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "This event is no longer available.");
    }

    private static FavoriteResponse toResponse(EventFavorite f) {
        return new FavoriteResponse(f.favoriteId(), f.eventId(), f.createdAt(), f.notifyAt());
    }

    private static EventResponse toResponse(RegionalEvent e, ZoneId zone, Boolean isFavorite) {
        return new EventResponse(e.eventId(), e.version(), e.name(), e.cityId(), zone.getId(), e.location(),
                e.startsAt(), e.endsAt(), e.description(), e.status(), isFavorite);
    }
}
