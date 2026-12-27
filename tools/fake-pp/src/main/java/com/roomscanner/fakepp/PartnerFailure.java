package com.roomscanner.fakepp;

import java.util.List;

/**
 * A request PP refuses: becomes a reply with {@code ok: false}, this contract error code and, for
 * {@code INVALID_REQUEST}, the wrong field in {@code details[]} (Shared rules: {@code {field, issue}}).
 */
class PartnerFailure extends RuntimeException {

    /** One wrong field, for example {@code {"field": "checkOut", "issue": "before_check_in"}}. */
    record Detail(String field, String issue) {
    }

    private final String code;
    private final List<Detail> details;

    PartnerFailure(String code, String message) {
        this(code, message, List.of());
    }

    PartnerFailure(String code, String message, List<Detail> details) {
        super(message);
        this.code = code;
        this.details = List.copyOf(details);
    }

    String code() {
        return code;
    }

    List<Detail> details() {
        return details;
    }

    /** A wrong field: {@code details[]} names it. */
    static PartnerFailure invalid(String field, String issue, String message) {
        return new PartnerFailure("INVALID_REQUEST", message, List.of(new Detail(field, issue)));
    }

    /** Wrong as a whole, no one field to name (an unknown operation, a reused messageId). */
    static PartnerFailure invalid(String message) {
        return new PartnerFailure("INVALID_REQUEST", message);
    }

    static PartnerFailure notFound(String message) {
        return new PartnerFailure("NOT_FOUND", message);
    }
}
