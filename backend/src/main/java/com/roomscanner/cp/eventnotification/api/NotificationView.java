package com.roomscanner.cp.eventnotification.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * One notice as the browser gets it (contract §9a). The inbox and the live push send this same object, so a notice
 * always looks the same. Details of other kinds are left out of the JSON.
 *
 * @param readAt null while unread, and always sent
 * @param suggestions EVENT only, 0 to 2
 * @param searchLink EVENT only, {@code /search?cityId=…}
 */
public record NotificationView(
        UUID notificationId,
        NotificationKind kind,
        String title,
        String body,
        Instant createdAt,
        Instant readAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) EventInfo event,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<SuggestedProvider> suggestions,
        @JsonInclude(JsonInclude.Include.NON_NULL) String searchLink,
        @JsonInclude(JsonInclude.Include.NON_NULL) BookingInfo booking,
        @JsonInclude(JsonInclude.Include.NON_NULL) SubscriptionInfo subscription) {

    /** The event, for kind EVENT. */
    public record EventInfo(UUID eventId, String name, String cityId, String location, Instant startsAt) {}

    /**
     * The booking, for kind BOOKING. {@code bookingRef} and {@code returnPayoutStatus} can be null.
     *
     * @param cancellationStatus {@code REJECTED} only when the partner refused a cancellation, otherwise null. Always
     *     null until the cancel card
     */
    public record BookingInfo(UUID orderId, String bookingRef, BookingStatus bookingStatus,
            PayoutStatus returnPayoutStatus, String cancellationStatus) {}

    /** The membership, for kind SUBSCRIPTION. */
    public record SubscriptionInfo(LocalDate activeTo) {}
}
