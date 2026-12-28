package com.roomscanner.cp.shared.partner.kafka;

/** A message that breaks the contract: its envelope, or the data in it. The text names the problem and never quotes the message. */
public class BadPartnerMessageException extends RuntimeException {

    private final String correlationId;
    private final String operation;

    BadPartnerMessageException(String problem) {
        this(problem, null, null);
    }

    BadPartnerMessageException(String problem, String correlationId, String operation) {
        super(problem);
        this.correlationId = correlationId;
        this.operation = operation;
    }

    /** The request this message belongs to, or null when even that can't be read. */
    public String correlationId() {
        return correlationId;
    }

    /** Null exactly when {@link #correlationId} is null. */
    public String operation() {
        return operation;
    }
}
