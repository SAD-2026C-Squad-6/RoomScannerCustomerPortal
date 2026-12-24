package com.roomscanner.cp.shared.partner.kafka;

/** A message that breaks the agreed envelope. The text names the problem and never quotes the message. */
public class BadPartnerMessageException extends RuntimeException {

    BadPartnerMessageException(String problem) {
        super(problem);
    }
}
