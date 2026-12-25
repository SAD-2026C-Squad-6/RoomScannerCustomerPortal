package com.roomscanner.cp.eventnotification.controller;

import com.roomscanner.cp.eventnotification.dto.EventPage;
import com.roomscanner.cp.eventnotification.dto.FavoriteResponse;
import com.roomscanner.cp.eventnotification.service.EventInternalApi;
import com.roomscanner.cp.shared.security.SignedIn;
import java.security.Principal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Regional events and favourites for customers (contract 5b). The service checks Premium on every call. */
@RestController
class EventController {

    private final EventInternalApi events;

    EventController(EventInternalApi events) {
        this.events = events;
    }

    @GetMapping("/events")
    EventPage list(Principal user, @RequestParam(name = "cityId", required = false) String cityId,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "cursor", required = false) String cursor) {
        return events.listPublished(SignedIn.idOf(user), cityId, from, cursor);
    }

    @GetMapping("/events/favorites")
    EventPage favorites(Principal user, @RequestParam(name = "cursor", required = false) String cursor) {
        return events.listFavorites(SignedIn.idOf(user), cursor);
    }

    @PostMapping("/events/{eventId}/favorite")
    ResponseEntity<FavoriteResponse> favorite(Principal user, @PathVariable("eventId") UUID eventId) {
        EventInternalApi.SavedFavorite saved = events.favorite(SignedIn.idOf(user), eventId);
        return ResponseEntity.status(saved.isNew() ? HttpStatus.CREATED : HttpStatus.OK).body(saved.favorite());
    }

    @DeleteMapping("/events/{eventId}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unfavorite(Principal user, @PathVariable("eventId") UUID eventId) {
        events.unfavorite(SignedIn.idOf(user), eventId);
    }
}
