package com.roomscanner.cp.shared.error;

import java.util.List;

/**
 * The one error body for every 4xx/5xx response (API contract, "Shared common types": Error).
 *
 * <pre>
 * { "code": "DUPLICATE_EMAIL", "message": "This email is already registered.",
 *   "details": [ { "field": "email", "issue": "already_registered" } ] }
 * </pre>
 *
 * @param code    machine code in UPPER_SNAKE, stable once published; the frontend switches on it
 * @param message short human-readable summary
 * @param details field-level problems; an empty list when there are none
 */
public record ErrorResponse(String code, String message, List<FieldIssue> details) {

    public ErrorResponse {
        details = details == null ? List.of() : List.copyOf(details);
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, List.of());
    }

    /** One field-level problem, e.g. {@code { "field": "email", "issue": "already_registered" }}. */
    public record FieldIssue(String field, String issue) {
    }
}
