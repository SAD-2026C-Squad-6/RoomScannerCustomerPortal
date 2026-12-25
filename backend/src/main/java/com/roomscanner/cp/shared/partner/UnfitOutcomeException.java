package com.roomscanner.cp.shared.partner;

/** PP's news doesn't fit the contract or our order. It names the field, so PP can find the mistake. */
public class UnfitOutcomeException extends RuntimeException {

    private final String field;
    private final String issue;

    /** @param issue never the value itself: it goes into the log */
    public UnfitOutcomeException(String field, String issue) {
        super(field + " " + issue);
        this.field = field;
        this.issue = issue;
    }

    public String field() {
        return field;
    }

    public String issue() {
        return issue;
    }
}
