package com.roomscanner.cp.shared.error;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.util.List;
import org.apache.tomcat.util.http.fileupload.FileUploadException;
import org.apache.tomcat.util.http.fileupload.MultipartStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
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

    @ExceptionHandler({org.springframework.dao.DataAccessException.class,
            org.springframework.transaction.TransactionException.class})
    ResponseEntity<ErrorResponse> unavailable(Exception failure, jakarta.servlet.http.HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/auth/") || path.startsWith("/customers/me")) {
            // Even a DataAccessException can escape during commit. AuthService handles known rollbacks.
            if (path.equals("/auth/refresh")) {
                return status(HttpStatus.SERVICE_UNAVAILABLE,
                        ErrorResponse.of("REFRESH_OUTCOME_UNKNOWN", "Please sign in again."));
            }
            String code = path.startsWith("/auth/") ? "AUTH_DEPENDENCY_UNAVAILABLE" : "PROFILE_DEPENDENCY_UNAVAILABLE";
            return status(HttpStatus.SERVICE_UNAVAILABLE, ErrorResponse.of(code, "Service temporarily unavailable."));
        }
        return status(HttpStatus.INTERNAL_SERVER_ERROR, ErrorResponse.of("INTERNAL_ERROR", "Unexpected server error."));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorResponse> oversizedUpload() {
        return status(HttpStatus.PAYLOAD_TOO_LARGE, ErrorResponse.of("FILE_TOO_LARGE", "Upload too large."));
    }

    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    ResponseEntity<ErrorResponse> multipartFailure(org.springframework.web.multipart.MultipartException failure) {
        // Tomcat also uses IOException for malformed multipart syntax. Look past any parser
        // wrapper so a real storage failure (such as a full temporary volume) remains a 5xx.
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(failure);
        boolean invalidForm = failure.contains(org.apache.coyote.BadRequestException.class)
                || cause instanceof FileUploadException
                || cause instanceof MultipartStream.MalformedStreamException
                || cause instanceof MultipartStream.IllegalBoundaryException;
        if (!invalidForm && (cause instanceof IOException || cause instanceof IllegalStateException)) {
            // The avatar is currently the only upload. Before adding another upload endpoint,
            // select its own dependency code here instead of returning a profile error for every form.
            log.warn("Multipart processing unavailable ({})", cause.getClass().getSimpleName());
            return status(HttpStatus.SERVICE_UNAVAILABLE,
                    ErrorResponse.of("PROFILE_DEPENDENCY_UNAVAILABLE", "Upload temporarily unavailable."));
        }
        return status(HttpStatus.BAD_REQUEST, ErrorResponse.of("VALIDATION_FAILED", "Expected one file."));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handleApi(ApiException e) {
        return response(e.status(), e.code()).headers(e.headers()).body(e.toResponse());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleInvalidBody(MethodArgumentNotValidException e) {
        List<ErrorResponse.FieldIssue> issues = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorResponse.FieldIssue(f.getField(), f.getDefaultMessage()))
                .toList();
        return status(HttpStatus.BAD_REQUEST,
                new ErrorResponse(CommonErrorCodes.VALIDATION_FAILED, "Some fields are not valid.", issues));
    }

    private static final List<Class<? extends Annotation>> NAMED_PARAMETERS =
            List.of(RequestParam.class, PathVariable.class, RequestHeader.class, CookieValue.class);

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ErrorResponse> handleInvalidParameter(HandlerMethodValidationException e) {
        if (e.isForReturnValue()) {
            // Our own answer broke its constraints: a server bug, not the client's fault. Don't show the rule.
            log.error("A controller returned a value that fails its own validation", e);
            return status(HttpStatus.INTERNAL_SERVER_ERROR,
                    ErrorResponse.of(CommonErrorCodes.INTERNAL_ERROR, "Something went wrong. Please try again."));
        }
        List<ErrorResponse.FieldIssue> issues = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(err -> new ErrorResponse.FieldIssue(
                                clientName(r.getMethodParameter()), err.getDefaultMessage())))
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
        // e.getHeaders() carries "Allow" with the supported methods (RFC 9110 §15.5.6: a 405 must send it).
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).headers(e.getHeaders())
                .body(ErrorResponse.of(CommonErrorCodes.METHOD_NOT_ALLOWED, "This method is not allowed here."));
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
            return ResponseEntity.status(status).headers(springError.getHeaders())
                    .body(ErrorResponse.of(code, status.getReasonPhrase() + "."));
        }
        log.error("Unexpected error", e);
        return status(HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorResponse.of(CommonErrorCodes.INTERNAL_ERROR, "Something went wrong. Please try again."));
    }

    /**
     * The name the client used: {@code @RequestParam("commentsLimit") int limit} reports {@code commentsLimit},
     * not the Java name {@code limit}. Falls back to the Java name when none is declared.
     */
    private static String clientName(MethodParameter parameter) {
        MergedAnnotations annotations = MergedAnnotations.from(parameter.getParameterAnnotations());
        for (Class<? extends Annotation> type : NAMED_PARAMETERS) {
            MergedAnnotation<? extends Annotation> annotation = annotations.get(type);
            if (annotation.isPresent() && !annotation.getString("name").isEmpty()) {
                return annotation.getString("name");
            }
        }
        return parameter.getParameterName();
    }

    private static ResponseEntity<ErrorResponse> status(HttpStatus status, ErrorResponse body) {
        return response(status, body.code()).body(body);
    }

    private static ResponseEntity.BodyBuilder response(HttpStatus status, String code) {
        var response = ResponseEntity.status(status);
        // A minimum wait, not permission to replay an upload whose database commit may have succeeded.
        if (status == HttpStatus.SERVICE_UNAVAILABLE && "PROFILE_DEPENDENCY_UNAVAILABLE".equals(code)) {
            response.header(HttpHeaders.RETRY_AFTER, "1");
        }
        return response;
    }
}
