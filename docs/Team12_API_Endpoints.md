# RoomScanner API Contract — Customer Portal (CP)

**Status:** Negotiable skeleton — for team/squad discussion. **Not yet agreed with Provider Portal (PP).**
**Owner:** _(?)_ · **Reviewer:** _(?)_
**Last updated:** 2026-11-22 · **Milestone 1 submission:** 4 Dec 2026, 18:00 (Common Req) · **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06).
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

> This file documents the Customer Portal subsystem's API surface, organized **feature by feature
> following the CP SRS §2.1 → §2.7**. Internal endpoints are included for completeness (TW-M01/TW-U04 ask
> us to document *every* endpoint); the **[Partner]** endpoints are the cross-team contract the squad
> must agree (TW-S06). Items marked `(?)` are proposals to confirm — do not treat them as final.
>
> **Each endpoint shows:** a **description block** (protocol · direction, data exchanged, purpose, SRS),
> then a **Schema** block (`jsonc`; value = field **type**, `//` = note — TW-M01), then an **Example**
> block (`json`; realistic values — TW-U04). The **operations summary table** below lists every endpoint.

---

## Operations summary

Legend for Tag: `[I]` Internal (CP only) · `[P]` Partner (crosses to PP). Direction: `CP→PP` CP calls PP · `PP→CP` PP calls CP.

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
| 11 | Room search | [`GET /search`](#ep-search) | [P] CP→PP | city, term, room type, services, dates → matching providers + room summaries; find accommodation | REST · GET (U: Kafka) | CP-SEARCH-S01–M03 / PP-SEARCH-S01–U02 |
| 12 | Room search | [`GET /providers/{id}/rooms`](#ep-provider-rooms) | [P] CP→PP | provider id → room listings (price, qty, images, amenities); show a provider's rooms | REST · GET | CP-SEARCH-S03 / PP-SEARCH-S03 |
| 13 | Premium | [`POST /subscriptions`](#ep-subscriptions) | [I] | payment token → PREMIUM status + period; buy the $100/yr membership | REST · POST | CP-SUB-S01/S02 |
| 14 | Premium | [`GET /subscriptions/me`](#ep-subscriptions) | [I] | bearer token → current membership status/period; show entitlement | REST · GET | CP-SUB-S02 |
| 15 | Events | [`POST /admin/events`](#ep-events) | [I] | event name, city, location, time → event id; admin creates a regional event | REST · POST | CP-EVENT-S01 |
| 16 | Events | [`GET /events`](#ep-events) | [I] | bearer token (Premium) → event list; browse Premium-only events | REST · GET | CP-EVENT-S01/M01 |
| 17 | Events | [`POST /events/{id}/favorite`](#ep-events) | [I] | event id → saved favorite; Premium favorites an event | REST · POST | CP-EVENT-M01 |
| 18 | Events | [Event → provider suggestions](#ep-event-suggestions) | [P] CP→PP, PP→CP | event id + city → top-2 providers in that city; suggest stays for a favorited event | REST/socket (U: Kafka) | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02/M01/U01-02 |
| 19 | Premium | [`GET /rooms/{id}/discount`](#ep-discount) | [P] CP→PP | room id + membership → room's discount package (type, value, eligibility); apply Premium discount at booking | REST · GET | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 20 | Reviews | [`POST /reviews`](#ep-reviews) | [I] | provider, booking ref, overall + subcategory stars/feedback → review id; write a review | REST · POST | CP-RATING-S01–S03, M01/M02 |
| 21 | Reviews | [`GET /reviews/me`](#ep-reviews) | [I] | bearer token → own reviews; list/view own reviews | REST · GET | CP-RATING-S02 |
| 22 | Reviews | [`PUT /reviews/{id}`](#ep-reviews) | [I] | review id + fields → updated review; edit own review | REST · PUT | CP-RATING-S02 |
| 23 | Reviews | [`DELETE /reviews/{id}`](#ep-reviews) | [I] | review id → archived; soft-delete to archive, keep references | REST · DELETE | CP-RATING-S04 |
| 24 | Reviews | [`GET /providers/{id}/rating-stats`](#ep-rating-stats) | [P] PP→CP | provider id → CP-calculated Overall + subcategory stats + feedback %; PP displays stats | REST · GET (U: Kafka) | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 25 | Booking | [`POST` booking create → PP](#ep-booking-create) | [P] CP→PP | customer, membership, room, qty, tourist counts, dates → booking ref + reserved status; reserve rooms | REST · POST (U: Kafka) | CP-BOOK-S01/S02 / PP-BOOK-S01/S02 |
| 26 | Payment | [`POST /payments`](#ep-payments) | [P] CP→PP | booking ref + payment token → SUCCEEDED/FAILED + ref; pay via sandbox before the booking order | REST · POST | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 27 | Payment | [`POST /bookings/{ref}/cancel`](#ep-payments) | [P] CP→PP | booking ref → cancellation + refund state; customer cancels, PP refunds | REST · POST | CP-MONEY-M02/M03 / PP-MONEY-M02 |
| 28 | Booking | [`GET /bookings/me`](#ep-bookings-me) | [I] | bearer token → bookings grouped Pending/Not-reviewed/Past; show booking history | REST · GET | CP-BOOK-S02 |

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
- Money as integer **minor units** + ISO-4217 currency code. **VND is a zero-decimal currency**, so a
  minor unit = 1 VND (e.g. `amount: 2500000` = 2,500,000 VND). Assumed currency: `VND` _(?)_.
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
  "amount": "integer",         // minor units; VND is zero-decimal so amount = whole VND
  "currency": "string"         // ISO-4217, e.g. "VND"
}

// Page — wraps list responses
{
  "items": [],                 // the rows
  "next_cursor": "string|null",// pass back to fetch the next page
  "total": "integer|null"      // total count where cheap to compute
}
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

## §4. Room search & room details  `[Partner — CP→PP]`
SRS: CP-SEARCH-S01–S03, M01–M03. PP owns the catalogue + authoritative availability; CP sends criteria
and renders results. Transport: **REST (Medium)** → **Kafka (Ultimo, planned — PP-SEARCH-U02)**.

### <a id="ep-search"></a>`GET /search` → PP search service  · S→M
CP frontend calls CP backend, which calls **PP's search API**.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka `cp.search.request/response`)
**Data exchanged:** city, search term, room type, service filters, dates, paging cursor → matching
providers with room summaries (price, quantity, rating). PP performs FTS/shard retrieval.
**Purpose:** Find accommodation providers at the destination and lazy-load more results.
**SRS:** CP-SEARCH-S01–S03, M01–M03 / PP-SEARCH-S01–S03, M01/M02, U02.

**Schema**

```jsonc
// CP → PP request (query params)
{
  "city": "string",                                  // required
  "term": "string",                                  // case-insensitive substring (CP-SEARCH-S01)
  "room_type": "BUNK|SINGLE_TWIN|DOUBLE|null",       // optional
  "services": ["string"],                            // >=4 filter values, e.g. "FREE_WIFI" (S02)
  "check_in": "date",
  "check_out": "date",
  "guests": "integer",
  "cursor": "string|null"                            // lazy load (CP-SEARCH-M02)
  // M: multi-field FTS + room/service filters use OR semantics (CP-SEARCH-M01)
}
```

```jsonc
// PP → CP response 200 (CP consumes)
{
  "providers": [
    {
      "provider_id": "string",
      "name": "string",
      "logo_url": "string",
      "type": "string",                              // Resort | Hotel | Motel/Hostel | Homestay
      "overall_rating": "number",
      "room_summaries": [
        { "room_id": "string", "room_type": "string",
          "quantity_available": "integer", "price_per_night": {} /* Money */ }
      ]
    }
  ],
  "next_cursor": "string|null"
}
```

**Example**

```json
// CP → PP request  (GET /search?city=River%20City&term=he&room_type=SINGLE_TWIN&services=FREE_WIFI)
{
  "city": "River City", "term": "he", "room_type": "SINGLE_TWIN",
  "services": ["FREE_WIFI", "PRIVATE_BATHROOM"],
  "check_in": "2027-04-10", "check_out": "2027-04-14", "guests": 2, "cursor": null
}
```

```json
// PP → CP response 200
{
  "providers": [
    {
      "provider_id": "prov_sheraton", "name": "Sheraton Hotel",
      "logo_url": "https://cdn.roomscanner.example/logos/sheraton.png",
      "type": "Hotel", "overall_rating": 4.5,
      "room_summaries": [
        { "room_id": "room_twin_01", "room_type": "SINGLE_TWIN",
          "quantity_available": 3, "price_per_night": { "amount": 1800000, "currency": "VND" } }
      ]
    }
  ],
  "next_cursor": "eyJvZmZzZXQiOjIwfQ"
}
```

### <a id="ep-provider-rooms"></a>`GET /providers/{provider_id}/rooms` → PP  · S
Room listings for a selected provider; open a room's details (CP-SEARCH-S03).

**Protocol · direction:** REST · GET · `[Partner]` CP→PP
**Data exchanged:** `provider_id` → that provider's room listings (name, quantity, price, images, amenities).
**Purpose:** Show the available rooms when a customer opens a provider, then drill into room details.
**SRS:** CP-SEARCH-S03 / PP-SEARCH-S03.

**Schema**

```jsonc
// PP → CP response 200
{
  "rooms": [
    { "room_id": "string", "name": "string", "quantity_available": "integer",
      "price_per_night": {} /* Money */, "images": ["string"],
      "amenities": ["string"] }  // FREE_WIFI | KITCHEN | WASHING_MACHINE | PETS_ALLOWED
  ]
}
```

**Example**

```json
{
  "rooms": [
    {
      "room_id": "room_twin_01", "name": "Deluxe Twin", "quantity_available": 3,
      "price_per_night": { "amount": 1800000, "currency": "VND" },
      "images": ["https://cdn.roomscanner.example/rooms/room_twin_01_1.jpg"],
      "amenities": ["FREE_WIFI", "PRIVATE_BATHROOM"]
    }
  ]
}
```

### Ultimo — planned  · U · Kafka
Send channel `cp.search.request` (CP→PP), receive channel `cp.search.response` (PP→CP), correlated by
`request_id` (PP-SEARCH-U02, INT-U02). Resend on failure (INT-U03).

**Example — Kafka messages (payload uses the schemas above)**

```json
// → cp.search.request
{
  "request_id": "req_search_1c90", "reply_channel": "cp.search.response",
  "sent_at": "2027-03-01T09:00:00Z",
  "payload": { "city": "River City", "term": "he", "services": ["FREE_WIFI"] }
}
```

```json
// → cp.search.response
{ "request_id": "req_search_1c90", "status": "OK", "error": null,
  "payload": { "providers": [], "next_cursor": null } }
```

**To agree with PP:**
- Exact search endpoint path, query param names, and the room-type / service vocab.
- Result fields CP may display vs. private data PP must exclude (PP-SEARCH-S02).
- Pagination/lazy-load technique (cursor vs. page) (CP-SEARCH-M02).
- Date/availability semantics.

---

## §5. Premium membership & regional events
SRS: CP-SUB-S01–S02, CP-EVENT-S01, M01–M03, U01–U03. Mixed internal + partner.

### <a id="ep-subscriptions"></a>5a. Premium subscription  `[Internal]`  · S
`POST /subscriptions` — buy the $100/yr Premium via a third-party payment sandbox; activate only on
success; persist period and expire at annual end (CP-SUB-S01/S02).

**Protocol · direction:** REST · POST · `[Internal]` (+ `GET /subscriptions/me`)
**Data exchanged:** `payment_token` → `PREMIUM` tier + `active_from`/`active_to`.
**Purpose:** Sell and activate the annual Premium membership and expose its status.
**SRS:** CP-SUB-S01, S02.

**Schema**

```jsonc
// Request
{ "payment_token": "string" }        // from the payment-sandbox widget
// Response 200
{ "membership_tier": "PREMIUM", "active_from": "date", "active_to": "date" }
// GET /subscriptions/me → current status (same shape)
```

**Example**

```json
// Request
{ "payment_token": "tok_sandbox_visa_4242" }
```

```json
// Response 200
{ "membership_tier": "PREMIUM", "active_from": "2026-11-21", "active_to": "2027-11-21" }
```

### <a id="ep-events"></a>5b. Event admin & favorites  `[Internal]`  · S→M
- `POST /admin/events` (admin only) — create/manage regional events with info + location (CP-EVENT-S01).
  Event content shown to **Premium customers only**.
- `GET /events` — list events (Premium-gated).
- `POST /events/{event_id}/favorite` — active-Premium only; favorites are **events**, not cities
  (CP-EVENT-M01).

**Protocol · direction:** REST · POST/GET · `[Internal]`
**Data exchanged:** (create) event name, city, location, start time → `event_id`; (favorite) `event_id`
→ saved favorite target.
**Purpose:** Admins publish regional events; Premium customers browse and favorite individual events.
**SRS:** CP-EVENT-S01, M01.

**Schema**

```jsonc
// POST /admin/events — Request
{
  "name": "string", "city": "string", "location": "string",
  "starts_at": "date-time",          // ISO-8601 UTC
  "description": "string"
}
// Response 201 → { event_id, ...echoed fields }
```

**Example**

```json
// Request
{
  "name": "Hùng King's Temple Festival", "city": "Viet Tri City",
  "location": "Hùng Temple, Phú Thọ", "starts_at": "2027-04-12T00:00:00Z",
  "description": "Annual commemoration of the Hùng Kings."
}
```

```json
// Response 201
{
  "event_id": "evt_hung_king_2027", "name": "Hùng King's Temple Festival",
  "city": "Viet Tri City", "location": "Hùng Temple, Phú Thọ",
  "starts_at": "2027-04-12T00:00:00Z", "description": "Annual commemoration of the Hùng Kings."
}
```

### <a id="ep-event-suggestions"></a>5c. Event → provider suggestions  `[Partner]`
On favorite, CP obtains the two top-rated providers in the event's city from PP.

**Protocol · direction:** REST or socket · `[Partner]` CP→PP then PP→CP  (Ultimo: Kafka
`cp.event.favorited` / `cp.event.notification`)
**Data exchanged:** favorited `event_id` + `city` → top-2 providers in that city (name, logo, type,
rating, price). CP adds the event info + a search-UI link.
**Purpose:** Suggest places to stay for a favorited event and notify eligible Premium customers; at
Ultimo, notify immediately if the event is ongoing or within 2 months, else at the 2-month mark.
**SRS:** CP-EVENT-M02, M03, U01–U03 / PP-EVENT-S02, M01, U01, U02.

**Medium — REST (PP-EVENT-S02) or socket (PP-EVENT-M01)**

**Schema**

```jsonc
// CP → PP request
{ "event_id": "string", "city": "string" }
// PP → CP response — the top 2 providers in that city (CP-EVENT-M02)
{
  "providers": [
    { "provider_id": "string", "name": "string", "logo_url": "string",
      "type": "string", "overall_rating": "number", "price_per_night": {} /* Money */ }
  ]
}
```

**Example**

```json
// CP → PP request
{ "event_id": "evt_hung_king_2027", "city": "Viet Tri City" }
```

```json
// PP → CP response (top 2)
{
  "providers": [
    { "provider_id": "prov_muong", "name": "Muong Thanh Hotel",
      "logo_url": "https://cdn.roomscanner.example/logos/muong.png", "type": "Hotel",
      "overall_rating": 4.7, "price_per_night": { "amount": 1200000, "currency": "VND" } },
    { "provider_id": "prov_saigon", "name": "Saigon Riverside",
      "logo_url": "https://cdn.roomscanner.example/logos/saigon.png", "type": "Hotel",
      "overall_rating": 4.6, "price_per_night": { "amount": 1500000, "currency": "VND" } }
  ]
}
```

CP then shows an in-app notification with event info + the two providers + a link into CP's search UI
for the event city (CP-EVENT-M03), e.g. `/search?city=Viet%20Tri%20City`.

**Ultimo — planned  · U · Kafka**
CP **creates** the topics; CP publishes the favorite (`cp.event.favorited`, CP→PP) and consumes the
notification (`cp.event.notification`, PP→CP) (CP-EVENT-U01/U02). Deliver only to eligible
active-Premium favorites. **Timing (CP-EVENT-U03):** notify immediately if the event is ongoing or
starts within 2 months; otherwise notify at the 2-month mark.

**Example — Kafka messages**

```json
// → cp.event.favorited
{
  "request_id": "req_evt_55", "reply_channel": "cp.event.notification",
  "sent_at": "2027-02-15T08:30:00Z",
  "payload": { "event_id": "evt_hung_king_2027", "city": "Viet Tri City", "customer_id": "cus_01HQ8Z3M7K" }
}
```

```json
// → cp.event.notification
{
  "request_id": "req_evt_55", "status": "OK", "error": null,
  "payload": {
    "event_id": "evt_hung_king_2027", "city": "Viet Tri City",
    "providers": [ { "provider_id": "prov_muong", "name": "Muong Thanh Hotel", "overall_rating": 4.7,
                     "price_per_night": { "amount": 1200000, "currency": "VND" } } ]
  }
}
```

**To agree with PP:**
- Medium transport for suggestions: REST vs. socket.
- Who creates the Kafka topics and their names (CP owns per SRS); correlation keys.
- Exact provider-suggestion fields and the "top 2" ranking rule.
- The frontend search-route URL template for the event city.

### <a id="ep-discount"></a>5d. Premium room discount  `[Partner — CP→PP]`
CP sends the selected room + the customer's membership so PP returns the discount policy that applies to
that room; the discounted price is then used for booking/payment. PP defines and owns the packages — CP
does not invent per-booking discounts.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP
**Data exchanged:** selected `room_id`, customer `membership_tier` (+ stay dates for eligibility timing)
→ the room's selected discount package (type, value, eligibility, effective-until), or `null` when the
customer is not Premium or no policy applies.
**Purpose:** Apply the correct Premium room discount at booking/payment, honoring PP-owned packages.
**SRS:** CP §3 "Premium room discounts", CP-MONEY-M01 (discount honored) / PP-DISCOUNT-S01, S02.
**Note:** PP-DISCOUNT defines **no** Medium/Ultimo additions, so this exchange stays **REST** — there is
no Kafka variant.

**Schema**

```jsonc
// GET /rooms/{room_id}/discount — CP → PP request (membership + order context)
{
  "membership_tier": "STANDARD|PREMIUM",   // CP supplies membership (PP-DISCOUNT-S02)
  "check_in": "date",                       // order context for eligibility timing
  "check_out": "date"
}
// PP → CP response 200 — the room's selected policy, or discount: null when none / ineligible
{
  "room_id": "string",
  "discount": {
    "package_id": "string",
    "name": "string",
    "type": "PERCENT|FIXED",               // PERCENT = percent off; FIXED = Money off
    "value": "number",                      // percent (e.g. 10) OR minor units when FIXED
    "applies_to": "PREMIUM",                // policy benefits Premium customers (PP-DISCOUNT-S01)
    "effective_until": "date|null"          // in effect until the program is cancelled
  }
}
```

**Example**

```json
// PP → CP response 200 (Premium customer — a 10% package applies to this room)
{
  "room_id": "room_twin_01",
  "discount": {
    "package_id": "disc_spring10", "name": "Spring Premium 10%",
    "type": "PERCENT", "value": 10, "applies_to": "PREMIUM", "effective_until": "2027-06-30"
  }
}
```

```json
// PP → CP response 200 (Standard customer — no Premium discount)
{ "room_id": "room_twin_01", "discount": null }
```

**To agree with PP:**
- Endpoint path + whether CP passes `customer_id` or just `membership_tier` (PP derives eligibility).
- Discount model: percent vs. fixed Money, stacking rules, and VND rounding.
- How a cancelled/changed package affects existing bookings (PP-DISCOUNT-S02 timing).

---

## §6. Customer reviews & rating statistics  `[Partner — PP→CP]`
SRS: CP-RATING-S01–S04, M01–M03, U01–U02. **CP owns reviews (Primary Resource)** and calculates the
statistics PP displays. Internal CRUD + a partner **stats** service PP calls.

### <a id="ep-reviews"></a>6a. Review CRUD  `[Internal]`  · S→M
Create from the **first day** of the booked stay; eligibility uses PP booking info (CP-RATING-S01).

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
    "service":      { "stars": "integer", "feedback_options": ["string"] }, // stars 1..5, 0-2 presets
    "friendliness": { "stars": "integer", "feedback_options": ["string"] },
    "room":         { "stars": "integer", "feedback_options": ["string"] }
  }
}
// Response 201 → { review_id }
// Also: GET /reviews/me (list own), PUT /reviews/{id} (edit), DELETE /reviews/{id} (archive, CP-RATING-S04)
```

**Example**

```json
// Request
{
  "provider_id": "prov_sheraton", "booking_ref": "bkg_20270412_0007",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedback_options": ["SERVICE_EFFICIENT"] },
    "friendliness": { "stars": 5, "feedback_options": [] },
    "room":         { "stars": 4, "feedback_options": ["ROOM_CLEAN"] }
  }
}
```

```json
// Response 201
{ "review_id": "rev_01HQc12P" }
```

### <a id="ep-rating-stats"></a>6b. Rating statistics service  `[Partner — PP→CP]`
PP requests CP-calculated provider-level statistics (PP must not recalculate them).

**Protocol · direction:** REST · GET · `[Partner]` PP→CP  (Ultimo: Kafka `cp.rating.request/response`)
**Data exchanged:** `provider_id` (+ requested scope) → CP-calculated Overall + Service/Friendliness/Room
means, counts, and per-preset-feedback counts/percentages.
**Purpose:** Let PP display authoritative, CP-owned rating statistics without recalculating them.
**SRS:** CP-RATING-M03, U01, U02 / PP-RATING-S01, M01, U01.

**Medium — REST:** `GET /providers/{provider_id}/rating-stats`

**Schema**

```jsonc
// PP → CP response 200 (CP-RATING-M03)
{
  "provider_id": "string",
  "overall": { "average": "number", "count": "integer" },   // independent 1..5, no presets
  "subcategories": {
    "service": {
      "average": "number", "count": "integer",
      "feedback": [ { "option": "string", "count": "integer", "percent": "number" } ]
    },
    "friendliness": { "average": "number", "count": "integer", "feedback": [] },
    "room":         { "average": "number", "count": "integer", "feedback": [] }
  },
  "total_reviews": "integer"             // reviews with no preset selected are still counted
}
```

**Example**

```json
{
  "provider_id": "prov_sheraton",
  "overall": { "average": 4.3, "count": 128 },
  "subcategories": {
    "service": {
      "average": 4.1, "count": 128,
      "feedback": [
        { "option": "The food is delicious", "count": 77, "percent": 60.2 },
        { "option": "The services are highly convenient and efficient", "count": 44, "percent": 34.4 }
      ]
    },
    "friendliness": { "average": 4.6, "count": 128, "feedback": [] },
    "room":         { "average": 4.2, "count": 128, "feedback": [] }
  },
  "total_reviews": 128
}
```

**Ultimo — planned  · U · Kafka:** request channel `cp.rating.request` (PP→CP), reply
channel `cp.rating.response` (CP→PP), correlated by `request_id` (CP-RATING-U01, INT-U02/U03). No
real-time push. **Shard-scoped retrieval:** reviews are sharded by `provider_id` (BE-M07), so stats read
from only the relevant shard (CP-RATING-U02). Ultimo rating requests continue through a redundant service
when the primary fails (CP-RATING §3 / PP-RATING-U01).

**Example — Kafka messages**

```json
// → cp.rating.request
{
  "request_id": "req_rating_8f2a", "reply_channel": "cp.rating.response",
  "sent_at": "2027-03-02T10:15:00Z",
  "payload": { "provider_id": "prov_sheraton", "scope": ["overall", "subcategories"] }
}
```

```json
// → cp.rating.response  (payload = the REST rating-stats object above)
{ "request_id": "req_rating_8f2a", "status": "OK", "error": null,
  "payload": { "provider_id": "prov_sheraton", "overall": { "average": 4.3, "count": 128 } } }
```

**To agree with PP:**
- Stats endpoint path + response shape (above is CP's proposal).
- How PP authorizes a stats request (scope) and how booking eligibility is shared (PP owns it).
- Preset-feedback option catalogue per subcategory + star group, and percentage denominators.
- Confirm the Kafka rating channel names; REST stays the fallback.

---

## §7. Booking requests, payment & customer outcomes  `[Partner — CP→PP]`
SRS: CP-BOOK-S01–S02, CP-MONEY-S01/M01–M03/U01–U03 (U04 escrow out of scope). PP owns reservations/
bookings; CP is the payer/customer team. Transport: **REST (Medium)** → **Kafka (Ultimo, planned —
CP-MONEY-U01)**.

### <a id="ep-booking-create"></a>7a. Create booking → PP  · S

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka `cp.booking.request/response`)
**Data exchanged:** customer id, membership tier, room id, quantity, adult/child counts, dates →
`booking_ref` + `RESERVED_PENDING_APPROVAL` + eligibility + reserved inventory.
**Purpose:** Reserve the selected rooms (qty ≤ adults + children) pending receptionist approval.
**SRS:** CP-BOOK-S01, S02 / PP-BOOK-S01, S02.

**Schema**

```jsonc
// CP → PP request
{
  "customer_id": "string",
  "membership_tier": "STANDARD|PREMIUM",
  "room_id": "string",
  "quantity": "integer",             // enforce quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",
  "children": "integer",
  "check_in": "date",
  "check_out": "date"
}
// PP → CP response 201 → { booking_ref, status, eligibility, inventory }
```

**Example**

```json
// CP → PP request
{
  "customer_id": "cus_01HQ8Z3M7K", "membership_tier": "PREMIUM",
  "room_id": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
  "check_in": "2027-04-12", "check_out": "2027-04-14"
}
```

```json
// PP → CP response 201
{
  "booking_ref": "bkg_20270412_0007", "status": "RESERVED_PENDING_APPROVAL",
  "eligibility": { "eligible": true, "reason": null },
  "inventory": { "reserved": 1 }
}
```

### <a id="ep-payments"></a>7b. Payment  · S→M
- **S:** CP issues a simulated transaction order (no third party); PP issues completion/cancellation;
  CP emails the customer on confirmation (CP-MONEY-S01).
- **M:** CP initiates payment via a third-party sandbox (e.g. Stripe/PayPal); the booking order is
  sent **only after** a successful payment; failures report the exact cause (CP-MONEY-M01).

**Protocol · direction:** REST · POST · `[Partner]` CP→PP (payment via 3rd-party sandbox)
**Data exchanged:** `booking_ref` + `payment_token` → `payment_ref` + `SUCCEEDED/FAILED` + exact
`failure_reason`.
**Purpose:** Take payment in the sandbox so the booking order only proceeds after a successful charge.
**SRS:** CP-MONEY-S01, M01 / PP-MONEY-M01.

**Schema**

```jsonc
// POST /payments — Request
{ "booking_ref": "string", "payment_token": "string" }
// Response 200
{ "payment_ref": "string", "status": "SUCCEEDED|FAILED", "failure_reason": "string|null" }
```

**Example**

```json
// Request
{ "booking_ref": "bkg_20270412_0007", "payment_token": "tok_sandbox_visa_4242" }
```

```json
// Response 200 (success)
{ "payment_ref": "pay_01HQd90X", "status": "SUCCEEDED", "failure_reason": null }
```

```json
// Response 200 (failure — exact cause, CP-MONEY-M01)
{ "payment_ref": "pay_01HQd91Y", "status": "FAILED", "failure_reason": "card_declined: insufficient_funds" }
```

- **Cancellation (M):** `POST /bookings/{booking_ref}/cancel` — coordinated with PP, which cancels the
  reservation and triggers the provider-side return payout; CP shows a real-time notification
  (CP-MONEY-M02/M03).

**Schema**

```jsonc
// POST /bookings/{booking_ref}/cancel — Request  ·  booking_ref is in the path
{ "reason": "string|null" }          // optional customer-supplied note
// PP → CP response 200
{
  "booking_ref": "string",
  "status": "CANCELLED",
  "refund": {
    "state": "PENDING|REFUNDED|NOT_APPLICABLE",  // PP owns the refund outcome (CP-MONEY-M02/M03)
    "amount": {}                                  // Money, present when a refund applies
  }
}
```

**Example**

```json
// Response 200
{
  "booking_ref": "bkg_20270412_0007", "status": "CANCELLED",
  "refund": { "state": "REFUNDED", "amount": { "amount": 1800000, "currency": "VND" } }
}
```

### <a id="ep-bookings-me"></a>7c. Booking display groups  · S
`GET /bookings/me` groups bookings as **Pending & Active**, **Not Reviewed**, **Past** (CP-BOOK-S02).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** bearer token → bookings split into `pending_active` / `not_reviewed` / `past`.
**Purpose:** Show the customer their bookings in the three required UI groups.
**SRS:** CP-BOOK-S02.

**Example**

```json
// Response 200
{
  "pending_active": [ { "booking_ref": "bkg_20270412_0007", "provider_name": "Sheraton Hotel",
                        "check_in": "2027-04-12", "check_out": "2027-04-14", "status": "CONFIRMED" } ],
  "not_reviewed":   [ { "booking_ref": "bkg_20270101_0003", "provider_name": "Muong Thanh Hotel" } ],
  "past":           [ { "booking_ref": "bkg_20260901_0001", "provider_name": "Saigon Riverside" } ]
}
```

### Ultimo — planned  · U · Kafka
Booking create/responses over channels `cp.booking.request` / `cp.booking.response` (CP-MONEY-U01);
completion/cancellation with refund returned over Kafka, clearly distinguishing pending/cancelled from
completed (CP-MONEY-U02/U03). _(Escrow, CP-MONEY-U04, is out of scope.)_

**Example — Kafka messages (payload uses the booking schema above)**

```json
// → cp.booking.request
{
  "request_id": "req_booking_7a1", "reply_channel": "cp.booking.response",
  "sent_at": "2027-03-05T04:00:00Z",
  "payload": {
    "customer_id": "cus_01HQ8Z3M7K", "membership_tier": "PREMIUM",
    "room_id": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
    "check_in": "2027-04-12", "check_out": "2027-04-14"
  }
}
```

```json
// → cp.booking.response
{ "request_id": "req_booking_7a1", "status": "OK", "error": null,
  "payload": { "booking_ref": "bkg_20270412_0007", "status": "RESERVED_PENDING_APPROVAL" } }
```

**To agree with PP:**
- Booking-create endpoint/path and the exact request fields PP needs.
- Outcome/status enums and how PP reports confirmation/cancellation/refund back to CP.
- Who initiates/owns each payment step; Medium payment provider (Stripe vs. PayPal).
- Kafka message shapes for booking create + completion/cancellation outcomes.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-MONEY-U04 — escrow payment** (authorize → capture → release/transfer → payout → refund; a third
  party holds funds until conditions are met). ❌ Skip — heavy third-party escrow integration; booking/
  payment uses the Medium third-party sandbox flow (CP-MONEY-M01) instead.

---

## §8. Cross-ecosystem PMS — out of scope (skipped)

**BE-U09 — cross-ecosystem PMS.** ❌ Skip — makes a room created in our squad bookable in a **different**
squad's RoomScanner via a shared Property Management System over Kafka (the "Booking.com room shows in
Agoda" idea). Depends on a partner squad + shared PMS infrastructure (DEP-U05) outside our control, so it
is deliberately not implemented. Documented here for completeness; revisit only if the course provides the
cross-squad setup.

---

## Cross-cutting items to agree with PP

- **Inter-subsystem auth (INT-M03):** **Default proposal** — every partner call carries a shared squad
  service token (a secret issued in the squad org) in an `X-Service-Auth` header, or mTLS between
  subsystems. Both subsystems validate it on each partner request and **reject untrusted callers**
  (INT-M03). Only the trusted partner subsystem is accepted; this is separate from the end-user JWT.
- **Error format + codes:** adopt the `Error` type above; agree a shared code list.
- **Shared ID ownership:** who mints `provider_id`, `room_id`, `customer_id`, `booking_ref`, and their
  formats.
- **Kafka conventions (Ultimo):** topic naming (`cp.<feature>.<request|response>`), send/receive channel
  pairs, `request_id` correlation, resend policy (INT-U02/U03).
- **Base URLs + versioning:** e.g. `/api/v1`; environments for the demo.
- **Money representation:** minor units + currency vs. decimal; VND zero-decimal handling.

---

## Team meeting agenda (decisions to make)

1. Assign **Owner** and **Reviewer** for this contract (TW-M02) and the squad GitHub org repo location (TW-S02/S06).
2. Agree conventions: snake_case, ISO-8601 UTC, Money, error format, and partner auth (`X-Service-Auth` / mTLS).
3. Agree Kafka topic names + `request_id` correlation / resend for the planned CP↔PP channels (search, events, rating, booking).
4. Confirm the **rating-stats** (PP→CP) and **event topics** (CP-owned) directions as CP's to expose.
5. Decide the Medium payment provider (Stripe vs. PayPal).
6. Split who writes the PP half of each partner exchange (search, events, rating, booking, discount).

---

## Requirement coverage map

| Feature | CP SRS IDs | PP-side IDs | Transport |
|---|---|---|---|
| §1 Registration | CP-REG-S01–M04, U01/U02 (SSO Google; U03 shard out of scope) | — | Internal |
| §2 Login/session | CP-LOGIN-S01–M04, U01/U02 (U03/U04/U06 out of scope) | — | Internal |
| §3 Profile | CP-PROFILE-S01, M01 (U01/U02 out of scope) | — | Internal |
| §4 Room search | CP-SEARCH-S01–M03 | PP-SEARCH-S01–U02 | REST (M) → Kafka (U, planned) |
| §5 Premium, events & discounts | CP-SUB-S01–S02, CP-EVENT-S01–U03, §3 Discounts | PP-EVENT-S01–U02, PP-DISCOUNT-S01/S02 | REST/socket (M) → Kafka (U, planned); discount = REST |
| §6 Reviews & stats | CP-RATING-S01–U02 | PP-RATING-S01–U02 | REST (M) → Kafka (U, planned) |
| §7 Booking & payment | CP-BOOK-S01–S02, CP-MONEY-S01–U03 (U04 escrow out of scope) | PP-BOOK/PP-MONEY-* | REST (M) → Kafka (U, planned) |

_Contract-format coverage: **TW-S06** (abstract request/response) ✅ · **TW-M01** (typed JSON) ✅ ·
**TW-U04** (example JSON objects per endpoint) ✅ · **INT-U02/U03** (Kafka channels + correlation + resend) ✅._
