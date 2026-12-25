package com.roomscanner.cp.eventnotification.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.eventnotification.api.NotificationView.SubscriptionInfo;
import com.roomscanner.cp.eventnotification.dto.NotificationPage;
import com.roomscanner.cp.eventnotification.service.NotificationInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The inbox routes over HTTP, with the service mocked: parameters, the signed-in customer and the JSON. */
@WebMvcTest(NotificationController.class)
class NotificationControllerTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final Principal SIGNED_IN = CUSTOMER::toString;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    NotificationInternalApi notifications;

    @Test
    void listsThePageOfTheSignedInCustomer() throws Exception {
        UUID id = UUID.fromString("60000000-0000-4000-8000-000000000002");
        given(notifications.list(CUSTOMER, true, "abc")).willReturn(new NotificationPage(List.of(
                new NotificationView(id, NotificationKind.SUBSCRIPTION, "Your Premium membership is active", "Welcome.",
                        Instant.parse("2027-03-20T02:10:05Z"), null, null, null, null, null,
                        new SubscriptionInfo(LocalDate.parse("2028-03-20")))), "next", 7));

        mvc.perform(get("/notifications").param("unreadOnly", "true").param("cursor", "abc").principal(SIGNED_IN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].notificationId").value(id.toString()))
                .andExpect(jsonPath("$.items[0].readAt").isEmpty())
                .andExpect(jsonPath("$.items[0].subscription.activeTo").value("2028-03-20"))
                .andExpect(jsonPath("$.items[0].booking").doesNotExist())
                .andExpect(jsonPath("$.nextCursor").value("next"))
                .andExpect(jsonPath("$.total").value(7));
    }

    @Test
    void unreadOnlyIsFalseWhenMissing() throws Exception {
        given(notifications.list(CUSTOMER, false, null)).willReturn(new NotificationPage(List.of(), null, 0));

        mvc.perform(get("/notifications").principal(SIGNED_IN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.nextCursor").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void markAsReadIs204() throws Exception {
        UUID id = UUID.fromString("60000000-0000-4000-8000-000000000005");

        mvc.perform(post("/notifications/{id}/read", id).principal(SIGNED_IN))
                .andExpect(status().isNoContent());
        verify(notifications).markRead(CUSTOMER, id);
    }

    @Test
    void markAsReadOfANoticeTheCustomerCantSeeIs404() throws Exception {
        UUID id = UUID.fromString("60000000-0000-4000-8000-000000000005");
        willThrow(new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "This notification was not found."))
                .given(notifications).markRead(CUSTOMER, id);

        mvc.perform(post("/notifications/{id}/read", id).principal(SIGNED_IN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
    }

    @Test
    void nobodySignedInIsA401() throws Exception {
        mvc.perform(get("/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
        verifyNoInteractions(notifications);
    }
}
