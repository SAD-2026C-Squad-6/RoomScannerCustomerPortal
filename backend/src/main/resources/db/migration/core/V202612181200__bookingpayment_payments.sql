-- Payments, commands to PP, CP's copy of PP's booking, and return payouts (#75, data dictionary section 9).
-- Rules that compare two rows stay in the service (#79): an order's request fields are frozen once a payment exists,
-- a payment copies the order's total, and a CREATE command needs a SUCCEEDED payment.

-- One payment against the sandbox gateway, for a booking order or a Premium purchase, never both.
CREATE TABLE payment_attempt (
    payment_id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id            uuid        REFERENCES booking_order (order_id),
    subscription_id     uuid        REFERENCES premium_subscription (subscription_id),
    gateway             text        NOT NULL,
    gateway_payment_ref text,
    checkout_session_id text,
    checkout_expires_at timestamptz,
    idempotency_key     uuid        NOT NULL,
    amount_minor        bigint      NOT NULL,
    currency            char(3)     NOT NULL REFERENCES currency (code),
    status              text        NOT NULL DEFAULT 'CREATED',
    failure_reason      text,
    created_at          timestamptz NOT NULL DEFAULT now(),
    succeeded_at        timestamptz,

    CONSTRAINT uq_payment_attempt_gateway_ref UNIQUE (gateway_payment_ref),
    CONSTRAINT uq_payment_attempt_checkout_session UNIQUE (checkout_session_id),
    CONSTRAINT uq_payment_attempt_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payment_attempt_status
        CHECK (status IN ('CREATED', 'PENDING', 'UNKNOWN', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_payment_attempt_one_target CHECK (num_nonnulls(order_id, subscription_id) = 1),
    CONSTRAINT ck_payment_attempt_checkout_pair CHECK ((checkout_session_id IS NULL) = (checkout_expires_at IS NULL)),
    CONSTRAINT ck_payment_attempt_succeeded
        CHECK (status <> 'SUCCEEDED' OR (gateway_payment_ref IS NOT NULL AND succeeded_at IS NOT NULL)),
    CONSTRAINT ck_payment_attempt_amount CHECK (amount_minor > 0),
    -- Premium is always USD 100; a booking's amount is copied from its order by the service.
    CONSTRAINT ck_payment_attempt_premium_price
        CHECK (subscription_id IS NULL OR (amount_minor = 10000 AND currency = 'USD'))
);

-- Only one open or successful attempt per order and per subscription; a FAILED one can be retried.
CREATE UNIQUE INDEX uq_payment_attempt_open_order
    ON payment_attempt (order_id) WHERE status IN ('CREATED', 'PENDING', 'UNKNOWN', 'SUCCEEDED');
CREATE UNIQUE INDEX uq_payment_attempt_open_subscription
    ON payment_attempt (subscription_id) WHERE status IN ('CREATED', 'PENDING', 'UNKNOWN', 'SUCCEEDED');

-- A CP -> PP request about an order (create or cancel). A timeout leaves it UNKNOWN; it is resent, never duplicated.
CREATE TABLE booking_command (
    command_id        uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id          uuid        NOT NULL REFERENCES booking_order (order_id),
    kind              text        NOT NULL,
    request_id        uuid        REFERENCES kafka_request (request_id),
    status            text        NOT NULL DEFAULT 'QUEUED',
    response_snapshot jsonb,
    failure_code      text,
    created_at        timestamptz NOT NULL DEFAULT now(),
    resolved_at       timestamptz,

    -- UNIQUE makes the link to kafka_request one-to-one (R23).
    CONSTRAINT uq_booking_command_request UNIQUE (request_id),
    CONSTRAINT ck_booking_command_kind CHECK (kind IN ('CREATE', 'CANCEL')),
    CONSTRAINT ck_booking_command_status CHECK (status IN ('QUEUED', 'SENT', 'UNKNOWN', 'ACCEPTED', 'REJECTED'))
);

-- One CREATE per order ever; one CANCEL still waiting at a time.
CREATE UNIQUE INDEX uq_booking_command_one_create ON booking_command (order_id) WHERE kind = 'CREATE';
CREATE UNIQUE INDEX uq_booking_command_one_open_cancel
    ON booking_command (order_id) WHERE kind = 'CANCEL' AND status IN ('QUEUED', 'SENT', 'UNKNOWN');

-- CP's copy of PP's booking once PP accepts it. Only newer partner versions are applied (service).
CREATE TABLE booking_mirror (
    booking_ref          varchar(64) PRIMARY KEY,
    order_id             uuid        NOT NULL REFERENCES booking_order (order_id),
    booking_status       text        NOT NULL,
    partner_version      bigint      NOT NULL,
    original_payment_ref text        NOT NULL,
    cancelled_by         text,
    confirmed_at         timestamptz,
    cancelled_at         timestamptz,
    synced_at            timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT uq_booking_mirror_order UNIQUE (order_id),
    CONSTRAINT ck_booking_mirror_status CHECK (booking_status IN ('PENDING_APPROVAL', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_booking_mirror_cancelled_by CHECK (cancelled_by IN ('CUSTOMER', 'RECEPTIONIST')),
    CONSTRAINT ck_booking_mirror_confirmed CHECK (booking_status <> 'CONFIRMED' OR confirmed_at IS NOT NULL),
    CONSTRAINT ck_booking_mirror_cancelled
        CHECK (booking_status <> 'CANCELLED' OR (cancelled_at IS NOT NULL AND cancelled_by IS NOT NULL))
);

-- Money PP pays back to the customer after a cancellation or a rejection after payment (not a refund).
-- booking_ref is NULL when PP rejected the paid order, because no booking was created.
CREATE TABLE return_payout (
    return_payout_id uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id       uuid        NOT NULL REFERENCES payment_attempt (payment_id),
    booking_ref      varchar(64) REFERENCES booking_mirror (booking_ref),
    payout_ref       text,
    amount_minor     bigint      NOT NULL,
    currency         char(3)     NOT NULL REFERENCES currency (code),
    status           text        NOT NULL,
    failure_reason   text,
    partner_version  bigint      NOT NULL,
    updated_at       timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT uq_return_payout_payout_ref UNIQUE (payout_ref),
    CONSTRAINT ck_return_payout_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_return_payout_succeeded CHECK (status <> 'SUCCEEDED' OR payout_ref IS NOT NULL),
    CONSTRAINT ck_return_payout_amount CHECK (amount_minor > 0)
);

-- At most one payout in progress or paid per original payment.
CREATE UNIQUE INDEX uq_return_payout_one_live
    ON return_payout (payment_id) WHERE status IN ('PENDING', 'SUCCEEDED');
