-- Premium membership (#77, data dictionary section 6). One row per annual purchase; Premium is worked out from
-- PAID periods, there is no flag on customer.
-- btree_gist lets one exclusion constraint compare the customer (=) and the period (&&) together.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE premium_subscription (
    subscription_id    uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id        uuid        NOT NULL REFERENCES customer (customer_id),
    purchase_key       uuid        NOT NULL,
    amount_minor       bigint      NOT NULL,
    currency           char(3)     NOT NULL REFERENCES currency (code),
    purchase_status    text        NOT NULL,
    starts_at          timestamptz,
    ends_at            timestamptz,
    payment_ref        text,
    failure_reason     text,
    expiry_notified_at timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT uq_premium_subscription_purchase_key UNIQUE (purchase_key),
    CONSTRAINT ck_premium_subscription_status
        CHECK (purchase_status IN ('PENDING_PAYMENT', 'PAID', 'FAILED')),
    CONSTRAINT ck_premium_subscription_price CHECK (amount_minor = 10000 AND currency = 'USD'),
    -- A period exists exactly when the purchase is paid, and it has a real length.
    CONSTRAINT ck_premium_subscription_period_when_paid
        CHECK ((purchase_status = 'PAID') = (starts_at IS NOT NULL AND ends_at IS NOT NULL)),
    CONSTRAINT ck_premium_subscription_period_order CHECK (ends_at > starts_at),
    -- activate always passes the payment reference (#34 section 4.3).
    CONSTRAINT ck_premium_subscription_paid_has_ref CHECK (purchase_status <> 'PAID' OR payment_ref IS NOT NULL),
    -- Paid periods of one customer never overlap; a renewal starts at the latest ends_at.
    CONSTRAINT ex_premium_subscription_paid_overlap
        EXCLUDE USING gist (customer_id WITH =, tstzrange(starts_at, ends_at) WITH &&)
        WHERE (purchase_status = 'PAID')
);

-- At most one purchase waiting for payment per customer.
CREATE UNIQUE INDEX uq_premium_subscription_one_pending
    ON premium_subscription (customer_id) WHERE purchase_status = 'PENDING_PAYMENT';

-- The daily expiry job: paid periods that ended and were not notified yet.
CREATE INDEX ix_premium_subscription_expiry_due
    ON premium_subscription (ends_at) WHERE purchase_status = 'PAID' AND expiry_notified_at IS NULL;
