package com.roomscanner.cp.review.service;

import com.roomscanner.cp.review.api.ReviewReadException;
import com.roomscanner.cp.shared.error.ApiException;
import java.util.function.Supplier;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.TransactionException;

public final class ReviewFailures {
    private ReviewFailures() {}

    public static <T> T translate(Supplier<T> call) {
        try {
            return call.get();
        } catch (ReviewReadException ex) {
            var status = switch (ex.code()) {
                case COMMENTS_CHANGED -> HttpStatus.CONFLICT;
                case REVIEW_READ_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
                case REVIEW_DATA_INTEGRITY -> HttpStatus.INTERNAL_SERVER_ERROR;
                default -> HttpStatus.BAD_REQUEST;
            };
            throw new ApiException(status, ex.code().name(), "Review request could not be completed.");
        } catch (DataAccessException | TransactionException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "REVIEW_READ_UNAVAILABLE", "Review data unavailable.");
        }
    }
}
