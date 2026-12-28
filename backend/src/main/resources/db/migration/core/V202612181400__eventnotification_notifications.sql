-- Notifications (#78, data dictionary section 8). One row per notice and channel: a notice that is also emailed has two.
-- The service saves the row in the caller's transaction and sends it after the commit (#35 section 7).
CREATE TABLE notification (
    notification_id      uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id          uuid        NOT NULL REFERENCES customer (customer_id),
    kind                 text        NOT NULL,
    event_id             uuid        REFERENCES regional_event (event_id),
    order_id             uuid        REFERENCES booking_order (order_id),
    subscription_id      uuid        REFERENCES premium_subscription (subscription_id),
    -- event_favorite.favorite_id. No foreign key, so the notice stays when the favourite is removed.
    favorite_instance_id uuid,
    event_version        bigint,
    channel              text        NOT NULL,
    content_snapshot     jsonb       NOT NULL,
    dedupe_key           text        NOT NULL,
    delivery_status      text        NOT NULL DEFAULT 'PENDING',
    published_at         timestamptz,
    created_at           timestamptz NOT NULL DEFAULT now(),
    delivered_at         timestamptz,
    read_at              timestamptz,

    -- The same notice is never saved twice on one channel.
    CONSTRAINT uq_notification_dedupe_key UNIQUE (dedupe_key),
    CONSTRAINT ck_notification_kind CHECK (kind IN ('EVENT', 'BOOKING', 'SUBSCRIPTION')),
    CONSTRAINT ck_notification_channel CHECK (channel IN ('IN_APP', 'EMAIL')),
    CONSTRAINT ck_notification_delivery_status
        CHECK (delivery_status IN ('PENDING', 'SENT', 'FAILED', 'SUPPRESSED')),
    -- Exactly one subject, and it is the one that kind names.
    CONSTRAINT ck_notification_subject
        CHECK ((kind = 'EVENT') = (event_id IS NOT NULL)
           AND (kind = 'BOOKING') = (order_id IS NOT NULL)
           AND (kind = 'SUBSCRIPTION') = (subscription_id IS NOT NULL)),
    -- The push check needs the favourite and the event version (#35 section 5.1).
    CONSTRAINT ck_notification_event_source
        CHECK (kind <> 'EVENT' OR (favorite_instance_id IS NOT NULL AND event_version IS NOT NULL)),
    -- An in-app notice is published when it is saved; an email never is.
    CONSTRAINT ck_notification_published_in_app CHECK ((channel = 'IN_APP') = (published_at IS NOT NULL)),
    CONSTRAINT ck_notification_read_in_app CHECK (read_at IS NULL OR channel = 'IN_APP'),
    CONSTRAINT ck_notification_sent_has_time CHECK (delivery_status <> 'SENT' OR delivered_at IS NOT NULL)
);

-- The inbox: one customer's notices, newest first. The id keeps the order fixed when two have the same time.
CREATE INDEX ix_notification_customer_newest
    ON notification (customer_id, created_at DESC, notification_id DESC);

-- The 0 to 2 places to stay in an event notice, as the partner (PP) sent them. Only EVENT notices have them
-- (service rule). provider_id is PP's own id, so there is no foreign key.
CREATE TABLE notification_suggestion (
    notification_id      uuid     NOT NULL REFERENCES notification (notification_id),
    rank                 smallint NOT NULL,
    provider_id          text     NOT NULL,
    provider_name        text     NOT NULL,
    provider_type        text     NOT NULL,
    room_name            text,
    room_type            text,
    logo_url             text,
    overall_rating       numeric(3, 2),
    nightly_amount_minor bigint   NOT NULL,
    currency             char(3)  NOT NULL REFERENCES currency (code),

    CONSTRAINT pk_notification_suggestion PRIMARY KEY (notification_id, rank),
    CONSTRAINT uq_notification_suggestion_provider UNIQUE (notification_id, provider_id),
    CONSTRAINT ck_notification_suggestion_rank CHECK (rank IN (1, 2)),
    CONSTRAINT ck_notification_suggestion_provider_type
        CHECK (provider_type IN ('RESORT', 'HOTEL', 'MOTEL_HOSTEL', 'HOMESTAY')),
    CONSTRAINT ck_notification_suggestion_room_type CHECK (room_type IN ('BUNK', 'SINGLE_TWIN', 'DOUBLE')),
    -- Null means no ratings yet.
    CONSTRAINT ck_notification_suggestion_rating CHECK (overall_rating BETWEEN 1 AND 5),
    CONSTRAINT ck_notification_suggestion_price CHECK (nightly_amount_minor > 0)
);
