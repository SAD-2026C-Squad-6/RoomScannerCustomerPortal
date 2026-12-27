package com.roomscanner.fakepp;

/** A request PP refuses: becomes a reply with {@code ok: false} and this contract error code. */
class PartnerFailure extends RuntimeException {

    private final String code;

    PartnerFailure(String code, String message) {
        super(message);
        this.code = code;
    }

    String code() {
        return code;
    }

    static PartnerFailure invalid(String message) {
        return new PartnerFailure("INVALID_REQUEST", message);
    }

    static PartnerFailure notFound(String message) {
        return new PartnerFailure("NOT_FOUND", message);
    }
}
