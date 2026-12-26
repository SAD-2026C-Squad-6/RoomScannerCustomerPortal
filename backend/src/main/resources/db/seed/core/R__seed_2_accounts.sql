-- Seed data 2 of 5 (#30): the test accounts. Plan: docs/data/32-seed-data-plan.md section 3.
-- now() is T in the plan, the moment of loading. A1 = liv.parker@example.com is also the dev user (#29).

-- The password of every LOCAL account is Str0ng!pass. Each hash is Argon2id with the settings on card #30.
INSERT INTO account (account_id, email_normalized, calling_code, national_number, auth_method, role, status,
                     created_at, activated_at, password_hash) VALUES
    -- A1: normal customer, has the bookings
    ('10000000-0000-4000-8000-000000000001', 'liv.parker@example.com', '+84', '912345678', 'LOCAL', 'CUSTOMER', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     '$argon2id$v=19$m=19456,t=2,p=1$yqqAaxuE83YBWOq+gGZG9Q$GGYwgTh4aTHWBYbT7aRLXbnjMMuJU1++p95TVl+AvWA'),
    -- A2: Premium customer
    ('10000000-0000-4000-8000-000000000002', 'premium@example.com', '+84', '912345602', 'LOCAL', 'CUSTOMER', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     '$argon2id$v=19$m=19456,t=2,p=1$NOsNZMX8iOoo2GEmZU4jQg$mzWOVnnmCBfr6OEAAQxoA0GdaT/TF8Uvk3D/MpmfN2U'),
    -- A3: Premium has ended
    ('10000000-0000-4000-8000-000000000003', 'expired@example.com', '+61', '412345603', 'LOCAL', 'CUSTOMER', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     '$argon2id$v=19$m=19456,t=2,p=1$g9KxmLeaU4oRgzhgC7TKDg$K9fNAqCSR6/5DDda5Zx45EA+Oba8lyPjOpnbMNdXLeg'),
    -- A4: signs in with Google, so it has no password
    ('10000000-0000-4000-8000-000000000004', 'google@example.com', '+84', '912345604', 'SSO', 'CUSTOMER', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     NULL),
    -- A5: not activated yet
    ('10000000-0000-4000-8000-000000000005', 'pending@example.com', '+84', '912345605', 'LOCAL', 'CUSTOMER', 'PENDING_ACTIVATION',
     now(), NULL,
     '$argon2id$v=19$m=19456,t=2,p=1$CmStAeemXmUTIoJ3FVvw9Q$Fd6GVAOmmlaP9QviA/XrgHtkxCA85b2XRHkHESsYvtc'),
    -- A6: for testing the login lock (the lock itself is in Redis, not here)
    ('10000000-0000-4000-8000-000000000006', 'locked@example.com', '+61', '412345606', 'LOCAL', 'CUSTOMER', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     '$argon2id$v=19$m=19456,t=2,p=1$j5CV5aUUJq2cLyRGHMX8ig$C8qGD3IML526c7WFYCOO+RDNszleY3Tl6W/NQXX7pOM'),
    -- A7: has the past stays behind the reviews
    ('10000000-0000-4000-8000-000000000007', 'reviewer@example.com', '+84', '912345607', 'LOCAL', 'CUSTOMER', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     '$argon2id$v=19$m=19456,t=2,p=1$5QUA6Gnc5duiXxHJS53XFw$aQQFY4gkMrfP7LC8RagLeaDnXQlOpklt+hhwAHTxL5E'),
    -- A8: admin
    ('10000000-0000-4000-8000-000000000008', 'admin@example.com', '+84', '912345608', 'LOCAL', 'ADMIN', 'ACTIVE',
     now() - interval '500 days', now() - interval '500 days',
     '$argon2id$v=19$m=19456,t=2,p=1$IoM2NdLuDOaGyyrgyOfyYQ$k4/7ZbAEaqFaUd3cCS4cLEPLeSh+l4obnbYa4kIBAew')
ON CONFLICT DO NOTHING;

-- The customer profile has the same id as the account. A8 is an admin, so it has none.
INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES
    ('10000000-0000-4000-8000-000000000001', 'AU', '1998-04-12'),
    ('10000000-0000-4000-8000-000000000002', 'VN', '1995-09-30'),
    ('10000000-0000-4000-8000-000000000003', 'AU', '1990-01-15'),
    ('10000000-0000-4000-8000-000000000004', 'VN', '2001-06-08'),
    ('10000000-0000-4000-8000-000000000005', 'VN', '2000-02-29'),
    ('10000000-0000-4000-8000-000000000006', 'AU', '1988-11-03'),
    ('10000000-0000-4000-8000-000000000007', 'VN', '1993-07-21')
ON CONFLICT DO NOTHING;

-- A4's Google link. The Google id is a placeholder, so a real Google sign-in does not find it.
INSERT INTO sso_identity (sso_identity_id, account_id, provider, provider_subject, email_at_link) VALUES
    ('11000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000004',
     'GOOGLE', 'seed-google-subject-a4', 'google@example.com')
ON CONFLICT DO NOTHING;

-- A5's activation link, valid for 24 hours. Only the hash is stored; the token to use in the link is the text below.
-- It has 43 characters, like the real tokens.
INSERT INTO activation_token (activation_id, account_id, token_hash, created_at, expires_at) VALUES
    ('12000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000005',
     sha256('seed-activation-token-a5-for-local-tests-00'), now(), now() + interval '24 hours')
ON CONFLICT DO NOTHING;
