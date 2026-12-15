package com.roomscanner.cp.shared.error;

import java.time.Duration;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

/**
 * Throw this from a service when a request breaks a business rule. {@link ApiExceptionHandler} turns it
 * into the shared {@link ErrorResponse} with the given HTTP status.
 *
 * <pre>
 * throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "This email is already registered.");
 * </pre>
 *
 * Use the codes written in the API contract for that endpoint. Add a module-specific subclass only if it
 * carries extra data.
 *
 * <p>When the client must wait before trying again (423 ACCOUNT_LOCKED, login throttling), add the wait as a
 * {@code Retry-After} header; the body stays the shared JSON:
 *
 * <pre>
 * throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Too many attempts.").retryAfter(remaining);
 * </pre>
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ErrorResponse.FieldIssue> details;
    private final HttpHeaders headers = new HttpHeaders();

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of());
    }

    public ApiException(HttpStatus status, String code, String message, List<ErrorResponse.FieldIssue> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = List.copyOf(details);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<ErrorResponse.FieldIssue> details() {
        return details;
    }

    /**
     * Adds {@code Retry-After} in whole seconds, rounded up so the client never retries too early.
     * Call it where the exception is created, before throwing.
     */
    public ApiException retryAfter(Duration wait) {
        long seconds = Math.max(1, wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0));
        headers.set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        return this;
    }

    /** Extra response headers; read-only. */
    public HttpHeaders headers() {
        return HttpHeaders.readOnlyHttpHeaders(headers);
    }

    public ErrorResponse toResponse() {
        return new ErrorResponse(code, getMessage(), details);
    }
}
