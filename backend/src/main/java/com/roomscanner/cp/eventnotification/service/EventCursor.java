package com.roomscanner.cp.eventnotification.service;

import com.roomscanner.cp.eventnotification.repository.RegionalEventRepository.After;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** Turns "where the last page stopped" into the opaque {@code cursor} text of the contract, and back. */
final class EventCursor {

    private EventCursor() {
    }

    static String encode(After after) {
        String text = after.startsAt() + "|" + after.eventId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    static After decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
            return new After(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException e) { // not Base64, no "|", not a time or not an ID: the client changed it
            throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                    "The cursor is not valid.", List.of(new FieldIssue("cursor", "invalid")));
        }
    }
}
