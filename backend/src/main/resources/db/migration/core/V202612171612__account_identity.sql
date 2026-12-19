-- Identity and login (#76, data dictionary section 4). Country already exists.
-- Account creates a CUSTOMER account and its profile in one transaction. Admins have no profile.
CREATE TABLE account (
    account_id       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email_normalized varchar(254) NOT NULL,
    calling_code     varchar(4) NOT NULL CHECK (calling_code ~ '^[+][1-9][0-9]{0,2}$'),
    national_number  varchar(12) NOT NULL CHECK (national_number ~ '^[0-9]{1,12}$'),
    phone_e164       varchar(16) GENERATED ALWAYS AS (calling_code || national_number) STORED NOT NULL,
    password_hash    text,
    auth_method      text NOT NULL CHECK (auth_method IN ('LOCAL', 'SSO')),
    role             text NOT NULL CHECK (role IN ('CUSTOMER', 'ADMIN')),
    status           text NOT NULL CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE', 'DISABLED')),
    activated_at     timestamptz,
    auth_version     bigint NOT NULL DEFAULT 1 CHECK (auth_version >= 1),
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT uq_account_email_normalized UNIQUE (email_normalized),
    CONSTRAINT uq_account_phone_e164 UNIQUE (phone_e164),
    CHECK (email_normalized <> '' AND email_normalized = lower(btrim(email_normalized))),
    CHECK ((auth_method = 'LOCAL') = (password_hash IS NOT NULL)),
    CHECK (password_hash IS NULL OR starts_with(password_hash, '$argon2id$')),
    CHECK (status <> 'ACTIVE' OR activated_at IS NOT NULL)
);

CREATE TABLE customer (
    customer_id            uuid PRIMARY KEY REFERENCES account (account_id),
    residence_country_code char(2) NOT NULL REFERENCES country (country_code),
    birthday               date NOT NULL,
    passport_ciphertext    bytea,
    avatar_object_key      text,
    updated_at             timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE sso_identity (
    sso_identity_id  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id       uuid NOT NULL UNIQUE REFERENCES account (account_id),
    provider         text NOT NULL CHECK (provider = 'GOOGLE'),
    provider_subject text NOT NULL,
    email_at_link    varchar(254) NOT NULL,
    linked_at        timestamptz NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_subject)
);

-- Token digests use the 32 bytes of SHA-256. The service supplies the expiry for each issuance.
CREATE TABLE activation_token (
    activation_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id    uuid NOT NULL REFERENCES account (account_id),
    token_hash    bytea NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    created_at    timestamptz NOT NULL DEFAULT now(),
    expires_at    timestamptz NOT NULL,
    consumed_at   timestamptz,
    CHECK (expires_at > created_at)
);

CREATE INDEX ix_activation_token_account ON activation_token (account_id);

CREATE TABLE refresh_token (
    refresh_token_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id       uuid NOT NULL REFERENCES account (account_id),
    family_id        uuid NOT NULL,
    token_hash       bytea NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    issued_at        timestamptz NOT NULL DEFAULT now(),
    expires_at       timestamptz NOT NULL,
    revoked_at       timestamptz,
    replaced_by_id   uuid UNIQUE,
    CHECK (expires_at > issued_at),
    CHECK (replaced_by_id IS NULL OR (revoked_at IS NOT NULL AND replaced_by_id <> refresh_token_id)),

    -- The leading columns support account/family revocation (#40). A replacement must
    -- belong to the same account and session and keep the original absolute expiry.
    UNIQUE (account_id, family_id, expires_at, refresh_token_id),
    FOREIGN KEY (account_id, family_id, expires_at, replaced_by_id)
        REFERENCES refresh_token (account_id, family_id, expires_at, refresh_token_id)
);

-- Rotate in one transaction: revoke the old token, insert its successor, then link the two.
CREATE UNIQUE INDEX uq_refresh_token_live_family ON refresh_token (family_id) WHERE revoked_at IS NULL;
