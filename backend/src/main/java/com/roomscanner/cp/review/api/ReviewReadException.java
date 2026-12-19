package com.roomscanner.cp.review.api;

public final class ReviewReadException extends RuntimeException {
    private final ReviewReadErrorCode code;

    public ReviewReadException(ReviewReadErrorCode code) {
        super(code.name());
        this.code = code;
    }

    public ReviewReadErrorCode code() { return code; }
}
