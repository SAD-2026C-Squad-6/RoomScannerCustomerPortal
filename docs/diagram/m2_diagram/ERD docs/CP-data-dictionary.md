# RoomScanner Customer Portal — Data Model & Data Dictionary

**Team 12 · Milestone 2 update to M1-D01 / M1-P01** · Updated 2 Jan 2027 · Diagrams: [`CP-ERD.drawio`](../CP-ERD.drawio) (our tables) and [`Shared-ERD.drawio`](../Shared-ERD.drawio) (our tables and the Provider Portal's)
**Owner:** Huỳnh Ngọc Tài · **Authors:** Huỳnh Ngọc Tài, Trương Kiếm Minh · **Reviewers:** each other (Ngọc Tài ↔ Kiếm Minh), per board issue #3
The definitions follow the [CP contracts](../../../api-contract/README.md) and the database migrations on `dev`. See the [partner notes](../../../archive/api-contract/PP-agreement-notes.md) for earlier decisions, and the [Milestone 1 version](../../m1_diagram/ERD%20docs/CP-data-dictionary.md) for how the model looked then.

**Dictionary scope** · 24 core and 8 review-shard tables (**32 CP tables**, **269 CP columns**), 8 Provider Portal reference boxes and 71 relationships in the appendix. Each review-shard table is counted once.

**What exists on 28 Dec 2026** · all 32 tables are on `dev`. The 24 core tables are created by the migrations in [`db/migration/core`](../../../../backend/src/main/resources/db/migration/core/), the 8 review-shard tables by those in [`db/migration/review-shard`](../../../../backend/src/main/resources/db/migration/review-shard/). [§13](#13-decisions-with-pp-and-open-items) lists what changed since Milestone 1.

## Contents
1. [How to read this document](#1-how-to-read-this-document)
2. [Decision log](#2-decision-log)
3. [Stores at a glance](#3-stores-at-a-glance)

**Feature groups** (same grouping and colours as the ERD; each has its tables, relationships and rules):

4. [Identity and login](#g-identity) — CP SRS §2.1–§2.3 · `account`, `sso_identity`, `customer`, `activation_token`, `refresh_token`
5. [Reference data](#g-reference) — CP SRS §2.1, §2.4, §2.5 · `country`, `currency`, `city`
6. [Premium membership](#g-membership) — CP SRS §2.5 · `premium_subscription`
7. [Regional events](#g-events) — CP SRS §2.5 · `regional_event`, `event_favorite`
8. [Notifications](#g-notifications) — CP SRS §2.5, §2.7 · `notification`, `notification_suggestion`
9. [Booking and payment](#g-booking) — CP SRS §2.7 · `booking_order`, `payment_attempt`, `booking_command`, `booking_mirror`, `return_payout`
10. [Reviews and rating statistics](#g-reviews) — CP SRS §2.6 · `review_shard`, `review_bucket_map`, `review_locator`, `provider_review_state`, `rating_category`, `feedback_option`, `review`, `review_score`, `review_feedback`, `review_archive`, `review_outbox`
11. [Integration (Kafka, outbox, inbox)](#g-integration) — Common Req §7 · `core_outbox`, `inbox_message`, `kafka_request`
12. [Provider Portal tables (Team 11)](#g-pp) — CP-PP agreement · PP `City`, PP `Branch`, PP `Provider Account`, PP `Room Identity`, PP `Discount Package`, PP `Quote`, PP `Booking`, PP `Return Payout`

13. [Decisions with PP and open items](#13-decisions-with-pp-and-open-items)
14. [Deliberately out of scope](#14-deliberately-out-of-scope)
- [Appendix: relationship index (R01–R71)](#appendix-relationship-index)

---

## 1. How to read this document

- **Feature groups.** Sections 4–12 group the tables by feature. Each section starts with its SRS section, the colour its tables have on the shared ERD ([`Shared-ERD.drawio`](../Shared-ERD.drawio), where colour = component), the decisions that shaped it and quick links to its tables. It then lists its relationships in plain words, its rules, and every table in full.
- **Columns.** NOT NULL unless *Null* = yes. Keys: **PK** primary · **FK** foreign key (same database) · **UQ** unique · **UQ1** grouped unique (columns marked UQ1 are unique together) · **REF** logical reference, no SQL FK. ★ = added for our locked scope.
- **Lines in the ERD.** A **solid line** is a real foreign key: both tables are in the same database, so Postgres rejects bad references. A **dashed line** means the child only stores the other table's ID, because that table is in another database (a review shard) or belongs to the Provider Portal; our services keep these consistent. "1 → 0..\*" means each parent row can have zero or more child rows, and each child row has exactly one parent.
- **Relationship IDs and names.** R01–R71 number the relationships; the numbers are used only in this document. On both ERDs every line carries its relationship name instead, written as a sentence: first table, relationship (italic), second table, read from the one end to the many end, e.g. customer *places* booking_order. Each one is explained in its feature group; the [appendix](#appendix-relationship-index) lists all of them with their exact columns and their name on the ERD.

---

## 2. Decision log

| # | Decision | Why |
|---|---|---|
| D1 | **Spring Boot + PostgreSQL 17.** The same **Docker** images run in development and in the Milestone 2 deployment: one core database and two review shards. | DEP-M02 requires all databases to be Dockerized; one setup means the schema is identical everywhere. *(Milestone 1 planned hosted Postgres on Supabase for development. It was dropped.)* |
| D2 | **No shared database with Provider Portal.** PP IDs (`provider_id`, `room_id`, `quote_id`, `booking_ref`) are opaque `text` references with no SQL FK. PP's `quote_id` and `booking_ref` are up to 64 characters and carry PP's booking shard; CP stores them as received and sends them back unchanged. | Each team owns its data (Common §7); the two systems talk only through the API contract. |
| D3 | **Reviews are the sharded Primary Resource:** one core DB + **two review shard DBs**, routed by `provider_id` through `review_bucket_map` and `review_shard`. | BE-M07; one provider's reviews and statistics live on one shard, so rating stats read a single shard (CP-RATING-U02). |
| D4 | **Email and phone are both unique.** | Login accepts either identifier (CP-LOGIN-S01), so each must resolve to exactly one account. |
| D5 | **Countries: Australia + Vietnam. Every price is in USD.** Money = integer minor units (cents) + currency, so 7000 = USD 70.00. **Premium = USD 100** (10000). | Agreed with Team 11 on 22 Dec: one currency on both sides, so no exchange rates are needed. *(Milestone 1 priced rooms in the property's currency, AUD or VND.)* The `currency` table and the `currency` columns stay. |
| D6 | **Quote → pay → book.** `booking_order` holds PP's quote; `payment_attempt` must succeed before a `booking_command` CREATE. | CP-MONEY-M01 / PP-MONEY-M01; PP-DISCOUNT-S02 (PP calculates the discount). Contract §7a–7c. |
| D7 | **Money back = `return_payout`**, a separate provider→customer payout, recorded from PP's replies. | PP-MONEY-M02/M03 — not a refund of the original charge; cancellation and payout status are separate. |
| D8 | **Membership is derived** from PAID `premium_subscription` periods. | Check `starts_at <= now < ends_at` for access. The hourly job only schedules expiry notices (CP-SUB-S02). |
| D9 | **Google SSO + refresh tokens** (`sso_identity`, `refresh_token`); access-token revocation, lockout and the short-lived Google sign-in state and tickets stay in Redis. | Locked scope: CP-REG-U01/U02, CP-LOGIN-U01/U02; CP-LOGIN-M04 needs a dedicated Redis. |
| D10 | **Durable messaging:** `kafka_request` (correlation + resend), `inbox_message` (dedupe incoming), `core_outbox` / `review_outbox` (same-transaction delivery). | INT-U01–U03 Kafka evidence; nothing is lost or double-applied on crashes or retries. |
| D11 | **City IDs** (`VN-HCM`, `AU-SYD` …): `city` is a copy of PP's city list; events have **`ends_at`** and a **`version`**. | Shared with PP search/events; `ends_at` tells whether an event is ongoing (CP-EVENT-U03). |
| D12 | **18 fixed feedback codes** (`SERVICE_HIGH_1` …) seeded on each shard, same as the contract catalogue. | CP-RATING-M02; composite FKs stop a low-star option being attached to a high-star score. |
| D13 | **Wire format follows Team 11:** camelCase JSON and one Kafka topic pair per portal (`kafka_request.operation` says what was asked), plus three topics for outcomes, payouts and events. Every call between the portals goes over Kafka. Database columns stay snake_case. | Decision A9 with PP; the API contract is renamed, the tables are not. |
| D14 | **Provider Portal tables come from Team 11.** The shared ERD draws Team 11's real tables (as they were on 4 Dec 2026) in place of our eight earlier reference boxes (`pp_city` … `pp_return_payout`). §12 maps each box to its real table and keeps only the fields that cross the API. | Every CP↔PP link (R40–R69) points at a real PP table, including our IDs that PP stores (R52–R54), and nobody has to guess PP's schema. |

---

## 3. Stores at a glance

| Store | Technology | Feature groups and tables |
|---|---|---|
| **Core DB** | PostgreSQL 17 (Docker) | [§4 Identity and login](#g-identity): [`account`](#tbl-account), [`sso_identity`](#tbl-sso_identity), [`customer`](#tbl-customer), [`activation_token`](#tbl-activation_token), [`refresh_token`](#tbl-refresh_token)<br>[§5 Reference data](#g-reference): [`country`](#tbl-country), [`currency`](#tbl-currency), [`city`](#tbl-city)<br>[§6 Premium membership](#g-membership): [`premium_subscription`](#tbl-premium_subscription)<br>[§7 Regional events](#g-events): [`regional_event`](#tbl-regional_event), [`event_favorite`](#tbl-event_favorite)<br>[§8 Notifications](#g-notifications): [`notification`](#tbl-notification), [`notification_suggestion`](#tbl-notification_suggestion)<br>[§9 Booking and payment](#g-booking): [`booking_order`](#tbl-booking_order), [`payment_attempt`](#tbl-payment_attempt), [`booking_command`](#tbl-booking_command), [`booking_mirror`](#tbl-booking_mirror), [`return_payout`](#tbl-return_payout)<br>[§10 Reviews and rating statistics](#g-reviews): [`review_shard`](#tbl-review_shard), [`review_bucket_map`](#tbl-review_bucket_map), [`review_locator`](#tbl-review_locator)<br>[§11 Integration (Kafka, outbox, inbox)](#g-integration): [`core_outbox`](#tbl-core_outbox), [`inbox_message`](#tbl-inbox_message), [`kafka_request`](#tbl-kafka_request) |
| **Review shard 0 and shard 1** | PostgreSQL 17 (Docker), identical schema on each shard | [§10 Reviews and rating statistics](#g-reviews): [`provider_review_state`](#tbl-provider_review_state), [`rating_category`](#tbl-rating_category), [`feedback_option`](#tbl-feedback_option), [`review`](#tbl-review), [`review_score`](#tbl-review_score), [`review_feedback`](#tbl-review_feedback), [`review_archive`](#tbl-review_archive), [`review_outbox`](#tbl-review_outbox) |
| **Provider Portal (Team 11)** | Their database — Team 11's real tables on the shared ERD; §12 lists the fields CP uses | [§12 Provider Portal tables (Team 11)](#g-pp): [PP `City`](#tbl-pp_city), [PP `Branch`](#tbl-pp_branch), [PP `Provider Account`](#tbl-pp_provider), [PP `Room Identity`](#tbl-pp_room), [PP `Discount Package`](#tbl-pp_discount_package), [PP `Quote`](#tbl-pp_quote), [PP `Booking`](#tbl-pp_booking), [PP `Return Payout`](#tbl-pp_return_payout) |
| **Auth Redis** (dedicated) | Redis 7 | `revoked:{jti}`, `login-fail:{account_id}`, `login-lock:{account_id}`, `{operation}-source:{source}` (request limits), `sso-state:{stateDigest}`, `sso-ticket:{ticketDigest}` — [§4 Identity and login](#g-identity) |
| **Cache Redis** | Redis 7 | `rating:{provider_id}:{statistics_version}`, 60 s TTL — [§10 Reviews and rating statistics](#g-reviews) |
| **Object storage** | RustFS (S3-compatible) | resized avatars, `customer.avatar_object_key` — [§4 Identity and login](#g-identity) |

---

## <a id="g-identity"></a>4. Identity and login

**SRS:** CP SRS §2.1 Customer registration, §2.2 Login and session, §2.3 Profile (CP-REG, CP-LOGIN, CP-PROFILE)  
**ERD colour:** blue (Identity & account) · **Decisions:** [D4](#2-decision-log), [D9](#2-decision-log)

**Tables:** [`account`](#tbl-account) · [`sso_identity`](#tbl-sso_identity) · [`customer`](#tbl-customer) · [`activation_token`](#tbl-activation_token) · [`refresh_token`](#tbl-refresh_token)

**Deletion order.** The foreign keys defined by the identity migration use PostgreSQL's default NO ACTION. Delete dependent rows before the parent account. The planned #41 cleanup rechecks under the account lock that a LOCAL customer is still `PENDING_ACTIVATION`, at least one activation link was issued, every link is expired and unused, and no session, Google identity or unrelated business reference exists. It removes the expired links and profile before the account in the same transaction. Other references must prevent deletion.

**Not in tables:** the dedicated **Auth Redis** holds `revoked:{jti}`, `login-fail:{account_id}` and `login-lock:{account_id}` (5 wrong passwords in 60 seconds lock the account for 15 minutes, CP-LOGIN-M02–M04), and `{operation}-source:{source}`, which limits how often one address may call register, login and similar endpoints. For Google sign-in, `sso-state:{stateDigest}` holds the PKCE verifier, nonce, redirect URI and browser-binding digest. `sso-ticket:{ticketDigest}` holds the verified identity, intended purpose and binding digest. Derive suffixes with SHA-256. Each record expires ten minutes after issue. Atomically consume only on matching binding and, for a ticket, matching purpose (CP-REG-U01, CP-LOGIN-U01). Resized avatars live in **object storage**, referenced by `customer.avatar_object_key` (CP-PROFILE-M01).

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R01 | account 1 → 0..1 customer | FK | A customer profile is attached to a login account, and only CUSTOMER accounts get one. Admin accounts have none. |
| R02 | account 1 → 0..1 sso_identity | FK | An account can be linked to one SSO login (e.g. Google). |
| R03 | account 1 → 0..\* activation_token | FK | An account can be sent several activation links, for example after a resend. |
| R04 | account 1 → 0..\* refresh_token | FK | A session can have multiple rotation rows and at most one unrevoked refresh token. |
| R05 | refresh_token → refresh_token (`replaced_by_id`) | FK | Rotation chain: each refresh token points to the token that replaced it. If an old token in the chain is reused, the whole chain can be revoked. |
| R06 | country 1 → 0..\* customer | FK | The customer's country of residence, picked from the country list (any country; it is not the phone code or the accommodation's country, CP-REG-S04). Only cities are limited to AU/VN. |

**Also linked from other groups:** R09 `account` → `regional_event` ([§7 Regional events](#g-events)) · R10 `customer` → `event_favorite` ([§7 Regional events](#g-events)) · R12 `customer` → `premium_subscription` ([§6 Premium membership](#g-membership)) · R13 `customer` → `notification` ([§8 Notifications](#g-notifications)) · R19 `customer` → `booking_order` ([§9 Booking and payment](#g-booking)) · R27 `customer` → `review_locator` ([§10 Reviews and rating statistics](#g-reviews)) · R39 `customer` → `review` ([§10 Reviews and rating statistics](#g-reviews)) · R54 `customer` → PP `Booking` ([§12 Provider Portal tables (Team 11)](#g-pp))

**Rules**

- **No cascade.** No foreign key in the core database has `ON DELETE`, so an account can be deleted only after its customer profile, tokens and Google link. A clean-up of unfinished registrations has to delete those first.

**Tables in this group**

#### <a id="tbl-account"></a>`account`
*Core DB* — Login identity for customers and admins. One row per person; unique email AND unique phone so either identifier resolves to exactly one account.  
**Requirements:** CP-REG-S01–S03, M01–M03; CP-LOGIN-S01, M01–M03; REG-U02 (SSO has no local password)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `account_id` | `uuid` | PK |  | gen_random_uuid() |
| `email_normalized` | `varchar(254)` | UQ |  | lower-cased; CP-REG-M02 pattern |
| `calling_code` | `varchar(4)` |  |  | e.g. '+84', '+61' |
| `national_number` | `varchar(12)` |  |  | digits only, < 13 (CP-REG-M03) |
| `phone_e164` | `varchar(16)` | UQ |  | generated: calling_code || national_number |
| `password_hash` | `text` |  | yes | LOCAL uses the Argon2id PHC string starting with `$argon2id$` without a `{argon2}` prefix. NULL for SSO. |
| `auth_method` | `text` |  |  | 'LOCAL' | 'SSO' |
| `role` | `text` |  |  | 'CUSTOMER' | 'ADMIN' (public sign-up is always CUSTOMER) |
| `status` | `text` |  |  | 'PENDING_ACTIVATION' | 'ACTIVE' | 'DISABLED' |
| `activated_at` | `timestamptz` |  | yes |  |
| `auth_version` | `bigint` |  |  | default 1; bump on password/security change to invalidate tokens |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `(auth_method = 'LOCAL') = (password_hash IS NOT NULL)` (`ck_account_method_password`) · `status <> 'ACTIVE' OR activated_at IS NOT NULL` (`ck_account_active_timestamp`) · `role IN ('CUSTOMER','ADMIN')` (`ck_account_role`) · the values of `auth_method` and `status` (`ck_account_auth_method`, `ck_account_status`) · `email_normalized` is not empty, trimmed and lower case (`ck_account_normalized_email`) · `calling_code ~ '^[+][1-9][0-9]{0,2}$'` (`ck_account_calling_code`) · `national_number ~ '^[0-9]{1,12}$'` (`ck_account_national_number`) · `password_hash` starts with `$argon2id$` (`ck_account_password_hash`) · `auth_version >= 1` (`ck_account_auth_version`)

**Enforced by:** DB: unique email/phone, checks. Service: email/password/phone validation (also in UI), Redis lockout.

**Password hashing.** Registration, login and the development seed loader use the same Spring `PasswordEncoder`: `Argon2PasswordEncoder(16, 32, 1, 19456, 2)` (16-byte salt, 32-byte hash, one lane, 19,456 KiB, two iterations). Generate a fresh salt for each LOCAL password. Store only the encoded value and check resource usage on the deployment target.

#### <a id="tbl-sso_identity"></a>`sso_identity` ★
*Core DB* — Links an account to its Google identity (the squad-selected SSO provider). The provider subject, not the email, identifies the user.  
**Requirements:** CP-REG-U01/U02; CP-LOGIN-U01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `sso_identity_id` | `uuid` | PK |  | gen_random_uuid() |
| `account_id` | `uuid` | FK,UQ |  | → account; one Google link per account |
| `provider` | `text` | UQ1 |  | 'GOOGLE' |
| `provider_subject` | `text` | UQ1 |  | Google 'sub' claim |
| `email_at_link` | `varchar(254)` |  |  | email Google reported when linked |
| `linked_at` | `timestamptz` |  |  | now() |

**Rules:** `provider = 'GOOGLE'` (`ck_sso_identity_google`)

**Enforced by:** Service: verify the Google id_token before insert; account.auth_method = SSO.

#### <a id="tbl-customer"></a>`customer`
*Core DB* — Customer profile (1:1 with a CUSTOMER account; ADMIN accounts have none). Holds registration fields that are not credentials.  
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

#### <a id="tbl-activation_token"></a>`activation_token`
*Core DB* — Single-use email activation link. Only the hash of the token is stored.  
**Requirements:** CP-REG-S03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `activation_id` | `uuid` | PK |  | gen_random_uuid() |
| `account_id` | `uuid` | FK |  | → account |
| `token_hash` | `bytea` | UQ |  | SHA-256 of the emailed token |
| `created_at` | `timestamptz` |  |  | now() |
| `expires_at` | `timestamptz` |  |  | 24 hours after `created_at` |
| `consumed_at` | `timestamptz` |  | yes | set when used; reuse rejected |

**Rules:** `expires_at > created_at` (`ck_activation_token_expiry`) · `octet_length(token_hash) = 32` (`ck_activation_token_digest`)

**Indexes:** `(account_id)`

**Enforced by:** Service: consume token + set account ACTIVE in one transaction.

#### <a id="tbl-refresh_token"></a>`refresh_token` ★
*Core DB* — Long-lived refresh tokens for local and SSO sessions (rotation: each use issues a new token in the same family; reuse of an old one revokes the family).  
**Requirements:** CP-LOGIN-U02 (access/refresh); access-token revocation stays in Redis (CP-LOGIN-M03/M04)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `refresh_token_id` | `uuid` | PK |  | gen_random_uuid() |
| `account_id` | `uuid` | FK |  | → account |
| `family_id` | `uuid` |  |  | all rotations of one login session |
| `token_hash` | `bytea` | UQ |  | only the hash is stored |
| `issued_at` | `timestamptz` |  |  | now() |
| `expires_at` | `timestamptz` |  |  | 7 days after login; a renewal keeps the original end |
| `revoked_at` | `timestamptz` |  | yes | logout, rotation or reuse detection |
| `replaced_by_id` | `uuid` | FK,UQ | yes | → refresh_token (next in rotation); UNIQUE makes R05 at most one-to-one: a token can replace only one old token |

**Rules:** `expires_at > issued_at` (`ck_refresh_token_expiry`) · `octet_length(token_hash) = 32` (`ck_refresh_token_digest`) · `replaced_by_id IS NULL OR (revoked_at IS NOT NULL AND replaced_by_id <> refresh_token_id)` (`ck_refresh_token_rotation`) · the successor has the same `account_id`, `family_id` and `expires_at` (composite FK behind R05), and no two tokens share a successor

**Indexes:** `UNIQUE (family_id) WHERE revoked_at IS NULL` (`uq_refresh_token_live_family`) — one live token per login session, counting expired rows too

**Enforced by:** Service: rotate on every /auth/refresh, in one transaction with the account locked and in this order: revoke the old token, insert the new one, link the two. Inserting first breaks the live-family index. Revoke the family on reuse or logout. The browser holds the token in an HttpOnly cookie.

---

## <a id="g-reference"></a>5. Reference data

**SRS:** CP SRS §2.1 (country of residence, CP-REG-S04), §2.4 and §2.5 (cities for search and events); contract conventions (money)  
**ERD colour:** grey (Location & reference) · **Decisions:** [D5](#2-decision-log), [D11](#2-decision-log)

**Tables:** [`country`](#tbl-country) · [`currency`](#tbl-currency) · [`city`](#tbl-city)

**Not drawn in the ERD:** every `currency` column is an FK → `currency.code` (`premium_subscription`, `notification_suggestion`, `booking_order`, `payment_attempt`, `return_payout`). The lines are left out so the diagram stays readable.

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R07 | country 1 → 0..\* city | FK | Each city belongs to one country. |

**Also linked from other groups:** R06 `country` → `customer` ([§4 Identity and login](#g-identity)) · R08 `city` → `regional_event` ([§7 Regional events](#g-events)) · R49 PP `City` → `city` ([§12 Provider Portal tables (Team 11)](#g-pp))

**Tables in this group**

#### <a id="tbl-country"></a>`country`
*Core DB* — Selectable country-of-residence list (GET /countries).  
**Requirements:** CP-REG-S04

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `country_code` | `char(2)` | PK |  | ISO 3166-1, e.g. 'VN', 'AU' |
| `name` | `text` |  |  |  |

**Rules:** `country_code ~ '^[A-Z]{2}$'`

#### <a id="tbl-currency"></a>`currency` ★
*Core DB* — Currencies the system handles and their minor-unit exponent, so integer amounts are interpreted correctly.  
**Requirements:** Contract conventions (Money); Premium USD (CP-SUB-S01); room prices in USD (agreed 22 Dec)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `code` | `char(3)` | PK |  | ISO 4217. Every price uses 'USD'; 'VND' and 'AUD' are also in the reference data but unused |
| `minor_unit_exponent` | `smallint` |  |  | USD 2 (VND 0, AUD 2) |
| `name` | `text` |  |  |  |

**Rules:** `minor_unit_exponent BETWEEN 0 AND 3`

#### <a id="tbl-city"></a>`city`
*Core DB* — Copy of Provider Portal's city list (20 cities, decision B1), loaded by our migrations and fetched from PP at every start of the backend; PP owns it because providers add branches in new cities. The same city_id is used by events, search and PP branches.  
**Requirements:** CP-EVENT-S01, M02; CP-SEARCH-S01; PP-ROOM-S01; contract §4 (`catalogue.cities.list`), §5b

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `city_id` | `text` | PK |  | '{country}-{code}', e.g. 'VN-HCM', 'AU-SYD' |
| `country_code` | `char(2)` | FK |  | → country |
| `name` | `text` |  |  |  |
| `time_zone` | `text` |  |  | IANA zone, e.g. 'Asia/Ho_Chi_Minh' |

---

## <a id="g-membership"></a>6. Premium membership

**SRS:** CP SRS §2.5 Premium membership (CP-SUB-S01, CP-SUB-S02)  
**ERD colour:** magenta (Membership, events & subscription) · **Decisions:** [D8](#2-decision-log)

**Tables:** [`premium_subscription`](#tbl-premium_subscription)

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R12 | customer 1 → 0..\* premium_subscription | FK | Each paid period is one row. Membership is worked out from PAID periods; there is no flag on `customer`. |

**Also linked from other groups:** R16 `premium_subscription` → `notification` ([§8 Notifications](#g-notifications)) · R21 `premium_subscription` → `payment_attempt` ([§9 Booking and payment](#g-booking))

**Tables in this group**

#### <a id="tbl-premium_subscription"></a>`premium_subscription`
*Core DB* — One row per annual Premium purchase. A customer has Premium access while a PAID period satisfies `starts_at <= now < ends_at`. Access ends at the boundary even if the notification job runs later.
**Requirements:** CP-SUB-S01, S02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `subscription_id` | `uuid` | PK |  | gen_random_uuid() |
| `customer_id` | `uuid` | FK |  | → customer |
| `purchase_key` | `uuid` | UQ |  | Idempotency-Key header of POST /subscriptions; a retry returns the same purchase |
| `amount_minor` | `bigint` |  |  | 10000 (USD 100) |
| `currency` | `char(3)` | FK |  | → currency; 'USD' |
| `purchase_status` | `text` |  |  | `PENDING_PAYMENT`, `PAID` or `FAILED` |
| `starts_at` | `timestamptz` |  | yes | set when PAID |
| `ends_at` | `timestamptz` |  | yes | starts_at + 1 year |
| `payment_ref` | `text` |  | yes | Payment reference copied from `activate` on verified success. |
| `failure_reason` | `text` |  | yes | Final failure reason copied from `recordFailure`. A retryable card decline leaves the purchase pending. |
| `expiry_notified_at` | `timestamptz` |  | yes | Time the expiry notices were recorded for this period. NULL until then. |
| `checkout_opened_at` | `timestamptz` |  | yes | When the payment page of this purchase was opened. NULL = nobody was ever given a page, so a new purchase may replace this one after 35 minutes. Once set, only the payment result ends the purchase. |
| `created_at` | `timestamptz` |  |  | now() |

**Rules:** `amount_minor = 10000 AND currency = 'USD'` · `(purchase_status = 'PAID') = (starts_at IS NOT NULL AND ends_at IS NOT NULL)` · `ends_at > starts_at` · `PAID has payment_ref`

**Indexes:** `UNIQUE (customer_id) WHERE purchase_status = 'PENDING_PAYMENT'` · `EXCLUDE overlapping PAID periods per customer (btree_gist)` · `(ends_at) WHERE purchase_status = 'PAID' AND expiry_notified_at IS NULL`

**Enforced by:** Service: activate only after verified payment; renewal = new row starting at the latest ends_at.

Premium reads its own payment fields for `GET /subscriptions/me`. Booking & Payment owns `payment_attempt`.

**Expiry notices (built, #124).** The hourly job selects PAID periods with `ends_at <= now`, NULL `expiry_notified_at` and no later PAID period for that customer. Record the IN_APP and EMAIL notices, their outbox work and the period marker in one core transaction. On retry, reuse the same per-channel keys in [§8](#g-notifications). The marker records scheduling only. An email can still be delivered twice if a worker stops after sending and before recording the result.

---

## <a id="g-events"></a>7. Regional events

**SRS:** CP SRS §2.5 Regional events (CP-EVENT-S01–U03)  
**ERD colour:** magenta (Membership, events & subscription) · **Decisions:** [D11](#2-decision-log)

**Tables:** [`regional_event`](#tbl-regional_event) · [`event_favorite`](#tbl-event_favorite)

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R08 | city 1 → 0..\* regional_event | FK | Each event takes place in one city (the contract's `cityId`). |
| R09 | account 1 → 0..\* regional_event | FK | Records which admin created the event. |
| R10 | customer 1 → 0..\* event_favorite | FK | The customer who saved the event as a favourite. |
| R11 | regional_event 1 → 0..\* event_favorite | FK | The event that was favourited. `event_favorite` is the many-to-many link between customers and events, and it also holds `notify_at`. |

**Also linked from other groups:** R14 `regional_event` → `notification` ([§8 Notifications](#g-notifications)) · R17 `event_favorite` → `notification` ([§8 Notifications](#g-notifications))

**Rules**

- **Event notification timing (CP-EVENT-U03).** `notify_at = max(favorited_at, trigger)`, where `trigger` = 00:00 in the event city time zone (`city.time_zone`) on (local start date − 2 calendar months − 1 day), clamped at month ends. This follows the SRS example: an event on 12 April 2027 triggers on 11 February 2027, so Tim (favourited 15 Feb) is notified immediately and Andy (favourited 12 Dec) on 11 Feb. If the event is ongoing or the trigger has passed, notify immediately; otherwise a scheduler sends it at `notify_at`. Editing other event fields does not retrigger; `notified_at` prevents repeats. Recipients must still be active Premium and still favoriting.

**Tables in this group**

#### <a id="tbl-regional_event"></a>`regional_event`
*Core DB* — Admin-managed regional tourist events. Shown to active Premium customers only. Cancelled, never hard-deleted once favorited.  
**Requirements:** CP-EVENT-S01, M01–M03, U03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `event_id` | `uuid` | PK |  | gen_random_uuid() |
| `city_id` | `text` | FK |  | → city |
| `created_by_account_id` | `uuid` | FK |  | → account (role ADMIN) |
| `name` | `text` |  |  | at most 200 characters (checked by the API) |
| `description` | `text` |  |  | at most 4000 characters (checked by the API); empty when none |
| `location` | `text` |  |  | venue / address within the city; at most 300 characters (checked by the API) |
| `starts_at` | `timestamptz` |  |  | UTC instant |
| `ends_at` | `timestamptz` |  |  | UTC; tells whether the event is ongoing (EVENT-U03) |
| `status` | `text` |  |  | 'PUBLISHED' (default) | 'CANCELLED' (PUT /admin/events cancels; never hard-deleted) |
| `version` | `bigint` |  |  | default 1; +1 on every edit |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `ends_at > starts_at` · `version >= 1`

**Indexes:** `(city_id, starts_at) WHERE status = 'PUBLISHED'`

**Enforced by:** Service: ADMIN-only writes; text limits on name, location and description (400 VALIDATION_FAILED, `too_long`); Premium-only reads; PUT requires the current version (409 VERSION_CONFLICT); a changed starts_at recomputes notify_at on unsent favorites.

#### <a id="tbl-event_favorite"></a>`event_favorite`
*Core DB* — A Premium customer favoriting one event (favorites are events, not cities). Also holds the EVENT-U03 notification schedule.  
**Requirements:** CP-EVENT-M01, U01–U03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `favorite_id` | `uuid` | PK |  | new id on every re-favorite |
| `customer_id` | `uuid` | FK,UQ1 |  | → customer |
| `event_id` | `uuid` | FK,UQ1 |  | → regional_event |
| `created_at` | `timestamptz` |  |  | now() |
| `notify_at` | `timestamptz` |  |  | max(created_at, trigger); trigger = 00:00 city time on start date − 2 months − 1 day — EVENT-U03 |
| `notified_at` | `timestamptz` |  | yes | set once the broker has stored `event.favorited`; the notice follows with PP's answer |
| `claimed_until` | `timestamptz` |  | yes | a reminder scheduler is sending it until this time (5 minutes); after that it is free again. NULL when never claimed, or after an admin edit |
| `scheduled_event_version` | `bigint` |  |  | event version notify_at was computed from |

**Rules:** `notify_at >= created_at` · `scheduled_event_version >= 1`

**Indexes:** `(notify_at) WHERE notified_at IS NULL — scheduler scan` · `(event_id)`

**Enforced by:** Service: requires active Premium at favorite time and again at delivery. DELETE /events/{id}/favorite deletes the row; sent notifications keep favorite_instance_id (R17).

---

## <a id="g-notifications"></a>8. Notifications

**SRS:** CP SRS §2.5 event reminders (CP-EVENT-M03, U02) and §2.7 booking outcomes (CP-MONEY-S01, M02)  
**ERD colour:** magenta (Membership, events & subscription)

**Tables:** [`notification`](#tbl-notification) · [`notification_suggestion`](#tbl-notification_suggestion)

R14–R16 are "0..1" because each notification is about exactly one of the three: an event, a booking order or a Premium purchase. The other two columns stay empty.

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R13 | customer 1 → 0..\* notification | FK | Who receives the notification. |
| R14 | regional_event 0..1 → 0..\* notification | FK | Set when the notification is about an event, such as a reminder. |
| R15 | booking_order 0..1 → 0..\* notification | FK | Set when it is about a booking, such as confirmed, cancelled or payout status. |
| R16 | premium_subscription 0..1 → 0..\* notification | FK | Set when it is about membership: activated or ended. |
| R17 | event_favorite → notification (dashed) | REF | The favourite that triggered the reminder. Deliberately not a foreign key, so the notification stays in the history after the customer removes the favourite. |
| R18 | notification 1 → 0..2 notification_suggestion | FK | An event reminder suggests up to 2 nearby providers. |

**Also linked from other groups:** R45 PP `Provider Account` → `notification_suggestion` ([§12 Provider Portal tables (Team 11)](#g-pp))

**Tables in this group**

#### <a id="tbl-notification"></a>`notification`
*Core DB* — Persistent in-app / email notifications. Exactly one business subject: an event, a booking order or a subscription.  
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
| `content_snapshot` | `jsonb` |  |  | Plain text title and body plus kind-specific details (EVENT, including city search link, BOOKING or SUBSCRIPTION). Suggestions remain separate. Use favorite_instance_id and event_version for private delivery checks. Keep correlation data out of the public DTO. |
| `dedupe_key` | `text` | UQ |  | Use `{customerId}:{channel}:` followed by `BOOKING:{orderId}:{version}`, `CANCEL_REFUSED:{commandId}` (a refused cancellation, which has no new PP version), `PAYOUT:{orderId}:{version}` (money back; a cancellation can have the same version), `EVENT:{favoriteId}:{eventVersion}`, `PREMIUM_ACTIVATED:{subscriptionId}` or `PREMIUM_EXPIRED:{subscriptionId}`. Use full UUIDs, the PP booking version or the original requested event version, and `IN_APP` or `EMAIL`. Retain the key on retries. |
| `delivery_status` | `text` |  |  | PENDING / SENT / FAILED / SUPPRESSED; delivery handling, not proof of browser display |
| `published_at` | `timestamptz` |  | yes | When the notice became visible in the inbox. Set once on IN_APP save, visible on commit. NULL for EMAIL. |
| `created_at` | `timestamptz` |  |  | now() |
| `delivered_at` | `timestamptz` |  | yes |  |
| `read_at` | `timestamptz` |  | yes | in-app only |

**Rules:** `num_nonnulls(event_id, order_id, subscription_id) = 1` · `kind matches the non-null subject column` · `(channel = 'IN_APP') = (published_at IS NOT NULL)` · `read_at only for IN_APP` · `EVENT has favorite_instance_id and event_version` · `SENT has delivered_at`

**Indexes:** `(customer_id, created_at DESC, notification_id DESC)`

**Enforced by:** Notification joins the caller's core transaction. Validate eligibility through commit. For EVENT, correlate the original favorite instance and expected version with the request before checking current state. Store that request context durably in CP without extending the PP wire contract. Definitive ineligibility creates no visible notice. On dependency failure retry the input. Insert suggestion children and outbox work only when the corresponding channel row was inserted.

For IN_APP, publish on save. Recheck eligibility before sending after commit. A later disqualification ends the push as SUPPRESSED while preserving publication and read history. Retry transient failures. SENT and delivered_at describe completed best-effort handling, including offline completion. Neither indicates browser receipt. EMAIL has separate delivery handling. Hide published EVENT history while Premium is inactive. Apply identical visibility to list, counts and mark-read. The first successful read sets read_at once.

#### <a id="tbl-notification_suggestion"></a>`notification_suggestion`
*Core DB* — The top-2 provider suggestions PP returned for an event notification (display snapshot, not inventory).  
**Requirements:** CP-EVENT-M02, M03; PP-EVENT-S02/U01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `notification_id` | `uuid` | PK,FK |  | → notification |
| `rank` | `smallint` | PK |  | 1 or 2 |
| `provider_id` | `text` | REF |  | PP provider |
| `provider_name` | `text` |  |  |  |
| `provider_type` | `text` |  |  | 'RESORT' | 'HOTEL' | 'MOTEL_HOSTEL' | 'HOMESTAY' |
| `room_name` | `text` |  | yes | the room the nightly price is for (PP's lowest-priced room) |
| `room_type` | `text` |  | yes | 'BUNK' | 'SINGLE_TWIN' | 'DOUBLE' |
| `logo_url` | `text` |  | yes |  |
| `overall_rating` | `numeric(3,2)` |  | yes | 1.00–5.00; null = no ratings yet |
| `nightly_amount_minor` | `bigint` |  |  |  |
| `currency` | `char(3)` | FK |  | → currency |

**Rules:** `rank IN (1,2)` · `UNIQUE (notification_id, provider_id)` · `overall_rating BETWEEN 1 AND 5` · `nightly_amount_minor > 0`

---

## <a id="g-booking"></a>9. Booking and payment

**SRS:** CP SRS §2.7 Booking requests, payment and outcomes (CP-BOOK-S01–S02, CP-MONEY-S01–U03)  
**ERD colour:** orange (Quote, booking & payment); `return_payout` is purple (Booking outcome & return payout) · **Decisions:** [D6](#2-decision-log), [D7](#2-decision-log)

**Tables:** [`booking_order`](#tbl-booking_order) · [`payment_attempt`](#tbl-payment_attempt) · [`booking_command`](#tbl-booking_command) · [`booking_mirror`](#tbl-booking_mirror) · [`return_payout`](#tbl-return_payout)

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R19 | customer 1 → 0..\* booking_order | FK | CP's checkout order: room, dates, guests and the quoted price. |
| R20 | booking_order 0..1 → 0..\* payment_attempt | FK | Payment attempts for an order. A failed attempt can be retried, but only one attempt can be open or successful at a time. |
| R21 | premium_subscription 0..1 → 0..\* payment_attempt | FK | The same payment table handles the USD 100 Premium charge. Each attempt is for an order or for a subscription, never both. |
| R22 | booking_order 1 → 0..\* booking_command | FK | Messages CP sent to PP for this order (create, cancel). |
| R23 | kafka_request 0..1 ↔ 0..1 booking_command | FK | Links a command to its Kafka request row, which holds the correlation ID and resend tracking. |
| R24 | booking_order 1 → 0..1 booking_mirror | FK | Once PP accepts, CP keeps a local copy of the booking (`booking_ref`, status, version). |
| R25 | payment_attempt 1 → 0..\* return_payout | FK | Each return payout points back to the original payment (PP-MONEY-M03). |
| R26 | booking_mirror 0..1 → 0..\* return_payout | FK | The cancelled booking the payout belongs to. Empty when PP rejected the booking after payment (409), because no booking was ever created. |

**Also linked from other groups:** R15 `booking_order` → `notification` ([§8 Notifications](#g-notifications)) · R28 `booking_mirror` → `review_locator` ([§10 Reviews and rating statistics](#g-reviews)) · R38 `booking_mirror` → `review` ([§10 Reviews and rating statistics](#g-reviews)) · R40 PP `Provider Account` → `booking_order` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R41 PP `Room Identity` → `booking_order` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R42 PP `Quote` → `booking_order` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R43 PP `Booking` → `booking_mirror` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R50 PP `Discount Package` → `booking_order` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R51 PP `Return Payout` → `return_payout` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R52 `booking_order` → PP `Booking Request` ([§12 Provider Portal tables (Team 11)](#g-pp)) · R53 `payment_attempt` → PP `Booking Request` ([§12 Provider Portal tables (Team 11)](#g-pp))

**Rules**

- **Booking flow (contract §7).** 1) PP quote → `booking_order` (DRAFT) · 2) `payment_attempt` SUCCEEDED → order PAID · 3) `booking_command` CREATE (+ `kafka_request`), order SENT, in the same transaction → PP reply creates `booking_mirror` (PENDING_APPROVAL) · 4) PP outcomes (via `inbox_message`) update `booking_mirror` / `return_payout` only when their version is newer; a REJECTED outcome (paid order refused, no `booking_ref`) sets the order REJECTED and creates a `return_payout` with no `booking_ref` · 5) each outcome creates a `notification` (real-time + confirmation email).
- **Booking display groups (CP-BOOK-S02).** Derived, not stored. **Pending & Active** = paid, not cancelled, today < check_out · **Not Reviewed** = confirmed, stay started, no ACTIVE `review_locator` row · **Past** = reviewed and today > check_out; cancelled and rejected orders are also shown here (team decision — the SRS groups do not cover them).

**Tables in this group**

#### <a id="tbl-booking_order"></a>`booking_order`
*Core DB* — CP's checkout order. Created from a PP quote before payment; frozen once a payment attempt exists. Pay first, then book.  
**Requirements:** CP-BOOK-S01, S02; CP-MONEY-M01; PP-DISCOUNT-S02; contract §7a–7c

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `order_id` | `uuid` | PK |  | sent to PP as cp_order_id |
| `customer_id` | `uuid` | FK |  | → customer |
| `provider_id` | `text` | REF |  | PP provider; from the search result, sent to PP in the quote (7a) because PP picks its booking shard by it |
| `room_id` | `text` | REF |  | PP room |
| `quote_id` | `varchar(64)` | REF,UQ |  | PP quote (7a); up to 64 characters, sent back unchanged in 7c |
| `quote_expires_at` | `timestamptz` |  |  | charge only before this |
| `check_in` | `date` |  |  | property-local date |
| `check_out` | `date` |  |  | exclusive |
| `property_time_zone` | `text` |  |  | IANA zone, from the quote (E7 `timeZone`) |
| `quantity` | `integer` |  |  | rooms |
| `adults` | `integer` |  |  |  |
| `children` | `integer` |  |  |  |
| `guest_name` | `varchar(100)` |  |  | who checks in, asked in the booking form; default 'Guest' (orders from before 2 Jan); sent to PP as `guestName` (7c) |
| `membership_at_quote` | `text` |  |  | 'STANDARD' | 'PREMIUM' — fixed at quote time |
| `discount_package_id` | `text` | REF | yes | PP discount package applied |
| `discount_package_version` | `integer` |  | yes |  |
| `subtotal_minor` | `bigint` |  |  |  |
| `discount_minor` | `bigint` |  |  | default 0: no package |
| `total_minor` | `bigint` |  |  | amount charged |
| `currency` | `char(3)` | FK |  | → currency; 'USD' |
| `room_snapshot` | `jsonb` |  |  | provider name + room name/type/images at order time (shown by GET /bookings/me) |
| `status` | `text` |  |  | 'DRAFT' (default) | 'PAID' | 'SENT' | 'UNKNOWN' | 'ACCEPTED' | 'REJECTED' |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `check_out > check_in` · `quantity > 0 AND quantity <= adults + children` · `total_minor = subtotal_minor - discount_minor AND total_minor > 0` · `adults >= 1 AND children >= 0` · `guest_name` is not blank · `discount_package_id` and `discount_package_version` are both set or both empty

**Indexes:** `(customer_id, created_at DESC)`

**Enforced by:** Service: the request fields never change after the order is made.

#### <a id="tbl-payment_attempt"></a>`payment_attempt`
*Core DB* — One payment operation against the sandbox gateway, for either a booking order or a Premium purchase. Retries reuse the row and idempotency key.  
**Requirements:** CP-MONEY-M01; CP-SUB-S01; PP-MONEY-M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `payment_id` | `uuid` | PK |  | gen_random_uuid() |
| `order_id` | `uuid` | FK | yes | → booking_order |
| `subscription_id` | `uuid` | FK | yes | → premium_subscription |
| `gateway` | `text` |  |  | e.g. 'STRIPE_SANDBOX' |
| `gateway_payment_ref` | `text` | UQ | yes | payment_ref sent to PP |
| `checkout_session_id` | `text` | UQ | yes | Stripe Checkout Session id (cs_…), saved when the page is created. Used to give a retry the same page, to close the page at expiry, and to match Stripe's webhook to this attempt |
| `checkout_expires_at` | `timestamptz` |  | yes | planned closure deadline, independent of confirmed gateway closure — the order's `expires_at` for a booking, 30 minutes after creation for Premium |
| `idempotency_key` | `uuid` | UQ |  | Booking uses the `Idempotency-Key` of `POST /payments`. Premium uses `UUID.nameUUIDFromBytes(("PREMIUM:" + purchaseKey).getBytes(UTF_8))`. Forward this stable attempt key to the gateway. |
| `amount_minor` | `bigint` |  |  | = order total / 10000 USD |
| `currency` | `char(3)` | FK |  | → currency |
| `status` | `text` |  |  | 'CREATED' (default) | 'PENDING' | 'UNKNOWN' | 'SUCCEEDED' | 'FAILED' |
| `failure_reason` | `text` |  | yes | exact gateway cause (CP-MONEY-M01) |
| `created_at` | `timestamptz` |  |  | now() |
| `succeeded_at` | `timestamptz` |  | yes |  |

**Rules:** `num_nonnulls(order_id, subscription_id) = 1` · `(checkout_session_id IS NULL) = (checkout_expires_at IS NULL)` · `status <> 'SUCCEEDED' OR (gateway_payment_ref IS NOT NULL AND succeeded_at IS NOT NULL)` · `(amount_minor, currency) = the order's (total_minor, currency), or (10000, 'USD') for Premium — copied server-side, never from the client`

**Indexes:** `UNIQUE (order_id) WHERE status IN ('CREATED','PENDING','UNKNOWN','SUCCEEDED')` · `UNIQUE (subscription_id) WHERE status IN ('CREATED','PENDING','UNKNOWN','SUCCEEDED')`

**Enforced by:** Service: verify the result server-to-server (never trust the browser redirect); never charge twice.

#### <a id="tbl-booking_command"></a>`booking_command`
*Core DB* — A durable CP→PP request about an order (create or cancel). A timeout leaves it UNKNOWN and it is retried with the same identity, never duplicated.  
**Requirements:** CP-BOOK-S01; CP-MONEY-M01, M03; INT-U03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `command_id` | `uuid` | PK |  | gen_random_uuid() |
| `order_id` | `uuid` | FK |  | → booking_order |
| `kind` | `text` |  |  | 'CREATE' | 'CANCEL' |
| `request_id` | `uuid` | FK,UQ | yes | → kafka_request; UNIQUE makes R23 one-to-one |
| `status` | `text` |  |  | 'QUEUED' (default; the backend starts at 'SENT') | 'SENT' | 'UNKNOWN' | 'ACCEPTED' | 'REJECTED' |
| `response_snapshot` | `jsonb` |  | yes | PP's reply |
| `failure_code` | `text` |  | yes | PP's error code: CREATE → INSUFFICIENT_AVAILABILITY, AMOUNT_MISMATCH or QUOTE_EXPIRED; CANCEL → CANCELLATION_CLOSED (contract: error codes) |
| `created_at` | `timestamptz` |  |  | now() |
| `resolved_at` | `timestamptz` |  | yes |  |

**Indexes:** `UNIQUE (order_id) WHERE kind = 'CREATE'` · `UNIQUE (order_id) WHERE kind = 'CANCEL' AND status IN ('QUEUED','SENT','UNKNOWN')`

**Enforced by:** Service: the CREATE command is written in the transaction that records the SUCCEEDED payment.

#### <a id="tbl-booking_mirror"></a>`booking_mirror`
*Core DB* — CP's copy of PP's booking state, updated from create/cancel replies and booking outcomes (7e). Only newer partner versions are applied.  
**Requirements:** CP-BOOK-S02; CP-MONEY-S01, M02, U02; PP-MONEY-M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `booking_ref` | `varchar(64)` | PK,REF |  | PP booking reference; up to 64 characters, sent back unchanged in 7d |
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

#### <a id="tbl-return_payout"></a>`return_payout`
*Core DB* — Money returned to the customer by a separate provider→customer payout after a cancellation or a rejection-after-payment. Not a refund of the original charge.  
**Requirements:** CP-MONEY-M02, M03; PP-MONEY-M02, M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `return_payout_id` | `uuid` | PK |  | gen_random_uuid() |
| `payment_id` | `uuid` | FK |  | → payment_attempt (original charge) |
| `booking_ref` | `varchar(64)` | FK | yes | → booking_mirror; NULL when PP rejected after payment (409) |
| `payout_ref` | `text` | UQ | yes | gateway payout ref; NULL until issued |
| `amount_minor` | `bigint` |  |  |  |
| `currency` | `char(3)` | FK |  | → currency |
| `status` | `text` |  |  | 'PENDING' | 'SUCCEEDED' | 'FAILED' |
| `failure_reason` | `text` |  | yes | gateway cause when FAILED |
| `partner_version` | `bigint` |  |  | version of the PP outcome that set this status |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `status <> 'SUCCEEDED' OR payout_ref IS NOT NULL` · `amount_minor > 0`

**Indexes:** `UNIQUE (payment_id) WHERE status IN ('PENDING','SUCCEEDED')`

**Enforced by:** Service: rows are written only from PP replies/outcomes; CP never initiates the payout. A payout update is applied only if its version > partner_version.

---

## <a id="g-reviews"></a>10. Reviews and rating statistics

**SRS:** CP SRS §2.6 Reviews and rating statistics, our Primary Resource (CP-RATING-S01–U02); sharding BE-M07  
**ERD colour:** teal (Reviews & rating statistics) · **Decisions:** [D3](#2-decision-log), [D12](#2-decision-log)

**Tables:** [`review_shard`](#tbl-review_shard) · [`review_bucket_map`](#tbl-review_bucket_map) · [`review_locator`](#tbl-review_locator) · [`provider_review_state`](#tbl-provider_review_state) · [`rating_category`](#tbl-rating_category) · [`feedback_option`](#tbl-feedback_option) · [`review`](#tbl-review) · [`review_score`](#tbl-review_score) · [`review_feedback`](#tbl-review_feedback) · [`review_archive`](#tbl-review_archive) · [`review_outbox`](#tbl-review_outbox)

`review_shard`, `review_bucket_map` and `review_locator` are in the **core DB**; every other table here exists on **each review shard**.

**Status on 27 Dec 2026:** all 11 tables, the review service and the answers to PP's rating requests are on `dev`.

**Not in tables:** the **Cache Redis** keeps rating statistics under `rating:{provider_id}:{statistics_version}` (60 s TTL, BE-M08).

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R27 | customer 1 → 0..\* review_locator | FK | `review_locator` is the core database's index of reviews: who wrote each one and which shard holds it. |
| R28 | booking_mirror 1 → 0..\* review_locator | FK | The booking that was reviewed. Eligibility comes from this booking. |
| R29 | provider_review_state 1 → 0..\* review | FK | Reviews are grouped by provider, and `provider_id` is the shard key. The state row holds that provider's statistics and their version. |
| R30 | provider_review_state 1 → 0..\* review_archive | FK | Archived reviews stay on the same shard as the provider. |
| R31 | review 1 → 3 review_score | FK | Each review has exactly 3 scores (service, friendliness, room). Deleting the review deletes its scores. |
| R32 | rating_category 1 → 0..\* review_score | FK | Which category each score is for. |
| R33 | rating_category 1 → 6 feedback_option | FK | Each category has 6 feedback options (3 categories × 6 = the 18 codes). |
| R34 | review_score 1 → 0..2 review_feedback | FK | A customer can tick up to 2 feedback options per score. The key includes `star_group`, so the options must match the score's star group (LOW 1–2★, MID 3★ or HIGH 4–5★). |
| R35 | feedback_option 1 → 0..\* review_feedback | FK | Which of the 18 codes was ticked. |
| R36 | review_locator ↔ review (dashed) | REF | From a locator to the active review on its shard. |
| R37 | review_locator ↔ review_archive (dashed) | REF | From a locator to the archived copy, once the review has been deleted or replaced. |
| R38 | booking_mirror 1 → 0..1 review (dashed) | REF | At most one active review per booking. |
| R39 | customer 1 → 0..\* review (dashed) | REF | The review's author, stored in the shard as an ID only. |
| R70 | review_shard 1 → 0..\* review_bucket_map | FK | Which shard each of the 128 buckets is assigned to. |
| R71 | review_shard 1 → 0..\* review_locator | FK | The shard that holds the review; its row gives the host and port to connect to. |

**Also linked from other groups:** R44 PP `Provider Account` → `provider_review_state` ([§12 Provider Portal tables (Team 11)](#g-pp))

**Rules**

- **Review sharding (BE-M07, CP-RATING-U02).** `bucket = sha256(provider_id) mod 128`, where `provider_id` is always the lower-case, hyphenated UUID, so the same provider always gets the same bucket; a versioned bucket map (`review_bucket_map`) assigns buckets to shard 0 or shard 1, and `review_shard` says where each shard is (host, port, database). The backend's shard router follows `provider_id → bucket → shard_no → host:port` and keeps one connection pool per shard; passwords come from the environment (`.env`), never from a table. All review tables carry `provider_id`, so a provider's reviews, scores, feedback, archive and statistics stay on one shard. `review_locator` (core) lets "my reviews" query only the shards that hold the customer's reviews — no scanning all shards.
- **Rating statistics (CP-RATING-M03).** Overall and each subcategory: average + count (+ 1–5 histogram). Per feedback code: `percent = reviews selecting it ÷ reviews with that subcategory × 100`; reviews selecting nothing still count. Archived reviews are excluded. Read `provider_review_state.statistics_version` on the selected shard before checking Cache Redis. Cache only the full aggregates for that provider and version. Read requested comments and compute missing aggregates on the same `REPEATABLE READ` snapshot. An empty provider has version 0 until its first write. Retain its version row after the last deletion.
- **Review deletion (CP-RATING-S04).** One shard transaction: copy review + scores + feedback into `review_archive`, delete the active rows, bump `statistics_version`, write a `review_outbox` event so core marks the locator ARCHIVED.

**Tables in this group**

#### <a id="tbl-review_shard"></a>`review_shard`
*Core DB* — Where each review shard lives, so a `shard_no` leads to an actual database (added 11 Dec after the Milestone 1 interview).  
**Requirements:** BE-M07; CP-RATING-U02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `shard_no` | `smallint` | PK |  | 0 or 1 |
| `host` | `text` |  |  | e.g. `localhost` on a laptop, `review-shard-1` inside Docker |
| `port` | `integer` |  |  | e.g. 5433 / 5434 on a laptop (`REVIEW_SHARD_1_PORT`, `REVIEW_SHARD_2_PORT`), 5432 inside Docker |
| `database_name` | `text` |  |  | `cp_review` |
| `status` | `text` |  |  | 'ACTIVE' \| 'READ_ONLY' (read-only while buckets are being moved) |

**Rules:** `shard_no IN (0,1)` · `port BETWEEN 1 AND 65535` · `host` and `database_name` only letters, digits and `_` (`host` also `.` and `-`) · `UNIQUE (host, port, database_name)`

**Enforced by:** Service: the backend writes its two rows when it starts (`LocalReviewDirectory`) and builds one connection pool per shard from this table. User and password come from the environment, not this table.

#### <a id="tbl-review_bucket_map"></a>`review_bucket_map`
*Core DB* — The versioned bucket map: which shard each of the 128 buckets belongs to.  
**Requirements:** BE-M07; CP-RATING-U02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `bucket` | `smallint` | PK |  | 0–127 = `sha256(provider_id) mod 128` |
| `shard_no` | `smallint` | FK |  | → review_shard |
| `map_version` | `integer` |  |  | +1 whenever buckets are reassigned; the router reloads the map when it changes |

**Rules:** `bucket BETWEEN 0 AND 127` · `map_version > 0`

**Enforced by:** Service: the backend writes the map when it starts: buckets 0–63 → shard 0, 64–127 → shard 1. Moving a bucket means copying its providers' rows first, then updating the map.

#### <a id="tbl-review_locator"></a>`review_locator`
*Core DB* — Small index in core telling CP which shard holds a customer's review, so 'my reviews' queries only the relevant shards. Rebuildable from the shards.  
**Requirements:** CP-RATING-S02; BE-M07

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `review_id` | `uuid` | PK |  | same id as on the shard |
| `provider_id` | `text` | REF |  | shard key |
| `shard_no` | `smallint` | FK |  | → review_shard; resolved from review_bucket_map |
| `customer_id` | `uuid` | FK |  | → customer |
| `booking_ref` | `text` | FK |  | → booking_mirror |
| `record_state` | `text` |  |  | 'ACTIVE' | 'ARCHIVED' |
| `record_version` | `bigint` |  |  | apply only newer versions; starts at 1 |
| `created_at` | `timestamptz` |  |  | when the review was written; orders "my reviews", newest first |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `record_version > 0`

**Indexes:** `(customer_id, record_state, created_at DESC, review_id DESC)` · `(booking_ref)`

**Enforced by:** Service: upserted from review_outbox events; shard data wins on conflict.

#### <a id="tbl-provider_review_state"></a>`provider_review_state`
*Review shard (on each of the 2 shards)* — One row per provider on its shard: lock target for review writes and the statistics cache generation.  
**Requirements:** BE-M07, BE-M08; CP-RATING-M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,REF |  | shard key |
| `statistics_version` | `bigint` |  |  | default 0, +1 on every review change; Redis key rating:{provider_id}:{version} |

#### <a id="tbl-rating_category"></a>`rating_category`
*Review shard (on each of the 2 shards)* — The three rating subcategories (seeded on every shard).  
**Requirements:** CP-RATING-M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `category_code` | `text` | PK |  | 'SERVICE' | 'FRIENDLINESS' | 'ROOM' |
| `display_name` | `text` |  |  |  |

#### <a id="tbl-feedback_option"></a>`feedback_option`
*Review shard (on each of the 2 shards)* — The 18 preset feedback options: 2 per star group (LOW 1–2★, MID 3★, HIGH 4–5★) per subcategory. Same codes as the contract catalogue.  
**Requirements:** CP-RATING-M02; contract §6 feedback catalogue

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `category_code` | `text` | PK,FK |  | → rating_category |
| `star_group` | `text` | PK |  | 'LOW' | 'MID' | 'HIGH' |
| `slot` | `smallint` | PK |  | 1 or 2 |
| `option_code` | `text` | UQ |  | e.g. 'SERVICE_HIGH_1' |
| `label` | `text` |  |  | e.g. 'The food is delicious' |

#### <a id="tbl-review"></a>`review`
*Review shard (on each of the 2 shards)* — Active provider review (Primary Resource), stored on the shard chosen by provider_id. One active review per booking.  
**Requirements:** CP-RATING-S01–S03; BE-M07; CP-RATING-U02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | shard key → provider_review_state |
| `review_id` | `uuid` | PK |  | gen_random_uuid() |
| `customer_id` | `uuid` | REF |  | core customer |
| `booking_ref` | `text` | REF,UQ1 |  | UNIQUE (provider_id, booking_ref) |
| `overall_stars` | `smallint` |  |  | 1–5, entered independently, no presets |
| `comment` | `text` |  | yes | ≤ 1000 words |
| `eligibility_snapshot` | `jsonb` |  |  | PP's 6c answer as received, eight fields: bookingRef, customerId, providerId, eligible, eligibleFrom, timeZone, reason, checkedAt |
| `record_version` | `bigint` |  |  | default 1; optimistic edits |
| `created_at` | `timestamptz` |  |  | now() |
| `updated_at` | `timestamptz` |  |  | now() |

**Rules:** `overall_stars BETWEEN 1 AND 5` · `length(booking_ref) BETWEEN 1 AND 64` · `record_version > 0`

**Indexes:** `(provider_id, created_at DESC, review_id DESC)`

**Enforced by:** Service: call PP review eligibility (6c) before insert; word count in UI + backend.

#### <a id="tbl-review_score"></a>`review_score`
*Review shard (on each of the 2 shards)* — Stars for each subcategory — exactly three rows per review.  
**Requirements:** CP-RATING-M01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | → review |
| `review_id` | `uuid` | PK,FK |  | → review |
| `category_code` | `text` | PK,FK |  | → rating_category |
| `stars` | `smallint` |  |  | 1–5 |
| `star_group` | `text` |  |  | generated, so never empty: LOW (1–2) / MID (3) / HIGH (4–5) |

**Rules:** `stars BETWEEN 1 AND 5` · `deferred trigger: exactly 3 scores per review`

**Indexes:** `UNIQUE (provider_id, review_id, category_code, star_group) — target of the review_feedback FK (R34)`

#### <a id="tbl-review_feedback"></a>`review_feedback`
*Review shard (on each of the 2 shards)* — Feedback options a customer picked: 0–2 per subcategory, only from the star group of that subcategory (enforced by the composite FKs).  
**Requirements:** CP-RATING-M02, M03

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `provider_id` | `text` | PK,FK |  | → review_score |
| `review_id` | `uuid` | PK,FK |  | → review_score |
| `category_code` | `text` | PK,FK |  | → review_score, feedback_option |
| `star_group` | `text` | FK |  | must equal the score's star_group |
| `slot` | `smallint` | PK,FK |  | → feedback_option (1 or 2 ⇒ max two picks) |

#### <a id="tbl-review_archive"></a>`review_archive`
*Review shard (on each of the 2 shards)* — Deleted reviews moved here as a complete immutable snapshot (review + scores + feedback). Excluded from active queries and statistics.  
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

#### <a id="tbl-review_outbox"></a>`review_outbox`
*Review shard (on each of the 2 shards)* — Same-transaction outbox on each shard: tells core to update review_locator after a create/edit/archive.  
**Requirements:** BE-M07 (cross-store consistency)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `message_id` | `uuid` | PK |  | gen_random_uuid() |
| `aggregate_type` | `text` | UQ1 |  | always 'REVIEW' |
| `aggregate_key` | `text` | UQ1 |  |  |
| `aggregate_version` | `bigint` | UQ1 |  |  |
| `event_type` | `text` | UQ1 |  | 'REVIEW_ACTIVE' | 'REVIEW_ARCHIVED' |
| `payload` | `jsonb` |  |  |  |
| `created_at` | `timestamptz` |  |  | now() |
| `available_at` | `timestamptz` |  |  | default now(); next attempt time |
| `attempt_count` | `integer` |  |  | default 0 |
| `delivered_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Indexes:** `(available_at) WHERE delivered_at IS NULL`

---

## <a id="g-integration"></a>11. Integration (Kafka, outbox, inbox)

**SRS:** Common Requirements §7.3 Kafka request and response (INT-U01–U03)  
**ERD colour:** grey (Kafka messaging) · **Decisions:** [D10](#2-decision-log), [D13](#2-decision-log)

**Tables:** [`core_outbox`](#tbl-core_outbox) · [`inbox_message`](#tbl-inbox_message) · [`kafka_request`](#tbl-kafka_request)

**Status on 27 Dec 2026:** all three tables and the Kafka client are on `dev`. Which client runs is a setting: Kafka, or a stub that answers for PP.

**Not drawn in the ERD:** `core_outbox`, `inbox_message` and `review_outbox` refer to rows by `aggregate_type` + `aggregate_key`, so they can point at any table and have no fixed parent.

**Also linked from other groups:** R23 `kafka_request` → `booking_command` ([§9 Booking and payment](#g-booking))

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R62 | core_outbox 1 → 0..1 PP Processed Message | REF | Not used since 27 Dec: a command to PP is saved in `kafka_request` (R63), and its `messageId` is in that row's `payload`. The line stays so that the numbers don't move. |
| R63 | kafka_request 1 → 0..1 PP Processed Message | REF | PP records our `request_id` as the request's `correlationId` and echoes it in the reply. |
| R64 | PP Pending Outgoing Message 1 → 0..1 inbox_message | REF | We record PP's `messageId` (or a booking outcome's `outcomeId`) to ignore a repeat. |

**Rules**

- **Retries and duplicates (INT-U02/U03).** Outgoing Kafka requests are tracked in `kafka_request` and resent until a correlated reply arrives: after 5 seconds without an answer, up to three resends after 1, 3 and 9 seconds, with the same `messageId` and `correlationId`. After those 4 sends a question is dropped. A booking (and, with PR #152, a cancellation) is kept and sent once a minute, up to 64 times in all. The whole message, with its `messageId`, is in `kafka_request.payload`, saved in the same transaction as the payment, so PP ignores one that arrives twice. Incoming PP messages are recorded in `inbox_message`; a repeated id is acknowledged as `duplicate`. Payments reuse their `idempotency_key`, so a retry never charges twice.

**Tables in this group**

#### <a id="tbl-core_outbox"></a>`core_outbox`
*Core DB* — Work written in the same transaction as a business change (live notices, emails, activation emails) and delivered afterwards by a worker — nothing is lost if the app crashes. Messages to PP are not here: they are in `kafka_request`.  
**Requirements:** Resilience for CP-MONEY-S01 emails and notifications

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `message_id` | `uuid` | PK |  | gen_random_uuid() |
| `aggregate_type` | `text` | UQ1 |  | 'NOTIFICATION' | 'ACTIVATION_TOKEN' |
| `aggregate_key` | `text` | UQ1 |  |  |
| `aggregate_version` | `bigint` | UQ1 |  |  |
| `event_type` | `text` | UQ1 |  | 'SEND_IN_APP' | 'SEND_EMAIL' | 'ACCOUNT_ACTIVATION' |
| `payload` | `jsonb` |  |  |  |
| `created_at` | `timestamptz` |  |  | now() |
| `available_at` | `timestamptz` |  |  | default now(); next attempt time |
| `attempt_count` | `integer` |  |  | default 0 |
| `delivered_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Rules:** `attempt_count >= 0`

**Indexes:** `(available_at) WHERE delivered_at IS NULL`

#### <a id="tbl-inbox_message"></a>`inbox_message`
*Core DB* — Incoming PP messages (booking outcomes, event notifications), our answers to PP's rating requests, and Stripe's webhook events, each recorded once; a repeated id is answered as a duplicate.  
**Requirements:** CP-MONEY-M02 (outcomes incl. REJECTED-after-payment, contract 7e); CP-EVENT-U02; INT-U02

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `source_system` | `text` | PK |  | 'PP' | 'GATEWAY' |
| `source_event_id` | `text` | PK |  | An outcome: `outcome:{outcomeId}`; a rating request: `rating:{messageId}`; a message set aside: `set-aside:{messageId}` |
| `payload_hash` | `bytea` |  |  | same id + different hash → QUARANTINED |
| `payload` | `jsonb` |  |  |  |
| `status` | `text` |  |  | 'RECEIVED' | 'PROCESSED' | 'QUARANTINED' |
| `received_at` | `timestamptz` |  |  | now() |
| `processed_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Rules:** `(status = 'PROCESSED') = (processed_at IS NOT NULL)`

**Enforced by:** Kafka: PP's messages arrive only on `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests` and `cp.events`, which only PP's login may write to. This replaced the `X-Service-Auth` header. Stripe webhooks ('GATEWAY') are accepted only with a valid signature.

#### <a id="tbl-kafka_request"></a>`kafka_request` ★
*Core DB* — Every Kafka request CP sends to PP: correlation id, reply channel and retry state. Responses are matched by request_id; failed or timed-out requests are resent.  
**Requirements:** INT-U01, INT-U02 (correlation), INT-U03 (resend); CP-MONEY-U01; CP-EVENT-U01

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `request_id` | `uuid` | PK |  | sent as correlationId; echoed in the response. A resend reuses the same `request_id` (only `attempt_count` and `last_sent_at` change), so PP sees one correlationId per request |
| `topic` | `text` |  |  | e.g. 'pp.requests' |
| `reply_topic` | `text` |  |  | e.g. 'pp.responses' |
| `operation` | `text` |  |  | e.g. 'booking.create' (one request channel per portal; this says what was asked) |
| `aggregate_type` | `text` |  |  | 'CATALOGUE' | 'QUOTE' | 'BOOKING' | 'BOOKING_ORDER'; 'EVENT_FAVORITE' (#132: `aggregate_key` = favourite ID / event version) |
| `aggregate_key` | `text` |  |  | For EVENT_FAVORITE, persist `<favorite UUID>/<scheduled_event_version>` with the request before sending. On reply resolve by correlationId and compare both original values. Keep this key out of the PP payload. |
| `payload` | `jsonb` |  |  | the whole message as sent, with its `messageId` |
| `status` | `text` |  |  | 'PENDING' (default) | 'REPLIED' | 'FAILED' |
| `attempt_count` | `integer` |  |  | default 0 |
| `next_retry_at` | `timestamptz` |  | yes | 5 s wait, then resends after 1 s / 3 s / 9 s; bookings (and cancellations with PR #152, event requests since #132) then every 60 s for up to an hour |
| `last_sent_at` | `timestamptz` |  | yes |  |
| `replied_at` | `timestamptz` |  | yes |  |
| `last_error` | `text` |  | yes |  |

**Rules:** `attempt_count >= 0` · `(status = 'REPLIED') = (replied_at IS NOT NULL)`

**Indexes:** `(next_retry_at) WHERE status = 'PENDING'`

**Enforced by:** Service: retry worker resends PENDING requests past next_retry_at; give up → FAILED + alert.

---

## <a id="g-pp"></a>12. Provider Portal tables (Team 11)

**SRS:** The agreed API contract: operations E1–E11, all over Kafka, in [`CP-PP-Agreement.md`](../../../api-contract/CP-PP-Agreement.md)  
**ERD colour:** each PP table has its component's colour · **Decisions:** [D2](#2-decision-log), [D14](#2-decision-log)

**Tables:** [PP `City`](#tbl-pp_city) · [PP `Branch`](#tbl-pp_branch) · [PP `Provider Account`](#tbl-pp_provider) · [PP `Room Identity`](#tbl-pp_room) · [PP `Discount Package`](#tbl-pp_discount_package) · [PP `Quote`](#tbl-pp_quote) · [PP `Booking`](#tbl-pp_booking) · [PP `Return Payout`](#tbl-pp_return_payout)

PP owns these; they are not our tables. The shared ERD shows Team 11's real tables with all their columns, as they were on 4 Dec 2026, so this section only maps our earlier reference boxes to those tables and keeps, for each, the fields that cross the API (the contract's camelCase names) plus the IDs each side keeps. Types are API types (`string`, `integer`, `Money` = amount + currency, `string[]`).

| Earlier box | Team 11's table on the shared ERD |
|---|---|
| `pp_city` | City |
| `pp_branch` | Branch |
| `pp_provider` | Provider Account / Profile / Sign-in |
| `pp_room` | Room Identity (the room id and its branch) and Room Listing (name, price, quantity, package) |
| `pp_discount_package` | Discount Package |
| `pp_quote` | Quote |
| `pp_booking` | Booking, plus Booking Request, which keeps our order id and Stripe's payment ref (R52, R53) |
| `pp_return_payout` | Return Payout |
| (none) | Processed Message and Pending Outgoing Message, PP's Kafka tables, linked to ours by R62–R64 ([§11](#g-integration)) |

**Not drawn in the ERD:** R46 and R60 (see the table below). Team 11's own links between their tables are on the shared ERD.

**Agreed with PP:** R26 (a payout with no booking when PP rejects after payment, A4), R42 (one quote per order, A3), R43/R44 and R52–R54 (IDs stay stable once issued, B8) and R49 (PP owns the city list, B1).

**Relationships**

| # | Connection | Kind | Meaning |
|---|---|---|---|
| R40 | PP Provider Account 1 → 0..\* booking_order | REF | The provider being booked. |
| R41 | PP Room Identity 1 → 0..\* booking_order | REF | The room being booked. |
| R42 | PP Quote 1 → 0..1 booking_order | REF | The PP quote the order's price came from. A quote is used by one order at most. |
| R43 | PP Booking 1 → 0..1 booking_mirror | REF | Our copy of PP's booking. |
| R44 | PP Provider Account 1 → 0..1 provider_review_state | REF | Creates a provider's review data the first time they are reviewed. |
| R45 | PP Provider Account 1 → 0..\* notification_suggestion | REF | The provider suggested in an event reminder. |
| R46 | PP Provider Account 1 → 0..\* PP Room Identity | REF | A provider's rooms. No line on the shared ERD: PP links a room to its provider through its branch (R56, R57). |
| R47 | PP Room Identity 1 → 0..\* PP Booking | REF | The room a booking reserves. |
| R48 | PP Room Identity 1 → 0..\* PP Quote | REF | The room a quote prices. |
| R49 | PP City 1 → 0..1 city | REF | Our `city` table is a copy of PP's city list (E3). |
| R50 | PP Discount Package 0..1 → 0..\* booking_order | REF | The Premium package the quote applied (`discount_package_id`); empty when none applied. |
| R51 | PP Return Payout 0..1 → 0..1 return_payout | REF | Our copy of the payout the provider sends back. Linked once Stripe issues the payout reference. |
| R52 | booking_order 1 → 0..1 PP Booking Request | REF | PP stores our order id (`cpOrderId`); a repeated id is the same booking, never a second one. |
| R53 | payment_attempt 1 → 0..1 PP Booking Request | REF | PP stores Stripe's payment reference (`paymentRef`) as proof the customer has paid. |
| R54 | customer 1 → 0..\* PP Booking | REF | PP stores our customer id (`customerId`). |
| R55 | PP City 1 → 0..\* PP Branch | REF | Each branch is in one city. |
| R56 | PP Provider Account 1 → 0..\* PP Branch | REF | A provider can have several branches (properties). |
| R57 | PP Branch 1 → 0..\* PP Room Identity | REF | Rooms belong to a branch, which gives them their city and time zone. |
| R58 | PP Discount Package 0..1 → 0..\* PP Room Listing | REF | The package the receptionist selected for the room. |
| R59 | PP Quote 1 → 0..1 PP Booking | REF | The quote a booking was made from. |
| R60 | PP Booking 0..1 → 0..\* PP Return Payout | REF | Payouts for a booking. A rejected paid order has a payout but no booking. No line on the shared ERD: PP links a payout to its booking through its Booking Outcome. |
| R61 | PP Discount Package 0..1 → 0..\* PP Quote | REF | The package a quote applied. |
| R65 | PP Provider Account 1 → 0..\* review_locator | REF | The provider a review is about. The core index keeps `provider_id`, so a provider's reviews and their shard can be found without opening a shard. |
| R66 | customer 1 → 0..\* PP Quote | REF | PP stores our customer id (`customerId`) on every quote it prices (E7). |
| R67 | customer 1 → 0..\* PP Booking Request | REF | PP stores our customer id on the booking request (E8). |
| R68 | booking_order 1 → 0..\* PP Booking Outcome | REF | Every outcome PP reports names our order (`cpOrderId`, E11), including a rejection when no booking was created. |
| R69 | booking_order 1 → 0..1 PP Return Payout | REF | The payout PP sends back names our order (`cpOrderId`), so it can be matched even when PP rejected a paid order and no booking exists. |

**Tables in this group**

#### <a id="tbl-pp_city"></a>PP City · fields CP uses (was `pp_city`)
*Provider Portal (not ours)* — PP's city list. PP owns it because providers add branches in new cities; our `city` table is a copy (R49).  
**Requirements:** PP-ROOM-S01, PP-EVENT-S01 / CP-SEARCH-S01, CP-EVENT-S01 · E3 `GET /cities`

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `cityId` | `string` | PK |  | '{country}-{code}', e.g. 'VN-VTR' · E3 |
| `name` | `string` |  |  | E3 |
| `countryCode` | `string` |  |  | 'AU' | 'VN' · E3 |
| `timeZone` | `string` |  |  | IANA zone, e.g. 'Asia/Ho_Chi_Minh' · E3 |

#### <a id="tbl-pp_branch"></a>PP Branch · fields CP uses (was `pp_branch`)
*Provider Portal (not ours)* — One property of a provider, at one address in one city (PP-ROOM-S01). Rooms belong to a branch.  
**Requirements:** PP-ROOM-S01 · E2 (`branchId`)

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `branchId` | `string` | PK |  | sent with each room · E2 |
| `providerId` | `string` | FK |  | → PP Provider Account (R56) |
| `cityId` | `string` | FK |  | → PP City (R55) |
| `address` | `string` |  |  | PP-only; not sent to CP |
| `timeZone` | `string` |  |  | the property's time zone; reaches CP as `timeZone` in E7 and E6 |

#### <a id="tbl-pp_provider"></a>PP Provider Account · fields CP uses (was `pp_provider`)
*Provider Portal (not ours)* — PP-owned accommodation provider (not in CP's database).  
**Requirements:** PP-SEARCH-S01–S02, PP-EVENT-S02 · E1, E4

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `providerId` | `string` | PK |  | E1, E4 · also the shard key of our reviews |
| `name` | `string` |  |  | E1, E4 |
| `logoUrl` | `string` |  |  | E1, E4 |
| `type` | `string` |  |  | 'RESORT' | 'HOTEL' | 'MOTEL_HOSTEL' | 'HOMESTAY' · E1 |
| `overallRating` | `number` |  | yes | from our rating statistics (E10); PP never calculates it |
| `amenities` | `string[]` |  |  | the 4 agreed amenity codes (see `pp_room`) · E1 |
| `roomTypes` | `string[]` |  |  | 'BUNK' | 'SINGLE_TWIN' | 'DOUBLE' · E1 |

#### <a id="tbl-pp_room"></a>PP Room Identity + Room Listing · fields CP uses (was `pp_room`)
*Provider Portal (not ours)* — PP-owned room listing (a room with a quantity).  
**Requirements:** PP-ROOM-S02–S06, PP-SEARCH-S03 · E1, E2

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `roomId` | `string` | PK |  | E1, E2 |
| `providerId` | `string` | FK |  | → PP Provider Account (R46) |
| `branchId` | `string` | FK |  | → PP Branch (R57) · E2 |
| `name` | `string` |  |  | E2 |
| `roomType` | `string` |  |  | 'BUNK' | 'SINGLE_TWIN' | 'DOUBLE' · E1 |
| `pricePerNight` | `Money` |  |  | in USD · E1, E2 |
| `quantityAvailable` | `integer` |  |  | E1, E2 |
| `images` | `string[]` |  |  | image URLs · E2 |
| `amenities` | `string[]` |  |  | FREE_WIFI | KITCHEN | WASHING_MACHINE | PETS_ALLOWED · E2 (four since 22 Dec; Milestone 1 had seven) |
| `packageId` | `string` | FK | yes | → PP Discount Package (R58); sent as `premiumDiscount` · E2, E5 |

#### <a id="tbl-pp_discount_package"></a>PP Discount Package · fields CP uses (was `pp_discount_package`)
*Provider Portal (not ours)* — Premium discount package set by the receptionist. One package per room, no stacking; display only — the charged price comes from the quote.  
**Requirements:** PP-DISCOUNT-S01–S02 · E5 (inside E2), E7

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `packageId` | `string` | PK |  | E5 |
| `version` | `integer` |  |  | a quote records the version it applied · E7 |
| `name` | `string` |  |  | E5 |
| `type` | `string` |  |  | 'PERCENT' | 'FIXED' · E5 |
| `value` | `number` |  |  | percent, or minor units when FIXED · E5 |
| `currency` | `string` |  | yes | FIXED only · E5 |
| `effectiveUntil` | `date` |  | yes | null = until the programme is cancelled · E5 |

#### <a id="tbl-pp_quote"></a>PP Quote · fields CP uses (was `pp_quote`) ★
*Provider Portal (not ours)* — PP-issued price quote. PP calculates the price incl. the Premium discount and honours it for 15 minutes.  
**Requirements:** PP-DISCOUNT-S02, PP-BOOK-S01 · E7

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `quoteId` | `string` | PK |  | E7 · up to 64 characters, PP's format; CP sends it back unchanged in E8 |
| `roomId` | `string` | FK |  | → PP Room Identity (R48) |
| `providerId` | `string` | FK |  | → PP Provider Account (not drawn) · sent by CP in E7 |
| `timeZone` | `string` |  |  | the property's IANA zone · E7 |
| `customerId` | `string` | REF |  | our customer id (not drawn) |
| `membershipTier` | `string` |  |  | 'STANDARD' | 'PREMIUM' · E7 |
| `quantity` | `integer` |  |  | ≤ adults + children |
| `adults` | `integer` |  |  |  |
| `children` | `integer` |  |  |  |
| `checkIn` | `date` |  |  |  |
| `checkOut` | `date` |  |  |  |
| `nights` | `integer` |  |  | E7 |
| `subtotal` | `Money` |  |  | E7 `price` |
| `discount` | `Money` |  |  | E7 `price` |
| `total` | `Money` |  |  | the amount CP charges · E7 |
| `packageId` | `string` | FK | yes | → PP Discount Package (R61) · `discountPolicy` |
| `packageVersion` | `integer` |  | yes | `discountPolicy.version` |
| `expiresAt` | `date-time` |  |  | 15 minutes after it is issued |

#### <a id="tbl-pp_booking"></a>PP Booking · fields CP uses (was `pp_booking`)
*Provider Portal (not ours)* — PP-owned reservation (PP's Primary Resource). A paid order PP refuses never becomes a booking; that REJECTED outcome exists only in E11.  
**Requirements:** PP-BOOK-S01–S02, PP-MONEY-M01, M03 · E8, E9, E11

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `bookingRef` | `string` | PK |  | E8 · up to 64 characters, PP's format (holds PP's shard); CP sends it back unchanged in E9 |
| `cpOrderId` | `string` | REF |  | our `booking_order.order_id` (R52); a repeat is the same booking |
| `quoteId` | `string` | FK |  | → PP Quote (R59) |
| `customerId` | `string` | REF |  | our customer id (R54) |
| `roomId` | `string` | FK |  | → PP Room Identity (R47) |
| `providerId` | `string` | FK |  | → PP Provider Account (not drawn) |
| `quantity` | `integer` |  |  | ≤ adults + children (PP-BOOK-S02) |
| `adults` | `integer` |  |  |  |
| `children` | `integer` |  |  |  |
| `guestName` | `string` |  |  | our `booking_order.guest_name` · E8 |
| `checkIn` | `date` |  |  |  |
| `checkOut` | `date` |  |  |  |
| `bookingStatus` | `string` |  |  | 'PENDING_APPROVAL' | 'CONFIRMED' | 'CANCELLED' |
| `cancelledBy` | `string` |  | yes | 'CUSTOMER' | 'RECEPTIONIST' |
| `cancelledAt` | `date-time` |  | yes |  |
| `paymentRef` | `string` | REF |  | Stripe's payment ref passed on by CP (R53) · E8 |
| `version` | `integer` |  |  | goes up on every change · E11 |

#### <a id="tbl-pp_return_payout"></a>PP Return Payout · fields CP uses (was `pp_return_payout`)
*Provider Portal (not ours)* — The provider's separate payout that returns the customer's money after a cancellation or a rejection (PP-MONEY-M02). Our `return_payout` is a copy of its status (R51).  
**Requirements:** PP-MONEY-M02–M03 · E9, E11

| Column | Type | Key | Null | Notes |
|---|---|---|---|---|
| `payoutRef` | `string` | PK |  | Stripe's payout ref; E9/E11 report null until it is issued |
| `bookingRef` | `string` | FK | yes | → PP Booking (R60); null when the paid order was rejected |
| `cpOrderId` | `string` | REF |  | our order id (not drawn) |
| `paymentRef` | `string` | REF |  | the original payment it returns (not drawn) |
| `amount` | `Money` |  |  | E9, E11 |
| `status` | `string` |  |  | 'PENDING' | 'SUCCEEDED' | 'FAILED' · E9, E11 |
| `failureReason` | `string` |  | yes | gateway cause when FAILED |

---

## 13. Decisions with PP and open items

Shared decisions agreed between Team 12 and Team 11 on 2026-11-27, with later changes from 11 and 22 Dec. Full list with SRS references: [`PP-agreement-notes.md`](../../../archive/api-contract/PP-agreement-notes.md).

**Agreed (affects the model):**

- **No escrow** on either side (A1). The payment tables stay Medium: `payment_attempt` + `return_payout`.
- **Rejected after payment** (A4): `return_payout.booking_ref` stays nullable (R26).
- **Event timing** (B3): CP owns `event_favorite.notify_at`; PP publishes when CP sends `event.favorited`.
- **City list** (B1): PP owns it; `city` is CP's copy, loaded by our migrations and fetched from PP at every start.
- **Naming** (A9): camelCase on the wire, snake_case in the database; `kafka_request.operation` added for the per-portal topics.
- **Cancellation window** (A8): before the first stay day — a service rule, no table change.
- **PMS (their R19)** (B11): skipped; PP mocks the data.

**Also decided (no table change):** top 2 event suggestions = highest `overallRating`, then more reviews, then name, unrated providers fill the gaps (11 Dec); a room matches a date range if one is free every night; a paid quote keeps its price when a package changes; Kafka envelope `source`/`target` = `sea:cp`/`sea:pp`; PP sends `branchId` with each room. The shared summary: [`CP-PP-Agreement.md`](../../../api-contract/CP-PP-Agreement.md).

**Agreed on 22 Dec (Team 11's answers):**

- **USD everywhere** (D5). Amounts travel in cents.
- **Four amenities:** `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`.
- **Kafka for every call.** Neither side calls the other by REST, so there are no base URLs to exchange.
- **Provider and room ids are UUIDs.** We keep storing them as `text`, unchanged.

**Changed since Milestone 1**

| Date | Change |
|---|---|
| 11 Dec | Dockerized PostgreSQL 17 in development too, no Supabase (D1) |
| 11 Dec | `review_shard` and `review_bucket_map` added (R70, R71); `review_locator.shard_no` is a foreign key |
| 13–15 Dec | `premium_subscription`: `payment_ref`, `failure_reason`, `expiry_notified_at`. `notification`: `published_at` |
| 20 Dec | `premium_subscription.checkout_opened_at` |
| 22 Dec | USD prices, four amenities, Kafka for every call |
| 25 Dec | This document checked against the migrations: `varchar(64)` for `quote_id` and `booking_ref`, the stricter checks on accounts, tokens, orders and Premium, the refused-cancellation key |
| 25–27 Dec | `review_locator.created_at` and its index for "my reviews"; the identity checks have names; `event_favorite.claimed_until`, so only one reminder scheduler sends each reminder |
| 2 Jan | `booking_order.guest_name`: PP's booking needs the guest's name. Not on `customer`, because the SRS fixes the fields of a registration (CP-REG-S01) |

**Still open:** Team 11's broker address for the joint test (by 31 Dec). It doesn't change a table. One small question on our side: an unpaid Premium purchase may today have `starts_at` without `ends_at`; both the table and this document allow it.


---

## 14. Deliberately out of scope

| Item | Requirement | What the model would need |
|---|---|---|
| Escrow payment | CP-MONEY-U04 | authorize/capture/release states and held-funds tracking |
| Account sharding | CP-REG-U03, CP-LOGIN-U03/U04, CP-PROFILE-U01/U02 | account shard key, routing map, migration records |
| Login circuit breaker | CP-LOGIN-U06 | none (runtime behaviour only) |
| Cross-ecosystem PMS | BE-U09 | partner-squad IDs, entitlement and access records |

---

## Appendix: relationship index

Every relationship with its exact columns. Read as: one **parent** row relates to *Children per parent* child rows; each child has *Parent per child* parent rows. **FK** = SQL foreign key (solid line) · **REF** = logical reference (dashed line).

| ID | Parent (columns) | Child (columns) | Name on the ERD | Parent per child | Children per parent | Kind | Group | Note |
|---|---|---|---|---|---|---|---|---|
| R01 | `account` (account_id) | `customer` (customer_id) | account *is the login of* customer | 1 | 0..1 | FK | [§4](#g-identity) | CUSTOMER accounts only |
| R02 | `account` (account_id) | `sso_identity` (account_id) | account *signs in with Google through* sso_identity | 1 | 0..1 | FK | [§4](#g-identity) |  |
| R03 | `account` (account_id) | `activation_token` (account_id) | account *is activated by a link in* activation_token | 1 | 0..* | FK | [§4](#g-identity) |  |
| R04 | `account` (account_id) | `refresh_token` (account_id) | account *keeps login sessions in* refresh_token | 1 | 0..* | FK | [§4](#g-identity) |  |
| R05 | `refresh_token` (refresh_token_id) | `refresh_token` (replaced_by_id) | refresh_token *replaces the used* refresh_token | 0..1 | 0..1 | FK | [§4](#g-identity) | rotation chain |
| R06 | `country` (country_code) | `customer` (residence_country_code) | country *is the residence of* customer | 1 | 0..* | FK | [§4](#g-identity) |  |
| R07 | `country` (country_code) | `city` (country_code) | country *groups* city | 1 | 0..* | FK | [§5](#g-reference) |  |
| R08 | `city` (city_id) | `regional_event` (city_id) | city *hosts* regional_event | 1 | 0..* | FK | [§7](#g-events) |  |
| R09 | `account` (account_id) | `regional_event` (created_by_account_id) | account *(admin) publishes* regional_event | 1 | 0..* | FK | [§7](#g-events) | ADMIN author |
| R10 | `customer` (customer_id) | `event_favorite` (customer_id) | customer *bookmarks events in* event_favorite | 1 | 0..* | FK | [§7](#g-events) |  |
| R11 | `regional_event` (event_id) | `event_favorite` (event_id) | regional_event *is favourited in* event_favorite | 1 | 0..* | FK | [§7](#g-events) |  |
| R12 | `customer` (customer_id) | `premium_subscription` (customer_id) | customer *pays for membership in* premium_subscription | 1 | 0..* | FK | [§6](#g-membership) |  |
| R13 | `customer` (customer_id) | `notification` (customer_id) | customer *receives* notification | 1 | 0..* | FK | [§8](#g-notifications) |  |
| R14 | `regional_event` (event_id) | `notification` (event_id) | regional_event *is announced in* notification | 0..1 | 0..* | FK | [§8](#g-notifications) |  |
| R15 | `booking_order` (order_id) | `notification` (order_id) | booking_order *is announced to the customer in* notification | 0..1 | 0..* | FK | [§8](#g-notifications) |  |
| R16 | `premium_subscription` (subscription_id) | `notification` (subscription_id) | premium_subscription *is announced to the customer in* notification | 0..1 | 0..* | FK | [§8](#g-notifications) |  |
| R17 | `event_favorite` (favorite_id) | `notification` (favorite_instance_id) | event_favorite *triggers the reminder in* notification | 0..1 | 0..* | REF | [§8](#g-notifications) | kept after unfavorite |
| R18 | `notification` (notification_id) | `notification_suggestion` (notification_id) | notification *suggests stays in* notification_suggestion | 1 | 0..2 | FK | [§8](#g-notifications) | top-2 |
| R19 | `customer` (customer_id) | `booking_order` (customer_id) | customer *places* booking_order | 1 | 0..* | FK | [§9](#g-booking) |  |
| R20 | `booking_order` (order_id) | `payment_attempt` (order_id) | booking_order *is paid through* payment_attempt | 0..1 | 0..* | FK | [§9](#g-booking) | one open/successful at a time |
| R21 | `premium_subscription` (subscription_id) | `payment_attempt` (subscription_id) | premium_subscription *is paid through* payment_attempt | 0..1 | 0..* | FK | [§9](#g-booking) |  |
| R22 | `booking_order` (order_id) | `booking_command` (order_id) | booking_order *is sent to PP via* booking_command | 1 | 0..* | FK | [§9](#g-booking) |  |
| R23 | `kafka_request` (request_id) | `booking_command` (request_id) | kafka_request *carries and retries* booking_command | 0..1 | 0..1 | FK | [§9](#g-booking) |  |
| R24 | `booking_order` (order_id) | `booking_mirror` (order_id) | booking_order *keeps PP's booking copy in* booking_mirror | 1 | 0..1 | FK | [§9](#g-booking) |  |
| R25 | `payment_attempt` (payment_id) | `return_payout` (payment_id) | payment_attempt *is paid back through* return_payout | 1 | 0..* | FK | [§9](#g-booking) |  |
| R26 | `booking_mirror` (booking_ref) | `return_payout` (booking_ref) | booking_mirror *gets its return payout in* return_payout | 0..1 | 0..* | FK | [§9](#g-booking) | NULL on rejection-after-payment |
| R27 | `customer` (customer_id) | `review_locator` (customer_id) | customer *is the author in* review_locator | 1 | 0..* | FK | [§10](#g-reviews) |  |
| R28 | `booking_mirror` (booking_ref) | `review_locator` (booking_ref) | booking_mirror *allows a review in* review_locator | 1 | 0..* | FK | [§10](#g-reviews) |  |
| R29 | `provider_review_state` (provider_id) | `review` (provider_id) | provider_review_state *aggregates ratings of* review | 1 | 0..* | FK | [§10](#g-reviews) |  |
| R30 | `provider_review_state` (provider_id) | `review_archive` (provider_id) | provider_review_state *archives* review_archive | 1 | 0..* | FK | [§10](#g-reviews) |  |
| R31 | `review` (provider_id, review_id) | `review_score` (provider_id, review_id) | review *is scored per category in* review_score | 1 | 3 | FK | [§10](#g-reviews) | cascade delete |
| R32 | `rating_category` (category_code) | `review_score` (category_code) | rating_category *classifies* review_score | 1 | 0..* | FK | [§10](#g-reviews) |  |
| R33 | `rating_category` (category_code) | `feedback_option` (category_code) | rating_category *offers feedback options in* feedback_option | 1 | 6 | FK | [§10](#g-reviews) |  |
| R34 | `review_score` (provider_id, review_id, category_code, star_group) | `review_feedback` (provider_id, review_id, category_code, star_group) | review_score *gets feedback in* review_feedback | 1 | 0..2 | FK | [§10](#g-reviews) | same star group |
| R35 | `feedback_option` (category_code, star_group, slot) | `review_feedback` (category_code, star_group, slot) | feedback_option *is ticked in* review_feedback | 1 | 0..* | FK | [§10](#g-reviews) |  |
| R36 | `review_locator` (review_id) | `review` (review_id) | review *is located via* review_locator | 0..1 | 0..1 | REF | [§10](#g-reviews) | cross-store (core ↔ shard) |
| R37 | `review_locator` (review_id) | `review_archive` (review_id) | review_archive *is located via* review_locator | 0..1 | 0..1 | REF | [§10](#g-reviews) | cross-store |
| R38 | `booking_mirror` (booking_ref) | `review` (booking_ref) | booking_mirror *is reviewed once in* review | 1 | 0..1 | REF | [§10](#g-reviews) | cross-store; one active review per booking |
| R39 | `customer` (customer_id) | `review` (customer_id) | customer *writes* review | 1 | 0..* | REF | [§10](#g-reviews) | cross-store |
| R40 | PP `Provider Account` (providerId) | `booking_order` (provider_id) | PP Provider Account *receives* booking_order | 1 | 0..* | REF | [§12](#g-pp) | PP-owned |
| R41 | PP `Room Identity` (roomId) | `booking_order` (room_id) | PP Room Identity *is the room booked in* booking_order | 1 | 0..* | REF | [§12](#g-pp) | PP-owned |
| R42 | PP `Quote` (quoteId) | `booking_order` (quote_id) | PP Quote *fixes the charged price of* booking_order | 1 | 0..1 | REF | [§12](#g-pp) | PP-owned |
| R43 | PP `Booking` (bookingRef) | `booking_mirror` (booking_ref) | PP Booking *is mirrored locally as* booking_mirror | 1 | 0..1 | REF | [§12](#g-pp) | PP-owned |
| R44 | PP `Provider Account` (providerId) | `provider_review_state` (provider_id) | PP Provider Account *is rated in* provider_review_state | 1 | 0..1 | REF | [§12](#g-pp) | shard key |
| R45 | PP `Provider Account` (providerId) | `notification_suggestion` (provider_id) | PP Provider Account *is suggested in* notification_suggestion | 1 | 0..* | REF | [§12](#g-pp) |  |
| R46 | PP `Provider Account` (providerId) | PP `Room Identity` (providerId) | — (no line) | 1 | 0..* | REF | [§12](#g-pp) | inside PP; no line on the shared ERD |
| R47 | PP `Room Identity` (roomId) | PP `Booking` (roomId) | Room Identity *is reserved in* Booking | 1 | 0..* | REF | [§12](#g-pp) | inside PP |
| R48 | PP `Room Identity` (roomId) | PP `Quote` (roomId) | Room Identity *is priced for a stay in* Quote | 1 | 0..* | REF | [§12](#g-pp) | inside PP |
| R49 | PP `City` (cityId) | `city` (city_id) | PP City *is cached locally as* city | 1 | 0..1 | REF | [§12](#g-pp) | our copy of PP's city list (E3) |
| R50 | PP `Discount Package` (packageId) | `booking_order` (discount_package_id) | PP Discount Package *discounts the price of* booking_order | 0..1 | 0..* | REF | [§12](#g-pp) | package the quote applied (E7) |
| R51 | PP `Return Payout` (payoutRef) | `return_payout` (payout_ref) | PP Return Payout *is mirrored locally as* return_payout | 0..1 | 0..1 | REF | [§12](#g-pp) | our copy of the payout status (E9, E11) |
| R52 | `booking_order` (order_id) | PP `Booking Request` (cpOrderId) | booking_order *is sent to PP as* PP Booking Request | 1 | 0..1 | REF | [§12](#g-pp) | PP keeps our order id (E8) |
| R53 | `payment_attempt` (gateway_payment_ref) | PP `Booking Request` (paymentRef) | payment_attempt *proves payment for* PP Booking Request | 1 | 0..1 | REF | [§12](#g-pp) | proof of payment (E8) |
| R54 | `customer` (customer_id) | PP `Booking` (customerId) | customer *owns* PP Booking | 1 | 0..* | REF | [§12](#g-pp) | PP keeps our customer id (E8) |
| R55 | PP `City` (cityId) | PP `Branch` (cityId) | City *is the location of* Branch | 1 | 0..* | REF | [§12](#g-pp) | inside PP |
| R56 | PP `Provider Account` (providerId) | PP `Branch` (providerId) | Provider Account *runs* Branch | 1 | 0..* | REF | [§12](#g-pp) | inside PP |
| R57 | PP `Branch` (branchId) | PP `Room Identity` (branchId) | Branch *houses* Room Identity | 1 | 0..* | REF | [§12](#g-pp) | inside PP |
| R58 | PP `Discount Package` (packageId) | PP `Room Listing` (packageId) | Discount Package *is the offer chosen for* Room Listing | 0..1 | 0..* | REF | [§12](#g-pp) | inside PP; the room's package |
| R59 | PP `Quote` (quoteId) | PP `Booking` (quoteId) | Quote *is booked as* Booking | 1 | 0..1 | REF | [§12](#g-pp) | inside PP |
| R60 | PP `Booking` (bookingRef) | PP `Return Payout` (bookingRef) | — (no line) | 0..1 | 0..* | REF | [§12](#g-pp) | inside PP; no line on the shared ERD; null when rejected |
| R61 | PP `Discount Package` (packageId) | PP `Quote` (policyId) | Discount Package *is applied when pricing* Quote | 0..1 | 0..* | REF | [§12](#g-pp) | inside PP |
| R62 | `core_outbox` (message_id) | PP `Processed Message` (messageId) | core_outbox *is de-duplicated by* PP Processed Message | 1 | 0..1 | REF | [§11](#g-integration) | cross-portal; not used since 27 Dec, see R63 |
| R63 | `kafka_request` (request_id) | PP `Processed Message` (correlationId) | kafka_request *is correlated by* PP Processed Message | 1 | 0..1 | REF | [§11](#g-integration) | cross-portal; echoed in the reply |
| R64 | PP `Pending Outgoing Message` (messageId) | `inbox_message` (source_event_id) | PP Pending Outgoing Message *is de-duplicated as* inbox_message | 1 | 0..1 | REF | [§11](#g-integration) | cross-portal; we ignore a repeated id |
| R65 | PP `Provider Account` (providerId) | `review_locator` (provider_id) | PP Provider Account *is reviewed in* review_locator | 1 | 0..* | REF | [§12](#g-pp) | core index of reviews |
| R66 | `customer` (customer_id) | PP `Quote` (customerId) | customer *requests a price in* PP Quote | 1 | 0..* | REF | [§12](#g-pp) | PP keeps our customer id (E7) |
| R67 | `customer` (customer_id) | PP `Booking Request` (customerId) | customer *submits* PP Booking Request | 1 | 0..* | REF | [§12](#g-pp) | PP keeps our customer id (E8) |
| R68 | `booking_order` (order_id) | PP `Booking Outcome` (cpOrderId) | booking_order *gets status updates from* PP Booking Outcome | 1 | 0..* | REF | [§12](#g-pp) | every outcome names our order (E11) |
| R69 | `booking_order` (order_id) | PP `Return Payout` (cpOrderId) | booking_order *is paid back by* PP Return Payout | 1 | 0..1 | REF | [§12](#g-pp) | also when no booking exists |
| R70 | `review_shard` (shard_no) | `review_bucket_map` (shard_no) | review_shard *holds the buckets in* review_bucket_map | 1 | 0..* | FK | [§10](#g-reviews) | added 11 Dec |
| R71 | `review_shard` (shard_no) | `review_locator` (shard_no) | review_shard *holds the review listed in* review_locator | 1 | 0..* | FK | [§10](#g-reviews) | added 11 Dec |

