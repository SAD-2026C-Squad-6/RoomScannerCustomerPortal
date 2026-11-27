# RoomScanner API Contract — Customer Portal (CP) · Internal endpoints

**Status:** Negotiable skeleton — for team/squad discussion. **Not yet agreed with Provider Portal (PP).**
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-11-26 · **Milestone 1 submission:** 4 Dec 2026, 18:00 (Common Req) · **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06).
**Scope:** CP-only endpoints (CP frontend ↔ CP backend). **Supplementary reference** — the graded squad contract (services supplied to the partner, TW-S06) is **`Team12_API_Contract_External.md`**.
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

---

## Operations summary

Legend for Tag: `[I]` Internal (CP only). All endpoints here are CP frontend ↔ CP backend over REST.

| # | Feature | Endpoint / operation | Tag | Data exchanged → purpose | Protocol · direction | SRS (CP / PP) |
|---|---------|----------------------|-----|--------------------------|----------------------|---------------|
| 1 | Registration | [`POST /auth/register`](#ep-register) | [I] | email, phone, country, birthday, password → customer id + PENDING_ACTIVATION; create a local account | REST · POST | CP-REG-S01/S02, M01–M04 |
| 2 | Registration | [`GET /auth/activate`](#ep-activate) | [I] | activation token → ACTIVE status; enable login after email activation | REST · GET | CP-REG-S03 |
| 3 | Registration | [`GET /countries`](#ep-countries) | [I] | — → country code/name list; populate the country-of-residence selector | REST · GET | CP-REG-S04 |
| 4 | Registration | [`POST /auth/sso/register`](#ep-sso-register) | [I] | Google id_token + missing fields → SSO customer id; register via Google | REST · POST | CP-REG-U01/U02 |
| 5 | Login | [`POST /auth/login`](#ep-login) | [I] | email or phone + password → access token (JWS→JWE) + role; authenticate a local account | REST · POST | CP-LOGIN-S01/S02, M01/M02 |
| 6 | Login | [`POST /auth/logout`](#ep-logout) | [I] | bearer token → 204; revoke the token in Redis | REST · POST | CP-LOGIN-M03/M04 |
| 7 | Login | [`POST /auth/refresh`](#ep-refresh) | [I] | refresh token → new access token; keep the session alive without re-login | REST · POST | CP-LOGIN-U01/U02 |
| 8 | Profile | [`GET /customers/me`](#ep-profile-get) | [I] | bearer token → own profile incl. membership tier; show account/contact info | REST · GET | CP-PROFILE-S01 |
| 9 | Profile | [`PUT /customers/me`](#ep-profile-put) | [I] | changed fields (phone, country) → saved profile; edit own account info | REST · PUT | CP-PROFILE-S01 |
| 10 | Profile | [`POST /customers/me/avatar`](#ep-avatar) | [I] | image file → avatar URL; upload + auto-resize an avatar | REST · POST (multipart) | CP-PROFILE-M01 |
| 11 | Premium | [`POST /subscriptions`](#ep-subscriptions) | [I] | payment token → PREMIUM status + period; buy the $100/yr membership | REST · POST | CP-SUB-S01/S02 |
| 12 | Premium | [`GET /subscriptions/me`](#ep-subscriptions) | [I] | bearer token → current membership status/period; show entitlement | REST · GET | CP-SUB-S02 |
| 13 | Events | [`POST /admin/events`](#ep-events) | [I] | event name, city id, location, start/end time → event id; admin creates a regional event | REST · POST | CP-EVENT-S01 |
| 14 | Events | [`PUT /admin/events/{id}`](#ep-events) | [I] | event id + version + changed fields / CANCELLED → saved event; admin manages or cancels an event | REST · PUT | CP-EVENT-S01, U03 |
| 15 | Events | [`GET /cities`](#ep-events) | [I] | — → squad-agreed city list (id, name, country, time zone); pick an event's city / search city | REST · GET | CP-EVENT-S01, CP-SEARCH-S01 |
| 16 | Events | [`GET /events`](#ep-events) | [I] | bearer token (Premium) + city/date filters → page of events; browse Premium-only events | REST · GET | CP-EVENT-S01/M01 |
| 17 | Events | [`POST /events/{id}/favorite`](#ep-events) | [I] | event id → saved favorite + notification due time; Premium favorites an event | REST · POST | CP-EVENT-M01 |
| 18 | Events | [`DELETE /events/{id}/favorite`](#ep-events) | [I] | event id → 204; Premium removes a favorite | REST · DELETE | CP-EVENT-M01 |
| 19 | Reviews | [`POST /reviews`](#ep-reviews) | [I] | provider, booking ref, overall + subcategory stars/feedback → review id; write a review | REST · POST | CP-RATING-S01–S03, M01/M02 |
| 20 | Reviews | [`GET /reviews/me`](#ep-reviews) | [I] | bearer token → own reviews; list/view own reviews | REST · GET | CP-RATING-S02 |
| 21 | Reviews | [`PUT /reviews/{id}`](#ep-reviews) | [I] | review id + version + changed fields → updated review (409 on a stale version); edit own review | REST · PUT | CP-RATING-S02 |
| 22 | Reviews | [`DELETE /reviews/{id}`](#ep-reviews) | [I] | review id → 204; move to the archive, keep references | REST · DELETE | CP-RATING-S04 |
| 23 | Booking | [`GET /bookings/me`](#ep-bookings-me) | [I] | bearer token → bookings grouped Pending/Not-reviewed/Past; show booking history | REST · GET | CP-BOOK-S02 |
| 24 | Notifications | [`GET /notifications`](#ep-notifications) | [I] | bearer token (+ unread filter, cursor) → page of notifications; the customer's inbox of event suggestions, booking outcomes and membership notices | REST · GET | CP-EVENT-M03, CP-MONEY-M02, CP-SUB-S02 |
| 25 | Notifications | [`POST /notifications/{id}/read`](#ep-notifications) | [I] | notification id → 204; mark a notification as read | REST · POST | CP-EVENT-M03 |
| 26 | Notifications | [`WS /ws/notifications`](#ep-notifications) | [I] | access token → each new notification pushed as it is created; real-time in-app notification | WebSocket · push | CP-EVENT-M03, U02/U03, CP-MONEY-M02 |

---

## How to read this file

**Legend**

| Tag | Meaning |
|-----|---------|
| `[Internal]` | CP frontend ↔ CP backend only. Provider Portal is not involved. |
| `[Partner]` | Crosses to Provider Portal. Part of the squad API contract. |
| `CP→PP` | CP calls PP (CP is the client / consumer). |
| `PP→CP` | PP calls CP (CP exposes the service / provider). |
| `S` / `M` / `U` | Feature tier: Simplex / Medium / Ultimo. |

**Level strategy (this team — locked):** **Backend = Medium architecture + Ultimo Kafka integration.**
Every CP↔PP exchange (search, event suggestions, rating-stats, booking, cancellation) is **planned over
Kafka** (INT-U01/U02/U03); the Premium discount stays REST (PP defines no Ultimo). Also **in scope:**
**SSO (Google)** (REG/LOGIN-U01/U02), the **event 2-month timing** (CP-EVENT-U03), and **shard-scoped
rating reads** (CP-RATING-U02 — reviews sharded by `provider_id` per BE-M07).
**Out of scope** (deliberately not implemented): escrow (CP-MONEY-U04), account sharding (CP-REG-U03,
CP-LOGIN-U03/U04, CP-PROFILE-U01/U02), login circuit breaker (CP-LOGIN-U06), and the cross-ecosystem
PMS (BE-U09). Frontend is built at **Medium** (no headless/FE-U).

**Transport rules**

- **REST** — Medium integration (CommonRequirements §7.2; INT-M01/M02/M03). Actual partner APIs, authenticated.
- **Kafka** — Ultimo integration (CommonRequirements §7.3; INT-U01/U02/U03). Every request has a
  send channel + a receive channel; responses correlate to their request; failed requests are resent.
- **Socket** — used only where a feature names real-time push (e.g. PP-EVENT-M01).

**Kafka message envelope** _(proposal — used by every Kafka exchange below)_

```jsonc
// Request envelope (sender → send channel)
{
  "request_id": "string",      // unique id; the response echoes it for correlation (INT-U02)
  "reply_channel": "string",   // receive channel the sender listens on
  "sent_at": "date-time",
  "payload": {}                // feature-specific body (see each section)
}
// Response envelope (receiver → reply_channel)
{
  "request_id": "string",      // same id as the request (INT-U02)
  "status": "OK|ERROR",
  "error": "string|null",      // populated when status = ERROR; sender may resend (INT-U03)
  "payload": {}
}
```

**Conventions** _(proposals — agree with PP)_

- JSON field names in `snake_case`.
- Timestamps in ISO-8601, UTC (e.g. `2027-04-12T00:00:00Z`).
- Money as integer **minor units** + ISO-4217 currency code. Our two countries are **Australia and
  Vietnam**: rooms are priced and charged in the **property's local currency** — `AUD` (2 decimals, so
  `18900` = A$189.00) or `VND` (zero-decimal, so `1800000` = 1,800,000 ₫). **Premium** is fixed by the SRS at
  **USD 100/year** = `{ "amount": 10000, "currency": "USD" }`. No conversion rates are stored; any
  card-side conversion is handled by the payment gateway.
- Auth: application JWT/JWE in `Authorization: Bearer <token>` for internal calls; partner-to-partner
  auth is an open item (see Cross-cutting).

**Shared common types** _(proposals)_

```jsonc
// Error — returned on any 4xx/5xx
{
  "code": "string",            // machine code, e.g. "DUPLICATE_EMAIL"
  "message": "string",         // human-readable summary
  "details": [                 // optional field-level problems
    { "field": "string", "issue": "string" }
  ]
}

// Money
{
  "amount": "integer",         // minor units: AUD/USD in cents (×100), VND in whole đồng (×1)
  "currency": "string"         // ISO-4217: "AUD" | "VND" | "USD" (USD for Premium only)
}

// Page — wraps list responses
{
  "items": [],                 // the rows
  "next_cursor": "string|null",// pass back to fetch the next page
  "total": "integer|null"      // total count where cheap to compute
}
```

```json
// Example — Money (one per currency)
{ "amount": 18900,   "currency": "AUD" }   // A$189.00 — a Sydney room per night
{ "amount": 1800000, "currency": "VND" }   // 1,800,000 ₫ — a Ho Chi Minh City room per night
{ "amount": 10000,   "currency": "USD" }   // US$100.00 — annual Premium membership
```

```json
// Example — Error
{
  "code": "DUPLICATE_EMAIL",
  "message": "This email is already registered.",
  "details": [ { "field": "email", "issue": "already_registered" } ]
}
```

---

## §1. Customer registration  `[Internal]`
SRS: CP-REG-S01–S04, M01–M04, U01–U03. Purpose: create and activate customer accounts. No partner.

### <a id="ep-register"></a>`POST /auth/register`  · S→M
Register a local customer account.

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** email, phone (calling code + number), country of residence, birthday, optional
passport, password + repeat → new `customer_id` and `PENDING_ACTIVATION` status (or `409 DUPLICATE_EMAIL`).
**Purpose:** Create a local account so the customer can activate it by email and then log in.
**SRS:** CP-REG-S01, S02; validation M01–M04.

**Schema**

```jsonc
// Request
{
  "email": "string",                 // required · login email (CP-REG-M02 pattern)
  "phone": {
    "calling_code": "string",        // required · e.g. "+84"
    "number": "string"               // required · digits only, < 13 after code (CP-REG-M03)
  },
  "country_of_residence": "string",  // required · a code from GET /countries (CP-REG-S04)
  "birthday": "date",                // required · ISO-8601; no age constraint (CP-REG-M04)
  "passport_number": "string|null",  // optional
  "password": "string",              // required · >=8, 1 number + 1 special + 1 upper (CP-REG-M01)
  "repeat_password": "string"        // required · must equal password
}
// Response 201 → { customer_id, status } · Response 409 → Error "DUPLICATE_EMAIL" (CP-REG-S02)
```

**Example**

```json
// Request
{
  "email": "liv.parker@example.com",
  "phone": { "calling_code": "+84", "number": "912345678" },
  "country_of_residence": "VN",
  "birthday": "2001-04-06",
  "passport_number": null,
  "password": "Str0ng!pass",
  "repeat_password": "Str0ng!pass"
}
```

```json
// Response 201
{ "customer_id": "cus_01HQ8Z3M7K", "status": "PENDING_ACTIVATION" }
```

### <a id="ep-activate"></a>`GET /auth/activate?token=…`  · S
Activate via the emailed link; login is denied until activated (CP-REG-S03).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** activation `token` (query) → `customer_id` + `ACTIVE` status.
**Purpose:** Confirm ownership of the email and unlock password login.
**SRS:** CP-REG-S03.

**Schema**

```jsonc
// Response 200
{ "customer_id": "string", "status": "ACTIVE" }
```

**Example**

```json
{ "customer_id": "cus_01HQ8Z3M7K", "status": "ACTIVE" }
```

### <a id="ep-countries"></a>`GET /countries`  · S
Selectable country-of-residence list (CP-REG-S04; not the phone code or accommodation country).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** — → array of `{ code, name }`.
**Purpose:** Populate the country-of-residence selector shown in registration and profile.
**SRS:** CP-REG-S04.

**Schema**

```jsonc
// Response 200
{ "countries": [ { "code": "string", "name": "string" } ] }
```

**Example**

```json
{ "countries": [ { "code": "VN", "name": "Vietnam" }, { "code": "TW", "name": "Taiwan" } ] }
```

### <a id="ep-sso-register"></a>`POST /auth/sso/register`  · U
Register via **Google** SSO, prompt missing fields, **no local-password access**, no local email
validation (CP-REG-U01/U02). _(Account sharding, CP-REG-U03, is out of scope — see Level strategy.)_

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** Google `id_token` + any prompted missing fields → `customer_id`,
`ACTIVE`, `auth_method: "SSO"`.
**Purpose:** Create a persistent SSO account via Google without a local password.
**SRS:** CP-REG-U01, U02.

**Schema**

```jsonc
// Request
{
  "provider": "GOOGLE",                     // SSO provider chosen by the squad
  "id_token": "string",                     // Google ID token the backend verifies
  "country_of_residence": "string",         // prompted if missing from the provider profile
  "birthday": "date"                        // prompted if missing
}
// Response 201 → { customer_id, status, auth_method: "SSO" }
```

**Example**

```json
// Request
{ "provider": "GOOGLE", "id_token": "ya29.A0ARrda...", "country_of_residence": "VN", "birthday": "2001-04-06" }
```

```json
// Response 201
{ "customer_id": "cus_01HQ9AA111", "status": "ACTIVE", "auth_method": "SSO" }
```

**To agree with PP:** nothing — internal only.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-REG-U03 — account shard key & placement.** ❌ Skip — requires account sharding; backend is a Medium
  modular monolith, so SSO and local registration are delivered without shard placement.

---

## §2. Customer login & session handling  `[Internal]`
SRS: CP-LOGIN-S01–S02, M01–M04, U01–U06. Purpose: authenticate and manage sessions. No partner.

### <a id="ep-login"></a>`POST /auth/login`  · S→M
Authenticate an activated local account by **email or phone** + password (CP-LOGIN-S01).

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** `identifier` (email or phone) + optional `calling_code` + `password` → `access_token`
(JWS at Simplex, **JWE** at Medium) + `role` (or `423` when locked).
**Purpose:** Prove identity and issue the session token used on every authenticated call.
**SRS:** CP-LOGIN-S01, S02; JWE M01; lockout M02.

**Schema**

```jsonc
// Request
{
  "identifier": "string",            // required · registered email OR phone number
  "calling_code": "string|null",     // required when identifier is a phone (CP-LOGIN-S01)
  "password": "string"               // required
}
// Response 200 → { access_token, token_type, role } · S: JWS, M: JWE (CP-LOGIN-S02/M01)
// Response 423 → account locked: 5 fails / 60s, email+phone combined (CP-LOGIN-M02)
```

**Example**

```json
// Request (email)
{ "identifier": "liv.parker@example.com", "calling_code": null, "password": "Str0ng!pass" }
```

```json
// Request (phone) — same account, either identifier works
{ "identifier": "912345678", "calling_code": "+84", "password": "Str0ng!pass" }
```

```json
// Response 200
{ "access_token": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "token_type": "Bearer", "role": "CUSTOMER" }
```

### <a id="ep-logout"></a>`POST /auth/logout`  · M

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** bearer token (header) → `204` no content.
**Purpose:** Revoke/invalidate the JWE so the token can't be reused (checked in a dedicated Redis).
**SRS:** CP-LOGIN-M03, M04.

Revoke/invalidate the JWE; revoked/expired tokens are rejected (M03), checked via a dedicated Redis
instance (M04). Send the token in the `Authorization` header. **Response 204** (no body).

### <a id="ep-refresh"></a>`POST /auth/refresh`  · U

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** `refresh_token` → new short-lived `access_token` (JWE) + `expires_in`.
**Purpose:** Keep a session alive without re-entering credentials; SSO sessions use the same flow.
**SRS:** CP-LOGIN-U01 (SSO app-JWE), U02 (access/refresh).

Short-lived access + longer-lived refresh tokens; access tokens carrying identity use JWE
(CP-LOGIN-U02). SSO (Google) login returns an application JWE with provider-derived identity + user id +
role (U01). _(Shard routing U03/U04 and the login circuit breaker U06 are out of scope — see Level
strategy.)_

**Schema**

```jsonc
// Request
{ "refresh_token": "string" }
// Response 200 → { access_token, token_type, expires_in }
```

**Example**

```json
// Request
{ "refresh_token": "rt_01HQb77Z..." }
```

```json
// Response 200
{ "access_token": "eyJhbGciOiJkaXIi...", "token_type": "Bearer", "expires_in": 900 }
```

**To agree with PP:** nothing — internal only.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-LOGIN-U03/U04 — shard-routing login** (email/phone → correct shard via a Redis map, no scans).
  ❌ Skip — requires account sharding.
- **CP-LOGIN-U06 — login circuit breaker** (fast-fail + recovery on an unavailable login service).
  ❌ Skip — only meaningful on a distributed/microservice login; backend is a Medium modular monolith.

---

## §3. Customer profile management  `[Internal]`
SRS: CP-PROFILE-S01, M01. Purpose: customers manage their own account/contact info. (U01/U02 account sharding out of scope.)

### <a id="ep-profile-get"></a>`GET /customers/me`  · S

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** bearer token → full own profile incl. `membership_tier` and `avatar_url`.
**Purpose:** Show the signed-in customer their own account and contact details.
**SRS:** CP-PROFILE-S01.

**Schema**

```jsonc
// Response 200
{
  "customer_id": "string",
  "email": "string",
  "phone": { "calling_code": "string", "number": "string" },
  "country_of_residence": "string",
  "membership_tier": "STANDARD|PREMIUM",
  "avatar_url": "string|null"
}
```

**Example**

```json
{
  "customer_id": "cus_01HQ8Z3M7K",
  "email": "liv.parker@example.com",
  "phone": { "calling_code": "+84", "number": "912345678" },
  "country_of_residence": "VN",
  "membership_tier": "PREMIUM",
  "avatar_url": "https://cdn.roomscanner.example/avatars/cus_01HQ8Z3M7K.webp"
}
```

### <a id="ep-profile-put"></a>`PUT /customers/me`  · S
Edit permitted fields incl. country of residence; respects identity rules + the SSO no-local-password
restriction (CP-PROFILE-S01).

**Protocol · direction:** REST · PUT · `[Internal]`
**Data exchanged:** changed fields (phone, country of residence) → the saved profile object.
**Purpose:** Let customers update their own contact info and see the saved values.
**SRS:** CP-PROFILE-S01.

**Schema**

```jsonc
// Request — send only the fields being changed (final set TBD)
{
  "phone": { "calling_code": "string", "number": "string" }, // optional
  "country_of_residence": "string"                           // optional
}
// Response 200 → the saved profile (same shape as GET /customers/me)
```

**Example**

```json
// Request
{ "country_of_residence": "TW" }
```

### <a id="ep-avatar"></a>`POST /customers/me/avatar`  · M
Upload avatar as `multipart/form-data` (field `file`); backend auto-resizes/compresses to the team
display size (CP-PROFILE-M01).

**Protocol · direction:** REST · POST (multipart) · `[Internal]`
**Data exchanged:** image file → stored `avatar_url` (resized + compressed).
**Purpose:** Let customers set a profile picture shown across the portal.
**SRS:** CP-PROFILE-M01.

**Schema**

```jsonc
// Response 200
{ "avatar_url": "string" }
```

**Example**

```json
{ "avatar_url": "https://cdn.roomscanner.example/avatars/cus_01HQ8Z3M7K.webp" }
```

**To agree with PP:** nothing — internal only.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-PROFILE-U01/U02 — shard-persist & account migration** (persist edits in the correct shard; migrate
  the whole account when an edit changes its shard key). ❌ Skip — requires account sharding; profile edits
  simply persist and return the saved values.

---

## §5. Premium membership — internal endpoints
SRS: CP-SUB-S01/S02, CP-EVENT-S01/M01. Internal purchase + event admin/favorites.

> Partner exchanges for this feature — **Event → provider suggestions** and **Premium room discount** — are in `Team12_API_Contract_External.md` §5.

### <a id="ep-subscriptions"></a>5a. Premium subscription  `[Internal]`  · S
`POST /subscriptions` — buy the $100/yr Premium via a third-party payment sandbox; activate only on
success; persist period and expire at annual end (CP-SUB-S01/S02).

**Protocol · direction:** REST · POST · `[Internal]` (+ `GET /subscriptions/me`)
**Data exchanged:** `payment_token` → `PREMIUM` tier + `active_from`/`active_to`.
**Purpose:** Sell and activate the annual Premium membership and expose its status.
**SRS:** CP-SUB-S01, S02.

**Schema**

```jsonc
// Header: Idempotency-Key: <uuid> — required; one key per purchase attempt. A retry with the same key
//         returns the first result and never charges twice.
// Request
{ "payment_token": "string" }        // from the payment-sandbox widget
// Response 200
{
  "membership_tier": "PREMIUM",
  "active_from": "date",
  "active_to": "date",
  "price_paid": {},                  // Money — always { 10000, "USD" } (USD 100/year, CP-SUB-S01)
  "payment_ref": "string"
}
// GET /subscriptions/me → current status (same shape)
```

**Example**

```json
// Request  ·  Idempotency-Key: 6f1c2a9e-1b7d-4c3e-9a51-2f0d8c7b4e10
{ "payment_token": "tok_sandbox_visa_4242" }
```

```json
// Response 200
{
  "membership_tier": "PREMIUM", "active_from": "2026-11-21", "active_to": "2027-11-21",
  "price_paid": { "amount": 10000, "currency": "USD" }, "payment_ref": "pay_01HQsub01"
}
```

### <a id="ep-events"></a>5b. Event admin & favorites  `[Internal]`  · S→M
- `POST /admin/events` (admin only) — create a regional event with its information and location (CP-EVENT-S01).
- `PUT /admin/events/{event_id}` (admin only) — **manage** an event: edit its fields or cancel it
  (`status: "CANCELLED"`). Send the `version` you last read; a stale one gets `409 VERSION_CONFLICT`. Events are
  cancelled, never hard-deleted, so favorites and sent notifications keep their reference. A changed `starts_at`
  re-schedules the favorites' 2-month notification (CP-EVENT-U03).
- `GET /events` — list published events. **Active Premium only** (`403 PREMIUM_REQUIRED` otherwise).
- `GET /cities` — the squad-agreed city list (id, name, country, time zone) used to pick an event's city
  and by the search UI; the same `city_id`s are used with PP.
- `POST /events/{event_id}/favorite` — active-Premium only; favorites are **events**, not cities
  (CP-EVENT-M01). Favoriting an event twice returns the existing favorite.
- `DELETE /events/{event_id}/favorite` — remove the favorite. Notifications already sent stay in the
  customer's history. **204**.

**Protocol · direction:** REST · POST/PUT/GET/DELETE · `[Internal]`
**Data exchanged:** (create/manage) event name, city id, location, start + end time, status, version → the saved
event; (list) city/date filters → Premium event list; (favorite) `event_id` → saved favorite + when its
notification is due; (unfavorite) `event_id` → 204.
**Purpose:** Admins publish and manage regional events; Premium customers browse, favorite and unfavorite individual events.
**SRS:** CP-EVENT-S01, M01, U03.

**Schema**

```jsonc
// POST /admin/events — Request
{
  "name": "string",
  "city_id": "string",               // from GET /cities; same id PP uses, e.g. "VN-VTR"
  "location": "string",              // venue / address within the city
  "starts_at": "date-time",          // ISO-8601 UTC
  "ends_at": "date-time",            // ISO-8601 UTC, after starts_at — tells CP when an event is ongoing (CP-EVENT-U03)
  "description": "string"
}
// Response 201 → Event (status "PUBLISHED", version 1)

// PUT /admin/events/{event_id} — Request · send only the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read (optimistic lock)
  "name": "string",
  "city_id": "string",
  "location": "string",
  "starts_at": "date-time",
  "ends_at": "date-time",
  "description": "string",
  "status": "PUBLISHED|CANCELLED"    // CANCELLED = cancel the event
}
// Response 200 → Event (version + 1) · Response 409 → Error "VERSION_CONFLICT"

// Event — returned by the admin calls and listed by GET /events
{
  "event_id": "string",
  "version": "integer",              // increases on every edit
  "name": "string",
  "city_id": "string",
  "time_zone": "string",             // IANA zone of the city
  "location": "string",
  "starts_at": "date-time",
  "ends_at": "date-time",
  "description": "string",
  "status": "PUBLISHED|CANCELLED",
  "is_favorite": "boolean"           // GET /events only — has the caller favorited it
}

// GET /events?city_id=&from=&cursor= — Response 200 → Page of Event (published only)
// Response 403 → Error "PREMIUM_REQUIRED"

// POST /events/{event_id}/favorite — no body · Response 201 (200 when already favorited)
{
  "favorite_id": "string",
  "event_id": "string",
  "favorited_at": "date-time",
  "notify_at": "date-time"           // when the suggestion notification is due: now if the event is ongoing or
                                     // starts within 2 months, else starts_at − 2 months (CP-EVENT-U03)
}
// Response 403 → Error "PREMIUM_REQUIRED"

// DELETE /events/{event_id}/favorite — Response 204

// GET /cities — Response 200
{ "cities": [ { "city_id": "string", "name": "string", "country_code": "AU|VN", "time_zone": "string" } ] }
```

**Example**

```json
// POST /admin/events — Request
{
  "name": "Hùng King's Temple Festival", "city_id": "VN-VTR",
  "location": "Hùng Temple, Phú Thọ",
  "starts_at": "2027-04-11T17:00:00Z", "ends_at": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings."
}
```

```json
// Response 201
{
  "event_id": "evt_hung_king_2027", "version": 1, "name": "Hùng King's Temple Festival",
  "city_id": "VN-VTR", "time_zone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ",
  "starts_at": "2027-04-11T17:00:00Z", "ends_at": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED"
}
```
_(`starts_at` 2027-04-11T17:00Z = 12 April 00:00 in Vietnam, matching the SRS example.)_

```json
// PUT /admin/events/evt_hung_king_2027 — Request (move the location; version 1 was last read)
{ "version": 1, "location": "Hùng Temple, Phú Thọ (main gate)" }
```

```json
// GET /events?city_id=VN-VTR — Response 200
{
  "items": [
    { "event_id": "evt_hung_king_2027", "version": 2, "name": "Hùng King's Temple Festival",
      "city_id": "VN-VTR", "time_zone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ (main gate)",
      "starts_at": "2027-04-11T17:00:00Z", "ends_at": "2027-04-14T17:00:00Z",
      "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED", "is_favorite": false }
  ],
  "next_cursor": null, "total": 1
}
```

```json
// POST /events/evt_hung_king_2027/favorite — Response 201 (favorited on 20 Jan; the event is more than
// 2 months away, so the notification is due at starts_at − 2 months)
{
  "favorite_id": "fav_01HQe5F0", "event_id": "evt_hung_king_2027",
  "favorited_at": "2027-01-20T08:30:00Z", "notify_at": "2027-02-11T17:00:00Z"
}
```

```json
// GET /cities — Response 200
{
  "cities": [
    { "city_id": "VN-HCM", "name": "Ho Chi Minh City", "country_code": "VN", "time_zone": "Asia/Ho_Chi_Minh" },
    { "city_id": "VN-VTR", "name": "Viet Tri City",    "country_code": "VN", "time_zone": "Asia/Ho_Chi_Minh" },
    { "city_id": "AU-SYD", "name": "Sydney",           "country_code": "AU", "time_zone": "Australia/Sydney" },
    { "city_id": "AU-MEL", "name": "Melbourne",        "country_code": "AU", "time_zone": "Australia/Melbourne" }
  ]
}
```

---

## §6. Customer reviews — internal CRUD  `[Internal]`
SRS: CP-RATING-S01–S04, M01/M02. CP owns reviews (Primary Resource); customers write/list/edit/archive.

> The **rating-statistics** service CP supplies to PP, and the **review-eligibility** check CP asks PP for, are in `Team12_API_Contract_External.md` §6.

### <a id="ep-reviews"></a>6a. Review CRUD  `[Internal]`  · S→M
Create from the **first day** of the booked stay; eligibility uses PP booking info (CP-RATING-S01).
Before creating a review, CP calls **Review eligibility** (`Team12_API_Contract_External.md` §6c) and rejects it with `403 REVIEW_NOT_ELIGIBLE` (+ PP's reason) when `eligible` is false; PP's answer is stored with the review as evidence.
Feedback option codes (18, by subcategory + star group) are listed in the **Feedback option catalogue** in `Team12_API_Contract_External.md` §6.

**Protocol · direction:** REST · POST/GET/PUT/DELETE · `[Internal]`
**Data exchanged:** provider id, booking ref, overall (1–5) + optional comment + subcategory
stars/feedback → `review_id`; list/edit/archive own reviews.
**Purpose:** Let eligible customers write, view, edit and soft-delete their own provider reviews.
**SRS:** CP-RATING-S01, S02, S03, S04; subcategories/feedback M01, M02.

**Schema**

```jsonc
// POST /reviews — Request
{
  "provider_id": "string",
  "booking_ref": "string",           // proves eligibility (PP owns booking evidence)
  "overall": "integer",              // 1..5, entered independently, no presets (CP-RATING-S02)
  "comment": "string|null",          // optional, <= 1000 words (CP-RATING-S03)
  "subcategories": {                 // M: CP-RATING-M01/M02
    "service":      { "stars": "integer", "feedback_options": ["string"] }, // stars 1..5; 0–2 codes from the matching star group (feedback catalogue)
    "friendliness": { "stars": "integer", "feedback_options": ["string"] },
    "room":         { "stars": "integer", "feedback_options": ["string"] }
  }
}
// Response 201 → Review (version 1)
// Response 403 → Error "REVIEW_NOT_ELIGIBLE" (+ PP's reason) · 409 → Error "REVIEW_EXISTS" (one active review per booking)

// PUT /reviews/{review_id} — Request · own review only; send the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {}                // same shape as POST; when sent, all three subcategories are replaced
}
// Response 200 → Review (version + 1) · 409 → Error "VERSION_CONFLICT" (edited elsewhere — reload and retry)

// DELETE /reviews/{review_id} — own review only · Response 204
// The review moves to the archive: it leaves GET /reviews/me and the rating statistics (CP-RATING-S04)

// GET /reviews/me?cursor= — Response 200 → Page of Review (active reviews only)

// Review
{
  "review_id": "string",
  "version": "integer",              // increases on every edit
  "provider_id": "string",
  "booking_ref": "string",
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {
    "service":      { "stars": "integer", "feedback_options": ["string"] },
    "friendliness": { "stars": "integer", "feedback_options": ["string"] },
    "room":         { "stars": "integer", "feedback_options": ["string"] }
  },
  "created_at": "date-time",
  "updated_at": "date-time"
}
```

**Example**

```json
// POST /reviews — Request
{
  "provider_id": "prov_sheraton", "booking_ref": "bkg_20270412_0007",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedback_options": ["SERVICE_HIGH_2"] },
    "friendliness": { "stars": 5, "feedback_options": [] },
    "room":         { "stars": 4, "feedback_options": ["ROOM_HIGH_1"] }
  }
}
```

```json
// Response 201
{
  "review_id": "rev_01HQc12P", "version": 1, "provider_id": "prov_sheraton", "booking_ref": "bkg_20270412_0007",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedback_options": ["SERVICE_HIGH_2"] },
    "friendliness": { "stars": 5, "feedback_options": [] },
    "room":         { "stars": 4, "feedback_options": ["ROOM_HIGH_1"] }
  },
  "created_at": "2027-04-13T10:00:00Z", "updated_at": "2027-04-13T10:00:00Z"
}
```

```json
// PUT /reviews/rev_01HQc12P — Request (raise Overall; version 1 was last read)
{ "version": 1, "overall": 5, "comment": "Great stay, clean rooms by the river. Lovely breakfast too." }
```

```json
// PUT — Response 409 (someone saved a newer version first)
{ "code": "VERSION_CONFLICT", "message": "This review was changed elsewhere. Reload it and try again.", "details": [] }
```

```json
// GET /reviews/me — Response 200
{
  "items": [
    { "review_id": "rev_01HQc12P", "version": 2, "provider_id": "prov_sheraton", "booking_ref": "bkg_20270412_0007",
      "overall": 5, "comment": "Great stay, clean rooms by the river. Lovely breakfast too.",
      "subcategories": {
        "service":      { "stars": 4, "feedback_options": ["SERVICE_HIGH_2"] },
        "friendliness": { "stars": 5, "feedback_options": [] },
        "room":         { "stars": 4, "feedback_options": ["ROOM_HIGH_1"] }
      },
      "created_at": "2027-04-13T10:00:00Z", "updated_at": "2027-04-14T08:12:00Z" }
  ],
  "next_cursor": null, "total": 1
}
```

---

## §7. Booking history — internal  `[Internal]`
SRS: CP-BOOK-S02. The customer-facing list of their own bookings.

> **Quote, payment, booking create, cancellation and booking outcomes** (CP↔PP) are in `Team12_API_Contract_External.md` §7.

### <a id="ep-bookings-me"></a>7f. Booking display groups  · S
`GET /bookings/me` groups bookings as **Pending & Active**, **Not Reviewed**, **Past** (CP-BOOK-S02).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** bearer token → bookings split into `pending_active` / `not_reviewed` / `past`.
**Purpose:** Show the customer their bookings in the three required UI groups.
**SRS:** CP-BOOK-S02.

**Schema**

```jsonc
// GET /bookings/me — Response 200
{
  "pending_active": [],   // BookingSummary — paid and before the final booking date (check-out), incl. awaiting approval
  "not_reviewed":   [],   // BookingSummary — confirmed, stay has started, no active review yet
  "past":           []    // BookingSummary — reviewed and after the final booking date; cancelled/rejected orders also land here
}
// A booking can appear in both pending_active and not_reviewed (during the stay, before a review is written).

// BookingSummary
{
  "order_id": "string",
  "booking_ref": "string|null",          // null while PP has not answered yet, or when PP rejected the order
  "provider_id": "string",
  "provider_name": "string",             // copy taken at order time
  "room_name": "string",
  "check_in": "date",
  "check_out": "date",
  "quantity": "integer",
  "total": {},                           // Money charged
  "status": "AWAITING_PP|PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
  "return_payout_status": "PENDING|SUCCEEDED|FAILED|null",
  "review_id": "string|null"             // set once the customer has reviewed this booking
}
```

**Example**

```json
// Response 200
{
  "pending_active": [
    { "order_id": "ord_01HQd8Q2", "booking_ref": "bkg_20270412_0007", "provider_id": "prov_sheraton",
      "provider_name": "Sheraton Hotel", "room_name": "Deluxe Twin", "check_in": "2027-04-12", "check_out": "2027-04-14",
      "quantity": 1, "total": { "amount": 3240000, "currency": "VND" }, "status": "CONFIRMED",
      "return_payout_status": null, "review_id": null }
  ],
  "not_reviewed": [
    { "order_id": "ord_01HQ7Z10", "booking_ref": "bkg_20270101_0003", "provider_id": "prov_muong",
      "provider_name": "Muong Thanh Hotel", "room_name": "Superior Double", "check_in": "2027-01-01", "check_out": "2027-01-03",
      "quantity": 1, "total": { "amount": 2400000, "currency": "VND" }, "status": "CONFIRMED",
      "return_payout_status": null, "review_id": null }
  ],
  "past": [
    { "order_id": "ord_01HQ1A01", "booking_ref": "bkg_20260901_0001", "provider_id": "prov_bondi",
      "provider_name": "Bondi Beach House", "room_name": "Ocean Double", "check_in": "2026-09-01", "check_out": "2026-09-04",
      "quantity": 1, "total": { "amount": 56700, "currency": "AUD" }, "status": "CONFIRMED",
      "return_payout_status": null, "review_id": "rev_01HQ2B02" }
  ]
}
```

---

## §9. Customer notifications  `[Internal]`
SRS: CP-EVENT-M03, U02, U03; CP-MONEY-S01, M02; CP-SUB-S02. One inbox for every notification CP shows the
customer — event suggestions, booking outcomes and membership — plus a live push channel so they appear in
real time. No partner: PP's messages arrive through §5c and §7e, and CP turns them into notifications here.

### <a id="ep-notifications"></a>9a. Notification inbox & real-time push  `[Internal]`  · M
- `GET /notifications` — the customer's notifications, newest first (paged).
- `POST /notifications/{notification_id}/read` — mark one as read. **204**.
- `WS /ws/notifications` — WebSocket; CP pushes each new notification the moment it is created
  (the "real-time in-app notification" of CP-EVENT-M03 and CP-MONEY-M02). If the socket is down, nothing is
  lost — the frontend reloads `GET /notifications` on reconnect.
- **Emails** (booking confirmed — CP-MONEY-S01; Premium expiry — CP-SUB-S02) are sent by the CP backend and
  need no endpoint.

**Protocol · direction:** REST · GET/POST + WebSocket push · `[Internal]`
**Data exchanged:** bearer token (+ `unread_only`, `cursor`) → page of notifications; notification id → read;
socket → each new notification as it is created.
**Purpose:** Show customers event suggestions and booking/payout outcomes in real time, and keep them as a history.
**SRS:** CP-EVENT-M03, U02, U03; CP-MONEY-S01, M02; CP-SUB-S02.

**Schema**

```jsonc
// GET /notifications?unread_only=false&cursor=… — Response 200 → Page of Notification
// POST /notifications/{notification_id}/read — no body · Response 204 (own notifications only)
// WS /ws/notifications — connect with the access token; server → client message:
{ "type": "notification.created", "notification": {} }   // Notification

// Notification
{
  "notification_id": "string",
  "kind": "EVENT|BOOKING|SUBSCRIPTION",
  "title": "string",
  "body": "string",
  "created_at": "date-time",
  "read_at": "date-time|null",
  "event": {                         // kind = EVENT only (CP-EVENT-M03): brief info + location
    "event_id": "string", "name": "string", "city_id": "string",
    "location": "string", "starts_at": "date-time"
  },
  "suggestions": [                   // kind = EVENT only: the top-2 providers PP returned (CP-EVENT-M02)
    { "provider_id": "string", "name": "string", "logo_url": "string", "type": "string",
      "overall_rating": "number", "price_per_night": {} /* Money */ }
  ],
  "search_link": "string|null",      // kind = EVENT: opens CP search for the event city
  "booking": {                       // kind = BOOKING only
    "order_id": "string", "booking_ref": "string|null",
    "booking_status": "PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
    "return_payout_status": "PENDING|SUCCEEDED|FAILED|null"
  },
  "subscription": {                  // kind = SUBSCRIPTION only
    "active_to": "date"
  }
}
// Fields for other kinds are omitted.
```

**Example**

```json
// GET /notifications — Response 200
{
  "items": [
    {
      "notification_id": "ntf_01HQg2AA", "kind": "BOOKING",
      "title": "Booking cancelled", "body": "Your Sheraton Hotel booking was cancelled. Your return payout is on its way.",
      "created_at": "2027-03-20T02:10:05Z", "read_at": null,
      "booking": { "order_id": "ord_01HQd8Q2", "booking_ref": "bkg_20270412_0007",
                   "booking_status": "CANCELLED", "return_payout_status": "PENDING" }
    },
    {
      "notification_id": "ntf_01HQf0EV", "kind": "EVENT",
      "title": "Hùng King's Temple Festival is coming up", "body": "Two top-rated places to stay in Viet Tri City.",
      "created_at": "2027-02-11T17:00:02Z", "read_at": "2027-02-12T01:00:00Z",
      "event": { "event_id": "evt_hung_king_2027", "name": "Hùng King's Temple Festival", "city_id": "VN-VTR",
                 "location": "Hùng Temple, Phú Thọ", "starts_at": "2027-04-11T17:00:00Z" },
      "suggestions": [
        { "provider_id": "prov_muong", "name": "Muong Thanh Hotel", "logo_url": "https://cdn.roomscanner.example/logos/muong.png",
          "type": "Hotel", "overall_rating": 4.7, "price_per_night": { "amount": 1200000, "currency": "VND" } },
        { "provider_id": "prov_vtr_riverside", "name": "Viet Tri Riverside Hotel", "logo_url": "https://cdn.roomscanner.example/logos/vtr_riverside.png",
          "type": "Hotel", "overall_rating": 4.6, "price_per_night": { "amount": 950000, "currency": "VND" } }
      ],
      "search_link": "/search?city_id=VN-VTR"
    }
  ],
  "next_cursor": null, "total": 2
}
```

```json
// WS /ws/notifications — server → client
{ "type": "notification.created", "notification": { "notification_id": "ntf_01HQg2AA", "kind": "BOOKING", "title": "Booking cancelled" } }
```

**To agree with PP:** nothing — internal only.

> **Companion:** the graded external contract → [`Team12_API_Contract_External.md`](Team12_API_Contract_External.md)
