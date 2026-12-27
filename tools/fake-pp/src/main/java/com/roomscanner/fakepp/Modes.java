package com.roomscanner.fakepp;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Misbehaving on purpose (plan §6), so CP's timeouts and resends can be tested without Team 11. Set at start-up with
 * {@code FAKE_PP_REPLY} and {@code FAKE_PP_EMPTY_RESULTS}, or while running with {@code POST /fake/mode}.
 */
@Component
class Modes {

    enum Reply {
        /** Answers at once. */
        NORMAL,
        /** Answers after 7 s, past CP's 5 s wait. */
        SLOW,
        /** Never answers. */
        SILENT,
        /** Ignores the first copy of each messageId and answers the resend. */
        DROP_FIRST,
        /** Does the work for the first copy but loses the reply; the resend gets the saved one. */
        LOSE_FIRST_REPLY;

        static Reply parse(String value) {
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "reply must be normal, slow, silent, drop-first or lose-first-reply, not " + value);
            }
        }

        String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    private volatile Reply reply;
    private volatile boolean replyTwice;
    private volatile boolean emptyResults;
    // The next booking.create only: NOT_FOUND or INVALID_REQUEST after payment, money returned by hand (plan §6).
    private volatile String createError;

    Modes(@Value("${fake-pp.reply:normal}") String reply,
            @Value("${fake-pp.reply-twice:false}") boolean replyTwice,
            @Value("${fake-pp.empty-results:off}") String emptyResults) {
        this.reply = Reply.parse(reply);
        this.replyTwice = replyTwice;
        this.emptyResults = onOff(emptyResults);
    }

    Reply reply() {
        return reply;
    }

    boolean replyTwice() {
        return replyTwice;
    }

    boolean emptyResults() {
        return emptyResults;
    }

    /** The error the next booking.create gets, or null. Taking it switches the mode off. */
    synchronized String takeCreateError() {
        String error = createError;
        createError = null;
        return error;
    }

    String createError() {
        return createError == null ? "none" : createError.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    synchronized void setCreateError(String value) {
        createError = switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "none" -> null;
            case "not-found" -> "NOT_FOUND";
            case "invalid-request" -> "INVALID_REQUEST";
            default -> throw new IllegalArgumentException("createError must be none, not-found or invalid-request");
        };
    }

    void setReply(Reply reply) {
        this.reply = reply;
    }

    void setReplyTwice(boolean replyTwice) {
        this.replyTwice = replyTwice;
    }

    void setEmptyResults(boolean emptyResults) {
        this.emptyResults = emptyResults;
    }

    static boolean onOff(String value) {
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "on", "true" -> true;
            case "off", "false" -> false;
            default -> throw new IllegalArgumentException("must be on or off, not " + value);
        };
    }
}
