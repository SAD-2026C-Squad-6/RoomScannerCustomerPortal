-- Booking orders and the two delivery tables (#75, data dictionary sections 9 and 11).
-- Pay first, then book: an order is created from a partner (PP) quote before any payment.
CREATE TABLE booking_order (
    order_id                 uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id              uuid        NOT NULL REFERENCES customer (customer_id),
    provider_id              text        NOT NULL,
    room_id                  text        NOT NULL,
    quote_id                 varchar(64) NOT NULL,
    quote_expires_at         timestamptz NOT NULL,
    check_in                 date        NOT NULL,
    check_out                date        NOT NULL,
    property_time_zone       text        NOT NULL,
    quantity                 integer     NOT NULL,
    adults                   integer     NOT NULL,
    children                 integer     NOT NULL,
    membership_at_quote      text        NOT NULL,
    discount_package_id      text,
    discount_package_version integer,
    subtotal_minor           bigint      NOT NULL,
    discount_minor           bigint      NOT NULL DEFAULT 0,
    total_minor              bigint      NOT NULL,
    currency                 char(3)     NOT NULL REFERENCES currency (code),
    room_snapshot            jsonb       NOT NULL,
    status                   text        NOT NULL DEFAULT 'DRAFT',
    created_at               timestamptz NOT NULL DEFAULT now(),
    updated_at               timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT uq_booking_order_quote UNIQUE (quote_id),
    CONSTRAINT ck_booking_order_status
        CHECK (status IN ('DRAFT', 'PAID', 'SENT', 'UNKNOWN', 'ACCEPTED', 'REJECTED')),
    CONSTRAINT ck_booking_order_membership CHECK (membership_at_quote IN ('STANDARD', 'PREMIUM')),
    CONSTRAINT ck_booking_order_dates CHECK (check_out > check_in),
    CONSTRAINT ck_booking_order_guests CHECK (adults >= 1 AND children >= 0),
    CONSTRAINT ck_booking_order_quantity CHECK (quantity > 0 AND quantity <= adults + children),
    CONSTRAINT ck_booking_order_total
        CHECK (discount_minor >= 0 AND total_minor = subtotal_minor - discount_minor AND total_minor > 0),
    -- A discount package is recorded with its version, or not at all.
    CONSTRAINT ck_booking_order_package
        CHECK ((discount_package_id IS NULL) = (discount_package_version IS NULL))
);

-- My Bookings: newest first per customer.
CREATE INDEX ix_booking_order_customer ON booking_order (customer_id, created_at DESC);

-- Every Kafka request to PP. Structure only: it stays empty until the Kafka link (Sprint 4).
-- A resend keeps the same request_id (the correlationId); only attempt_count and last_sent_at change.
CREATE TABLE kafka_request (
    request_id     uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    topic          text        NOT NULL,
    reply_topic    text        NOT NULL,
    operation      text        NOT NULL,
    aggregate_type text        NOT NULL,
    aggregate_key  text        NOT NULL,
    payload        jsonb       NOT NULL,
    status         text        NOT NULL DEFAULT 'PENDING',
    attempt_count  integer     NOT NULL DEFAULT 0,
    next_retry_at  timestamptz,
    last_sent_at   timestamptz,
    replied_at     timestamptz,
    last_error     text,

    CONSTRAINT ck_kafka_request_status CHECK (status IN ('PENDING', 'REPLIED', 'FAILED')),
    CONSTRAINT ck_kafka_request_attempts CHECK (attempt_count >= 0),
    CONSTRAINT ck_kafka_request_replied CHECK ((status = 'REPLIED') = (replied_at IS NOT NULL))
);

-- The resend worker's scan.
CREATE INDEX ix_kafka_request_retry ON kafka_request (next_retry_at) WHERE status = 'PENDING';

-- Work saved in the same transaction as a business change and delivered after the commit (notices, emails,
-- commands to PP). Rows point at their source by aggregate_type + aggregate_key, so there is no foreign key.
CREATE TABLE core_outbox (
    message_id        uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type    text        NOT NULL,
    aggregate_key     text        NOT NULL,
    aggregate_version bigint      NOT NULL,
    event_type        text        NOT NULL,
    payload           jsonb       NOT NULL,
    created_at        timestamptz NOT NULL DEFAULT now(),
    available_at      timestamptz NOT NULL DEFAULT now(),
    attempt_count     integer     NOT NULL DEFAULT 0,
    delivered_at      timestamptz,
    last_error        text,

    -- The same work for the same version of the same row is saved once.
    CONSTRAINT uq_core_outbox_work UNIQUE (aggregate_type, aggregate_key, aggregate_version, event_type),
    CONSTRAINT ck_core_outbox_attempts CHECK (attempt_count >= 0)
);

-- The delivery worker's scan.
CREATE INDEX ix_core_outbox_due ON core_outbox (available_at) WHERE delivered_at IS NULL;
