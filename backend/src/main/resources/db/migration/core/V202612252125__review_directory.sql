-- Needs #76 customer and #75 booking_mirror. The two endpoint rows come from the environment seed.
CREATE TABLE review_shard (
    shard_no smallint PRIMARY KEY CHECK (shard_no IN (0,1)),
    host text NOT NULL CHECK (host ~ '^[a-zA-Z0-9._-]+$'),
    port integer NOT NULL CHECK (port BETWEEN 1 AND 65535),
    database_name text NOT NULL CHECK (database_name ~ '^[a-zA-Z0-9_]+$'),
    status text NOT NULL CHECK (status IN ('ACTIVE','READ_ONLY')),
    UNIQUE (host,port,database_name)
);
CREATE TABLE review_bucket_map (
    bucket smallint PRIMARY KEY CHECK (bucket BETWEEN 0 AND 127),
    shard_no smallint NOT NULL REFERENCES review_shard,
    map_version integer NOT NULL CHECK (map_version > 0)
);
CREATE TABLE review_locator (
    review_id uuid PRIMARY KEY,
    provider_id text NOT NULL,
    shard_no smallint NOT NULL REFERENCES review_shard,
    customer_id uuid NOT NULL REFERENCES customer,
    booking_ref text NOT NULL REFERENCES booking_mirror(booking_ref),
    record_state text NOT NULL CHECK (record_state IN ('ACTIVE','ARCHIVED')),
    record_version bigint NOT NULL CHECK (record_version > 0),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX review_locator_owner ON review_locator(customer_id,record_state,created_at DESC,review_id DESC);
CREATE INDEX review_locator_booking ON review_locator(booking_ref);
