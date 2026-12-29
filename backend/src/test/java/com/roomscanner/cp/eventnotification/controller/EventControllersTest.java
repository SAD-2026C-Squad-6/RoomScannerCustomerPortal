package com.roomscanner.cp.eventnotification.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.eventnotification.api.EventStatus;
import com.roomscanner.cp.eventnotification.dto.EventLimits;
import com.roomscanner.cp.eventnotification.dto.EventPage;
import com.roomscanner.cp.eventnotification.dto.EventResponse;
import com.roomscanner.cp.eventnotification.dto.FavoriteResponse;
import com.roomscanner.cp.eventnotification.service.EventInternalApi;
import com.roomscanner.cp.eventnotification.service.EventInternalApi.SavedFavorite;
import com.roomscanner.cp.shared.error.ApiException;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The JSON, statuses and access rules of contract 5b. */
@WebMvcTest({EventController.class, AdminEventController.class})
class EventControllersTest {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID EVENT = UUID.fromString("2bff4741-5548-5c50-8846-5fd48e114218");
    private static final Principal USER = USER_ID::toString;
    private static final Instant START = Instant.parse("2027-04-11T17:00:00Z");
    private static final String NEW_EVENT = """
            { "name": "Festival", "cityId": "VN-VTR", "location": "Temple",
              "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z" }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    EventInternalApi events;

    @Test
    void theListHasTheContractShape() throws Exception {
        given(events.listPublished(USER_ID, "VN-VTR", START, null))
                .willReturn(new EventPage(List.of(event(true)), "next", null));

        mvc.perform(get("/events").principal(USER).param("cityId", "VN-VTR").param("from", "2027-04-11T17:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].eventId").value(EVENT.toString()))
                .andExpect(jsonPath("$.items[0].timeZone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.items[0].startsAt").value("2027-04-11T17:00:00Z"))
                .andExpect(jsonPath("$.items[0].isFavorite").value(true))
                .andExpect(jsonPath("$.nextCursor").value("next"));
    }

    @Test
    void premiumRequiredIsA403() throws Exception {
        given(events.listFavorites(USER_ID, null))
                .willThrow(new ApiException(HttpStatus.FORBIDDEN, "PREMIUM_REQUIRED", "Regional events need Premium."));
        mvc.perform(get("/events/favorites").principal(USER))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PREMIUM_REQUIRED"));
    }

    @Test
    void aNewFavouriteIs201AnExistingOne200AndRemovingIs204() throws Exception {
        FavoriteResponse favorite = new FavoriteResponse(UUID.randomUUID(), EVENT, START, START);
        given(events.favorite(USER_ID, EVENT))
                .willReturn(new SavedFavorite(true, favorite), new SavedFavorite(false, favorite));

        mvc.perform(post("/events/{id}/favorite", EVENT).principal(USER)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.notifyAt").value("2027-04-11T17:00:00Z"));
        mvc.perform(post("/events/{id}/favorite", EVENT).principal(USER)).andExpect(status().isOk());
        mvc.perform(delete("/events/{id}/favorite", EVENT).principal(USER)).andExpect(status().isNoContent());
    }

    @Test
    void onlyAnAdminCanWriteEvents() throws Exception {
        mvc.perform(json(post("/admin/events"), NEW_EVENT)).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/admin/events"), NEW_EVENT).principal(USER))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(json(put("/admin/events/{id}", EVENT), "{ \"version\": 1 }").principal(USER)).andExpect(status().isForbidden());
        verifyNoInteractions(events);
    }

    @Test
    void onlyAnAdminListsEveryEvent() throws Exception {
        given(events.listForAdmin("next")).willReturn(new EventPage(List.of(event(null)), null, null));
        mvc.perform(get("/admin/events").principal(USER)).andExpect(status().isForbidden());
        mvc.perform(admin(get("/admin/events").param("cursor", "next")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].eventId").value(EVENT.toString()))
                .andExpect(jsonPath("$.items[0].isFavorite").doesNotExist());
    }

    @Test
    void anAdminCreatesAnEventWithoutIsFavoriteInTheAnswer() throws Exception {
        given(events.create(eq(USER_ID), any())).willReturn(event(null));
        mvc.perform(admin(json(post("/admin/events"), NEW_EVENT)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.isFavorite").doesNotExist());
    }

    @Test
    void missingFieldsAreNamed() throws Exception {
        mvc.perform(admin(json(put("/admin/events/{id}", EVENT), "{ \"location\": \"Gate\" }")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("version"))
                .andExpect(jsonPath("$.details[0].issue").value("required"));
    }

    @Test
    void tooLongTextsAreRefusedBeforeTheService() throws Exception {
        String longName = "n".repeat(EventLimits.NAME + 1);
        mvc.perform(admin(json(post("/admin/events"), NEW_EVENT.replace("\"Festival\"", "\"" + longName + "\""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("name"))
                .andExpect(jsonPath("$.details[0].issue").value("too_long"));
        String longDescription = "d".repeat(EventLimits.DESCRIPTION + 1);
        mvc.perform(admin(json(put("/admin/events/{id}", EVENT),
                        "{ \"version\": 1, \"description\": \"" + longDescription + "\" }")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("description"))
                .andExpect(jsonPath("$.details[0].issue").value("too_long"));
        verifyNoInteractions(events);
    }

    @Test
    void theLongestAllowedTextsAreAccepted() throws Exception {
        given(events.create(eq(USER_ID), any())).willReturn(event(null));
        String body = NEW_EVENT.replace("\"Festival\"", "\"" + "n".repeat(EventLimits.NAME) + "\"")
                .replace("\"Temple\"", "\"" + "l".repeat(EventLimits.LOCATION) + "\"");
        mvc.perform(admin(json(post("/admin/events"), body))).andExpect(status().isCreated());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder request) {
        return request.principal(USER).with(r -> {
            r.addUserRole("ADMIN");
            return r;
        });
    }

    private static EventResponse event(Boolean isFavorite) {
        return new EventResponse(EVENT, 1, "Festival", "VN-VTR", "Asia/Ho_Chi_Minh", "Temple", START,
                START.plusSeconds(60), "", EventStatus.PUBLISHED, isFavorite);
    }
}
