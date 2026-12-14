package com.roomscanner.cp.shared.error;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Turns every exception thrown by a controller into the shared {@link ErrorResponse}, so all modules answer
 * errors the same way. Modules don't need their own handlers: throw {@link ApiException} instead.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handleApi(ApiException e) {
        return ResponseEntity.status(e.status()).body(e.toResponse());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleInvalidBody(MethodArgumentNotValidException e) {
        List<ErrorResponse.FieldIssue> issues = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorResponse.FieldIssue(f.getField(), f.getDefaultMessage()))
                .toList();
        return status(HttpStatus.BAD_REQUEST,
                new ErrorResponse(CommonErrorCodes.VALIDATION_FAILED, "Some fields are not valid.", issues));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ErrorResponse> handleInvalidParameter(HandlerMethodValidationException e) {
        List<ErrorResponse.FieldIssue> issues = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(err -> new ErrorResponse.FieldIssue(
                                r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
                .toList();
        return status(HttpStatus.BAD_REQUEST,
                new ErrorResponse(CommonErrorCodes.VALIDATION_FAILED, "Some fields are not valid.", issues));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorResponse> handleMalformed(Exception e) {
        return status(HttpStatus.BAD_REQUEST,
                ErrorResponse.of(CommonErrorCodes.MALFORMED_REQUEST, "The request could not be read."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException e) {
        return status(HttpStatus.NOT_FOUND, ErrorResponse.of(CommonErrorCodes.NOT_FOUND, "Not found."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> handleMethod(HttpRequestMethodNotSupportedException e) {
        return status(HttpStatus.METHOD_NOT_ALLOWED,
                ErrorResponse.of(CommonErrorCodes.METHOD_NOT_ALLOWED, "This method is not allowed here."));
    }

    /**
     * Anything else. Spring's own web exceptions (unsupported media type, ResponseStatusException, ...) carry
     * their HTTP status, so a 4xx stays a 4xx; everything else is a 500.
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        if (e instanceof org.springframework.web.ErrorResponse springError
                && springError.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(springError.getStatusCode().value());
            String code = status == HttpStatus.NOT_FOUND ? CommonErrorCodes.NOT_FOUND
                    : status == HttpStatus.METHOD_NOT_ALLOWED ? CommonErrorCodes.METHOD_NOT_ALLOWED
                    : CommonErrorCodes.MALFORMED_REQUEST;
            return status(status, ErrorResponse.of(code, status.getReasonPhrase() + "."));
        }
        log.error("Unexpected error", e);
        return status(HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorResponse.of(CommonErrorCodes.INTERNAL_ERROR, "Something went wrong. Please try again."));
    }

    private static ResponseEntity<ErrorResponse> status(HttpStatus status, ErrorResponse body) {
        return ResponseEntity.status(status).body(body);
    }
}
