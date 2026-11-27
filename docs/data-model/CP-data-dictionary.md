# RoomScanner Customer Portal — Data Model & Data Dictionary

**Team 12 · Milestone 1 (M1-D01 / M1-P01)** · Last updated: 2026-11-27 · Diagram: [`CP-ERD.drawio`](CP-ERD.drawio)
**Owner:** Huỳnh Ngọc Tài · **Authors:** Huỳnh Ngọc Tài, Trương Kiếm Minh · **Reviewers:** each other (Ngọc Tài ↔ Kiếm Minh), per board issue #3
**Aligned with:** `docs/api-contract/` (revision of 2026-11-27) and Provider Portal (Group 10) draft v1.0, 20 Nov 2026. Decisions agreed with PP: [`PP-agreement-notes.md`](../api-contract/PP-agreement-notes.md).

**Size:** 22 core tables + 8 review-shard tables = **30 CP tables**, plus 4 Provider Portal reference boxes · **249 columns** · **48 relationships**.

## Contents
1. [Decision log](#1-decision-log)
2. [Stores and modules](#2-stores-and-modules)
3. [Key rules](#3-key-rules)
4. [Tables](#4-tables)
5. [Relationship register](#5-relationship-register) — incl. [How the tables connect](#how-the-tables-connect)
6. [Decisions with PP and open items](#6-decisions-with-pp-and-open-items)
7. [Deliberately out of scope](#7-deliberately-out-of-scope)

---

## 1. Decision log

| # | Decision | Why |
|---|---|---|
| D1 | **Spring Boot + PostgreSQL.** Supabase (hosted Postgres) for development; **Dockerized PostgreSQL** for the M2 deployment. | DEP-M02 requires all databases to be Dockerized; Supabase is plain Postgres, so the schema is identical in both. *(Changed from the earlier draft, which assumed a JavaScript backend.)* |
| D2 | **No shared database with Provider Portal.** PP IDs (`provider_id`, `room_id`, `quote_id`, `booking_ref`) are opaque `text` references with no SQL FK. | Each team owns its data (Common §7); the two systems talk only through the API contract. |
| D3 | **Reviews are the sharded Primary Resource:** one core DB + **two review shard DBs**, routed by `provider_id`. | BE-M07; one provider's reviews and statistics live on one shard, so rating stats read a single shard (CP-RATING-U02). |
| D4 | **Email and phone are both unique.** | Login accepts either identifier (CP-LOGIN-S01), so each must resolve to exactly one account. |
| D5 | **Countries: Australia + Vietnam.** Money = integer minor units + currency. Rooms priced/charged in the property's currency (AUD or VND); **Premium = USD 100** (10000). | Matches the SRS fixed Premium price; no FX rates stored — the gateway handles card-side conversion. |
| D6 | **Quote → pay → book.** `booking_order` holds PP's quote; `payment_attempt` must succeed before a `booking_command` CREATE. | CP-MONEY-M01 / PP-MONEY-M01; PP-DISCOUNT-S02 (PP calculates the discount). Contract §7a–7c. |
| D7 | **Money back = `return_payout`**, a separate provider→customer payout, recorded from PP's replies. | PP-MONEY-M02/M03 — not a refund of the original charge; cancellation and payout status are separate. |
| D8 | **Membership is derived** from PAID `premium_subscription` periods, not stored as a flag. | No expiry job; the entitlement check is `starts_at <= now < ends_at` (CP-SUB-S02). |
| D9 | **Google SSO + refresh tokens** (`sso_identity`, `refresh_token`); access-token revocation and lockout stay in Redis. | Locked scope: CP-REG-U01/U02, CP-LOGIN-U01/U02; CP-LOGIN-M04 needs a dedicated Redis. |
| D10 | **Durable messaging:** `kafka_request` (correlation + resend), `inbox_message` (dedupe incoming), `core_outbox` / `review_outbox` (same-transaction delivery). | INT-U01–U03 Kafka evidence; nothing is lost or double-applied on crashes or retries. |
| D11 | **City IDs** (`VN-HCM`, `AU-SYD` …): `city` is a copy of PP's city list; events have **`ends_at`** and a **`version`**. | Shared with PP search/events; `ends_at` tells whether an event is ongoing (CP-EVENT-U03). |
| D12 | **18 fixed feedback codes** (`SERVICE_HIGH_1` …) seeded on each shard, same as the contract catalogue. | CP-RATING-M02; composite FKs stop a low-star option being attached to a high-star score. |
| D13 | **Wire format follows Group 10:** camelCase JSON and one Kafka topic pair per portal (`kafka_request.operation` says what was asked). Database columns stay snake_case. | Decision A9 with PP; the API contract is renamed, the tables are not. |

---

## 2. Stores and modules

| Store | Technology | Tables |
|---|---|---|
| **Core DB** | PostgreSQL (Supabase dev / Docker deploy) | *Identity:* `account`, `sso_identity`, `customer`, `activation_token`, `refresh_token`<br>*Reference:* `country`, `currency`, `city`<br>*Membership:* `premium_subscription`<br>*Events:* `regional_event`, `event_favorite`<br>*Notifications:* `notification`, `notification_suggestion`<br>*Booking:* `booking_order`, `payment_attempt`, `booking_command`, `booking_mirror`, `return_payout`<br>*Reviews routing:* `review_locator`<br>*Integration:* `core_outbox`, `inbox_message`, `kafka_request` |
| **Review shard 0 and shard 1** | PostgreSQL, identical schema on each shard | *Reviews:* `provider_review_state`, `rating_category`, `feedback_option`, `review`, `review_score`, `review_feedback`, `review_archive`, `review_outbox` |
| **Provider Portal (Group 10)** | Their database — shown only as reference boxes | *Provider Portal:* `pp_provider`, `pp_room`, `pp_quote`, `pp_booking` |
| **Auth Redis** (dedicated) | Redis | `revoked:{jti}`, `login-fail:{account_id}`, `login-lock:{account_id}` (CP-LOGIN-M02–M04) |
| **Cache Redis** | Redis | `rating:{provider_id}:{statistics_version}` — rating stats, 60 s TTL (BE-M08) |
| **Object storage** | S3-compatible | resized avatars, referenced by `customer.avatar_object_key` (CP-PROFILE-M01) |

---

## 3. Key rules

- **Review sharding (BE-M07, CP-RATING-U02).** `bucket = sha256(provider_id) mod 128`; a versioned bucket map assigns buckets to shard 0 or shard 1. All review tables carry `provider_id`, so a provider's reviews, scores, feedback, archive and statistics stay on one shard. `review_locator` (core) lets "my reviews" query only the shards that hold the customer's reviews — no scanning all shards.
- **Booking flow (contract §7).** 1) PP quote → `booking_order` (DRAFT) · 2) `payment_attempt` SUCCEEDED → order PAID · 3) `booking_command` CREATE (+ `kafka_request`) → PP reply creates `booking_mirror` (PENDING_APPROVAL) · 4) PP outcomes (via `inbox_message`) update `booking_mirror` / `return_payout` only when their version is newer; a REJECTED outcome (paid order refused, no `booking_ref`) sets the order REJECTED and creates a `return_payout` with no `booking_ref` · 5) each outcome creates a `notification` (real-time + confirmation email).
- **Booking display groups (CP-BOOK-S02).** Derived, not stored. **Pending & Active** = paid, not cancelled, today < check_out · **Not Reviewed** = confirmed, stay started, no ACTIVE `review_locator` row · **Past** = reviewed and today > check_out; cancelled and rejected orders are also shown here (team decision — the SRS groups do not cover them).
- **Event notification timing (CP-EVENT-U03).** `notify_at = max(favorited_at, starts_at − 2 months)`. If the event is ongoing or starts within 2 months, notify immediately; otherwise a scheduler sends it at `notify_at`. Editing other event fields does not retrigger; `notified_at` prevents repeats. Recipients must still be active Premium and still favoriting.
- **Rating statistics (CP-RATING-M03).** Overall and each subcategory: average + count (+ 1–5 histogram). Per feedback code: `percent = reviews selecting it ÷ reviews with that subcategory × 100`; reviews selecting nothing still count. Archived reviews are excluded. Cached in Redis by `statistics_version`.
- **Review deletion (CP-RATING-S04).** One shard transaction: copy review + scores + feedback into `review_archive`, delete the active rows, bump `statistics_version`, write a `review_outbox` event so core marks the locator ARCHIVED.
- **Retries and duplicates (INT-U02/U03).** Outgoing Kafka requests are tracked in `kafka_request` and resent until a correlated reply arrives. Incoming PP messages are recorded in `inbox_message`; a repeated id is acknowledged as `duplicate`. Payments reuse their `idempotency_key`, so a retry never charges twice.

---

## 4. Tables

Columns are NOT NULL unless *Null* = yes. Keys: **PK** primary · **FK** foreign key (same database) · **UQ** unique · **UQ1** grouped unique (columns marked UQ1 are unique together) · **REF** logical reference, no SQL FK. ★ = added for our locked scope.

### Core database

#### `account`
*Identity* — Login identity for customers and admins. One row per person; unique email AND unique phone so either identifier resolves to exactly one account.  
**Requirements:** CP-REG-S01–S03, M01–M03; CP-LOGIN-S01, M01–M03; REG-U02 (SSO has no local password)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `account_id` | `uuid` | PK |  | gen_random_uuid() |
| `email_normalized` | `varchar(254)` | UQ |  | lower-cased; CP-REG-M02 pattern |
| `calling_code` | `varchar(4)` |  |  | e.g. '+84', '+61' |
| `national_number` | `varchar(12)` |  |  | digits only, < 13 (CP-REG-M03) |
| `phone_e164` | `varchar(16)` | UQ |  | generated: calling_code || national_number |
| `password_hash` | `text` |  | yes | Argon2id/bcrypt; NULL for SSO accounts |
| `auth_method` | `text` |  |  | 'LOCAL' | 'SSO' |
| `role` | `text` |  |  | 'CUSTOMER' | 'ADMIN' (public sign-up is always CUSTOMER) |
| `status` | `text` |  |  | 'PENDING_ACTIVATION' | 'ACTIVE' | 'DISABLED' |
| `activated_at` | `timestamptz` |  | yes |  |
| `auth_version` | `bigint` |  |  | default 1; bump on password/security change to invalidate tokens |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `(auth_method = 'LOCAL') = (password_hash IS NOT NULL)` · `status <> 'ACTIVE' OR activated_at IS NOT NULL` · `role IN ('CUSTOMER','ADMIN')`

**Enforced by:** DB: unique email/phone, checks. Service: email/password/phone validation (also in UI), Redis lockout.

#### `sso_identity` ★
*Identity* — Links an account to its Google identity (the squad-selected SSO provider). The provider subject, not the email, identifies the user.  
**Requirements:** CP-REG-U01/U02; CP-LOGIN-U01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `sso_identity_id` | `uuid` | PK |  | gen_random_uuid() |
| `account_id` | `uuid` | FK,UQ |  | → account; one Google link per account |
| `provider` | `text` | UQ1 |  | 'GOOGLE' |
| `provider_subject` | `text` | UQ1 |  | Google 'sub' claim |
| `email_at_link` | `varchar(254)` |  |  | email Google reported when linked |
| `linked_at` | `timestamptz` |  |  | now() |

**Rules:** `provider = 'GOOGLE'`

**Enforced by:** Service: verify the Google id_token before insert; account.auth_method = SSO.

#### `customer`
*Identity* — Customer profile (1:1 with a CUSTOMER account; ADMIN accounts have none). Holds registration fields that are not credentials.  
**Requirements:** CP-REG-S01, S04; CP-PROFILE-S01, M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `customer_id` | `uuid` | PK,FK |  | = account.account_id |
| `residence_country_code` | `char(2)` | FK |  | → country; NOT the phone code or accommodation country (CP-REG-S04) |
| `birthday` | `date` |  |  | no age rule (CP-REG-M04) |
| `passport_ciphertext` | `bytea` |  | yes | optional passport number, encrypted |
| `avatar_object_key` | `text` |  | yes | object-storage key of the resized/compressed avatar |
| `updated_at` | `timestamptz` |  |  | now() |

**Enforced by:** Service: create account + customer in one transaction; image resize before upload.

#### `activation_token`
*Identity* — Single-use email activation link. Only the hash of the token is stored.  
**Requirements:** CP-REG-S03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `activation_id` | `uuid` | PK |  | gen_random_uuid() |
| `account_id` | `uuid` | FK |  | → account |
| `token_hash` | `bytea` | UQ |  | SHA-256 of the emailed token |
| `created_at` | `timestamptz` |  |  | now() |
| `expires_at` | `timestamptz` |  |  | proposed 24 h |
| `consumed_at` | `timestamptz` |  | yes | set when used; reuse rejected |

**Rules:** `expires_at > created_at`

**Enforced by:** Service: consume token + set account ACTIVE in one transaction.

#### `refresh_token` ★
*Identity* — Long-lived refresh tokens for local and SSO sessions (rotation: each use issues a new token in the same family; reuse of an old one revokes the family).  
**Requirements:** CP-LOGIN-U02 (access/refresh); access-token revocation stays in Redis (CP-LOGIN-M03/M04)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `refresh_token_id` | `uuid` | PK |  | gen_random_uuid() |
| `account_id` | `uuid` | FK |  | → account |
| `family_id` | `uuid` |  |  | all rotations of one login session |
| `token_hash` | `bytea` | UQ |  | only the hash is stored |
| `issued_at` | `timestamptz` |  |  | now() |
| `expires_at` | `timestamptz` |  |  | proposed 7 days |
| `revoked_at` | `timestamptz` |  | yes | logout, rotation or reuse detection |
| `replaced_by_id` | `uuid` | FK | yes | → refresh_token (next in rotation) |

**Rules:** `expires_at > issued_at`

**Enforced by:** Service: rotate on every /auth/refresh; revoke family on reuse or logout.

#### `country`
*Reference* — Selectable country-of-residence list (GET /countries).  
**Requirements:** CP-REG-S04

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `country_code` | `char(2)` | PK |  | ISO 3166-1, e.g. 'VN', 'AU' |
| `name` | `text` |  |  |  |

**Rules:** `country_code ~ '^[A-Z]{2}$'`

#### `currency` ★
*Reference* — Currencies the system handles and their minor-unit exponent, so integer amounts are interpreted correctly.  
**Requirements:** Contract conventions (Money); AU + VN countries; Premium USD (CP-SUB-S01)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `code` | `char(3)` | PK |  | ISO 4217: 'AUD', 'VND', 'USD' |
| `minor_unit_exponent` | `smallint` |  |  | AUD 2, VND 0, USD 2 |
| `name` | `text` |  |  |  |

**Rules:** `minor_unit_exponent BETWEEN 0 AND 3`

#### `city`
*Reference* — Copy of Provider Portal's city list (PP GET /cities, decision B1); PP owns it because providers add branches in new cities. The same city_id is used by events, search and PP branches.  
**Requirements:** CP-EVENT-S01, M02; CP-SEARCH-S01; PP-ROOM-S01; contract §4 (GET /cities → PP), §5b

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `city_id` | `text` | PK |  | '{country}-{code}', e.g. 'VN-HCM', 'AU-SYD' |
| `country_code` | `char(2)` | FK |  | → country |
| `name` | `text` |  |  |  |
| `time_zone` | `text` |  |  | IANA zone, e.g. 'Asia/Ho_Chi_Minh' |

#### `premium_subscription`
*Membership* — One row per annual Premium purchase. Membership is derived: a customer is Premium while a PAID row has starts_at <= now < ends_at (no mutable flag, no expiry job).  
**Requirements:** CP-SUB-S01, S02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `subscription_id` | `uuid` | PK |  | gen_random_uuid() |
| `customer_id` | `uuid` | FK |  | → customer |
| `purchase_key` | `uuid` | UQ |  | Idempotency-Key header of POST /subscriptions; a retry returns the same purchase |
| `amount_minor` | `bigint` |  |  | 10000 (USD 100) |
| `currency` | `char(3)` | FK |  | → currency; 'USD' |
| `purchase_status` | `text` |  |  | 'PENDING_PAYMENT' | 'PAID' | 'FAILED' |
| `starts_at` | `timestamptz` |  | yes | set when PAID |
| `ends_at` | `timestamptz` |  | yes | starts_at + 1 year |
| `created_at` | `timestamptz` |  |  | now() |

**Rules:** `amount_minor = 10000 AND currency = 'USD'` · `(purchase_status = 'PAID') = (starts_at IS NOT NULL AND ends_at IS NOT NULL)`

**Indexes:** `UNIQUE (customer_id) WHERE purchase_status = 'PENDING_PAYMENT'` · `EXCLUDE overlapping PAID periods per customer (btree_gist)`

**Enforced by:** Service: activate only after verified payment; renewal = new row starting at the latest ends_at.

#### `regional_event`
*Events* — Admin-managed regional tourist events. Shown to active Premium customers only. Cancelled, never hard-deleted once favorited.  
**Requirements:** CP-EVENT-S01, M01–M03, U03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `event_id` | `uuid` | PK |  | gen_random_uuid() |
| `city_id` | `text` | FK |  | → city |
| `created_by_account_id` | `uuid` | FK |  | → account (role ADMIN) |
| `name` | `text` |  |  |  |
| `description` | `text` |  |  |  |
| `location` | `text` |  |  | venue / address within the city |
| `starts_at` | `timestamptz` |  |  | UTC instant |
| `ends_at` | `timestamptz` |  |  | UTC; tells whether the event is ongoing (EVENT-U03) |
| `status` | `text` |  |  | 'PUBLISHED' | 'CANCELLED' (PUT /admin/events cancels; never hard-deleted) |
| `version` | `bigint` |  |  | default 1; +1 on every edit |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `ends_at > starts_at`

**Indexes:** `(city_id, starts_at) WHERE status = 'PUBLISHED'`

**Enforced by:** Service: ADMIN-only writes; Premium-only reads; PUT requires the current version (409 VERSION_CONFLICT); a changed starts_at recomputes notify_at on unsent favorites.

#### `event_favorite`
*Events* — A Premium customer favoriting one event (favorites are events, not cities). Also holds the EVENT-U03 notification schedule.  
**Requirements:** CP-EVENT-M01, U01–U03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `favorite_id` | `uuid` | PK |  | new id on every re-favorite |
| `customer_id` | `uuid` | FK,UQ1 |  | → customer |
| `event_id` | `uuid` | FK,UQ1 |  | → regional_event |
| `created_at` | `timestamptz` |  |  | now() |
| `notify_at` | `timestamptz` |  |  | max(created_at, starts_at − 2 months) — EVENT-U03 |
| `notified_at` | `timestamptz` |  | yes | set once the suggestion notification is sent |
| `scheduled_event_version` | `bigint` |  |  | event version notify_at was computed from |

**Indexes:** `(notify_at) WHERE notified_at IS NULL — scheduler scan`

**Enforced by:** Service: requires active Premium at favorite time and again at delivery. DELETE /events/{id}/favorite deletes the row; sent notifications keep favorite_instance_id (R17).

#### `notification`
*Notifications* — Persistent in-app / email notifications. Exactly one business subject: an event, a booking order or a subscription.  
**Requirements:** CP-EVENT-M03, U02; CP-MONEY-S01, M02; CP-SUB-S02 (expiry emails); contract §9 (GET /notifications, WS push)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `notification_id` | `uuid` | PK |  | gen_random_uuid() |
| `customer_id` | `uuid` | FK |  | → customer |
| `kind` | `text` |  |  | 'EVENT' | 'BOOKING' | 'SUBSCRIPTION' |
| `event_id` | `uuid` | FK | yes | → regional_event |
| `order_id` | `uuid` | FK | yes | → booking_order |
| `subscription_id` | `uuid` | FK | yes | → premium_subscription |
| `favorite_instance_id` | `uuid` | REF | yes | event_favorite.favorite_id that triggered it |
| `event_version` | `bigint` |  | yes | event version shown |
| `channel` | `text` |  |  | 'IN_APP' | 'EMAIL' |
| `content_snapshot` | `jsonb` |  |  | title, body, city search link (/search?cityId=…) |
| `dedupe_key` | `text` | UQ |  | e.g. outcome_id or favorite_id + event_version |
| `delivery_status` | `text` |  |  | 'PENDING' | 'SENT' | 'FAILED' | 'SUPPRESSED' |
| `created_at` | `timestamptz` |  |  | now() |
| `delivered_at` | `timestamptz` |  | yes |  |
| `read_at` | `timestamptz` |  | yes | in-app only |

**Rules:** `num_nonnulls(event_id, order_id, subscription_id) = 1` · `kind matches the non-null subject column`

**Indexes:** `(customer_id, created_at DESC)`

**Enforced by:** Service: recheck Premium + favorite + event status before delivery; real-time push over WebSocket.

#### `notification_suggestion`
*Notifications* — The top-2 provider suggestions PP returned for an event notification (display snapshot, not inventory).  
**Requirements:** CP-EVENT-M02, M03; PP-EVENT-S02/U01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `notification_id` | `uuid` | PK,FK |  | → notification |
| `rank` | `smallint` | PK |  | 1 or 2 |
| `provider_id` | `text` | REF |  | PP provider |
| `provider_name` | `text` |  |  |  |
| `provider_type` | `text` |  |  | Resort | Hotel | Motel/Hostel | Homestay |
| `logo_url` | `text` |  | yes |  |
| `overall_rating` | `numeric(3,2)` |  | yes | 1.00–5.00 |
| `nightly_amount_minor` | `bigint` |  |  |  |
| `currency` | `char(3)` | FK |  | → currency |

**Rules:** `rank IN (1,2)` · `UNIQUE (notification_id, provider_id)`

#### `booking_order`
*Booking* — CP's checkout order. Created from a PP quote before payment; frozen once a payment attempt exists. Pay first, then book.  
**Requirements:** CP-BOOK-S01, S02; CP-MONEY-M01; PP-DISCOUNT-S02; contract §7a–7c

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `order_id` | `uuid` | PK |  | sent to PP as cp_order_id |
| `customer_id` | `uuid` | FK |  | → customer |
| `provider_id` | `text` | REF |  | PP provider |
| `room_id` | `text` | REF |  | PP room |
| `quote_id` | `text` | REF,UQ |  | PP quote (7a) |
| `quote_expires_at` | `timestamptz` |  |  | charge only before this |
| `check_in` | `date` |  |  | property-local date |
| `check_out` | `date` |  |  | exclusive |
| `property_time_zone` | `text` |  |  | IANA zone |
| `quantity` | `integer` |  |  | rooms |
| `adults` | `integer` |  |  |  |
| `children` | `integer` |  |  |  |
| `membership_at_quote` | `text` |  |  | 'STANDARD' | 'PREMIUM' — fixed at quote time |
| `discount_package_id` | `text` | REF | yes | PP discount package applied |
| `discount_package_version` | `integer` |  | yes |  |
| `subtotal_minor` | `bigint` |  |  |  |
| `discount_minor` | `bigint` |  |  | 0 when no package |
| `total_minor` | `bigint` |  |  | amount charged |
| `currency` | `char(3)` | FK |  | → currency; property currency (AUD/VND) |
| `room_snapshot` | `jsonb` |  |  | provider name + room name/type/images at order time (shown by GET /bookings/me) |
| `status` | `text` |  |  | 'DRAFT' | 'PAID' | 'SENT' | 'UNKNOWN' | 'ACCEPTED' | 'REJECTED' |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `check_out > check_in` · `quantity > 0 AND quantity <= adults + children` · `total_minor = subtotal_minor - discount_minor AND total_minor > 0`

**Indexes:** `(customer_id, created_at DESC)`

**Enforced by:** DB trigger/service: request fields frozen once a payment_attempt exists.

#### `payment_attempt`
*Booking* — One payment operation against the sandbox gateway, for either a booking order or a Premium purchase. Retries reuse the row and idempotency key.  
**Requirements:** CP-MONEY-M01; CP-SUB-S01; PP-MONEY-M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `payment_id` | `uuid` | PK |  | gen_random_uuid() |
| `order_id` | `uuid` | FK | yes | → booking_order |
| `subscription_id` | `uuid` | FK | yes | → premium_subscription |
| `gateway` | `text` |  |  | e.g. 'STRIPE_SANDBOX' |
| `gateway_payment_ref` | `text` | UQ | yes | payment_ref sent to PP |
| `idempotency_key` | `uuid` | UQ |  | booking: Idempotency-Key header of POST /payments; Premium: derived from purchase_key. Forwarded to the gateway |
| `amount_minor` | `bigint` |  |  | = order total / 10000 USD |
| `currency` | `char(3)` | FK |  | → currency |
| `status` | `text` |  |  | 'CREATED' | 'PENDING' | 'UNKNOWN' | 'SUCCEEDED' | 'FAILED' |
| `failure_reason` | `text` |  | yes | exact gateway cause (CP-MONEY-M01) |
| `created_at` | `timestamptz` |  |  | now() |
| `succeeded_at` | `timestamptz` |  | yes |  |

**Rules:** `num_nonnulls(order_id, subscription_id) = 1` · `status <> 'SUCCEEDED' OR (gateway_payment_ref IS NOT NULL AND succeeded_at IS NOT NULL)`

**Indexes:** `UNIQUE (order_id) WHERE status IN ('CREATED','PENDING','UNKNOWN','SUCCEEDED')` · `UNIQUE (subscription_id) WHERE status IN ('CREATED','PENDING','UNKNOWN','SUCCEEDED')`

**Enforced by:** Service: verify the result server-to-server (never trust the browser redirect); never charge twice.

#### `booking_command`
*Booking* — A durable CP→PP request about an order (create or cancel). A timeout leaves it UNKNOWN and it is retried with the same identity, never duplicated.  
**Requirements:** CP-BOOK-S01; CP-MONEY-M01, M03; INT-U03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `command_id` | `uuid` | PK |  | gen_random_uuid() |
| `order_id` | `uuid` | FK |  | → booking_order |
| `kind` | `text` |  |  | 'CREATE' | 'CANCEL' |
| `request_id` | `uuid` | FK | yes | → kafka_request (Ultimo transport) |
| `status` | `text` |  |  | 'QUEUED' | 'SENT' | 'UNKNOWN' | 'ACCEPTED' | 'REJECTED' |
| `response_snapshot` | `jsonb` |  | yes | PP's reply |
| `failure_code` | `text` |  | yes | e.g. INSUFFICIENT_AVAILABILITY |
| `created_at` | `timestamptz` |  |  | now() |
| `resolved_at` | `timestamptz` |  | yes |  |

**Indexes:** `UNIQUE (order_id) WHERE kind = 'CREATE'` · `UNIQUE (order_id) WHERE kind = 'CANCEL' AND status IN ('QUEUED','SENT','UNKNOWN')`

**Enforced by:** DB trigger/service: a CREATE command requires a SUCCEEDED payment for the order.

#### `booking_mirror`
*Booking* — CP's copy of PP's booking state, updated from create/cancel replies and booking outcomes (7e). Only newer partner versions are applied.  
**Requirements:** CP-BOOK-S02; CP-MONEY-S01, M02, U02; PP-MONEY-M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `booking_ref` | `text` | PK,REF |  | PP booking reference |
| `order_id` | `uuid` | FK,UQ |  | → booking_order |
| `booking_status` | `text` |  |  | 'PENDING_APPROVAL' | 'CONFIRMED' | 'CANCELLED' |
| `partner_version` | `bigint` |  |  | outcome version from PP |
| `original_payment_ref` | `text` |  |  | preserved after cancellation |
| `cancelled_by` | `text` |  | yes | 'CUSTOMER' | 'RECEPTIONIST' |
| `confirmed_at` | `timestamptz` |  | yes |  |
| `cancelled_at` | `timestamptz` |  | yes |  |
| `synced_at` | `timestamptz` |  |  | now() |

**Rules:** `booking_status <> 'CONFIRMED' OR confirmed_at IS NOT NULL` · `booking_status <> 'CANCELLED' OR (cancelled_at IS NOT NULL AND cancelled_by IS NOT NULL)`

**Enforced by:** Service: apply an outcome only if its version > partner_version.

#### `return_payout`
*Booking* — Money returned to the customer by a separate provider→customer payout after a cancellation or a rejection-after-payment. Not a refund of the original charge.  
**Requirements:** CP-MONEY-M02, M03; PP-MONEY-M02, M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `return_payout_id` | `uuid` | PK |  | gen_random_uuid() |
| `payment_id` | `uuid` | FK |  | → payment_attempt (original charge) |
| `booking_ref` | `text` | FK | yes | → booking_mirror; NULL when PP rejected after payment (409) |
| `payout_ref` | `text` | UQ | yes | gateway payout ref; NULL until issued |
| `amount_minor` | `bigint` |  |  |  |
| `currency` | `char(3)` | FK |  | → currency |
| `status` | `text` |  |  | 'PENDING' | 'SUCCEEDED' | 'FAILED' |
| `failure_reason` | `text` |  | yes | gateway cause when FAILED |
| `partner_version` | `bigint` |  |  | version of the PP outcome that set this status |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `status <> 'SUCCEEDED' OR payout_ref IS NOT NULL` · `amount_minor > 0`

**Indexes:** `UNIQUE (payment_id) WHERE status IN ('PENDING','SUCCEEDED')`

**Enforced by:** Service: rows are written only from PP replies/outcomes; CP never initiates the payout.

#### `review_locator`
*Reviews routing* — Small index in core telling CP which shard holds a customer's review, so 'my reviews' queries only the relevant shards. Rebuildable from the shards.  
**Requirements:** CP-RATING-S02; BE-M07

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `review_id` | `uuid` | PK |  | same id as on the shard |
| `provider_id` | `text` | REF |  | shard key |
| `shard_no` | `smallint` |  |  | resolved from the bucket map |
| `customer_id` | `uuid` | FK |  | → customer |
| `booking_ref` | `text` | FK |  | → booking_mirror |
| `record_state` | `text` |  |  | 'ACTIVE' | 'ARCHIVED' |
| `record_version` | `bigint` |  |  | apply only newer versions |
| `updated_at` | `timestamptz` |  |  | now() |

**Indexes:** `(customer_id, record_state)` · `(booking_ref)`

**Enforced by:** Service: upserted from review_outbox events; shard data wins on conflict.

#### `core_outbox`
*Integration* — Work written in the same transaction as a business change (emails, notifications, PP commands) and delivered afterwards by a worker — nothing is lost if the app crashes.  
**Requirements:** Resilience for CP-MONEY-S01 emails, notifications, booking commands

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `message_id` | `uuid` | PK |  | gen_random_uuid() |
| `aggregate_type` | `text` | UQ1 |  | e.g. 'BOOKING_ORDER', 'REVIEW' |
| `aggregate_key` | `text` | UQ1 |  |  |
| `aggregate_version` | `bigint` | UQ1 |  |  |
| `event_type` | `text` | UQ1 |  | e.g. 'SEND_EMAIL', 'REVIEW_ARCHIVED' |
| `payload` | `jsonb` |  |  |  |
| `created_at` | `timestamptz` |  |  | now() |
| `available_at` | `timestamptz` |  |  | next attempt time |
| `attempt_count` | `integer` |  |  | default 0 |
| `delivered_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Indexes:** `(available_at) WHERE delivered_at IS NULL`

#### `inbox_message`
*Integration* — Incoming PP messages (booking outcomes, event notifications, replies) recorded once; a repeated id is answered as a duplicate.  
**Requirements:** CP-MONEY-M02 (outcomes incl. REJECTED-after-payment, contract 7e); CP-EVENT-U02; INT-U02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `source_system` | `text` | PK |  | 'PP' | 'GATEWAY' |
| `source_event_id` | `text` | PK |  | PP outcomeId, or the envelope messageId |
| `payload_hash` | `bytea` |  |  | same id + different hash → QUARANTINED |
| `payload` | `jsonb` |  |  |  |
| `status` | `text` |  |  | 'RECEIVED' | 'PROCESSED' | 'QUARANTINED' |
| `received_at` | `timestamptz` |  |  | now() |
| `processed_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Rules:** `(status = 'PROCESSED') = (processed_at IS NOT NULL)`

**Enforced by:** Service: authenticate the PP caller (X-Service-Auth) before insert.

#### `kafka_request` ★
*Integration* — Every Kafka request CP sends to PP: correlation id, reply channel and retry state. Responses are matched by request_id; failed or timed-out requests are resent.  
**Requirements:** INT-U01, INT-U02 (correlation), INT-U03 (resend); CP-MONEY-U01; CP-EVENT-U01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `request_id` | `uuid` | PK |  | sent as correlationId; echoed in the response |
| `topic` | `text` |  |  | e.g. 'rs.{squad}.v1.pp.requests' |
| `reply_topic` | `text` |  |  | e.g. 'rs.{squad}.v1.pp.responses' |
| `operation` | `text` |  |  | e.g. 'booking.create' (one topic pair per portal; this says what was asked) |
| `aggregate_type` | `text` |  |  | 'BOOKING_ORDER' | 'EVENT_FAVORITE' | 'SEARCH' … |
| `aggregate_key` | `text` |  |  |  |
| `payload` | `jsonb` |  |  | request body |
| `status` | `text` |  |  | 'PENDING' | 'REPLIED' | 'FAILED' |
| `attempt_count` | `integer` |  |  | default 0 |
| `next_retry_at` | `timestamptz` |  | yes | backoff, e.g. 1 s / 3 s / 9 s |
| `last_sent_at` | `timestamptz` |  | yes |  |
| `replied_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Indexes:** `(next_retry_at) WHERE status = 'PENDING'`

**Enforced by:** Service: retry worker resends PENDING requests past next_retry_at; give up → FAILED + alert.

### Review shards (same schema on shard 0 and shard 1)

#### `provider_review_state`
*Reviews* — One row per provider on its shard: lock target for review writes and the statistics cache generation.  
**Requirements:** BE-M07, BE-M08; CP-RATING-M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,REF |  | shard key |
| `statistics_version` | `bigint` |  |  | +1 on every review change; Redis key rating:{provider_id}:{version} |

#### `rating_category`
*Reviews* — The three rating subcategories (seeded on every shard).  
**Requirements:** CP-RATING-M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `category_code` | `text` | PK |  | 'SERVICE' | 'FRIENDLINESS' | 'ROOM' |
| `display_name` | `text` |  |  |  |

#### `feedback_option`
*Reviews* — The 18 preset feedback options: 2 per star group (LOW 1–2★, MID 3★, HIGH 4–5★) per subcategory. Same codes as the contract catalogue.  
**Requirements:** CP-RATING-M02; contract §6 feedback catalogue

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `category_code` | `text` | PK,FK |  | → rating_category |
| `star_group` | `text` | PK |  | 'LOW' | 'MID' | 'HIGH' |
| `slot` | `smallint` | PK |  | 1 or 2 |
| `option_code` | `text` | UQ |  | e.g. 'SERVICE_HIGH_1' |
| `label` | `text` |  |  | e.g. 'The food is delicious' |

#### `review`
*Reviews* — Active provider review (Primary Resource), stored on the shard chosen by provider_id. One active review per booking.  
**Requirements:** CP-RATING-S01–S03; BE-M07; CP-RATING-U02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | shard key → provider_review_state |
| `review_id` | `uuid` | PK |  | gen_random_uuid() |
| `customer_id` | `uuid` | REF |  | core customer |
| `booking_ref` | `text` | REF,UQ1 |  | UNIQUE (provider_id, booking_ref) |
| `overall_stars` | `smallint` |  |  | 1–5, entered independently, no presets |
| `comment` | `text` |  | yes | ≤ 1000 words |
| `eligibility_snapshot` | `jsonb` |  |  | PP's 6c answer as received: eligible, eligibleFrom, timeZone, checkedAt |
| `record_version` | `bigint` |  |  | default 1; optimistic edits |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `overall_stars BETWEEN 1 AND 5`

**Indexes:** `(provider_id, created_at DESC)`

**Enforced by:** Service: call PP review eligibility (6c) before insert; word count in UI + backend.

#### `review_score`
*Reviews* — Stars for each subcategory — exactly three rows per review.  
**Requirements:** CP-RATING-M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | → review |
| `review_id` | `uuid` | PK,FK |  | → review |
| `category_code` | `text` | PK,FK |  | → rating_category |
| `stars` | `smallint` |  |  | 1–5 |
| `star_group` | `text` |  |  | generated: LOW (1–2) / MID (3) / HIGH (4–5) |

**Rules:** `stars BETWEEN 1 AND 5` · `deferred trigger: exactly 3 scores per review`

**Indexes:** `UNIQUE (provider_id, review_id, category_code, star_group) — target of the review_feedback FK (R34)`

#### `review_feedback`
*Reviews* — Feedback options a customer picked: 0–2 per subcategory, only from the star group of that subcategory (enforced by the composite FKs).  
**Requirements:** CP-RATING-M02, M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | → review_score |
| `review_id` | `uuid` | PK,FK |  | → review_score |
| `category_code` | `text` | PK,FK |  | → review_score, feedback_option |
| `star_group` | `text` | FK |  | must equal the score's star_group |
| `slot` | `smallint` | PK,FK |  | → feedback_option (1 or 2 ⇒ max two picks) |

#### `review_archive`
*Reviews* — Deleted reviews moved here as a complete immutable snapshot (review + scores + feedback). Excluded from active queries and statistics.  
**Requirements:** CP-RATING-S04

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | → provider_review_state |
| `review_id` | `uuid` | PK |  | same id as the deleted review (never reused) |
| `customer_id` | `uuid` | REF |  |  |
| `booking_ref` | `text` | REF |  |  |
| `review_snapshot` | `jsonb` |  |  | review + scores + feedback |
| `archived_at` | `timestamptz` |  |  | now() |

**Enforced by:** Service: move + delete + bump statistics_version + outbox in one shard transaction.

#### `review_outbox`
*Reviews* — Same-transaction outbox on each shard: tells core to update review_locator after a create/edit/archive.  
**Requirements:** BE-M07 (cross-store consistency)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `message_id` | `uuid` | PK |  | gen_random_uuid() |
| `aggregate_type` | `text` | UQ1 |  | e.g. 'BOOKING_ORDER', 'REVIEW' |
| `aggregate_key` | `text` | UQ1 |  |  |
| `aggregate_version` | `bigint` | UQ1 |  |  |
| `event_type` | `text` | UQ1 |  | e.g. 'SEND_EMAIL', 'REVIEW_ARCHIVED' |
| `payload` | `jsonb` |  |  |  |
| `created_at` | `timestamptz` |  |  | now() |
| `available_at` | `timestamptz` |  |  | next attempt time |
| `attempt_count` | `integer` |  |  | default 0 |
| `delivered_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Indexes:** `(available_at) WHERE delivered_at IS NULL`

### Provider Portal reference boxes (not our tables)

#### `pp_provider`
*Provider Portal* — PP-owned accommodation provider (not in CP's database).  
**Requirements:** PP §2.3

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK |  |  |

#### `pp_room`
*Provider Portal* — PP-owned room listing.  
**Requirements:** PP §2.4

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `room_id` | `text` | PK |  |  |
| `provider_id` | `text` | FK |  |  |

#### `pp_quote` ★
*Provider Portal* — PP-issued price quote (contract 7a).  
**Requirements:** PP-DISCOUNT-S02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `quote_id` | `text` | PK |  |  |
| `room_id` | `text` | FK |  |  |

#### `pp_booking`
*Provider Portal* — PP-owned reservation (Primary Resource of PP).  
**Requirements:** PP §2.6

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `booking_ref` | `text` | PK |  |  |
| `room_id` | `text` | FK |  |  |

---

## 5. Relationship register

Read as: one **parent** row relates to *Children per parent* child rows; each child has *Parent per child* parent rows. **FK** = SQL foreign key (solid line). **REF** = logical reference enforced by the application (dashed line).

| ID | Parent (columns) | Child (columns) | Parent per child | Children per parent | Kind | Note |
|---|---|---|---|---|---|---|
| R01 | `account` (account_id) | `customer` (customer_id) | 1 | 0..1 | FK | CUSTOMER accounts only |
| R02 | `account` (account_id) | `sso_identity` (account_id) | 1 | 0..1 | FK |  |
| R03 | `account` (account_id) | `activation_token` (account_id) | 1 | 0..* | FK |  |
| R04 | `account` (account_id) | `refresh_token` (account_id) | 1 | 0..* | FK |  |
| R05 | `refresh_token` (refresh_token_id) | `refresh_token` (replaced_by_id) | 0..1 | 0..1 | FK | rotation chain |
| R06 | `country` (country_code) | `customer` (residence_country_code) | 1 | 0..* | FK |  |
| R07 | `country` (country_code) | `city` (country_code) | 1 | 0..* | FK |  |
| R08 | `city` (city_id) | `regional_event` (city_id) | 1 | 0..* | FK |  |
| R09 | `account` (account_id) | `regional_event` (created_by_account_id) | 1 | 0..* | FK | ADMIN author |
| R10 | `customer` (customer_id) | `event_favorite` (customer_id) | 1 | 0..* | FK |  |
| R11 | `regional_event` (event_id) | `event_favorite` (event_id) | 1 | 0..* | FK |  |
| R12 | `customer` (customer_id) | `premium_subscription` (customer_id) | 1 | 0..* | FK |  |
| R13 | `customer` (customer_id) | `notification` (customer_id) | 1 | 0..* | FK |  |
| R14 | `regional_event` (event_id) | `notification` (event_id) | 0..1 | 0..* | FK |  |
| R15 | `booking_order` (order_id) | `notification` (order_id) | 0..1 | 0..* | FK |  |
| R16 | `premium_subscription` (subscription_id) | `notification` (subscription_id) | 0..1 | 0..* | FK |  |
| R17 | `event_favorite` (favorite_id) | `notification` (favorite_instance_id) | 0..1 | 0..* | REF | kept after unfavorite |
| R18 | `notification` (notification_id) | `notification_suggestion` (notification_id) | 1 | 0..2 | FK | top-2 |
| R19 | `customer` (customer_id) | `booking_order` (customer_id) | 1 | 0..* | FK |  |
| R20 | `booking_order` (order_id) | `payment_attempt` (order_id) | 0..1 | 0..* | FK | one open/successful at a time |
| R21 | `premium_subscription` (subscription_id) | `payment_attempt` (subscription_id) | 0..1 | 0..* | FK |  |
| R22 | `booking_order` (order_id) | `booking_command` (order_id) | 1 | 0..* | FK |  |
| R23 | `kafka_request` (request_id) | `booking_command` (request_id) | 0..1 | 0..1 | FK |  |
| R24 | `booking_order` (order_id) | `booking_mirror` (order_id) | 1 | 0..1 | FK |  |
| R25 | `payment_attempt` (payment_id) | `return_payout` (payment_id) | 1 | 0..* | FK |  |
| R26 | `booking_mirror` (booking_ref) | `return_payout` (booking_ref) | 0..1 | 0..* | FK | NULL on rejection-after-payment |
| R27 | `customer` (customer_id) | `review_locator` (customer_id) | 1 | 0..* | FK |  |
| R28 | `booking_mirror` (booking_ref) | `review_locator` (booking_ref) | 1 | 0..* | FK |  |
| R29 | `provider_review_state` (provider_id) | `review` (provider_id) | 1 | 0..* | FK |  |
| R30 | `provider_review_state` (provider_id) | `review_archive` (provider_id) | 1 | 0..* | FK |  |
| R31 | `review` (provider_id, review_id) | `review_score` (provider_id, review_id) | 1 | 3 | FK | cascade delete |
| R32 | `rating_category` (category_code) | `review_score` (category_code) | 1 | 0..* | FK |  |
| R33 | `rating_category` (category_code) | `feedback_option` (category_code) | 1 | 6 | FK |  |
| R34 | `review_score` (provider_id, review_id, category_code, star_group) | `review_feedback` (provider_id, review_id, category_code, star_group) | 1 | 0..2 | FK | same star group |
| R35 | `feedback_option` (category_code, star_group, slot) | `review_feedback` (category_code, star_group, slot) | 1 | 0..* | FK |  |
| R36 | `review_locator` (review_id) | `review` (review_id) | 0..1 | 0..1 | REF | cross-store (core ↔ shard) |
| R37 | `review_locator` (review_id) | `review_archive` (review_id) | 0..1 | 0..1 | REF | cross-store |
| R38 | `booking_mirror` (booking_ref) | `review` (booking_ref) | 1 | 0..1 | REF | cross-store; one active review per booking |
| R39 | `customer` (customer_id) | `review` (customer_id) | 1 | 0..* | REF | cross-store |
| R40 | `pp_provider` (provider_id) | `booking_order` (provider_id) | 1 | 0..* | REF | PP-owned |
| R41 | `pp_room` (room_id) | `booking_order` (room_id) | 1 | 0..* | REF | PP-owned |
| R42 | `pp_quote` (quote_id) | `booking_order` (quote_id) | 1 | 0..1 | REF | PP-owned |
| R43 | `pp_booking` (booking_ref) | `booking_mirror` (booking_ref) | 1 | 0..1 | REF | PP-owned |
| R44 | `pp_provider` (provider_id) | `provider_review_state` (provider_id) | 1 | 0..1 | REF | shard key |
| R45 | `pp_provider` (provider_id) | `notification_suggestion` (provider_id) | 1 | 0..* | REF |  |
| R46 | `pp_provider` (provider_id) | `pp_room` (provider_id) | 1 | 0..* | REF | inside PP |
| R47 | `pp_room` (room_id) | `pp_booking` (room_id) | 1 | 0..* | REF | inside PP |
| R48 | `pp_room` (room_id) | `pp_quote` (room_id) | 1 | 0..* | REF | inside PP |

_Also: every `currency` column is an FK → `currency.code` (`premium_subscription`, `notification_suggestion`, `booking_order`, `payment_attempt`, `return_payout`); not drawn to keep the diagram readable._

### How the tables connect

The same 48 relationships, grouped by area and explained in plain words.

**Reading the diagram:** a **solid line** is a real foreign key: both tables are in the same database, so Postgres rejects bad references. A **dashed line** means the child only stores the other table's ID, because that table is in another database (the review shard) or is owned by the Provider Portal; our services keep these consistent. "1 → 0..\*" means each parent row can have zero or more child rows, and each child row has exactly one parent.

#### Login and accounts
| # | Connection | Meaning |
|---|---|---|
| R01 | account 1 → 0..1 customer | A customer profile is attached to a login account, and only CUSTOMER accounts get one. Admin accounts have none. |
| R02 | account 1 → 0..1 sso_identity | An account can be linked to one SSO login (e.g. Google). |
| R03 | account 1 → 0..\* activation_token | An account can be sent several activation links, for example after a resend. |
| R04 | account 1 → 0..\* refresh_token | One refresh token per device or session. |
| R05 | refresh_token → refresh_token (`replaced_by_id`) | Rotation chain: each refresh token points to the token that replaced it. If an old token in the chain is reused, the whole chain can be revoked. |

#### Reference data and events
| # | Connection | Meaning |
|---|---|---|
| R06 | country 1 → 0..\* customer | The customer's country of residence, picked from the country list (any country; it is not the phone code or the accommodation's country, CP-REG-S04). Only cities and room currencies are limited to AU/VN. |
| R07 | country 1 → 0..\* city | Each city belongs to one country. |
| R08 | city 1 → 0..\* regional_event | Each event takes place in one city (the contract's `cityId`). |
| R09 | account 1 → 0..\* regional_event | Records which admin created the event. |
| R10 | customer 1 → 0..\* event_favorite | The customer who saved the event as a favourite. |
| R11 | regional_event 1 → 0..\* event_favorite | The event that was favourited. `event_favorite` is the many-to-many link between customers and events, and it also holds `notify_at`. |

#### Premium membership
| # | Connection | Meaning |
|---|---|---|
| R12 | customer 1 → 0..\* premium_subscription | Each paid period is one row. Membership is worked out from PAID periods; there is no flag on `customer`. |

#### Notifications
| # | Connection | Meaning |
|---|---|---|
| R13 | customer 1 → 0..\* notification | Who receives the notification. |
| R14 | regional_event 0..1 → 0..\* notification | Set when the notification is about an event, such as a reminder. |
| R15 | booking_order 0..1 → 0..\* notification | Set when it is about a booking, such as confirmed, cancelled or payout status. |
| R16 | premium_subscription 0..1 → 0..\* notification | Set when it is about membership, such as paid or expiring. |
| R17 | event_favorite → notification (dashed) | The favourite that triggered the reminder. Deliberately not a foreign key, so the notification stays in the history after the customer removes the favourite. |
| R18 | notification 1 → 0..2 notification_suggestion | An event reminder suggests up to 2 nearby providers. |

R14–R16 are "0..1" because a notification is about one thing at most, and some are about nothing in particular.

#### Booking and payment (pay first, then book)
| # | Connection | Meaning |
|---|---|---|
| R19 | customer 1 → 0..\* booking_order | CP's checkout order: room, dates, guests and the quoted price. |
| R20 | booking_order 0..1 → 0..\* payment_attempt | Payment attempts for an order. A failed attempt can be retried, but only one attempt can be open or successful at a time. |
| R21 | premium_subscription 0..1 → 0..\* payment_attempt | The same payment table handles the USD 100 Premium charge. Each attempt is for an order or for a subscription, never both. |
| R22 | booking_order 1 → 0..\* booking_command | Messages CP sent to PP for this order (create, cancel). |
| R23 | kafka_request 0..1 ↔ 0..1 booking_command | Links a command to its Kafka request row, which holds the correlation ID and resend tracking. |
| R24 | booking_order 1 → 0..1 booking_mirror | Once PP accepts, CP keeps a local copy of the booking (`booking_ref`, status, version). |
| R25 | payment_attempt 1 → 0..\* return_payout | Each return payout points back to the original payment (PP-MONEY-M03). |
| R26 | booking_mirror 0..1 → 0..\* return_payout | The cancelled booking the payout belongs to. Empty when PP rejected the booking after payment (409), because no booking was ever created. |

#### Reviews: links between the core database and the shard
| # | Connection | Meaning |
|---|---|---|
| R27 | customer 1 → 0..\* review_locator | `review_locator` is the core database's index of reviews: who wrote each one and which shard holds it. |
| R28 | booking_mirror 1 → 0..\* review_locator | The booking that was reviewed. Eligibility comes from this booking. |
| R36 | review_locator ↔ review (dashed) | From a locator to the active review on its shard. |
| R37 | review_locator ↔ review_archive (dashed) | From a locator to the archived copy, once the review has been deleted or replaced. |
| R38 | booking_mirror 1 → 0..1 review (dashed) | At most one active review per booking. |
| R39 | customer 1 → 0..\* review (dashed) | The review's author, stored in the shard as an ID only. |

#### Inside the review shard
| # | Connection | Meaning |
|---|---|---|
| R29 | provider_review_state 1 → 0..\* review | Reviews are grouped by provider, and `provider_id` is the shard key. The state row holds that provider's statistics and their version. |
| R30 | provider_review_state 1 → 0..\* review_archive | Archived reviews stay on the same shard as the provider. |
| R31 | review 1 → 3 review_score | Each review has exactly 3 scores (service, friendliness, room). Deleting the review deletes its scores. |
| R32 | rating_category 1 → 0..\* review_score | Which category each score is for. |
| R33 | rating_category 1 → 6 feedback_option | Each category has 6 feedback options (3 categories × 6 = the 18 codes). |
| R34 | review_score 1 → 0..2 review_feedback | A customer can tick up to 2 feedback options per score. The key includes `star_group`, so the options must match the score's star group (LOW 1–2★, MID 3★ or HIGH 4–5★). |
| R35 | feedback_option 1 → 0..\* review_feedback | Which of the 18 codes was ticked. |

#### Provider Portal references (PP owns these tables; CP only stores their IDs)
| # | Connection | Meaning |
|---|---|---|
| R40 | pp_provider → booking_order | The provider being booked. |
| R41 | pp_room → booking_order | The room being booked. |
| R42 | pp_quote 1 → 0..1 booking_order | The PP quote the order's price came from. A quote is used by one order at most. |
| R43 | pp_booking 1 → 0..1 booking_mirror | Our copy of PP's booking. |
| R44 | pp_provider 1 → 0..1 provider_review_state | Creates a provider's review data the first time they are reviewed. |
| R45 | pp_provider → notification_suggestion | The provider suggested in an event reminder. |
| R46–R48 | pp_provider → pp_room → pp_booking / pp_quote | PP's own structure, drawn only for context. CP doesn't store any of it. |

#### Not drawn as lines
- **currency:** every `currency` column is a foreign key to `currency.code` (see the note above). The lines are left out so the diagram stays readable.
- **core_outbox, inbox_message, review_outbox:** these message tables refer to rows by `aggregate_type` + `aggregate_key`, so they can point at any table and have no fixed parent. `kafka_request` is connected only through R23.

**Agreed with PP:** R26 (a payout with no booking when PP rejects after payment, A4), R42 (one quote per order, A3) and R43/R44 (PP's `booking_ref` and `provider_id` stay stable, B8).

---

## 6. Decisions with PP and open items

Shared decisions agreed between Team 12 and Group 10 on 2026-11-27. Full list with SRS references: [`PP-agreement-notes.md`](../api-contract/PP-agreement-notes.md).

**Agreed (affects the model):**

- **No escrow** on either side (A1). The payment tables stay Medium: `payment_attempt` + `return_payout`.
- **Rejected after payment** (A4): `return_payout.booking_ref` stays nullable (R26).
- **Event timing** (B3): CP owns `event_favorite.notify_at`; PP publishes when CP sends `event.favorited`.
- **City list** (B1): PP owns it; `city` is CP's synced copy.
- **Naming** (A9): camelCase on the wire, snake_case in the database; `kafka_request.operation` added for the per-portal topics.
- **Cancellation window** (A8): before the first stay day — a service rule, no table change.
- **PMS (their R19)** (B11): skipped; PP mocks the data.

**Also decided (no table change):** top 2 event suggestions = highest `overallRating`, tie → more reviews; a room matches a date range if one is free every night; a paid quote keeps its price when a package changes; Kafka envelope `source`/`target` = `sea:cp`/`sea:pp`; PP sends `branchId` with each room. The shared summary: [`CP-PP-Agreement.md`](../api-contract/CP-PP-Agreement.md).

**Still open:** the error format (B9), the provider's Stripe payout setup, the squad code and both base URLs. None of them changes a table.


---

## 7. Deliberately out of scope

| Item | Requirement | What the model would need |
|---|---|---|
| Escrow payment | CP-MONEY-U04 | authorize/capture/release states and held-funds tracking |
| Account sharding | CP-REG-U03, CP-LOGIN-U03/U04, CP-PROFILE-U01/U02 | account shard key, routing map, migration records |
| Login circuit breaker | CP-LOGIN-U06 | none (runtime behaviour only) |
| Cross-ecosystem PMS | BE-U09 | partner-squad IDs, entitlement and access records |

