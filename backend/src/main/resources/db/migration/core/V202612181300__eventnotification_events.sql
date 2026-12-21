-- Regional events and favourites (#77, data dictionary section 7).
-- Events are cancelled, never hard-deleted once favourited. Admin-only writes and Premium-only reads are service rules.
CREATE TABLE regional_event (
    event_id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    city_id               text        NOT NULL REFERENCES city (city_id),
    created_by_account_id uuid        NOT NULL REFERENCES account (account_id),
    name                  text        NOT NULL,
    description           text        NOT NULL,
    location              text        NOT NULL,
    starts_at             timestamptz NOT NULL,
    ends_at               timestamptz NOT NULL,
    status                text        NOT NULL DEFAULT 'PUBLISHED',
    version               bigint      NOT NULL DEFAULT 1,
    created_at            timestamptz NOT NULL DEFAULT now(),
    updated_at            timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT ck_regional_event_status CHECK (status IN ('PUBLISHED', 'CANCELLED')),
    CONSTRAINT ck_regional_event_times CHECK (ends_at > starts_at),
    CONSTRAINT ck_regional_event_version CHECK (version >= 1)
);

-- The customer's event list: published events of a city by start time.
CREATE INDEX ix_regional_event_city_start ON regional_event (city_id, starts_at) WHERE status = 'PUBLISHED';

-- A Premium customer's favourite event. It also holds the notice schedule (CP-EVENT-U03):
-- notify_at = max(created_at, 00:00 city time on the start date - 2 months - 1 day), worked out by the service.
-- Removing a favourite deletes the row; favouriting again creates a new favorite_id.
CREATE TABLE event_favorite (
    favorite_id             uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id             uuid        NOT NULL REFERENCES customer (customer_id),
    event_id                uuid        NOT NULL REFERENCES regional_event (event_id),
    created_at              timestamptz NOT NULL DEFAULT now(),
    notify_at               timestamptz NOT NULL,
    notified_at             timestamptz,
    scheduled_event_version bigint      NOT NULL,

    CONSTRAINT uq_event_favorite_customer_event UNIQUE (customer_id, event_id),
    CONSTRAINT ck_event_favorite_notify_after_created CHECK (notify_at >= created_at),
    CONSTRAINT ck_event_favorite_version CHECK (scheduled_event_version >= 1)
);

-- The reminder scheduler's scan.
CREATE INDEX ix_event_favorite_due ON event_favorite (notify_at) WHERE notified_at IS NULL;
-- Recomputing notify_at when an event's start changes.
CREATE INDEX ix_event_favorite_event ON event_favorite (event_id);
