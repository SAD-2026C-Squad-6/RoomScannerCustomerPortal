package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * Turns "where the last page stopped" into the opaque {@code cursor} text of the contract, and back. The cursor also
 * holds the customer and the filter (contract §9a), so it can't be reused for someone else or with another filter.
 */
final class NotificationCursor {

    /** The last notice of the page: the next page starts after it. */
    record After(Instant createdAt, UUID notificationId) {
    }

    private NotificationCursor() {
    }

    static String encode(UUID customerId, boolean unreadOnly, After after) {
        String text = customerId + "|" + unreadOnly + "|" + after.createdAt() + "|" + after.notificationId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Null for the first page. A cursor that was changed, or made for another customer or filter, gives 400. */
    static After decode(String cursor, UUID customerId, boolean unreadOnly) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
            if (parts.length == 4 && parts[0].equals(customerId.toString())
                    && parts[1].equals(Boolean.toString(unreadOnly))) {
                return new After(Instant.parse(parts[2]), UUID.fromString(parts[3]));
            }
        } catch (RuntimeException e) { // not Base64, not a time or not an ID: the client changed it
            // falls through to the same 400 below
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                "The cursor is not valid.", List.of(new FieldIssue("cursor", "invalid")));
    }
}
