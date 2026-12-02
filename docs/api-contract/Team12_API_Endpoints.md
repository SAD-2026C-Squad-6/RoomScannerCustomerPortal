# RoomScanner API Contract — Customer Portal (CP)

**Status:** Shared decisions agreed between Team 12 (CP) and Group 10 (PP) on 2026-11-27; the decision record and the few points still open are in [`PP-agreement-notes.md`](PP-Agreement/PP-agreement-notes.md).
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-12-02 · **Milestone 1 submission:** 4 Dec 2026, 18:00 (Common Req) · **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06).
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
| 4 | Registration | [`GET /auth/sso/google`](#ep-sso-google) | [I] | — → redirect to Google's sign-in page; start a Google registration or login | REST · GET (redirect) | CP-REG-U01, CP-LOGIN-U01 |
| 5 | Registration | [`GET /auth/sso/google/callback`](#ep-sso-google) | [I] Google→CP | code + state → ID token verified; redirect to the frontend with a one-time ticket + next step (LOGIN / REGISTER) | REST · GET (redirect) | CP-REG-U01, CP-LOGIN-U01 |
| 6 | Registration | [`POST /auth/sso/register`](#ep-sso-register) | [I] | one-time ticket + missing fields → SSO customer id + session (access + refresh token); register via Google | REST · POST | CP-REG-U01/U02 |
| 7 | Login | [`POST /auth/login`](#ep-login) | [I] | email or phone + password → access token (JWS→JWE) + refresh token + role; authenticate a local account | REST · POST | CP-LOGIN-S01/S02, M01/M02 |
| 8 | Login | [`POST /auth/sso/session`](#ep-sso-session) | [I] | one-time ticket → access token (JWE) + refresh token + role; log in with a Google-linked account | REST · POST | CP-LOGIN-U01/U02 |
| 9 | Login | [`POST /auth/logout`](#ep-logout) | [I] | bearer token → 204; revoke the token in Redis and end the login session (its refresh token stops working) | REST · POST | CP-LOGIN-M03/M04 |
| 10 | Login | [`POST /auth/refresh`](#ep-refresh) | [I] | refresh token → new access token + new refresh token (rotated); keep the session alive without re-login | REST · POST | CP-LOGIN-U01/U02 |
| 11 | Profile | [`GET /customers/me`](#ep-profile-get) | [I] | bearer token → own profile (contact info, country, avatar; the membership tier comes from `GET /subscriptions/me`); show account/contact info | REST · GET | CP-PROFILE-S01 |
| 12 | Profile | [`PUT /customers/me`](#ep-profile-put) | [I] | changed fields (phone, country) → saved profile; edit own account info | REST · PUT | CP-PROFILE-S01 |
| 13 | Profile | [`POST /customers/me/avatar`](#ep-avatar) | [I] | image file → avatar URL; upload + auto-resize an avatar | REST · POST (multipart) | CP-PROFILE-M01 |
| 14 | Room search | [`GET /search`](#ep-search) | [P] CP→PP | city, term, room type, services, dates → matching providers + room summaries; find accommodation | REST · GET (U: Kafka) | CP-SEARCH-S01–M03 / PP-SEARCH-S01–U02 |
| 15 | Room search | [`GET /providers/{id}/rooms`](#ep-provider-rooms) | [P] CP→PP | provider id → room listings (price, qty, images, amenities, Premium discount); show a provider's rooms | REST · GET | CP-SEARCH-S03 / PP-SEARCH-S03 |
| 16 | Room search | [`GET /cities` → PP](#ep-pp-cities) | [P] CP→PP | — → PP's city list (id, name, country, time zone); the same city ids in search, events and PP branches | REST · GET (U: Kafka) | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |
| 17 | Premium | [`POST /subscriptions`](#ep-subscriptions) | [I] | Idempotency-Key → PENDING_PAYMENT purchase + Stripe checkout page; buy the $100/yr membership, activated when Stripe's webhook confirms the payment | REST · POST | CP-SUB-S01/S02 |
| 18 | Premium | [`GET /subscriptions/me`](#ep-subscriptions) | [I] | bearer token → current membership status/period + latest purchase status; show entitlement and the Premium payment result | REST · GET | CP-SUB-S02 |
| 19 | Events | [`POST /admin/events`](#ep-events) | [I] | event name, city id, location, start/end time → event id; admin creates a regional event | REST · POST | CP-EVENT-S01 |
| 20 | Events | [`PUT /admin/events/{id}`](#ep-events) | [I] | event id + version + changed fields / CANCELLED → saved event; admin manages or cancels an event | REST · PUT | CP-EVENT-S01, U03 |
| 21 | Events | [`GET /cities`](#ep-events) | [I] | — → CP's copy of PP's city list (id, name, country, time zone); pick an event's city / search city | REST · GET | CP-EVENT-S01, CP-SEARCH-S01 |
| 22 | Events | [`GET /events`](#ep-events) | [I] | bearer token (Premium) + city/date filters → page of events; browse Premium-only events | REST · GET | CP-EVENT-S01/M01 |
| 23 | Events | [`POST /events/{id}/favorite`](#ep-events) | [I] | event id → saved favorite + notification due time; Premium favorites an event | REST · POST | CP-EVENT-M01 |
| 24 | Events | [`DELETE /events/{id}/favorite`](#ep-events) | [I] | event id → 204; Premium removes a favorite | REST · DELETE | CP-EVENT-M01 |
| 25 | Events | [Event → provider suggestions](#ep-event-suggestions) | [P] CP→PP, PP→CP | event id + city → top-2 providers in that city; suggest stays for a favorited event | Kafka (REST fallback) | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02/M01/U01-02 |
| 26 | Premium | [Premium discount inside room details](#ep-discount) | [P] CP→PP | returned in `GET /providers/{id}/rooms` (no separate call): the room's Premium package (type, value); display only — the charged price comes from the quote | REST · GET (U: Kafka, with room details) | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 27 | Reviews | [`POST /reviews`](#ep-reviews) | [I] | provider, booking ref, overall + subcategory stars/feedback → review id; write a review | REST · POST | CP-RATING-S01–S03, M01/M02 |
| 28 | Reviews | [`GET /reviews/me`](#ep-reviews) | [I] | bearer token → own reviews; list/view own reviews | REST · GET | CP-RATING-S02 |
| 29 | Reviews | [`PUT /reviews/{id}`](#ep-reviews) | [I] | review id + version + changed fields → updated review (409 on a stale version); edit own review | REST · PUT | CP-RATING-S02 |
| 30 | Reviews | [`DELETE /reviews/{id}`](#ep-reviews) | [I] | review id → 204; move to the archive, keep references | REST · DELETE | CP-RATING-S04 |
| 31 | Reviews | [`GET /providers/{id}/rating-stats`](#ep-rating-stats) | [P] PP→CP · [I] | provider id → CP-calculated Overall + subcategory stats + feedback %; PP displays stats, and CP's own provider page shows them ([same endpoint, customer JWE](#ep-provider-rating)) | REST · GET (U: Kafka) | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 32 | Reviews | [Review eligibility → PP](#ep-review-eligibility) | [P] CP→PP | booking ref + customer id → provider, eligible flag, first stay day, time zone, reason; allow reviews only from the first day of a confirmed stay | REST · GET (U: Kafka) | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| 33 | Booking | [`POST /quotes` → PP](#ep-booking-quote) | [P] CP→PP | room, dates, qty, tourist counts, membership → quote id + subtotal/discount/total + policy + property time zone + expiry; fix the price to charge before payment | REST · POST (U: Kafka) | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S01/S02, PP-BOOK-S01 |
| 34 | Payment | [`POST /payments`](#ep-payments) | [I] CP→gateway | CP order id → PENDING + Stripe checkout page; pay first — Stripe's webhook confirms the payment, then the payment ref is passed to PP in the booking order | REST · POST | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 35 | Booking | [`POST /bookings` → PP](#ep-booking-create) | [P] CP→PP | CP order id, customer, membership, room, qty, tourist counts, dates **+ payment ref** → booking ref + PENDING_APPROVAL; reserve rooms only after a successful payment | REST · POST (U: Kafka) | CP-BOOK-S01/S02, CP-MONEY-M01 / PP-BOOK-S01/S02, PP-MONEY-M01 |
| 36 | Booking | [`POST /bookings/{ref}/cancel`](#ep-booking-cancel) | [P] CP→PP | booking ref → cancelled booking + original payment ref + **return-payout** status (separate provider→customer payout, not a refund) | REST · POST (U: Kafka) | CP-MONEY-M02/M03 / PP-MONEY-M02/M03 |
| 37 | Booking | [`POST /booking-outcomes`](#ep-booking-outcome) | [P] PP→CP | outcome id + version, booking status, payment ref, return payout → ack; PP reports confirmation / cancellation / payout status, CP notifies the customer in real time | REST · POST (U: Kafka) | CP-MONEY-S01/M02/M03 / PP-MONEY-S01/M02/M03 |
| 38 | Booking | [`GET /bookings/me`](#ep-bookings-me) | [I] | bearer token → bookings grouped Pending/Not-reviewed/Past; show booking history | REST · GET | CP-BOOK-S02 |
| 39 | Booking | [`POST /orders`](#ep-orders) | [I] | room, dates, qty, tourist counts → order id + DRAFT + quoted price (subtotal/discount/total) + expiry; CP gets the quote from PP (7a) and keeps it in its own order | REST · POST | CP-BOOK-S01/S02, CP-MONEY-M01 |
| 40 | Booking | [`POST /orders/{id}/cancel`](#ep-order-cancel) | [I] | order id (+ reason) → 202 REQUESTED; CP checks the cancellation window, then cancels at PP (7d); the result arrives via 7d / 7e | REST · POST | CP-MONEY-M02/M03 |
| 41 | Booking | [`GET /orders/{id}`](#ep-order-get) | [I] | order id → one order: booking fields + payment status, exact failure cause, expiry; payment result page and booking details | REST · GET | CP-BOOK-S02, CP-MONEY-M01 |
| 42 | Payment | [`POST /webhooks/stripe`](#ep-stripe-webhook) | [I] Stripe→CP | signed Stripe checkout / payment event → 200; the only source of a payment's final result (booking and Premium) | REST · POST (webhook) | CP-MONEY-M01, CP-SUB-S01 |
| 43 | Notifications | [`GET /notifications`](#ep-notifications) | [I] | bearer token (+ unread filter, cursor) → page of notifications; the customer's inbox of event suggestions, booking outcomes and membership notices | REST · GET | CP-EVENT-M03, CP-MONEY-M02, CP-SUB-S02 |
| 44 | Notifications | [`POST /notifications/{id}/read`](#ep-notifications) | [I] | notification id → 204; mark a notification as read | REST · POST | CP-EVENT-M03 |
| 45 | Notifications | [`WS /ws/notifications`](#ep-notifications) | [I] | access token → each new notification pushed as it is created; real-time in-app notification | WebSocket · push | CP-EVENT-M03, U02/U03, CP-MONEY-M02 |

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
Kafka** (INT-U01/U02/U03); the Premium discount comes inside the room details (§4, decision B5). Also **in scope:**
**SSO (Google)** (REG/LOGIN-U01/U02), the **event 2-month timing** (CP-EVENT-U03), and **shard-scoped
rating reads** (CP-RATING-U02 — reviews sharded by `providerId` per BE-M07).
**Out of scope** (deliberately not implemented): escrow (CP-MONEY-U04), account sharding (CP-REG-U03,
CP-LOGIN-U03/U04, CP-PROFILE-U01/U02), login circuit breaker (CP-LOGIN-U06), and the cross-ecosystem
PMS (BE-U09). Frontend is built at **Medium** (no headless/FE-U).

**Transport rules**

- **Mock (Simplex)** — until PP's system is reachable, CP develops and tests against a standalone mock of the PP
  endpoints below (CommonRequirements §7.1; INT-S01/S02). The mock is replaced by the real PP, not kept.
- **REST** — Medium integration (CommonRequirements §7.2; INT-M01/M02/M03). Actual partner APIs, authenticated.
- **Kafka** — Ultimo integration (CommonRequirements §7.3; INT-U01/U02/U03). Every request has a
  send channel + a receive channel; responses correlate to their request; failed requests are resent.
- **Socket** — only CP frontend ↔ CP backend live push (`WS /ws/notifications`). Event suggestions from PP use
  Kafka instead of PP's Medium socket (PP-EVENT-M01) — decision B4.

**Kafka topics and envelope** _(Group 10's convention, adopted — decision A9)_

One request/response topic pair **per portal**. The `operation` field, not the topic, says what is asked.
`{squad}` is replaced with the squad code.

| Topic | Sent by | Carries |
|---|---|---|
| `rs.{squad}.v1.pp.requests` | CP → PP | requests to PP operations: `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `rs.{squad}.v1.pp.responses` | PP → CP | PP's replies, matched by `correlationId` |
| `rs.{squad}.v1.cp.requests` | PP → CP | requests to CP operations: `rating.stats.get`, `booking.outcome.record` |
| `rs.{squad}.v1.cp.responses` | CP → PP | CP's replies |
| `rs.{squad}.v1.cp.events` | PP → CP | `event.notification` publications; the topic is **created by CP** (PP-EVENT-U01) |

**Who creates the topics:** each portal creates the pair for the operations it serves — PP creates `rs.{squad}.v1.pp.*`, CP creates `rs.{squad}.v1.cp.*` and the event topic.

```jsonc
// Request envelope (sender → the target portal's requests topic)
{
  "schemaVersion": "1.0",
  "messageId": "string",       // unique per message; a repeated messageId is ignored
  "correlationId": "string",   // chosen by the requester; the response echoes it (INT-U02)
  "operation": "string",       // e.g. "catalogue.search" — an operation name, not a topic
  "source": "sea:cp|sea:pp",  // Group 10's system names
  "target": "sea:cp|sea:pp",
  "sentAt": "date-time",       // our addition to Group 10's envelope (resends, debugging)
  "data": {}                   // operation-specific body (see each section)
}
// Response envelope (receiver → its own portal's responses topic)
{
  "schemaVersion": "1.0",
  "messageId": "string",
  "correlationId": "string",   // same as the request (INT-U02)
  "operation": "string",       // same as the request
  "source": "sea:cp|sea:pp",
  "target": "sea:cp|sea:pp",
  "ok": "boolean",
  "data": {},                  // null when ok = false
  "error": {}                  // Error type (below) when ok = false, else null; the requester may resend (INT-U03)
}
```

**Conventions** _(agreed with Group 10 — see `PP-agreement-notes.md`)_

- JSON field names in **`camelCase`** (squad convention, as Group 10 — decision A9). Enum values and error codes
  stay `UPPER_SNAKE`; CP's database columns stay `snake_case`.
- IDs are plain strings minted by their owner, with no `sea:…` prefix: PP mints `providerId`, `roomId`, `quoteId`,
  `bookingRef`; CP mints `customerId`, `cpOrderId`, `reviewId`. An ID never changes once issued (decision B8).
- Timestamps in ISO-8601, UTC (e.g. `2027-04-12T00:00:00Z`).
- Money as integer **minor units** + ISO-4217 currency code. Our two countries are **Australia and
  Vietnam**: rooms are priced and charged in the **property's local currency** — `AUD` (2 decimals, so
  `18900` = A$189.00) or `VND` (zero-decimal, so `1800000` = 1,800,000 ₫). **Premium** is fixed by the SRS at
  **USD 100/year** = `{ "amount": 10000, "currency": "USD" }`. No conversion rates are stored; any
  card-side conversion is handled by the payment gateway.
- **Rounding (decision A3):** PP rounds computed prices (discounts, totals) half-up — `AUD`/`USD` to the cent,
  `VND` to the nearest **1,000 ₫** (still sent in whole đồng, e.g. `3240000`).
- Auth: application JWT/JWE in `Authorization: Bearer <token>` for internal calls; partner-to-partner
  calls carry the shared squad secret in `X-Service-Auth` (decision A10, see Cross-cutting).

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
  "nextCursor": "string|null",// pass back to fetch the next page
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
passport, password + repeat → new `customerId` and `PENDING_ACTIVATION` status (or `409 DUPLICATE_EMAIL`).
**Purpose:** Create a local account so the customer can activate it by email and then log in.
**SRS:** CP-REG-S01, S02; validation M01–M04.

**Schema**

```jsonc
// Request
{
  "email": "string",                 // required · login email (CP-REG-M02 pattern)
  "phone": {
    "callingCode": "string",        // required · e.g. "+84"
    "number": "string"               // required · digits only, < 13 after code (CP-REG-M03)
  },
  "countryOfResidence": "string",  // required · a code from GET /countries (CP-REG-S04)
  "birthday": "date",                // required · ISO-8601; no age constraint (CP-REG-M04)
  "passportNumber": "string|null",  // optional
  "password": "string",              // required · >=8, 1 number + 1 special + 1 upper (CP-REG-M01)
  "repeatPassword": "string"        // required · must equal password
}
// Response 201 → { customerId, status } · Response 409 → Error "DUPLICATE_EMAIL" (CP-REG-S02)
```

**Example**

```json
// Request
{
  "email": "liv.parker@example.com",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "birthday": "2001-04-06",
  "passportNumber": null,
  "password": "Str0ng!pass",
  "repeatPassword": "Str0ng!pass"
}
```

```json
// Response 201
{ "customerId": "cus_01HQ8Z3M7K", "status": "PENDING_ACTIVATION" }
```

### <a id="ep-activate"></a>`GET /auth/activate?token=…`  · S
Activate via the emailed link; login is denied until activated (CP-REG-S03).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** activation `token` (query) → `customerId` + `ACTIVE` status.
**Purpose:** Confirm ownership of the email and unlock password login.
**SRS:** CP-REG-S03.

**Schema**

```jsonc
// Response 200
{ "customerId": "string", "status": "ACTIVE" }
```

**Example**

```json
{ "customerId": "cus_01HQ8Z3M7K", "status": "ACTIVE" }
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

### <a id="ep-sso-google"></a>`GET /auth/sso/google` and `GET /auth/sso/google/callback`  · U
Google sign-in uses Google's **authorization-code flow**: the browser goes to Google's sign-in page and comes back
to the CP backend, which talks to Google directly. The browser never holds Google's tokens. One flow serves both a
first Google registration (CP-REG-U01/U02) and a later Google login (CP-LOGIN-U01).

**Protocol · direction:** REST · GET (browser redirects) · `[Internal]` CP frontend → CP backend → Google (OpenID Connect)
**Data exchanged:** no body. `GET /auth/sso/google` → `302` to Google's sign-in page. Google → `GET
/auth/sso/google/callback?code=…&state=…` → CP swaps the code for Google's tokens, verifies the ID token, and sends
`302` to the frontend's sign-in result page with a one-time `ticket` and `next = LOGIN | REGISTER`.
**Purpose:** Prove the customer's Google identity on the server, then give the frontend a short-lived ticket it
exchanges for a CP session (`POST /auth/sso/session`) or a new account (`POST /auth/sso/register`).
**SRS:** CP-REG-U01, U02; CP-LOGIN-U01.

**Steps**

1. The frontend sends the browser to `GET /auth/sso/google`. CP creates a random `state` and a PKCE verifier, keeps
   them for 10 minutes, and redirects to Google with `scope=openid email profile`.
2. Google sends the browser to `GET /auth/sso/google/callback`. CP checks `state`, swaps `code` (with the PKCE
   verifier and the client secret, which stays on the backend) for Google's tokens, and verifies the ID token
   (signature, `iss`, `aud`, `exp`).
3. CP looks up `sso_identity` by Google's `sub`: found → `next=LOGIN`; not found → `next=REGISTER`.
4. CP keeps a one-time `ticket` in Auth Redis (Google `sub`, email, name; valid **10 minutes**, deleted on first
   use) and redirects the browser to the frontend.

**Schema**

```jsonc
// GET /auth/sso/google — no parameters
// Response 302 → Location: https://accounts.google.com/o/oauth2/v2/auth?client_id=…&redirect_uri=…/auth/sso/google/callback
//                &response_type=code&scope=openid%20email%20profile&state=…&code_challenge=…&code_challenge_method=S256

// GET /auth/sso/google/callback — query parameters from Google
{ "code": "string", "state": "string" }     // or { "error": "string", "state": "string" } when the customer cancels at Google
// Response 302 → Location: {frontend}/auth/sso/result?ticket=…&next=LOGIN|REGISTER   (the frontend's sign-in result page)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_FAILED                (cancelled at Google, bad state, or the ID token failed the check)
```

**Example**

```http
GET /auth/sso/google/callback?code=4/0AeanS0b...&state=st_7f3a9c
→ 302 Location: https://app.roomscanner.example/auth/sso/result?ticket=sso_01HQ9AB222&next=REGISTER
```

**Setup:** the callback address is registered in the Google Cloud console as an authorized redirect URI; the client
secret stays on the backend.

### <a id="ep-sso-register"></a>`POST /auth/sso/register`  · U
Register via **Google** SSO, prompt missing fields, **no local-password access**, no local email
validation (CP-REG-U01/U02). The frontend calls it when the sign-in result page gets `next=REGISTER`.
_(Account sharding, CP-REG-U03, is out of scope — see Level strategy.)_

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** the one-time `ticket` from the Google sign-in + the prompted fields → `customerId`, `ACTIVE`,
`authMethod: "SSO"` + a CP session (access token, refresh token + role), so the customer is signed in straight away.
**Purpose:** Create a persistent SSO account via Google without a local password.
**SRS:** CP-REG-U01, U02.

**Schema**

```jsonc
// Request
{
  "ticket": "string",                      // one-time ticket from GET /auth/sso/google/callback (next=REGISTER)
  "countryOfResidence": "string",         // prompted if missing from the provider profile
  "birthday": "date"                        // prompted if missing
}
// Response 201 → { customerId, status, authMethod: "SSO", accessToken, tokenType, expiresIn, refreshToken, role }
//   the session fields are the same as in POST /auth/login
// Response 401 → Error "SSO_TICKET_INVALID" (unknown, already used or older than 10 minutes — sign in with Google again)
// Response 409 → Error "SSO_ALREADY_REGISTERED" (this Google account already has a CP account — use POST /auth/sso/session)
```

**Example**

```json
// Request
{ "ticket": "sso_01HQ9AB222", "countryOfResidence": "VN", "birthday": "2001-04-06" }
```

```json
// Response 201
{
  "customerId": "cus_01HQ9AA111", "status": "ACTIVE", "authMethod": "SSO",
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "refreshToken": "rt_01HQ9AD444...", "role": "CUSTOMER"
}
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
**Data exchanged:** `identifier` (email or phone) + optional `callingCode` + `password` → `accessToken`
(JWS at Simplex, **JWE** at Medium) + `refreshToken` (U02) + `role` (or `423` when locked).
**Purpose:** Prove identity and issue the session token used on every authenticated call.
**SRS:** CP-LOGIN-S01, S02; JWE M01; lockout M02.

**Schema**

```jsonc
// Request
{
  "identifier": "string",            // required · registered email OR phone number
  "callingCode": "string|null",     // required when identifier is a phone (CP-LOGIN-S01)
  "password": "string"               // required
}
// Response 200 → { accessToken, tokenType, expiresIn, refreshToken, role } · S: JWS, M: JWE (CP-LOGIN-S02/M01)
//   accessToken: short-lived, valid expiresIn seconds (900)
//   refreshToken: valid 7 days, one per login session, rotated by POST /auth/refresh (CP-LOGIN-U02)
// Response 423 → account locked: 5 fails / 60s, email+phone combined (CP-LOGIN-M02)
```

**Example**

```json
// Request (email)
{ "identifier": "liv.parker@example.com", "callingCode": null, "password": "Str0ng!pass" }
```

```json
// Request (phone) — same account, either identifier works
{ "identifier": "912345678", "callingCode": "+84", "password": "Str0ng!pass" }
```

```json
// Response 200
{
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "refreshToken": "rt_01HQb77Z...", "role": "CUSTOMER"
}
```

### <a id="ep-sso-session"></a>`POST /auth/sso/session`  · U
Log in with an existing Google-linked account (CP-LOGIN-U01). The frontend calls it when the sign-in result page
gets `next=LOGIN` (see [`GET /auth/sso/google`](#ep-sso-google)).

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** the one-time `ticket` from the Google sign-in → the same session as `POST /auth/login`
(application JWE, refresh token + role).
**Purpose:** Turn a verified Google identity into a CP session without the browser ever holding Google's tokens.
**SRS:** CP-LOGIN-U01 (SSO app-JWE), U02.

**Schema**

```jsonc
// Request
{ "ticket": "string" }                  // one-time ticket from GET /auth/sso/google/callback (next=LOGIN)
// Response 200 → { accessToken, tokenType, expiresIn, refreshToken, role } — same as POST /auth/login
// Response 401 → Error "SSO_TICKET_INVALID" (unknown, already used or older than 10 minutes — sign in with Google again)
// Response 404 → Error "SSO_NOT_REGISTERED" (no CP account for this Google account — use POST /auth/sso/register)
```

**Example**

```json
// Request
{ "ticket": "sso_01HQ9AC333" }
```

```json
// Response 200
{
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "refreshToken": "rt_01HQ9AE555...", "role": "CUSTOMER"
}
```

### <a id="ep-logout"></a>`POST /auth/logout`  · M

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** bearer token (header) → `204` no content.
**Purpose:** Revoke/invalidate the JWE so the token can't be reused (checked in a dedicated Redis), and end the
login session so its refresh token stops working too.
**SRS:** CP-LOGIN-M03, M04.

Revoke/invalidate the JWE; revoked/expired tokens are rejected (M03), checked via a dedicated Redis
instance (M04). The access token carries its login session id, so the session's refresh tokens are revoked as
well and the session can't be refreshed after logout. Send the token in the `Authorization` header.
**Response 204** (no body).

### <a id="ep-refresh"></a>`POST /auth/refresh`  · U

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** `refreshToken` → new short-lived `accessToken` (JWE) + `expiresIn` + a new `refreshToken`
(rotation).
**Purpose:** Keep a session alive without re-entering credentials; SSO sessions use the same flow.
**SRS:** CP-LOGIN-U01 (SSO app-JWE), U02 (access/refresh).

Short-lived access + longer-lived refresh tokens; access tokens carrying identity use JWE
(CP-LOGIN-U02). SSO (Google) login returns an application JWE with provider-derived identity + user id +
role (U01). Every refresh **rotates** the refresh token: the old one stops working, and reusing an old one
ends the whole login session, so the customer must log in again.
_(Shard routing U03/U04 and the login circuit breaker U06 are out of scope — see Level
strategy.)_

**Schema**

```jsonc
// Request
{ "refreshToken": "string" }
// Response 200 → { accessToken, tokenType, expiresIn, refreshToken }   // the new refresh token replaces the old one
// Response 401 → Error "REFRESH_TOKEN_INVALID" (unknown, expired, revoked or already used; an already-used
//                token also ends its login session — log in again)
```

**Example**

```json
// Request
{ "refreshToken": "rt_01HQb77Z..." }
```

```json
// Response 200
{ "accessToken": "eyJhbGciOiJkaXIi...", "tokenType": "Bearer", "expiresIn": 900, "refreshToken": "rt_01HQc88Y..." }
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
**Data exchanged:** bearer token → full own profile incl. `avatarUrl`. The membership tier is not part of the
profile: the frontend reads it from `GET /subscriptions/me` (5a), so the Account module never needs to ask Premium.
**Purpose:** Show the signed-in customer their own account and contact details.
**SRS:** CP-PROFILE-S01.

**Schema**

```jsonc
// Response 200
{
  "customerId": "string",
  "email": "string",
  "phone": { "callingCode": "string", "number": "string" },
  "countryOfResidence": "string",
  "avatarUrl": "string|null"
}
```

**Example**

```json
{
  "customerId": "cus_01HQ8Z3M7K",
  "email": "liv.parker@example.com",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "avatarUrl": "https://cdn.roomscanner.example/avatars/cus_01HQ8Z3M7K.webp"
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
  "phone": { "callingCode": "string", "number": "string" }, // optional
  "countryOfResidence": "string"                           // optional
}
// Response 200 → the saved profile (same shape as GET /customers/me)
```

**Example**

```json
// Request
{ "countryOfResidence": "TW" }
```

### <a id="ep-avatar"></a>`POST /customers/me/avatar`  · M
Upload avatar as `multipart/form-data` (field `file`); backend auto-resizes/compresses to the team
display size (CP-PROFILE-M01).

**Protocol · direction:** REST · POST (multipart) · `[Internal]`
**Data exchanged:** image file → stored `avatarUrl` (resized + compressed).
**Purpose:** Let customers set a profile picture shown across the portal.
**SRS:** CP-PROFILE-M01.

**Schema**

```jsonc
// Response 200
{ "avatarUrl": "string" }
```

**Example**

```json
{ "avatarUrl": "https://cdn.roomscanner.example/avatars/cus_01HQ8Z3M7K.webp" }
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

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka operation `catalogue.search`)
**Data exchanged:** city id, search term, room type, service filters, dates, paging cursor → matching
providers with room summaries (price, quantity, rating). PP performs FTS/shard retrieval.
**Purpose:** Find accommodation providers at the destination and lazy-load more results.
**SRS:** CP-SEARCH-S01–S03, M01–M03 / PP-SEARCH-S01–S03, M01/M02, U02.

**Schema**

```jsonc
// CP → PP request (query params)
{
  "cityId": "string",                               // required · agreed city id, e.g. "VN-HCM", "AU-SYD"
  "term": "string",                                  // case-insensitive substring (CP-SEARCH-S01)
  "roomType": "BUNK|SINGLE_TWIN|DOUBLE|null",       // optional
  "services": ["string"],                            // 0+ of PP's four amenities: FREE_WIFI | KITCHEN | WASHING_MACHINE | PETS_ALLOWED (CP-SEARCH-S02 needs >= 4; PP-ROOM-S06)
  "checkIn": "date",
  "checkOut": "date",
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
      "providerId": "string",
      "name": "string",
      "logoUrl": "string",
      "type": "string",                              // Resort | Hotel | Motel/Hostel | Homestay
      "overallRating": "number",
      "amenities": ["string"],                       // services the provider offers (PP-SEARCH-S02)
      "roomTypes": ["string"],                       // room types it offers, e.g. ["SINGLE_TWIN","DOUBLE"] (PP-SEARCH-S02)
      "roomSummaries": [
        { "roomId": "string", "roomType": "string",
          "quantityAvailable": "integer", "pricePerNight": {} /* Money */ }
      ]
    }
  ],
  "nextCursor": "string|null"
}
```

**Example**

```json
// CP → PP request  (GET /search?cityId=VN-HCM&term=he&roomType=SINGLE_TWIN&services=FREE_WIFI,KITCHEN)
{
  "cityId": "VN-HCM", "term": "he", "roomType": "SINGLE_TWIN",
  "services": ["FREE_WIFI", "KITCHEN"],
  "checkIn": "2027-04-10", "checkOut": "2027-04-14", "guests": 2, "cursor": null
}
```

```json
// PP → CP response 200
{
  "providers": [
    {
      "providerId": "prov_sheraton", "name": "Sheraton Hotel",
      "logoUrl": "https://cdn.roomscanner.example/logos/sheraton.png",
      "type": "Hotel", "overallRating": 4.5,
      "amenities": ["FREE_WIFI", "KITCHEN"], "roomTypes": ["SINGLE_TWIN", "DOUBLE"],
      "roomSummaries": [
        { "roomId": "room_twin_01", "roomType": "SINGLE_TWIN",
          "quantityAvailable": 3, "pricePerNight": { "amount": 1800000, "currency": "VND" } }
      ]
    }
  ],
  "nextCursor": "eyJvZmZzZXQiOjIwfQ"
}
```

### <a id="ep-provider-rooms"></a>`GET /providers/{providerId}/rooms` → PP  · S
Room listings for a selected provider; open a room's details (CP-SEARCH-S03).

**Protocol · direction:** REST · GET · `[Partner]` CP→PP
**Data exchanged:** `providerId` → that provider's room listings (branch, name, quantity, price, images, amenities, Premium discount package).
**Purpose:** Show the available rooms when a customer opens a provider, then drill into room details.
**SRS:** CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-U02 (Kafka).

**Schema**

```jsonc
// PP → CP response 200
{
  "rooms": [
    { "roomId": "string", "branchId": "string", "name": "string", "quantityAvailable": "integer",
      "pricePerNight": {} /* Money */, "images": ["string"],
      "amenities": ["string"],    // FREE_WIFI | KITCHEN | WASHING_MACHINE | PETS_ALLOWED (PP-ROOM-S06; same codes as the search filter)
      "premiumDiscount": {        // the room's Premium package (5d) — display only; null when none is set
        "packageId": "string", "name": "string",
        "type": "PERCENT|FIXED",  // PERCENT = percent off; FIXED = Money off
        "value": "number",        // percent (e.g. 10) when PERCENT; minor units when FIXED
        "currency": "string|null",// set when FIXED
        "effectiveUntil": "date|null" } }
  ]
}
```

**Example**

```json
{
  "rooms": [
    {
      "roomId": "room_twin_01", "branchId": "br_sheraton_hcm", "name": "Deluxe Twin", "quantityAvailable": 3,
      "pricePerNight": { "amount": 1800000, "currency": "VND" },
      "images": ["https://cdn.roomscanner.example/rooms/room_twin_01_1.jpg"],
      "amenities": ["FREE_WIFI", "KITCHEN"],
      "premiumDiscount": { "packageId": "disc_spring10", "name": "Spring Premium 10%", "type": "PERCENT",
                           "value": 10, "currency": null, "effectiveUntil": "2027-06-30" }
    }
  ]
}
```

### <a id="ep-pp-cities"></a>`GET /cities` → PP  · S
PP owns the city list, because providers add branches in new cities (PP-ROOM-S01). CP fetches the list from PP and
keeps a copy (decision B1); CP's own `GET /cities` (internal, §5b) serves that copy to the CP frontend.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka operation `catalogue.cities.list`)
**Data exchanged:** — → every city PP has branches in (id, name, country, time zone).
**Purpose:** Use the same `cityId`s in search, events and PP branches.
**SRS:** CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01.

**Schema**

```jsonc
// PP → CP response 200
{ "cities": [ { "cityId": "string",        // "{country}-{code}", e.g. "VN-VTR"
                "name": "string", "countryCode": "AU|VN",
                "timeZone": "string" } ] } // IANA zone
```

**Example**

```json
{
  "cities": [
    { "cityId": "VN-HCM", "name": "Ho Chi Minh City", "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "VN-VTR", "name": "Viet Tri City",    "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "AU-SYD", "name": "Sydney",           "countryCode": "AU", "timeZone": "Australia/Sydney" },
    { "cityId": "AU-MEL", "name": "Melbourne",        "countryCode": "AU", "timeZone": "Australia/Melbourne" }
  ]
}
```

### Ultimo — planned  · U · Kafka
Operation `catalogue.search` on `rs.{squad}.v1.pp.requests`, reply on `rs.{squad}.v1.pp.responses`, correlated by
`correlationId` (PP-SEARCH-U02, INT-U02). Resend on failure (INT-U03). Room listings use `catalogue.provider.get`
and the city list `catalogue.cities.list` the same way.

**Example — Kafka messages (data uses the schemas above)**

```json
// → rs.{squad}.v1.pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_7f01", "correlationId": "req_search_1c90",
  "operation": "catalogue.search", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-01T09:00:00Z",
  "data": { "cityId": "VN-HCM", "term": "he", "services": ["FREE_WIFI"] }
}
```

```json
// → rs.{squad}.v1.pp.responses
{
  "schemaVersion": "1.0", "messageId": "msg_7f02", "correlationId": "req_search_1c90",
  "operation": "catalogue.search", "source": "sea:pp", "target": "sea:cp",
  "ok": true, "data": { "providers": [], "nextCursor": null }, "error": null
}
```

**Agreed with Group 10 (B2, B7):**
- The path, query params and result fields above; cursor paging with `nextCursor` (CP-SEARCH-M02).
- The service filter uses PP's four amenity codes (`FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`).
- PP leaves private provider/account data out of the results (PP-SEARCH-S02).

- **Date range (R10):** a room matches if at least one is free for every night from `checkIn` to `checkOut`.

---

## §5. Premium membership & regional events
SRS: CP-SUB-S01–S02, CP-EVENT-S01, M01–M03, U01–U03. Mixed internal + partner.

### <a id="ep-subscriptions"></a>5a. Premium subscription  `[Internal]`  · S
`POST /subscriptions` — buy the $100/yr Premium via a third-party payment sandbox; activate only on
success; persist period and expire at annual end (CP-SUB-S01/S02). The customer pays on **Stripe's hosted checkout
page**, as for a booking (7b). Premium is activated only when Stripe's signed webhook (7i) confirms the payment.

**Protocol · direction:** REST · POST · `[Internal]` (+ `GET /subscriptions/me`)
**Data exchanged:** no body (Idempotency-Key header) → `PENDING_PAYMENT` purchase + Stripe `checkoutUrl`. After the
webhook: `PREMIUM` tier + `activeFrom`/`activeTo`, read with `GET /subscriptions/me`.
**Purpose:** Sell and activate the annual Premium membership and expose its status.
**SRS:** CP-SUB-S01, S02.

**Schema**

```jsonc
// POST /subscriptions
// Header: Idempotency-Key: <uuid> — required; one key per purchase attempt, forwarded to Stripe. A retry with the
//         same key returns the same purchase and checkout page and never charges twice.
// Request — no body (the price is fixed: USD 100/year)
// Response 201
{
  "subscriptionId": "string",
  "purchaseStatus": "PENDING_PAYMENT",
  "checkoutUrl": "string",          // Stripe's hosted checkout page — send the browser here
  "checkoutExpiresAt": "date-time"  // 30 minutes (Stripe's shortest page lifetime); unpaid by then → FAILED
}
// Response 409 → Error "PAYMENT_IN_PROGRESS" (another purchase is still waiting for payment — resend its key)
// Stripe sends the browser back to {frontend}/premium/result, or to {frontend}/premium/result?cancelled=true when the
// customer leaves Stripe's page. That page reads GET /subscriptions/me while lastPurchase.purchaseStatus is
// PENDING_PAYMENT, with the same timing and buttons as the booking result page (7b); the browser coming back is
// never taken as proof of payment.

// GET /subscriptions/me — Response 200
{
  "membershipTier": "STANDARD|PREMIUM",
  "activeFrom": "date|null",
  "activeTo": "date|null",
  "pricePaid": {},                  // Money — always { 10000, "USD" } (USD 100/year, CP-SUB-S01); null when not Premium
  "paymentRef": "string|null",
  "lastPurchase": {                 // the latest POST /subscriptions; null if there is none
    "subscriptionId": "string",
    "purchaseStatus": "PENDING_PAYMENT|PAID|FAILED",   // PENDING_PAYMENT until Stripe's webhook (7i) settles it
    "failureReason": "string|null"  // exact gateway cause when FAILED
  }
}
```

**Example**

```json
// POST /subscriptions · Idempotency-Key: 6f1c2a9e-1b7d-4c3e-9a51-2f0d8c7b4e10 — Response 201
{
  "subscriptionId": "sub_01HQsub01", "purchaseStatus": "PENDING_PAYMENT",
  "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_b5C6d7E8...", "checkoutExpiresAt": "2026-11-21T09:30:00Z"
}
```

```json
// GET /subscriptions/me — Response 200, after Stripe's webhook confirmed the payment
{
  "membershipTier": "PREMIUM", "activeFrom": "2026-11-21", "activeTo": "2027-11-21",
  "pricePaid": { "amount": 10000, "currency": "USD" }, "paymentRef": "pay_01HQsub01",
  "lastPurchase": { "subscriptionId": "sub_01HQsub01", "purchaseStatus": "PAID", "failureReason": null }
}
```

### <a id="ep-events"></a>5b. Event admin & favorites  `[Internal]`  · S→M
- `POST /admin/events` (admin only) — create a regional event with its information and location (CP-EVENT-S01).
- `PUT /admin/events/{eventId}` (admin only) — **manage** an event: edit its fields or cancel it
  (`status: "CANCELLED"`). Send the `version` you last read; a stale one gets `409 VERSION_CONFLICT`. Events are
  cancelled, never hard-deleted, so favorites and sent notifications keep their reference. A changed `startsAt`
  re-schedules the favorites' 2-month notification (CP-EVENT-U03).
- `GET /events` — list published events. **Active Premium only** (`403 PREMIUM_REQUIRED` otherwise).
- `GET /cities` — CP's copy of **PP's city list** (id, name, country, time zone; synced from PP's `GET /cities`,
  decision B1), used to pick an event's city
  and by the search UI; the same `cityId`s are used with PP.
- `POST /events/{eventId}/favorite` — active-Premium only; favorites are **events**, not cities
  (CP-EVENT-M01). Favoriting an event twice returns the existing favorite.
- `DELETE /events/{eventId}/favorite` — remove the favorite. Notifications already sent stay in the
  customer's history. **204**.

**Protocol · direction:** REST · POST/PUT/GET/DELETE · `[Internal]`
**Data exchanged:** (create/manage) event name, city id, location, start + end time, status, version → the saved
event; (list) city/date filters → Premium event list; (favorite) `eventId` → saved favorite + when its
notification is due; (unfavorite) `eventId` → 204.
**Purpose:** Admins publish and manage regional events; Premium customers browse, favorite and unfavorite individual events.
**SRS:** CP-EVENT-S01, M01, U03.

**Schema**

```jsonc
// POST /admin/events — Request
{
  "name": "string",
  "cityId": "string",               // from GET /cities; same id PP uses, e.g. "VN-VTR"
  "location": "string",              // venue / address within the city
  "startsAt": "date-time",          // ISO-8601 UTC
  "endsAt": "date-time",            // ISO-8601 UTC, after startsAt — tells CP when an event is ongoing (CP-EVENT-U03)
  "description": "string"
}
// Response 201 → Event (status "PUBLISHED", version 1)

// PUT /admin/events/{eventId} — Request · send only the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read (optimistic lock)
  "name": "string",
  "cityId": "string",
  "location": "string",
  "startsAt": "date-time",
  "endsAt": "date-time",
  "description": "string",
  "status": "PUBLISHED|CANCELLED"    // CANCELLED = cancel the event
}
// Response 200 → Event (version + 1) · Response 409 → Error "VERSION_CONFLICT"

// Event — returned by the admin calls and listed by GET /events
{
  "eventId": "string",
  "version": "integer",              // increases on every edit
  "name": "string",
  "cityId": "string",
  "timeZone": "string",             // IANA zone of the city
  "location": "string",
  "startsAt": "date-time",
  "endsAt": "date-time",
  "description": "string",
  "status": "PUBLISHED|CANCELLED",
  "isFavorite": "boolean"           // GET /events only — has the caller favorited it
}

// GET /events?cityId=&from=&cursor= — Response 200 → Page of Event (published only)
// Response 403 → Error "PREMIUM_REQUIRED"

// POST /events/{eventId}/favorite — no body · Response 201 (200 when already favorited)
{
  "favoriteId": "string",
  "eventId": "string",
  "favoritedAt": "date-time",
  "notifyAt": "date-time"           // when the suggestion notification is due: now if the event is ongoing or
                                     // the 2-month mark has passed, else 00:00 city time on
                                     // (start date − 2 calendar months − 1 day) (CP-EVENT-U03)
}
// Response 403 → Error "PREMIUM_REQUIRED"

// DELETE /events/{eventId}/favorite — Response 204

// GET /cities — Response 200
{ "cities": [ { "cityId": "string", "name": "string", "countryCode": "AU|VN", "timeZone": "string" } ] }
```

**Example**

```json
// POST /admin/events — Request
{
  "name": "Hùng King's Temple Festival", "cityId": "VN-VTR",
  "location": "Hùng Temple, Phú Thọ",
  "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings."
}
```

```json
// Response 201
{
  "eventId": "evt_hung_king_2027", "version": 1, "name": "Hùng King's Temple Festival",
  "cityId": "VN-VTR", "timeZone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ",
  "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED"
}
```
_(`startsAt` 2027-04-11T17:00Z = 12 April 00:00 in Vietnam, matching the SRS example.)_

```json
// PUT /admin/events/evt_hung_king_2027 — Request (move the location; version 1 was last read)
{ "version": 1, "location": "Hùng Temple, Phú Thọ (main gate)" }
```

```json
// GET /events?cityId=VN-VTR — Response 200
{
  "items": [
    { "eventId": "evt_hung_king_2027", "version": 2, "name": "Hùng King's Temple Festival",
      "cityId": "VN-VTR", "timeZone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ (main gate)",
      "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
      "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED", "isFavorite": false }
  ],
  "nextCursor": null, "total": 1
}
```

```json
// POST /events/evt_hung_king_2027/favorite — Response 201 (favorited on 20 Jan; the event is more than
// 2 months away; it starts 12 Apr, so the notification is due at 00:00 Hồ Chí Minh time on 11 Feb)
{
  "favoriteId": "fav_01HQe5F0", "eventId": "evt_hung_king_2027",
  "favoritedAt": "2027-01-20T08:30:00Z", "notifyAt": "2027-02-10T17:00:00Z"
}
```

```json
// GET /cities — Response 200
{
  "cities": [
    { "cityId": "VN-HCM", "name": "Ho Chi Minh City", "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "VN-VTR", "name": "Viet Tri City",    "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "AU-SYD", "name": "Sydney",           "countryCode": "AU", "timeZone": "Australia/Sydney" },
    { "cityId": "AU-MEL", "name": "Melbourne",        "countryCode": "AU", "timeZone": "Australia/Melbourne" }
  ]
}
```

### <a id="ep-event-suggestions"></a>5c. Event → provider suggestions  `[Partner]`
When a Premium customer's favorite is due, CP asks PP for the two top-rated providers in the event's city; PP
publishes them back on CP's event topic.

**Protocol · direction:** Kafka (decision B4) · `[Partner]` CP→PP `event.favorited`, then PP→CP `event.notification`
on CP's topic `rs.{squad}.v1.cp.events`. REST (PP-EVENT-S02) stays as the fallback with the same data.
**Data exchanged:** favorited `eventId` + `cityId` + event info (name, location, start/end) → the same event info + the
top-2 providers in that city (name, logo, type, rating, price). CP adds the search-UI link.
**Purpose:** Suggest places to stay for a favorited event and notify eligible Premium customers at the right time.
**SRS:** CP-EVENT-M02, M03, U01–U03 / PP-EVENT-S02, M01, U01, U02.

**Who does what (decision B3).** **CP decides when:** it stores `notifyAt` on the favorite — immediately if the
event is ongoing or the 2-month mark has passed, otherwise at 00:00 city time on the day before the 2-month mark
(start date − 2 calendar months − 1 day: 12 April → 11 February, as in the SRS example) — re-checks active Premium at that
time, then sends `event.favorited`. **PP decides how it publishes:** on receiving it, PP picks the top 2 providers
and publishes `event.notification` straight away. PP runs no scheduler (CP-EVENT-U03, PP-EVENT-U02).

**Schema**

```jsonc
// CP → PP  event.favorited  (data) — the agreed event + city information (CP-EVENT-U01)
{ "eventId": "string", "cityId": "string", "customerId": "string",
  "event": { "name": "string", "location": "string", "startsAt": "date-time", "endsAt": "date-time" } }
// PP → CP  event.notification  (data) — event info, location and the top 2 providers in that city
// (CP-EVENT-M02, PP-EVENT-U01: "including event information, location, and two most highly rated")
{
  "eventId": "string", "cityId": "string",
  "event": { "name": "string", "location": "string", "startsAt": "date-time", "endsAt": "date-time" },  // echoed from event.favorited
  "providers": [
    { "providerId": "string", "name": "string", "logoUrl": "string",
      "type": "string", "overallRating": "number", "pricePerNight": {} /* Money */ }
  ]
}
```

**Example — Kafka messages**

```json
// → rs.{squad}.v1.pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_e101", "correlationId": "req_evt_55",
  "operation": "event.favorited", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-02-11T17:00:00Z",
  "data": { "eventId": "evt_hung_king_2027", "cityId": "VN-VTR", "customerId": "cus_01HQ8Z3M7K",
            "event": { "name": "Hùng King's Temple Festival", "location": "Hùng Temple, Phú Thọ",
                       "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z" } }
}
```

```json
// → rs.{squad}.v1.cp.events  (topic created by CP)
{
  "schemaVersion": "1.0", "messageId": "msg_e102", "correlationId": "req_evt_55",
  "operation": "event.notification", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-02-11T17:00:02Z",
  "data": {
    "eventId": "evt_hung_king_2027", "cityId": "VN-VTR",
    "event": { "name": "Hùng King's Temple Festival", "location": "Hùng Temple, Phú Thọ",
               "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z" },
    "providers": [
      { "providerId": "prov_muong", "name": "Muong Thanh Hotel",
        "logoUrl": "https://cdn.roomscanner.example/logos/muong.png", "type": "Hotel",
        "overallRating": 4.7, "pricePerNight": { "amount": 1200000, "currency": "VND" } },
      { "providerId": "prov_vtr_riverside", "name": "Viet Tri Riverside Hotel",
        "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png", "type": "Hotel",
        "overallRating": 4.6, "pricePerNight": { "amount": 950000, "currency": "VND" } }
    ]
  }
}
```

CP then shows an in-app notification with event info + the two providers + a link into CP's search UI
for the event city (CP-EVENT-M03), e.g. `/search?cityId=VN-VTR`. It is delivered only to eligible
active-Premium favorites (CP-EVENT-U02).

**Decided:**
- **Top 2 (R9):** the 2 providers in the event's city with the highest `overallRating`; a tie goes to the one with more reviews.
- **Search link:** CP's own frontend route `/search?cityId={cityId}` (CP decides; PP does not need it).

### <a id="ep-discount"></a>5d. Premium room discount — inside the room details  `[Partner — CP→PP]`
There is **no separate discount call** (decision B5). PP returns each room's Premium package as `premiumDiscount`
in the room listings (§4 `GET /providers/{providerId}/rooms`). It is **display only**: the price actually charged
comes from the **booking quote** (§7a), where PP applies the policy and fixes the total before payment.

**Rules:** one package per room and packages **do not stack** (PP-DISCOUNT-S01: "select which policy applies to
each room listing"); type `PERCENT` or `FIXED`; it benefits Premium customers only. PP owns the packages — CP never
invents per-booking discounts or calculates the price itself.
**SRS:** CP §3 "Premium room discounts", CP-MONEY-M01 (discount honored) / PP-DISCOUNT-S01, S02.

**Example:** see `premiumDiscount` in the §4 room-listing example.

**Decided (R11):** a quote that was already paid keeps its price; a changed or cancelled package only affects new
quotes and bookings (PP-DISCOUNT-S02 timing).

---

## §6. Customer reviews & rating statistics  `[Partner — PP→CP]`
SRS: CP-RATING-S01–S04, M01–M03, U01–U02. **CP owns reviews (Primary Resource)** and calculates the
statistics PP displays. Internal CRUD + a partner **stats** service PP calls.

### <a id="feedback-catalogue"></a>Feedback option catalogue  (shared vocabulary)
Each subcategory — **Service, Friendliness, Room** — has **two preset options per star group**: `LOW`
(1–2★), `MID` (3★), `HIGH` (4–5★), i.e. **18 codes** (CP-RATING-M02). For each subcategory a review selects
**0–2 codes**, only from the group matching that subcategory's stars. **Overall has no presets.** Codes never
change meaning; labels are proposed UI wording. Rating statistics (6b) report a count and percentage per code:
`percent = reviews selecting the code ÷ reviews with that subcategory × 100` — reviews selecting nothing still
count, and a subcategory's percentages can add up to more than 100 % (two picks allowed).

| Subcategory | Group | Code | Label |
|---|---|---|---|
| Service | LOW (1–2★) | `SERVICE_LOW_1` | Service was slow |
| Service | LOW (1–2★) | `SERVICE_LOW_2` | Services were unreliable |
| Service | MID (3★) | `SERVICE_MID_1` | Service was adequate |
| Service | MID (3★) | `SERVICE_MID_2` | Service could be more consistent |
| Service | HIGH (4–5★) | `SERVICE_HIGH_1` | The food is delicious |
| Service | HIGH (4–5★) | `SERVICE_HIGH_2` | The services are highly convenient and efficient |
| Friendliness | LOW (1–2★) | `FRIENDLINESS_LOW_1` | Staff were unwelcoming |
| Friendliness | LOW (1–2★) | `FRIENDLINESS_LOW_2` | Staff were unhelpful |
| Friendliness | MID (3★) | `FRIENDLINESS_MID_1` | Staff were polite |
| Friendliness | MID (3★) | `FRIENDLINESS_MID_2` | Help was available when requested |
| Friendliness | HIGH (4–5★) | `FRIENDLINESS_HIGH_1` | Staff were welcoming |
| Friendliness | HIGH (4–5★) | `FRIENDLINESS_HIGH_2` | Staff went out of their way to help |
| Room | LOW (1–2★) | `ROOM_LOW_1` | Room cleanliness needs improvement |
| Room | LOW (1–2★) | `ROOM_LOW_2` | Room facilities were poorly maintained |
| Room | MID (3★) | `ROOM_MID_1` | Room met basic needs |
| Room | MID (3★) | `ROOM_MID_2` | Room comfort was adequate |
| Room | HIGH (4–5★) | `ROOM_HIGH_1` | Room was clean and comfortable |
| Room | HIGH (4–5★) | `ROOM_HIGH_2` | Room facilities were well maintained |

### <a id="ep-reviews"></a>6a. Review CRUD  `[Internal]`  · S→M
Create from the **first day** of the booked stay; eligibility uses PP booking info (CP-RATING-S01).
Before creating a review, CP calls **Review eligibility** (`Team12_API_Contract_External.md` §6c) and rejects it with `403 REVIEW_NOT_ELIGIBLE` (+ PP's reason) when `eligible` is false; PP's answer is stored with the review as evidence.

**Protocol · direction:** REST · POST/GET/PUT/DELETE · `[Internal]`
**Data exchanged:** provider id, booking ref, overall (1–5) + optional comment + subcategory
stars/feedback → `reviewId`; list/edit/archive own reviews.
**Purpose:** Let eligible customers write, view, edit and soft-delete their own provider reviews.
**SRS:** CP-RATING-S01, S02, S03, S04; subcategories/feedback M01, M02.

**Schema**

```jsonc
// POST /reviews — Request
{
  "providerId": "string",
  "bookingRef": "string",           // proves eligibility (PP owns booking evidence)
  "overall": "integer",              // 1..5, entered independently, no presets (CP-RATING-S02)
  "comment": "string|null",          // optional, <= 1000 words (CP-RATING-S03)
  "subcategories": {                 // M: CP-RATING-M01/M02
    "service":      { "stars": "integer", "feedbackOptions": ["string"] }, // stars 1..5; 0–2 codes from the matching star group (feedback catalogue)
    "friendliness": { "stars": "integer", "feedbackOptions": ["string"] },
    "room":         { "stars": "integer", "feedbackOptions": ["string"] }
  }
}
// Response 201 → Review (version 1)
// Response 403 → Error "REVIEW_NOT_ELIGIBLE" (+ PP's reason) · 409 → Error "REVIEW_EXISTS" (one active review per booking)

// PUT /reviews/{reviewId} — Request · own review only; send the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {}                // same shape as POST; when sent, all three subcategories are replaced
}
// Response 200 → Review (version + 1) · 409 → Error "VERSION_CONFLICT" (edited elsewhere — reload and retry)

// DELETE /reviews/{reviewId} — own review only · Response 204
// The review moves to the archive: it leaves GET /reviews/me and the rating statistics (CP-RATING-S04)

// GET /reviews/me?cursor= — Response 200 → Page of Review (active reviews only)

// Review
{
  "reviewId": "string",
  "version": "integer",              // increases on every edit
  "providerId": "string",
  "bookingRef": "string",
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {
    "service":      { "stars": "integer", "feedbackOptions": ["string"] },
    "friendliness": { "stars": "integer", "feedbackOptions": ["string"] },
    "room":         { "stars": "integer", "feedbackOptions": ["string"] }
  },
  "createdAt": "date-time",
  "updatedAt": "date-time"
}
```

**Example**

```json
// POST /reviews — Request
{
  "providerId": "prov_sheraton", "bookingRef": "bkg_20270412_0007",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
    "friendliness": { "stars": 5, "feedbackOptions": [] },
    "room":         { "stars": 4, "feedbackOptions": ["ROOM_HIGH_1"] }
  }
}
```

```json
// Response 201
{
  "reviewId": "rev_01HQc12P", "version": 1, "providerId": "prov_sheraton", "bookingRef": "bkg_20270412_0007",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
    "friendliness": { "stars": 5, "feedbackOptions": [] },
    "room":         { "stars": 4, "feedbackOptions": ["ROOM_HIGH_1"] }
  },
  "createdAt": "2027-04-13T10:00:00Z", "updatedAt": "2027-04-13T10:00:00Z"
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
    { "reviewId": "rev_01HQc12P", "version": 2, "providerId": "prov_sheraton", "bookingRef": "bkg_20270412_0007",
      "overall": 5, "comment": "Great stay, clean rooms by the river. Lovely breakfast too.",
      "subcategories": {
        "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
        "friendliness": { "stars": 5, "feedbackOptions": [] },
        "room":         { "stars": 4, "feedbackOptions": ["ROOM_HIGH_1"] }
      },
      "createdAt": "2027-04-13T10:00:00Z", "updatedAt": "2027-04-14T08:12:00Z" }
  ],
  "nextCursor": null, "total": 1
}
```

### <a id="ep-rating-stats"></a>6b. Rating statistics service  `[Partner — PP→CP]`
PP requests CP-calculated provider-level statistics (PP must not recalculate them).

**Protocol · direction:** REST · GET · `[Partner]` PP→CP  (Ultimo: Kafka operation `rating.stats.get`)
**Data exchanged:** `providerId` (+ requested scope) → CP-calculated Overall + Service/Friendliness/Room
means, counts, and per-preset-feedback counts/percentages.
**Purpose:** Let PP display authoritative, CP-owned rating statistics without recalculating them.
**SRS:** CP-RATING-M03, U01, U02 / PP-RATING-S01, M01, U01.

**Medium — REST:** `GET /providers/{providerId}/rating-stats`

**Schema**

```jsonc
// PP → CP response 200 (CP-RATING-M03)
{
  "providerId": "string",
  "overall": { "average": "number", "count": "integer" },   // independent 1..5, no presets
  "subcategories": {
    "service": {
      "average": "number", "count": "integer",
      "feedback": [ { "optionCode": "string", "label": "string", "count": "integer", "percent": "number" } ]  // all 6 codes of the subcategory
    },
    "friendliness": { "average": "number", "count": "integer", "feedback": [] },
    "room":         { "average": "number", "count": "integer", "feedback": [] }
  },
  "totalReviews": "integer",            // reviews with no preset selected are still counted
  "comments": [                         // newest first, up to 20 — PP displays CP's comments (PP-RATING-S01)
    { "reviewId": "string", "overallStars": "integer", "comment": "string", "createdAt": "date-time" }
  ],
  "commentsCursor": "string|null"       // pass back as ?commentsCursor= for older comments
}
```

**Example**

```json
{
  "providerId": "prov_sheraton",
  "overall": { "average": 4.3, "count": 128 },
  "subcategories": {
    "service": {
      "average": 4.1, "count": 128,
      "feedback": [
        { "optionCode": "SERVICE_HIGH_1", "label": "The food is delicious", "count": 77, "percent": 60.2 },
        { "optionCode": "SERVICE_HIGH_2", "label": "The services are highly convenient and efficient", "count": 44, "percent": 34.4 }
      ]
    },
    "friendliness": { "average": 4.6, "count": 128, "feedback": [] },
    "room":         { "average": 4.2, "count": 128, "feedback": [] }
  },
  "totalReviews": 128,
  "comments": [
    { "reviewId": "rev_01HQh1AA", "overallStars": 5, "comment": "Great location and very friendly staff.",
      "createdAt": "2027-04-15T02:00:00Z" }
  ],
  "commentsCursor": "c_20"
}
```

**Ultimo — planned  · U · Kafka:** PP sends operation `rating.stats.get` on `rs.{squad}.v1.cp.requests`; CP
replies on `rs.{squad}.v1.cp.responses`, correlated by `correlationId` (CP-RATING-U01, INT-U02/U03). No
real-time push. **Shard-scoped retrieval:** reviews are sharded by `providerId` (BE-M07), so stats read
from only the relevant shard (CP-RATING-U02). Ultimo rating requests continue through a redundant service
when the primary fails (CP-RATING §3 / PP-RATING-U01).

**Example — Kafka messages**

```json
// → rs.{squad}.v1.cp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_r201", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-02T10:15:00Z",
  "data": { "providerId": "prov_sheraton", "scope": ["overall", "subcategories"] }
}
```

```json
// → rs.{squad}.v1.cp.responses  (data = the REST rating-stats object above)
{
  "schemaVersion": "1.0", "messageId": "msg_r202", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:cp", "target": "sea:pp", "ok": true,
  "data": { "providerId": "prov_sheraton", "overall": { "average": 4.3, "count": 128 } }, "error": null
}
```

**Agreed with Group 10 (B6):**
- The path and response shape above. CP calculates; PP displays and never recalculates (PP-RATING-M01).
- The 18 feedback codes/labels and the percentage denominator in the Feedback option catalogue.
- PP's calls are authenticated with `X-Service-Auth` (A10). REST stays the fallback for the Kafka operation.

### <a id="ep-provider-rating"></a>Provider page — rating statistics  `[Internal]`  · M
The provider page shows the provider's rating statistics and newest comments. CP owns and calculates this data
(Primary Resource, CP-RATING-M03), so the frontend reads it from our own backend over REST. It uses the **same
endpoint and response** as the rating-statistics service CP supplies to PP ([§6b](#ep-rating-stats)); no Kafka and nothing from PP.

**Protocol · direction:** REST · GET · `[Internal]` CP frontend → CP backend
**Endpoint:** `GET /providers/{providerId}/rating-stats` (+ `?commentsCursor=` for older comments)
**Data exchanged:** `providerId` → Overall + Service/Friendliness/Room averages and counts, the percentage per
preset feedback option, `totalReviews`, and the 20 newest comments with `commentsCursor`.
**Purpose:** Show a provider's ratings and recent comments on the provider page (frontend Provider and Rating modules).
**Auth:** the customer's JWE access token (`Authorization: Bearer …`), like every internal call. PP calls the same
path with `X-Service-Auth`, or uses the Kafka operation `rating.stats.get`.
**SRS:** CP-RATING-M03, U02.

- One Review service answers all callers: the same Cache Redis entry (`rating:{provider_id}:{statistics_version}`,
  60 s) and, on a miss, only that provider's shard (CP-RATING-U02). Archived reviews are not counted (CP-RATING-S04).
- The response shape is the one agreed with PP and does not change for this caller. If the provider page ever needs
  more per review (for example each review's subcategory stars), that goes in a separate internal endpoint, not here.

**Example**

```json
// GET /providers/prov_sheraton/rating-stats · Authorization: Bearer <customer JWE> — Response 200 (same shape as §6b)
{
  "providerId": "prov_sheraton",
  "overall": { "average": 4.3, "count": 128 },
  "subcategories": {
    "service":      { "average": 4.1, "count": 128, "feedback": [
      { "optionCode": "SERVICE_HIGH_1", "label": "The food is delicious", "count": 77, "percent": 60.2 } ] },
    "friendliness": { "average": 4.6, "count": 128, "feedback": [] },
    "room":         { "average": 4.2, "count": 128, "feedback": [] }
  },
  "totalReviews": 128,
  "comments": [
    { "reviewId": "rev_01HQh1AA", "overallStars": 5, "comment": "Great location and very friendly staff.",
      "createdAt": "2027-04-15T02:00:00Z" }
  ],
  "commentsCursor": "c_20"
}
```

### <a id="ep-review-eligibility"></a>6c. Review eligibility  `[Partner — CP→PP]`
Before CP accepts a new review, it asks PP whether the customer may review that provider for that booking.
PP owns booking evidence, so only PP can confirm that the booking **belongs to the customer**, is
**confirmed and not cancelled**, and that its **first stay day** has arrived in the property's time zone.
CP stores PP's answer with the review as eligibility evidence.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka operation `booking.eligibility.get`)
**Data exchanged:** `bookingRef` + `customerId` → provider id, eligible flag, first eligible day,
property time zone, and the reason when not eligible.
**Purpose:** Allow reviews only from the first day of a confirmed stay, for the customer's own booking.
**SRS:** CP-RATING-S01 / PP-BOOK-S01 ("supply provider and booking period information needed to establish
eligibility"), PP-RATING-S01.

**Schema**

```jsonc
// GET /bookings/{bookingRef}/review-eligibility?customerId=… — CP → PP
// PP → CP response 200
{
  "bookingRef": "string",
  "customerId": "string",
  "providerId": "string",                 // the provider the review will target
  "eligible": "boolean",
  "eligibleFrom": "date",                 // first stay day (check-in), property-local
  "timeZone": "string",                   // IANA zone of the property, e.g. "Asia/Ho_Chi_Minh"
  "reason": "STAY_NOT_STARTED|BOOKING_CANCELLED|NOT_CONFIRMED|NOT_OWNER|null",
  "checkedAt": "date-time"
}
```

**Example**

```json
// PP → CP response 200 — stay has started, review allowed
{
  "bookingRef": "bkg_20270412_0007", "customerId": "cus_01HQ8Z3M7K", "providerId": "prov_sheraton",
  "eligible": true, "eligibleFrom": "2027-04-12", "timeZone": "Asia/Ho_Chi_Minh",
  "reason": null, "checkedAt": "2027-04-12T03:00:00Z"
}
```

```json
// PP → CP response 200 — too early, CP rejects the review
{
  "bookingRef": "bkg_20270412_0007", "customerId": "cus_01HQ8Z3M7K", "providerId": "prov_sheraton",
  "eligible": false, "eligibleFrom": "2027-04-12", "timeZone": "Asia/Ho_Chi_Minh",
  "reason": "STAY_NOT_STARTED", "checkedAt": "2027-04-10T08:00:00Z"
}
```

**Decided:**
- The path and Kafka operation above (`booking.eligibility.get`); PP returns `eligibleFrom` and `timeZone`, not the full stay dates.
- **A7:** the first stay day starts at **midnight in the property's time zone**, and a **cancelled booking
  is not reviewable** (`reason: BOOKING_CANCELLED`). Reason codes as in the schema (A6).

---

## §7. Booking requests, payment & customer outcomes  `[Partner — CP→PP / PP→CP]`
SRS: CP-BOOK-S01–S02, CP-MONEY-S01/M01–M03/U01–U03 (U04 escrow out of scope) / PP-BOOK-S01–S02,
PP-MONEY-S01/M01–M03. PP owns reservations/bookings; CP is the payer/customer team. Transport: **REST
(Medium)** → **Kafka (Ultimo, planned — CP-MONEY-U01)**.

**Flow — quote, pay, then book (CP-MONEY-M01, PP-MONEY-M01, PP-DISCOUNT-S02):**

1. **7a** CP asks PP for a **quote**: the exact price incl. any Premium discount, valid until `expiresAt`.
2. Customer confirms → CP creates its own **order** (`orderId`) holding the quote, room, dates, quantity
   and tourist counts.
3. **7b** CP charges exactly the quote total through the payment-gateway sandbox (direct customer → provider
   payment), on Stripe's hosted checkout page; Stripe's signed webhook (7i) confirms the result. On failure, the
   exact cause is shown and **no booking order is sent**.
4. **7c** Only after a successful payment, CP sends the booking order to PP **with the quote id and payment
   reference**. PP reserves the rooms pending receptionist approval.
5. Receptionist approval confirms the booking **without charging again**. Any cancellation (**7d**) is
   followed by a **separate provider → customer return payout**, not a refund of the original charge
   (PP-MONEY-M02).
6. **7e** PP reports every outcome (confirmation, cancellation, return-payout status) back to CP, which
   shows it to the customer in real time.

**Frontend calls that drive this flow** (internal, 7g–7j below): `POST /orders` starts steps 1–2 (quote + draft order) · `POST /payments` opens Stripe's checkout page for step 3; once Stripe's webhook (`POST /webhooks/stripe`) confirms the payment, CP sends 7c by itself · `GET /orders/{orderId}` shows the payment result and one booking · `POST /orders/{orderId}/cancel` starts 7d.

### <a id="ep-booking-quote"></a>7a. Booking quote → PP  · M
Before the customer pays, CP asks PP for the **exact, final price** of the selected booking. PP applies the
room's Premium discount policy and returns a **quote** it promises to honour until `expiresAt`. CP charges
exactly the quote's `total` (7b) and sends the `quoteId` with the booking order (7c), so the charged amount
and the reserved price always match. CP never calculates the discount itself (PP-DISCOUNT-S02). A quote is valid
for **15 minutes**, and amounts are rounded as in Conventions — AUD/USD to the cent, VND to the nearest 1,000 ₫
(decision A3). The quote also returns the property's `timeZone`; CP stores it with the order to apply the
customer cancellation window (R7) and the booking groups.

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka operation `booking.quote.create`)
**Data exchanged:** room id, dates, quantity, adult/child counts, membership tier → `quoteId`, subtotal,
discount, total, applied discount policy (id + version), available quantity, the property's time zone, expiry.
**Purpose:** Fix the price to charge before payment, honouring PP-owned Premium discount packages.
**SRS:** CP-BOOK-S01, CP-MONEY-M01 (discount honoured), CP §3 "Premium room discounts" / PP-DISCOUNT-S01,
S02, PP-BOOK-S01.

**Schema**

```jsonc
// POST /quotes — CP → PP request
{
  "customerId": "string",
  "membershipTier": "STANDARD|PREMIUM",   // CP-verified membership; eligibility is fixed at quote time
  "roomId": "string",
  "quantity": "integer",                   // quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",
  "children": "integer",
  "checkIn": "date",
  "checkOut": "date"
}
// PP → CP response 201
{
  "quoteId": "string",
  "roomId": "string",
  "providerId": "string",
  "timeZone": "string",                   // IANA zone of the property (its branch); CP stores it with the order
  "nights": "integer",
  "availableQuantity": "integer",
  "price": {
    "subtotal": {},                        // Money — nightly price × nights × quantity
    "discount": {},                        // Money — 0 when no policy applies
    "total": {}                            // Money — the amount CP charges in 7b
  },
  "discountPolicy": {                     // null when the customer is Standard or no policy applies
    "packageId": "string",
    "version": "integer"
  },
  "expiresAt": "date-time"                // CP must charge before this time, or request a new quote
}
// PP → CP response 409 — Error "INSUFFICIENT_AVAILABILITY"
```

**Example**

```json
// CP → PP request
{
  "customerId": "cus_01HQ8Z3M7K", "membershipTier": "PREMIUM", "roomId": "room_twin_01",
  "quantity": 1, "adults": 2, "children": 0, "checkIn": "2027-04-12", "checkOut": "2027-04-14"
}
```

```json
// PP → CP response 201 (Premium 10% package applied)
{
  "quoteId": "qte_01HQd7K1", "roomId": "room_twin_01", "providerId": "prov_sheraton",
  "timeZone": "Asia/Ho_Chi_Minh", "nights": 2, "availableQuantity": 3,
  "price": {
    "subtotal": { "amount": 3600000, "currency": "VND" },
    "discount": { "amount": 360000, "currency": "VND" },
    "total":    { "amount": 3240000, "currency": "VND" }
  },
  "discountPolicy": { "packageId": "disc_spring10", "version": 1 },
  "expiresAt": "2027-03-05T04:05:00Z"
}
```

### <a id="ep-payments"></a>7b. Pay for the order  · S→M
- **S:** CP issues a simulated transaction order (no third party); PP issues completion/cancellation;
  CP emails the customer on confirmation (CP-MONEY-S01).
- **M:** CP charges the order via a third-party sandbox (**Stripe**, decision B10) as a **direct customer →
  provider payment**, on **Stripe's hosted checkout page** (card details go only to Stripe). The booking order
  (7c) is sent **only after** a successful payment; a failure reports the exact gateway cause (CP-MONEY-M01).

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend → payment-gateway sandbox
(PP is **not** called here; the resulting `paymentRef` is passed to PP in 7c)
**Data exchanged:** CP `orderId` → a Stripe checkout page: `checkoutUrl` + `PENDING` + `checkoutExpiresAt`. The
result (`paymentRef`, `SUCCEEDED/FAILED`, exact `failureReason`) arrives later through Stripe's webhook (7i) and is
read with `GET /orders/{orderId}` (7j).
**Purpose:** Take the payment before any reservation exists, so a booking order only follows a successful charge.
**SRS:** CP-MONEY-S01, M01 / PP-MONEY-M01.

**How the payment runs**

1. The frontend calls `POST /payments` and sends the browser to `checkoutUrl` (Stripe's page).
2. The customer pays on Stripe's page. A declined card can be retried there with another card; CP keeps the last
   decline cause.
3. Stripe sends the browser back to the frontend's payment result page: `{frontend}/payment/result?orderId=…`
   after paying, or `{frontend}/payment/result?orderId=…&cancelled=true` when the customer leaves Stripe's page.
   The browser coming back is **never** taken as proof of payment.
4. Stripe's signed webhook (7i) settles the attempt: `SUCCEEDED`, after which CP sends 7c by itself, or `FAILED`
   when the checkout page expires unpaid.
5. CP closes the checkout page at the order's `expiresAt` (the quote's 15 minutes), so nobody pays for an expired
   quote. Stripe's own shortest page lifetime is 30 minutes, so CP expires the page itself.

**The payment result page**

- While `paymentStatus` is `PENDING`, the page asks `GET /orders/{orderId}` (7j) again: every **2 seconds** for the
  first 30 seconds, then every **5 seconds**, for at most **2 minutes**. It stops as soon as the status is
  `SUCCEEDED` or `FAILED`. Stripe's webhook usually arrives within a few seconds.
- After 2 minutes it stops asking and says the payment is still being confirmed, with a **Check again** button.
  Once the webhook arrives, a paid booking also shows in `GET /bookings/me` (7f).
- While the browser tab is hidden it pauses, and asks once when the tab is shown again.
- With `cancelled=true` the page does not ask again. **Back to payment** resends `POST /payments` with the **same**
  Idempotency-Key, which returns the same open checkout page; a new key gets `409 PAYMENT_IN_PROGRESS` while that
  page is open. After `FAILED`, **Try again** uses a new key.
- The Premium result page (5a) follows the same rules with `GET /subscriptions/me` and `POST /subscriptions`.

**Schema**

```jsonc
// POST /payments — Request
// Header: Idempotency-Key: <uuid> — required; one key per payment attempt, forwarded to Stripe. A retry with the same
//         key (e.g. after a timeout, or after the customer left Stripe's page) returns the same checkout page and
//         never charges twice. A new attempt after FAILED uses a new key.
{
  "orderId": "string"               // CP checkout order holding the quote (7a)
}                                    // amount = the quote total, read server-side, never from the client
// Response 201
{
  "orderId": "string",
  "paymentStatus": "PENDING",       // the result arrives by webhook (7i); read it with GET /orders/{orderId} (7j)
  "amount": {},                      // Money to be charged = the quote total
  "checkoutUrl": "string",          // Stripe's hosted checkout page — send the browser here
  "checkoutExpiresAt": "date-time"  // = the order's expiresAt; the page is closed after this
}
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "ORDER_EXPIRED" (past the order's expiresAt — start again with POST /orders)
// Response 409 → Error "ALREADY_PAID" (the order already has a successful payment)
// Response 409 → Error "PAYMENT_IN_PROGRESS" (an attempt with another key is still open — resend that key to get its page back)
```

**Example**

```json
// Request  ·  Idempotency-Key: 0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e
{ "orderId": "ord_01HQd8Q2" }
```

```json
// Response 201
{
  "orderId": "ord_01HQd8Q2", "paymentStatus": "PENDING",
  "amount": { "amount": 3240000, "currency": "VND" },
  "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_a1B2c3D4...",
  "checkoutExpiresAt": "2027-03-05T04:05:00Z"
}
```

The final result (`SUCCEEDED` with `paymentRef`, or `FAILED` with the exact cause, e.g.
`"card_declined: insufficient_funds"`) is shown by `GET /orders/{orderId}` (7j) once Stripe's webhook (7i) arrives.

### <a id="ep-booking-create"></a>7c. Create booking → PP, `POST /bookings` (after successful payment)  · S→M

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka operation `booking.create`)
**Data exchanged:** CP order id, quote id, customer id, membership tier, room id, quantity, adult/child counts, dates
**+ the successful payment reference and amount** → `bookingRef` + `PENDING_APPROVAL` + reserved inventory.
**Purpose:** Hand PP a paid booking order so it reserves the rooms (qty ≤ adults + children) pending
receptionist approval. Approval confirms the booking **without a second charge**.
**SRS:** CP-BOOK-S01, S02, CP-MONEY-M01 / PP-BOOK-S01, S02, PP-MONEY-M01.

**Schema**

```jsonc
// POST /bookings — CP → PP request
{
  "cpOrderId": "string",           // CP order this booking fulfils (idempotency key for retries)
  "quoteId": "string",              // quote from 7a; PP reserves at that price
  "customerId": "string",
  "membershipTier": "STANDARD|PREMIUM",
  "roomId": "string",
  "quantity": "integer",             // enforce quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",
  "children": "integer",
  "checkIn": "date",
  "checkOut": "date",
  "payment": {                       // proof of the successful direct payment (PP-MONEY-M01)
    "paymentRef": "string",
    "amount": {},                    // Money charged in 7b
    "paidAt": "date-time"
  }
}
// PP → CP response 201
{
  "bookingRef": "string",
  "cpOrderId": "string",
  "bookingStatus": "PENDING_APPROVAL",  // reserved, no auto-expiry; only the receptionist approves (CP-BOOK-S02)
  "paymentRef": "string",               // original payment ref, preserved by PP (PP-MONEY-M03)
  "version": "integer",                  // outcome version; increases on every change (see 7e)
  "inventory": { "reserved": "integer" }
}
// PP → CP response 409 — Error "INSUFFICIENT_AVAILABILITY": rooms became unavailable after payment.
//   No booking is created. PP returns the paid amount through a return payout and reports it via 7e
//   as an outcome with bookingStatus "REJECTED" and bookingRef null.
```

**Example**

```json
// CP → PP request
{
  "cpOrderId": "ord_01HQd8Q2", "quoteId": "qte_01HQd7K1", "customerId": "cus_01HQ8Z3M7K",
  "membershipTier": "PREMIUM", "roomId": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
  "checkIn": "2027-04-12", "checkOut": "2027-04-14",
  "payment": {
    "paymentRef": "pay_01HQd90X",
    "amount": { "amount": 3240000, "currency": "VND" },
    "paidAt": "2027-03-05T03:59:12Z"
  }
}
```

```json
// PP → CP response 201
{
  "bookingRef": "bkg_20270412_0007", "cpOrderId": "ord_01HQd8Q2",
  "bookingStatus": "PENDING_APPROVAL", "paymentRef": "pay_01HQd90X",
  "version": 1, "inventory": { "reserved": 1 }
}
```

### <a id="ep-booking-cancel"></a>7d. Customer cancellation  · M
`POST /bookings/{bookingRef}/cancel` — the customer requests cancellation; PP cancels the reservation and
the provider issues a **separate return payout** to the customer (CP-MONEY-M03, PP-MONEY-M02). The
cancellation and the money return are reported **separately**: a cancelled booking can have a pending,
failed or successful payout (PP-MONEY-M03).

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka operation `booking.cancel`)
**Data exchanged:** `bookingRef` (+ optional reason) → cancelled booking + original payment ref +
return-payout status (ref, amount, failure cause).
**Purpose:** Let the customer cancel and see the actual cancellation and return-payout outcome.
**SRS:** CP-MONEY-M02, M03 / PP-MONEY-M02, M03.

**Schema**

```jsonc
// POST /bookings/{bookingRef}/cancel — Request  ·  bookingRef is in the path
{ "reason": "string|null" }          // optional customer-supplied note
// PP → CP response 200
{
  "bookingRef": "string",
  "bookingStatus": "CANCELLED",
  "cancelledBy": "CUSTOMER|RECEPTIONIST",
  "cancelledAt": "date-time",
  "originalPaymentRef": "string",     // preserved after cancellation (PP-MONEY-M03)
  "version": "integer",
  "returnPayout": {                    // separate provider → customer payout, NOT a refund (PP-MONEY-M02)
    "payoutRef": "string|null",        // null until the gateway issues one
    "status": "PENDING|SUCCEEDED|FAILED",
    "amount": {},                       // Money returned
    "failureReason": "string|null"     // gateway cause when FAILED (PP-MONEY-M03)
  }
}
```

**Example**

```json
// Response 200 — cancelled; payout still pending (final status arrives via 7e)
{
  "bookingRef": "bkg_20270412_0007", "bookingStatus": "CANCELLED",
  "cancelledBy": "CUSTOMER", "cancelledAt": "2027-03-20T02:10:00Z",
  "originalPaymentRef": "pay_01HQd90X", "version": 3,
  "returnPayout": {
    "payoutRef": null, "status": "PENDING",
    "amount": { "amount": 3240000, "currency": "VND" }, "failureReason": null
  }
}
```

```json
// Response 200 — cancelled; payout failed with the gateway cause
{
  "bookingRef": "bkg_20270412_0007", "bookingStatus": "CANCELLED",
  "cancelledBy": "CUSTOMER", "cancelledAt": "2027-03-20T02:10:00Z",
  "originalPaymentRef": "pay_01HQd90X", "version": 3,
  "returnPayout": {
    "payoutRef": "po_01HQf3AB", "status": "FAILED",
    "amount": { "amount": 3240000, "currency": "VND" },
    "failureReason": "payout_failed: recipient_account_invalid"
  }
}
```

### <a id="ep-booking-outcome"></a>7e. Booking outcome  `[Partner — PP→CP]`  · S→M
`POST /booking-outcomes` — PP pushes every booking state change to CP: receptionist **confirmation**,
receptionist **cancellation**, **rejection of a paid order** (rooms gone after payment, 7c 409), and
**return-payout status updates** (PENDING → SUCCEEDED/FAILED). CP updates
the booking, shows a **real-time in-app notification** (CP-MONEY-M02) and emails the customer on
confirmation (CP-MONEY-S01).

**Protocol · direction:** REST · POST · `[Partner]` PP→CP  (Ultimo: Kafka operation `booking.outcome.record`, PP→CP)
**Data exchanged:** outcome id + version, booking/order refs, booking status, original payment ref,
return payout (if any) → acknowledgement with duplicate detection.
**Purpose:** Keep CP's view of each booking authoritative and notify the customer of the actual outcome.
**SRS:** CP-MONEY-S01, M02, M03, U02 / PP-MONEY-S01, M02, M03.

**Schema**

```jsonc
// PP → CP request
{
  "outcomeId": "string",               // unique per update; CP ignores a repeated id (duplicate)
  "bookingRef": "string|null",         // null when PP rejected the paid order (no booking was created)
  "cpOrderId": "string",              // always present — CP matches the outcome to its order by this id
  "version": "integer",                 // per cpOrderId; CP ignores an update older than the one it has
  "bookingStatus": "PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",  // REJECTED = refused after payment (7c 409)
  "cancelledBy": "CUSTOMER|RECEPTIONIST|null",
  "rejectionReason": "string|null",    // REJECTED only, e.g. "INSUFFICIENT_AVAILABILITY"
  "originalPaymentRef": "string",
  "returnPayout": {                    // null when no money is being returned
    "payoutRef": "string|null",
    "status": "PENDING|SUCCEEDED|FAILED",
    "amount": {},                       // Money
    "failureReason": "string|null"
  },
  "occurredAt": "date-time"
}
// CP → PP response 200
{ "recorded": "boolean", "duplicate": "boolean" }
```

**Example**

```json
// PP → CP request — receptionist approved (no second charge)
{
  "outcomeId": "out_01HQe001", "bookingRef": "bkg_20270412_0007", "cpOrderId": "ord_01HQd8Q2",
  "version": 2, "bookingStatus": "CONFIRMED", "cancelledBy": null, "rejectionReason": null,
  "originalPaymentRef": "pay_01HQd90X", "returnPayout": null,
  "occurredAt": "2027-03-05T06:30:00Z"
}
```

```json
// PP → CP request — return payout completed after a cancellation
{
  "outcomeId": "out_01HQf9ZZ", "bookingRef": "bkg_20270412_0007", "cpOrderId": "ord_01HQd8Q2",
  "version": 4, "bookingStatus": "CANCELLED", "cancelledBy": "CUSTOMER", "rejectionReason": null,
  "originalPaymentRef": "pay_01HQd90X",
  "returnPayout": {
    "payoutRef": "po_01HQf3AB", "status": "SUCCEEDED",
    "amount": { "amount": 3240000, "currency": "VND" }, "failureReason": null
  },
  "occurredAt": "2027-03-21T09:00:00Z"
}
```

```json
// PP → CP request — paid order rejected (rooms sold out after payment); money goes back by return payout
{
  "outcomeId": "out_01HQd9R1", "bookingRef": null, "cpOrderId": "ord_01HQd8Q3",
  "version": 1, "bookingStatus": "REJECTED", "cancelledBy": null,
  "rejectionReason": "INSUFFICIENT_AVAILABILITY",
  "originalPaymentRef": "pay_01HQd92Z",
  "returnPayout": {
    "payoutRef": null, "status": "PENDING",
    "amount": { "amount": 18900, "currency": "AUD" }, "failureReason": null
  },
  "occurredAt": "2027-03-05T04:00:03Z"
}
```

```json
// CP → PP response 200
{ "recorded": true, "duplicate": false }
```

### <a id="ep-bookings-me"></a>7f. Booking display groups  `[Internal]`  · S
`GET /bookings/me` groups bookings as **Pending & Active**, **Not Reviewed**, **Past** (CP-BOOK-S02).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** bearer token → bookings split into `pendingActive` / `notReviewed` / `past`.
**Purpose:** Show the customer their bookings in the three required UI groups.
**SRS:** CP-BOOK-S02.

**Schema**

```jsonc
// GET /bookings/me — Response 200
{
  "pendingActive": [],   // BookingSummary — paid and before the final booking date (check-out), incl. awaiting approval
  "notReviewed":   [],   // BookingSummary — confirmed, stay has started, no active review yet
  "past":           []    // BookingSummary — reviewed and after the final booking date; cancelled/rejected orders also land here
}
// A booking can appear in both pendingActive and notReviewed (during the stay, before a review is written).

// BookingSummary
{
  "orderId": "string",
  "bookingRef": "string|null",          // null while PP has not answered yet, or when PP rejected the order
  "providerId": "string",
  "providerName": "string",             // copy taken at order time
  "roomName": "string",
  "checkIn": "date",
  "checkOut": "date",
  "quantity": "integer",
  "total": {},                           // Money charged
  "status": "AWAITING_PP|PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
  "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
  "reviewId": "string|null"             // set once the customer has reviewed this booking
}
```

**Example**

```json
// Response 200
{
  "pendingActive": [
    { "orderId": "ord_01HQd8Q2", "bookingRef": "bkg_20270412_0007", "providerId": "prov_sheraton",
      "providerName": "Sheraton Hotel", "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14",
      "quantity": 1, "total": { "amount": 3240000, "currency": "VND" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "reviewId": null }
  ],
  "notReviewed": [
    { "orderId": "ord_01HQ7Z10", "bookingRef": "bkg_20270101_0003", "providerId": "prov_muong",
      "providerName": "Muong Thanh Hotel", "roomName": "Superior Double", "checkIn": "2027-01-01", "checkOut": "2027-01-03",
      "quantity": 1, "total": { "amount": 2400000, "currency": "VND" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "reviewId": null }
  ],
  "past": [
    { "orderId": "ord_01HQ1A01", "bookingRef": "bkg_20260901_0001", "providerId": "prov_bondi",
      "providerName": "Bondi Beach House", "roomName": "Ocean Double", "checkIn": "2026-09-01", "checkOut": "2026-09-04",
      "quantity": 1, "total": { "amount": 56700, "currency": "AUD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "reviewId": "rev_01HQ2B02" }
  ]
}
```

### <a id="ep-orders"></a>7g. Start checkout — quote + draft order  `[Internal]`  · M
`POST /orders` — the customer has chosen a room, dates, quantity and tourist counts. CP asks PP for the quote
(7a) and creates its own **draft order** holding it, so the customer sees the exact price before paying.
Nothing is reserved yet: rooms are booked only after a successful payment (7b → 7c). A draft that is not paid
before `expiresAt` expires; the customer starts again with a new order.

**Frontend terms:** the frontend's "booking draft" is this draft order (`orderId`, total, `expiresAt`). Its
"booking order" is the booking CP sends to PP after the payment (7c, `booking.create`).

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend (CP then sends 7a to PP; Ultimo:
Kafka `booking.quote.create`, waiting for the correlated reply)
**Data exchanged:** room id, dates, quantity, adult/child counts → `orderId` + `DRAFT` + price (subtotal,
discount, total) + property time zone + `expiresAt`. The customer and the membership tier come from the access
token and the Premium module, never from the request.
**Purpose:** Fix the exact amount to pay and give the payment (7b) an `orderId` to charge.
**SRS:** CP-BOOK-S01, S02 (quantity ≤ adults + children), CP-MONEY-M01 / PP-DISCOUNT-S02.

**Schema**

```jsonc
// POST /orders — Request
{
  "roomId": "string",
  "checkIn": "date",
  "checkOut": "date",                  // after checkIn
  "quantity": "integer",               // quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",
  "children": "integer"
}
// Response 201 — Order
{
  "orderId": "string",                 // CP-minted; PP stores it as cpOrderId
  "status": "DRAFT",
  "providerId": "string",
  "providerName": "string",            // copy taken at order time
  "roomId": "string",
  "roomName": "string",                // copy taken at order time
  "checkIn": "date",
  "checkOut": "date",
  "nights": "integer",
  "quantity": "integer",
  "adults": "integer",
  "children": "integer",
  "timeZone": "string",                // the property's IANA zone, from the quote — used for the cancellation window
  "membershipAtQuote": "STANDARD|PREMIUM",
  "price": {
    "subtotal": {},                    // Money
    "discount": {},                    // Money — the Premium package PP applied; 0 otherwise
    "total": {}                        // Money — exactly what 7b charges
  },
  "expiresAt": "date-time"             // pay before this time (a quote is valid 15 minutes)
}
// Response 400 → Error "VALIDATION_FAILED" (e.g. quantity > adults + children, checkOut not after checkIn)
// Response 409 → Error "INSUFFICIENT_AVAILABILITY" (from PP's quote)
// Response 504 → Error "PARTNER_TIMEOUT" (PP did not answer in time; no order was created — try again)
```

**Example**

```json
// Request
{ "roomId": "room_twin_01", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1, "adults": 2, "children": 0 }
```

```json
// Response 201 (Premium customer; PP applied the 10% package — same quote as the 7a example)
{
  "orderId": "ord_01HQd8Q2", "status": "DRAFT",
  "providerId": "prov_sheraton", "providerName": "Sheraton Hotel",
  "roomId": "room_twin_01", "roomName": "Deluxe Twin",
  "checkIn": "2027-04-12", "checkOut": "2027-04-14", "nights": 2,
  "quantity": 1, "adults": 2, "children": 0,
  "timeZone": "Asia/Ho_Chi_Minh", "membershipAtQuote": "PREMIUM",
  "price": {
    "subtotal": { "amount": 3600000, "currency": "VND" },
    "discount": { "amount": 360000, "currency": "VND" },
    "total":    { "amount": 3240000, "currency": "VND" }
  },
  "expiresAt": "2027-03-05T04:05:00Z"
}
```

### <a id="ep-order-cancel"></a>7h. Cancel a booking  `[Internal]`  · M
`POST /orders/{orderId}/cancel` — the customer cancels a booking from their booking list. CP checks the rules
below, then sends the cancellation to PP (7d) with the order's `bookingRef`, so the frontend only ever needs
CP's own `orderId`. The result (cancelled, and the return payout's status) comes back from PP (7d reply, 7e
outcomes) and shows in `GET /bookings/me` (7f) and as a notification (§9).

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend (CP then sends 7d to PP; Ultimo:
Kafka `booking.cancel`)
**Data exchanged:** `orderId` (+ optional reason) → `202 Accepted`, cancellation `REQUESTED`.
**Rules checked by CP before anything is sent to PP:**
- the order belongs to the caller;
- PP has accepted it (it has a `bookingRef`) and it is `PENDING_APPROVAL` or `CONFIRMED`;
- it is still before the first stay day in the property's time zone (agreement R7);
- no other cancellation is open for this order.

**Purpose:** Let the customer cancel with CP's own order id; PP decides the cancellation and the return payout.
**SRS:** CP-MONEY-M02, M03 / PP-MONEY-M02, M03, PP-BOOK-S02.

**Schema**

```jsonc
// POST /orders/{orderId}/cancel — Request  ·  orderId is in the path
{ "reason": "string|null" }            // optional note, passed to PP
// Response 202
{
  "orderId": "string",
  "bookingRef": "string",
  "cancellationStatus": "REQUESTED"    // the booking keeps its status until PP replies; the result shows in 7f and §9
}
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "NOT_CANCELLABLE" (not accepted by PP yet, already cancelled or rejected, or a cancellation is already open)
// Response 409 → Error "CANCELLATION_WINDOW_CLOSED" (the first stay day has started in the property's time zone)
```

**Example**

```json
// POST /orders/ord_01HQd8Q2/cancel — Request
{ "reason": "Change of plans" }
```

```json
// Response 202
{ "orderId": "ord_01HQd8Q2", "bookingRef": "bkg_20270412_0007", "cancellationStatus": "REQUESTED" }
```

### <a id="ep-stripe-webhook"></a>7i. Stripe webhook  `[Internal]`  · M
`POST /webhooks/stripe` — Stripe tells CP the result of a checkout page opened by `POST /payments` (7b) or
`POST /subscriptions` (5a). It is the **only** source of a payment's final result: the browser coming back from
Stripe is never taken as proof. CP applies each event only once, by Stripe's event id, and never charges again.

**Protocol · direction:** REST · POST · `[Internal]` Stripe (payment sandbox) → CP backend. No bearer token:
the request is accepted only if its `Stripe-Signature` header verifies against CP's webhook signing secret.
**Data exchanged:** Stripe event `checkout.session.completed` / `checkout.session.expired` /
`payment_intent.payment_failed` → `200` (acknowledged).
**What CP does with each event:**
- `checkout.session.completed` with `payment_status = "paid"` → the attempt is `SUCCEEDED` and `paymentRef` is the
  PaymentIntent id. A booking is then sent to PP (7c); a Premium purchase becomes `PAID` and the membership starts.
- `payment_intent.payment_failed` → CP keeps the decline cause as `failureReason`. The attempt stays `PENDING`,
  because the customer can try another card on Stripe's page.
- `checkout.session.expired` → the attempt is `FAILED`, with the last decline cause or `checkout_expired`; a Premium
  purchase becomes `FAILED`. No booking is sent.

**Purpose:** Keep the payment status right on the server, so a booking order (7c) or a Premium activation
follows only a confirmed success.
**SRS:** CP-MONEY-M01, CP-SUB-S01.
**Local development:** Stripe cannot reach `localhost`; run `stripe listen --forward-to localhost:<port>/webhooks/stripe`
(Stripe CLI) and use the signing secret it prints.

**Schema** — only the fields CP reads; Stripe's field names are kept as Stripe sends them.

```jsonc
// POST /webhooks/stripe — Request (Stripe's event format)
// Header: Stripe-Signature: t=…,v1=… — verified with the webhook signing secret; otherwise 400 and nothing changes
{
  "id": "string",                      // Stripe event id — an event already applied is acknowledged and ignored
  "type": "checkout.session.completed|checkout.session.expired|payment_intent.payment_failed",
  "data": {
    "object": {                        // a Checkout Session for checkout.session.*, a PaymentIntent for payment_intent.*
      "id": "string",                  // the session id (cs_…) or the PaymentIntent id (pi_…)
      "payment_intent": "string|null", // session only — the PaymentIntent id = the paymentRef CP stores and passes to PP (7c)
      "payment_status": "paid|unpaid", // session only — CP records SUCCEEDED only on "paid"
      "amount_total": "integer",       // session only, minor units — must equal the stored attempt's amount
      "currency": "string",            // lower-case in Stripe, e.g. "vnd"
      "metadata": {                    // set by CP on the checkout session and on its PaymentIntent
        "purpose": "BOOKING|PREMIUM",
        "orderId": "string|null",      // BOOKING only
        "subscriptionId": "string|null", // PREMIUM only
        "idempotencyKey": "string"     // the attempt's Idempotency-Key (7b / 5a)
      },
      "last_payment_error": {          // payment_intent.payment_failed only → failureReason "code: decline_code" (as in 7j)
        "code": "string",
        "decline_code": "string|null",
        "message": "string"
      }
    }
  }
}
// Response 200 — {} (also for an event already applied)
// Response 400 — bad or missing signature
```

**Example**

```json
// Request — the customer paid on Stripe's checkout page
// (real Stripe ids start with "evt_" / "cs_" / "pi_"; the PaymentIntent id reuses the 7c placeholder)
{
  "id": "evt_01HQd9A1",
  "type": "checkout.session.completed",
  "data": { "object": {
    "id": "cs_test_a1B2c3D4", "payment_intent": "pay_01HQd90X", "payment_status": "paid",
    "amount_total": 3240000, "currency": "vnd",
    "metadata": { "purpose": "BOOKING", "orderId": "ord_01HQd8Q2", "subscriptionId": null,
                  "idempotencyKey": "0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e" }
  } }
}
```

### <a id="ep-order-get"></a>7j. One order — payment result and booking details  `[Internal]`  · M
`GET /orders/{orderId}` — one of the customer's own orders. The payment result page reads it after Stripe sends the
browser back, and again while the payment is `PENDING` (timing in 7b); the booking detail view reads it to show one
booking.

**Protocol · direction:** REST · GET · `[Internal]` CP frontend → CP backend (no call to PP: CP answers from its own
order and its copy of PP's booking)
**Data exchanged:** `orderId` → the same fields as one booking in `GET /bookings/me` (7f) + `paymentStatus`,
`failureReason`, `expiresAt`.
**Purpose:** Show the payment result without trusting the browser's return from Stripe, and show one booking's details.
**SRS:** CP-BOOK-S02, CP-MONEY-M01.

**Schema**

```jsonc
// GET /orders/{orderId} — Response 200  ·  orderId is in the path
{
  "orderId": "string",
  "bookingRef": "string|null",          // null until PP accepts the booking
  "providerId": "string",
  "providerName": "string",             // copy taken at order time
  "roomName": "string",
  "checkIn": "date",
  "checkOut": "date",
  "quantity": "integer",
  "total": {},                           // Money — the quote total (charged once paid)
  "status": "DRAFT|AWAITING_PP|PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",  // as in 7f, plus DRAFT = not paid yet
  "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
  "reviewId": "string|null",
  "paymentStatus": "NOT_STARTED|PENDING|SUCCEEDED|FAILED",  // the latest attempt; PENDING until Stripe's webhook (7i) settles it
  "failureReason": "string|null",       // exact gateway cause when FAILED (CP-MONEY-M01)
  "expiresAt": "date-time"              // pay before this time; a DRAFT past it has expired — start again with POST /orders
}
// Response 404 → Error "ORDER_NOT_FOUND" (no such order, or it belongs to another customer)
```

**Example**

```json
// Response 200 — paid; CP has sent the booking to PP and waits for its answer
{
  "orderId": "ord_01HQd8Q2", "bookingRef": null, "providerId": "prov_sheraton", "providerName": "Sheraton Hotel",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 3240000, "currency": "VND" }, "status": "AWAITING_PP", "returnPayoutStatus": null,
  "reviewId": null, "paymentStatus": "SUCCEEDED", "failureReason": null, "expiresAt": "2027-03-05T04:05:00Z"
}
```

```json
// Response 200 — the checkout page expired after a declined card; no booking was sent
{
  "orderId": "ord_01HQd8R3", "bookingRef": null, "providerId": "prov_sheraton", "providerName": "Sheraton Hotel",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 3240000, "currency": "VND" }, "status": "DRAFT", "returnPayoutStatus": null,
  "reviewId": null, "paymentStatus": "FAILED", "failureReason": "card_declined: insufficient_funds",
  "expiresAt": "2027-03-05T04:20:00Z"
}
```

### Ultimo — planned  · U · Kafka
CP sends `booking.quote.create`, `booking.create` and `booking.cancel` on `rs.{squad}.v1.pp.requests`; PP replies on
`rs.{squad}.v1.pp.responses` (CP-MONEY-U01). PP reports outcomes (confirmation, cancellation, rejection, return-payout
status) as `booking.outcome.record` on `rs.{squad}.v1.cp.requests`, and CP acknowledges on `rs.{squad}.v1.cp.responses`,
clearly distinguishing pending/cancelled from completed (CP-MONEY-U02/U03). _(Escrow, CP-MONEY-U04, is out of scope.)_

**Example — Kafka messages (data uses the schemas above)**

```json
// → rs.{squad}.v1.pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_b301", "correlationId": "req_booking_7a1",
  "operation": "booking.create", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-05T04:00:00Z",
  "data": {
    "cpOrderId": "ord_01HQd8Q2", "quoteId": "qte_01HQd7K1", "customerId": "cus_01HQ8Z3M7K",
    "membershipTier": "PREMIUM", "roomId": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
    "checkIn": "2027-04-12", "checkOut": "2027-04-14",
    "payment": { "paymentRef": "pay_01HQd90X",
                 "amount": { "amount": 3240000, "currency": "VND" }, "paidAt": "2027-03-05T03:59:12Z" }
  }
}
```

```json
// → rs.{squad}.v1.pp.responses
{
  "schemaVersion": "1.0", "messageId": "msg_b302", "correlationId": "req_booking_7a1",
  "operation": "booking.create", "source": "sea:pp", "target": "sea:cp", "ok": true,
  "data": { "bookingRef": "bkg_20270412_0007", "cpOrderId": "ord_01HQd8Q2",
            "bookingStatus": "PENDING_APPROVAL", "paymentRef": "pay_01HQd90X", "version": 1 },
  "error": null
}
```

```json
// → rs.{squad}.v1.pp.responses — rooms gone after payment: no booking; a REJECTED outcome follows (7e)
{
  "schemaVersion": "1.0", "messageId": "msg_b303", "correlationId": "req_booking_7a2",
  "operation": "booking.create", "source": "sea:pp", "target": "sea:cp", "ok": false, "data": null,
  "error": { "code": "INSUFFICIENT_AVAILABILITY", "message": "Requested quantity is unavailable.", "details": [] }
}
```

```json
// → rs.{squad}.v1.cp.requests  (data = the 7e outcome object)
{
  "schemaVersion": "1.0", "messageId": "msg_b304", "correlationId": "out_01HQe001",
  "operation": "booking.outcome.record", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-05T06:30:00Z",
  "data": { "outcomeId": "out_01HQe001", "bookingRef": "bkg_20270412_0007", "cpOrderId": "ord_01HQd8Q2",
            "version": 2, "bookingStatus": "CONFIRMED" }
}
```

**Agreed with Group 10** _(see `PP-agreement-notes.md`)_:
- Pay first, then book (A2); no escrow on either side (A1).
- Quote: PP calculates, valid **15 minutes**, and PP honours a quote paid before it expires; rounding as in Conventions (A3).
- Rooms gone after payment: `409 INSUFFICIENT_AVAILABILITY`, no booking, money returned by return payout, reported
  through 7e as `REJECTED` with `bookingRef: null` (A4).
- Outcome delivery (7e): `outcomeId` de-duplication and `version` ordering per `cpOrderId` (A5); a repeated
  `cpOrderId` in 7c is the same booking.
- Status enums: booking `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`; return payout
  `PENDING | SUCCEEDED | FAILED` with the gateway's cause when FAILED (A6).
- Customer cancellation only before the first stay day, in the property's time zone (A8).
- Payment gateway: **Stripe** sandbox on both sides (B10): CP takes the payment (7b), PP sends the return payout (7d/7e).

- Booking create path: **`POST /bookings`**.

**Still to agree with PP:** nothing for this section. How Group 10 sets up its own Stripe sandbox to send return
payouts is PP's internal setup, not part of the exchange.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-MONEY-U04 — escrow payment** (authorize → capture → release/transfer → payout → refund; a third
  party holds funds until conditions are met). ❌ Skip — heavy third-party escrow integration; booking/
  payment uses the Medium direct sandbox payment + separate return payout instead (CP-MONEY-M01–M03).

---

## §8. Cross-ecosystem PMS — out of scope (skipped)

**BE-U09 — cross-ecosystem PMS.** ❌ Skip — makes a room created in our squad bookable in a **different**
squad's RoomScanner via a shared Property Management System over Kafka (the "Booking.com room shows in
Agoda" idea). Depends on a partner squad + shared PMS infrastructure (DEP-U05) outside our control, so it
is deliberately not implemented. Documented here for completeness; revisit only if the course provides the
cross-squad setup.

---

## §9. Customer notifications  `[Internal]`
SRS: CP-EVENT-M03, U02, U03; CP-MONEY-S01, M02; CP-SUB-S02. One inbox for every notification CP shows the
customer — event suggestions, booking outcomes and membership — plus a live push channel so they appear in
real time. No partner: PP's messages arrive through §5c and §7e, and CP turns them into notifications here.

### <a id="ep-notifications"></a>9a. Notification inbox & real-time push  `[Internal]`  · M
- `GET /notifications` — the customer's notifications, newest first (paged).
- `POST /notifications/{notificationId}/read` — mark one as read. **204**.
- `WS /ws/notifications` — WebSocket; CP pushes each new notification the moment it is created
  (the "real-time in-app notification" of CP-EVENT-M03 and CP-MONEY-M02). If the socket is down, nothing is
  lost — the frontend reloads `GET /notifications` on reconnect.
- **Emails** (booking confirmed — CP-MONEY-S01; Premium expiry — CP-SUB-S02) are sent by the CP backend and
  need no endpoint.

**Protocol · direction:** REST · GET/POST + WebSocket push · `[Internal]`
**Data exchanged:** bearer token (+ `unreadOnly`, `cursor`) → page of notifications; notification id → read;
socket → each new notification as it is created.
**Purpose:** Show customers event suggestions and booking/payout outcomes in real time, and keep them as a history.
**SRS:** CP-EVENT-M03, U02, U03; CP-MONEY-S01, M02; CP-SUB-S02.

**Schema**

```jsonc
// GET /notifications?unreadOnly=false&cursor=… — Response 200 → Page of Notification
// POST /notifications/{notificationId}/read — no body · Response 204 (own notifications only)
// WS /ws/notifications — connect with the access token; server → client message:
{ "type": "notification.created", "notification": {} }   // Notification

// Notification
{
  "notificationId": "string",
  "kind": "EVENT|BOOKING|SUBSCRIPTION",
  "title": "string",
  "body": "string",
  "createdAt": "date-time",
  "readAt": "date-time|null",
  "event": {                         // kind = EVENT only (CP-EVENT-M03): brief info + location
    "eventId": "string", "name": "string", "cityId": "string",
    "location": "string", "startsAt": "date-time"
  },
  "suggestions": [                   // kind = EVENT only: the top-2 providers PP returned (CP-EVENT-M02)
    { "providerId": "string", "name": "string", "logoUrl": "string", "type": "string",
      "overallRating": "number", "pricePerNight": {} /* Money */ }
  ],
  "searchLink": "string|null",      // kind = EVENT: opens CP search for the event city
  "booking": {                       // kind = BOOKING only
    "orderId": "string", "bookingRef": "string|null",
    "bookingStatus": "PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
    "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null"
  },
  "subscription": {                  // kind = SUBSCRIPTION only
    "activeTo": "date"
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
      "notificationId": "ntf_01HQg2AA", "kind": "BOOKING",
      "title": "Booking cancelled", "body": "Your Sheraton Hotel booking was cancelled. Your return payout is on its way.",
      "createdAt": "2027-03-20T02:10:05Z", "readAt": null,
      "booking": { "orderId": "ord_01HQd8Q2", "bookingRef": "bkg_20270412_0007",
                   "bookingStatus": "CANCELLED", "returnPayoutStatus": "PENDING" }
    },
    {
      "notificationId": "ntf_01HQf0EV", "kind": "EVENT",
      "title": "Hùng King's Temple Festival is coming up", "body": "Two top-rated places to stay in Viet Tri City.",
      "createdAt": "2027-02-11T17:00:02Z", "readAt": "2027-02-12T01:00:00Z",
      "event": { "eventId": "evt_hung_king_2027", "name": "Hùng King's Temple Festival", "cityId": "VN-VTR",
                 "location": "Hùng Temple, Phú Thọ", "startsAt": "2027-04-11T17:00:00Z" },
      "suggestions": [
        { "providerId": "prov_muong", "name": "Muong Thanh Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/muong.png",
          "type": "Hotel", "overallRating": 4.7, "pricePerNight": { "amount": 1200000, "currency": "VND" } },
        { "providerId": "prov_vtr_riverside", "name": "Viet Tri Riverside Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png",
          "type": "Hotel", "overallRating": 4.6, "pricePerNight": { "amount": 950000, "currency": "VND" } }
      ],
      "searchLink": "/search?cityId=VN-VTR"
    }
  ],
  "nextCursor": null, "total": 2
}
```

```json
// WS /ws/notifications — server → client
{ "type": "notification.created", "notification": { "notificationId": "ntf_01HQg2AA", "kind": "BOOKING", "title": "Booking cancelled" } }
```

**To agree with PP:** nothing — internal only.

---

## Cross-cutting items to agree with PP

_Agreed between Team 12 and Group 10 — see [`PP-agreement-notes.md`](PP-Agreement/PP-agreement-notes.md)._

- **Inter-subsystem auth (INT-M03) — decided (A10):** every partner call carries the shared squad secret in an
  `X-Service-Auth` header. Both subsystems validate it on each partner request and **reject untrusted callers**.
  This is separate from the end-user JWT.
- **Naming + Kafka — decided (A9):** `camelCase` JSON; one topic pair per portal (`rs.{squad}.v1.pp.*`,
  `rs.{squad}.v1.cp.*`) plus CP's event topic; the `operation` field selects the operation; `correlationId`
  correlation and resend (INT-U02/U03). See *Kafka topics and envelope*.
- **Shared ID ownership — decided (B8):** PP mints `providerId`, `roomId`, `quoteId`, `bookingRef`; CP mints
  `customerId`, `cpOrderId`, `reviewId`. Plain strings, never changed once issued.
- **City IDs — decided (B1):** PP owns the city list (`GET /cities` → PP, §4). IDs are `{country}-{code}`, e.g.
  `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`; CP keeps a copy for events and search.
- **Money — decided (A3):** integer minor units + ISO currency; rooms in the property's currency (`AUD`, `VND`);
  Premium in `USD`; rounding as in Conventions. No FX conversion is exchanged.
- **Error format — our proposal, still to confirm (B9):** the `Error` type above; agree a shared code list.
- **Stable entry points (PP-BOOK-U01):** CP always calls PP through PP's normal base URL and Kafka topics, never a
  specific server, so PP's backup booking service can take over without any change on CP's side.
- **Base URLs:** each team shares its base URL before the Milestone 2 deployment. No URL versioning — Kafka is
  already versioned (`v1` in the topic names, `schemaVersion` in every message).

---

## Team meeting agenda (decisions to make)

1. ~~Assign **Owner** and **Reviewer**~~ — done (Owner: Ngọc Tài; Reviewers: rest of the team). Repo: `SharedDocumentation` (squad org) is the official copy (TW-S02/S06).
2. ~~Agree conventions~~ — agreed with Group 10: camelCase, ISO-8601 UTC, Money + rounding, `X-Service-Auth`. Error format is still ours, to confirm.
3. ~~Agree Kafka topic names~~ — Group 10's per-portal topics + `operation` + `correlationId`.
4. Confirm the **rating-stats** (PP→CP) and **event topics** (CP-owned) directions as CP's to expose.
5. ~~Decide the Medium payment provider~~ — Stripe.
6. Split who writes the PP half of each partner exchange (search, events, rating, booking, discount).

---

## Requirement coverage map

| Feature | CP SRS IDs | PP-side IDs | Transport |
|---|---|---|---|
| §1 Registration | CP-REG-S01–M04, U01/U02 (SSO Google; U03 shard out of scope) | — | Internal |
| §2 Login/session | CP-LOGIN-S01–M04, U01/U02 (U03/U04/U06 out of scope) | — | Internal |
| §3 Profile | CP-PROFILE-S01, M01 (U01/U02 out of scope) | — | Internal |
| §4 Room search | CP-SEARCH-S01–M03 | PP-SEARCH-S01–U02 | REST (M) → Kafka (U, planned) |
| §5 Premium, events & discounts | CP-SUB-S01–S02, CP-EVENT-S01–U03, §3 Discounts | PP-EVENT-S01–U02, PP-DISCOUNT-S01/S02 | Kafka (REST fallback); discount inside room details |
| §6 Reviews, stats & eligibility | CP-RATING-S01–U02 | PP-RATING-S01–U02, PP-BOOK-S01 | REST (M) → Kafka (U, planned) |
| §7 Quote, booking & payment | CP-BOOK-S01–S02, CP-MONEY-S01–U03 (U04 escrow out of scope) | PP-BOOK-S01/S02, PP-MONEY-S01/M01–M03, PP-DISCOUNT-S01/S02 | REST (M) → Kafka (U, planned) |
| §9 Notifications | CP-EVENT-M03, U02/U03, CP-MONEY-S01/M02, CP-SUB-S02 | — (fed by §5c and §7e) | Internal · REST + WebSocket push |

_Contract-format coverage: **TW-S06** (abstract request/response) ✅ · **TW-M01** (typed JSON) ✅ ·
**TW-U04** (example JSON objects per endpoint) ✅ · **INT-U02/U03** (Kafka channels + correlation + resend) ✅._
