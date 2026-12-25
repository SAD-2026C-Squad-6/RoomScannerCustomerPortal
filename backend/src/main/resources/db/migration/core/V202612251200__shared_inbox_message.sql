-- Messages other systems sent to CP, recorded once each (#79 part 2, data dictionary section 11). A repeated id is
-- answered as a duplicate and changes nothing. GATEWAY = Stripe's webhook; PP = the partner's messages (#117).
CREATE TABLE inbox_message (
    source_system   text        NOT NULL,
    source_event_id text        NOT NULL,
    payload_hash    bytea       NOT NULL,
    payload         jsonb       NOT NULL,
    status          text        NOT NULL,
    received_at     timestamptz NOT NULL DEFAULT now(),
    processed_at    timestamptz,
    last_error      text,

    CONSTRAINT pk_inbox_message PRIMARY KEY (source_system, source_event_id),
    CONSTRAINT ck_inbox_message_source CHECK (source_system IN ('PP', 'GATEWAY')),
    CONSTRAINT ck_inbox_message_status CHECK (status IN ('RECEIVED', 'PROCESSED', 'QUARANTINED')),
    CONSTRAINT ck_inbox_message_processed CHECK ((status = 'PROCESSED') = (processed_at IS NOT NULL))
);
