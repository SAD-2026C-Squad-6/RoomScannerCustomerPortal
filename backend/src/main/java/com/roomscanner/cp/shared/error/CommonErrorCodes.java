package com.roomscanner.cp.shared.error;

/**
 * Codes the shared handler uses for errors that don't belong to one module.
 * Module-specific codes (DUPLICATE_EMAIL, PREMIUM_REQUIRED, ...) live with their module.
 */
public final class CommonErrorCodes {

    /** 400: a field failed validation; {@code details} lists which. */
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    /** 400: the body isn't valid JSON, or a value has the wrong type. */
    public static final String MALFORMED_REQUEST = "MALFORMED_REQUEST";
    /** 404: no endpoint or resource at this path. */
    public static final String NOT_FOUND = "NOT_FOUND";
    /** 405: the path exists but not with this HTTP method. */
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    /** 500: an unexpected error; the cause is in the server log, never in the response. */
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private CommonErrorCodes() {
    }
}
