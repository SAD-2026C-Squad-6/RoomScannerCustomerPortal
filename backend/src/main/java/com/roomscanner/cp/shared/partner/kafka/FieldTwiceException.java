package com.roomscanner.cp.shared.partner.kafka;

/**
 * A field is there twice, so we can't know which value PP means. The envelope itself is fine: a listener for PP's own
 * messages can answer this one, instead of leaving PP to send it again and again.
 */
class FieldTwiceException extends BadPartnerMessageException {

    private final PartnerMessage envelope;
    private final String field;

    FieldTwiceException(PartnerMessage envelope, String field) {
        super("A field is there twice.", envelope.correlationId(), envelope.operation());
        this.envelope = envelope;
        this.field = field;
    }

    /** Its {@code data} is always JSON null, so nobody can use one of the two values by mistake. */
    PartnerMessage envelope() {
        return envelope;
    }

    /** As in {@code details[]}: {@code version} or {@code returnPayout.status}. */
    String field() {
        return field;
    }
}
