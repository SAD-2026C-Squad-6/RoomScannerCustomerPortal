package com.roomscanner.cp.shared.error;

import java.util.List;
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
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ErrorResponse.FieldIssue> details;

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

    public ErrorResponse toResponse() {
        return new ErrorResponse(code, getMessage(), details);
    }
}
