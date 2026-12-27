-- Name the existing PostgreSQL 17 checks from V202612171612 without rewriting rows or changing their predicates.
-- Keep the old migration immutable so an already deployed database can validate its original checksum.
ALTER TABLE account RENAME CONSTRAINT account_calling_code_check TO ck_account_calling_code;
ALTER TABLE account RENAME CONSTRAINT account_national_number_check TO ck_account_national_number;
ALTER TABLE account RENAME CONSTRAINT account_auth_method_check TO ck_account_auth_method;
ALTER TABLE account RENAME CONSTRAINT account_role_check TO ck_account_role;
ALTER TABLE account RENAME CONSTRAINT account_status_check TO ck_account_status;
ALTER TABLE account RENAME CONSTRAINT account_auth_version_check TO ck_account_auth_version;
ALTER TABLE account RENAME CONSTRAINT account_email_normalized_check TO ck_account_normalized_email;
ALTER TABLE account RENAME CONSTRAINT account_check TO ck_account_method_password;
ALTER TABLE account RENAME CONSTRAINT account_password_hash_check TO ck_account_password_hash;
ALTER TABLE account RENAME CONSTRAINT account_check1 TO ck_account_active_timestamp;
ALTER TABLE sso_identity RENAME CONSTRAINT sso_identity_provider_check TO ck_sso_identity_google;
ALTER TABLE activation_token RENAME CONSTRAINT activation_token_token_hash_check TO ck_activation_token_digest;
ALTER TABLE activation_token RENAME CONSTRAINT activation_token_check TO ck_activation_token_expiry;
ALTER TABLE refresh_token RENAME CONSTRAINT refresh_token_token_hash_check TO ck_refresh_token_digest;
ALTER TABLE refresh_token RENAME CONSTRAINT refresh_token_check TO ck_refresh_token_expiry;
ALTER TABLE refresh_token RENAME CONSTRAINT refresh_token_check1 TO ck_refresh_token_rotation;

COMMENT ON COLUMN refresh_token.replaced_by_id IS
    'Rotate atomically in this order: revoke the old token, insert the successor with unchanged owner, family and expiry, then link the old token to the new one.';
