package com.roomscanner.cp.eventnotification.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.eventnotification.api.NotificationView.BookingInfo;
import com.roomscanner.cp.eventnotification.api.NotificationView.EventInfo;
import com.roomscanner.cp.shared.dto.ProviderType;
import com.roomscanner.cp.shared.dto.RoomType;
import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** A notice as JSON has exactly the fields of the contract (§9a), as the frontend's mocks use them. */
class NotificationViewJsonTest {

    private static final UUID ID = UUID.fromString("677a8695-ede1-594d-bc08-3490246d3eca");
    private static final Instant CREATED = Instant.parse("2027-03-20T02:10:05Z");
    /** The partner's own id for a provider: a lower-case UUID, as the service saves it (Minh's PR #104 review). */
    private static final String PROVIDER_ID = "3f2b8c1e-5a4d-4e7b-9c6a-1d2e3f4a5b6c";

    private final JsonMapper json = new JsonMapper();

    @Test
    void aBookingNoticeSendsReadAtNullAndLeavesOutTheOtherKinds() {
        NotificationView notice = new NotificationView(ID, NotificationKind.BOOKING, "Booking cancelled", "Your booking…",
                CREATED, null, null, null, null,
                new BookingInfo(ID, null, BookingStatus.CANCELLED, PayoutStatus.PENDING, null), null);

        assertThat(json.readTree(json.writeValueAsString(notice))).isEqualTo(json.readTree("""
                { "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca", "kind": "BOOKING",
                  "title": "Booking cancelled", "body": "Your booking…",
                  "createdAt": "2027-03-20T02:10:05Z", "readAt": null,
                  "booking": { "orderId": "677a8695-ede1-594d-bc08-3490246d3eca", "bookingRef": null,
                               "bookingStatus": "CANCELLED", "returnPayoutStatus": "PENDING",
                               "cancellationStatus": null } }
                """));
    }

    @Test
    void anEventNoticeCarriesTheSuggestedProviders() {
        NotificationView notice = new NotificationView(ID, NotificationKind.EVENT, "Places to stay", "Near the event",
                CREATED, CREATED, new EventInfo(ID, "Harbour Lights Festival", "AU-SYD", "Circular Quay", CREATED),
                List.of(new SuggestedProvider(PROVIDER_ID, "Harborview Hostel", "https://example.com/logo.png",
                        ProviderType.MOTEL_HOSTEL, null, new Money(12000, "AUD"), "Single/Twin Bed",
                        RoomType.SINGLE_TWIN)),
                "/search?cityId=AU-SYD", null, null);

        assertThat(json.readTree(json.writeValueAsString(notice))).isEqualTo(json.readTree("""
                { "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca", "kind": "EVENT",
                  "title": "Places to stay", "body": "Near the event",
                  "createdAt": "2027-03-20T02:10:05Z", "readAt": "2027-03-20T02:10:05Z",
                  "event": { "eventId": "677a8695-ede1-594d-bc08-3490246d3eca", "name": "Harbour Lights Festival",
                             "cityId": "AU-SYD", "location": "Circular Quay", "startsAt": "2027-03-20T02:10:05Z" },
                  "suggestions": [ { "providerId": "3f2b8c1e-5a4d-4e7b-9c6a-1d2e3f4a5b6c", "name": "Harborview Hostel",
                                     "logoUrl": "https://example.com/logo.png", "type": "MOTEL_HOSTEL",
                                     "overallRating": null, "pricePerNight": { "amount": 12000, "currency": "AUD" },
                                     "roomName": "Single/Twin Bed", "roomType": "SINGLE_TWIN" } ],
                  "searchLink": "/search?cityId=AU-SYD" }
                """));
    }
}
