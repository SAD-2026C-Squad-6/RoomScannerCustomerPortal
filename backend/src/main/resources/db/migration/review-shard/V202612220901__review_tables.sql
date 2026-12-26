CREATE TABLE provider_review_state (
    provider_id text PRIMARY KEY,
    statistics_version bigint NOT NULL DEFAULT 0 CHECK (statistics_version >= 0)
);
CREATE TABLE rating_category (
    category_code text PRIMARY KEY CHECK (category_code IN ('SERVICE','FRIENDLINESS','ROOM')),
    display_name text NOT NULL
);
CREATE TABLE feedback_option (
    category_code text NOT NULL REFERENCES rating_category,
    star_group text NOT NULL CHECK (star_group IN ('LOW','MID','HIGH')),
    slot smallint NOT NULL CHECK (slot IN (1,2)),
    option_code text UNIQUE NOT NULL,
    label text NOT NULL,
    PRIMARY KEY (category_code,star_group,slot),
    CHECK (option_code = category_code || '_' || star_group || '_' || slot)
);
CREATE TABLE review (
    provider_id text NOT NULL REFERENCES provider_review_state,
    review_id uuid NOT NULL DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL,
    booking_ref text NOT NULL CHECK (length(booking_ref) BETWEEN 1 AND 64),
    overall_stars smallint NOT NULL CHECK (overall_stars BETWEEN 1 AND 5),
    comment text,
    eligibility_snapshot jsonb NOT NULL,
    record_version bigint NOT NULL DEFAULT 1 CHECK (record_version > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (provider_id,review_id),
    UNIQUE (provider_id,booking_ref)
);
CREATE INDEX review_comments ON review(provider_id,created_at DESC,review_id DESC);
CREATE TABLE review_score (
    provider_id text NOT NULL,
    review_id uuid NOT NULL,
    category_code text NOT NULL REFERENCES rating_category,
    stars smallint NOT NULL CHECK (stars BETWEEN 1 AND 5),
    star_group text GENERATED ALWAYS AS
        (CASE WHEN stars <= 2 THEN 'LOW' WHEN stars = 3 THEN 'MID' ELSE 'HIGH' END) STORED,
    PRIMARY KEY (provider_id,review_id,category_code),
    UNIQUE (provider_id,review_id,category_code,star_group),
    FOREIGN KEY (provider_id,review_id) REFERENCES review ON DELETE CASCADE
);
CREATE TABLE review_feedback (
    provider_id text NOT NULL,
    review_id uuid NOT NULL,
    category_code text NOT NULL,
    star_group text NOT NULL,
    slot smallint NOT NULL,
    PRIMARY KEY (provider_id,review_id,category_code,slot),
    FOREIGN KEY (provider_id,review_id,category_code,star_group)
        REFERENCES review_score(provider_id,review_id,category_code,star_group) ON DELETE CASCADE,
    FOREIGN KEY (category_code,star_group,slot) REFERENCES feedback_option
);
-- Validate the final state, including removal of an individual score. Archiving removes the parent too.
CREATE FUNCTION require_review_scores() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    pid text;
    rid uuid;
BEGIN
    IF TG_TABLE_NAME = 'review' THEN pid := NEW.provider_id; rid := NEW.review_id;
    ELSE pid := OLD.provider_id; rid := OLD.review_id;
    END IF;
    IF EXISTS (SELECT FROM review WHERE provider_id=pid AND review_id=rid)
       AND (SELECT count(*) FROM review_score WHERE provider_id=pid AND review_id=rid) <> 3 THEN
        RAISE EXCEPTION 'A review needs all three category scores' USING ERRCODE='23514';
    END IF;
    RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER review_needs_scores AFTER INSERT OR UPDATE ON review
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_review_scores();
CREATE CONSTRAINT TRIGGER review_keeps_scores AFTER DELETE OR UPDATE ON review_score
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_review_scores();

CREATE TABLE review_archive (
    provider_id text NOT NULL REFERENCES provider_review_state,
    review_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    booking_ref text NOT NULL,
    review_snapshot jsonb NOT NULL,
    archived_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (provider_id,review_id)
);
CREATE TABLE review_outbox (
    message_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type text NOT NULL,
    aggregate_key text NOT NULL,
    aggregate_version bigint NOT NULL,
    event_type text NOT NULL,
    payload jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    available_at timestamptz NOT NULL DEFAULT now(),
    attempt_count integer NOT NULL DEFAULT 0,
    delivered_at timestamptz,
    last_error text,
    UNIQUE(aggregate_type,aggregate_key,aggregate_version,event_type)
);
CREATE INDEX review_pending ON review_outbox(available_at) WHERE delivered_at IS NULL;
