package com.roomscanner.cp.eventnotification.controller;

import com.roomscanner.cp.eventnotification.dto.CreateEventRequest;
import com.roomscanner.cp.eventnotification.dto.EventPage;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.dto.UpdateEventRequest;
import com.roomscanner.cp.eventnotification.service.EventInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.SignedIn;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admins list, create, edit and cancel events (contract 5b). The role is checked here as well as in Security (#82), so these
 * calls are never open, not even while Security is not merged yet.
 */
@RestController
class AdminEventController {

    private final EventInternalApi events;

    AdminEventController(EventInternalApi events) {
        this.events = events;
    }

    /** Every event that hasn't ended, published or cancelled, 20 a page (#134: the admin page lists what it can edit). */
    @GetMapping("/admin/events")
    EventPage list(HttpServletRequest http, @RequestParam(name = "cursor", required = false) String cursor) {
        requireAdmin(http);
        return events.listForAdmin(cursor);
    }

    @PostMapping("/admin/events")
    @ResponseStatus(HttpStatus.CREATED)
    EventResponse create(HttpServletRequest http, @Valid @RequestBody CreateEventRequest request) {
        return events.create(requireAdmin(http), request);
    }

    @PutMapping("/admin/events/{eventId}")
    EventResponse update(HttpServletRequest http, @PathVariable("eventId") UUID eventId,
            @Valid @RequestBody UpdateEventRequest request) {
        requireAdmin(http);
        return events.update(eventId, request);
    }

    private static UUID requireAdmin(HttpServletRequest http) {
        UUID accountId = SignedIn.idOf(http.getUserPrincipal());
        if (!http.isUserInRole("ADMIN")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only an administrator can do this.");
        }
        return accountId;
    }
}
