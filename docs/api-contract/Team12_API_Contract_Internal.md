# RoomScanner API Contract — Customer Portal (CP) · Internal endpoints

**Status:** Milestone 2. Everything is agreed except items marked **proposed** or **open**, which still need Group 11's confirmation. The rules agreed with Group 11 are listed in the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md).
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-12-25 · **Milestone 2 API-contract deadline:** Fri 1 Jan 2027, 18:00, in the squad repo (Common Req §4 / TW-S06).
**Scope:** CP-only endpoints (CP frontend ↔ CP backend). **Supplementary reference** — the graded squad contract (services supplied to the partner, TW-S06) is **`Team12_API_Contract_External.md`**.
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

---

## Operations summary

Legend for Tag: `[I]` Internal (CP only). The CP frontend calls the CP backend over REST and receives live notifications over WebSocket.

| # | Feature | Endpoint / operation | Tag | Data exchanged → purpose | Protocol · direction | SRS (CP / PP) |
|---|---------|----------------------|-----|--------------------------|----------------------|---------------|
| 1 | Registration | [`POST /auth/register`](#ep-register) | [I] | email, phone, country, birthday, password → customer id + PENDING_ACTIVATION; create a local account | REST · POST | CP-REG-S01/S02, M01–M04 |
| 2 | Registration | [`GET /auth/activate`](#ep-activate) | [I] | activation token → ACTIVE status; enable login after email activation | REST · GET | CP-REG-S03 |
| 2a | Registration | [`POST /auth/activation/resend`](#ep-activation-resend) | [I] | email → always 202; a pending local account gets a new activation email | REST · POST | CP-REG-S03 |
| 3 | Registration | [`GET /countries`](#ep-countries) | [I] | — → country code/name list; populate the country-of-residence selector | REST · GET | CP-REG-S04 |
| 4 | Registration | [`GET /auth/sso/google`](#ep-sso-google) | [I] | — → redirect to Google's sign-in page; start a Google registration or login | REST · GET (redirect) | CP-REG-U01, CP-LOGIN-U01 |
| 5 | Registration | [`GET /auth/sso/google/callback`](#ep-sso-google) | [I] Google→CP | code + state → ID token verified; redirect to the frontend with a one-time ticket + next step (LOGIN / REGISTER) | REST · GET (redirect) | CP-REG-U01, CP-LOGIN-U01 |
| 6 | Registration | [`POST /auth/sso/register`](#ep-sso-register) | [I] | one-time ticket + missing fields → SSO customer id + session (access JSON + HttpOnly refresh cookie); register via Google | REST · POST | CP-REG-U01/U02 |
| 6a | Login | [`GET /auth/csrf`](#ep-csrf) | [I] | public browser request → CSRF cookie and header/cookie names for subsequent writes | REST · GET | Browser security |
| 7 | Login | [`POST /auth/login`](#ep-login) | [I] | email or phone + password → access token (JWS→JWE) + HttpOnly refresh cookie + role; authenticate a local account | REST · POST | CP-LOGIN-S01/S02, M01/M02 |
| 8 | Login | [`POST /auth/sso/session`](#ep-sso-session) | [I] | one-time ticket → access token (JWE) + HttpOnly refresh cookie + role; log in with a Google-linked account | REST · POST | CP-LOGIN-U01/U02 |
| 9 | Login | [`POST /auth/logout`](#ep-logout) | [I] | bearer token → 204; revoke the token in Redis and end the login session (its refresh token stops working) | REST · POST | CP-LOGIN-M03/M04 |
| 10 | Login | [`POST /auth/refresh`](#ep-refresh) | [I] | HttpOnly refresh cookie → new access JSON + rotated HttpOnly cookie; keep the session alive without re-login | REST · POST | CP-LOGIN-U01/U02 |
| 11 | Profile | [`GET /customers/me`](#ep-profile-get) | [I] | bearer token → own profile (contact info, country, avatar; the membership tier comes from `GET /subscriptions/me`); show account/contact info | REST · GET | CP-PROFILE-S01 |
| 12 | Profile | [`PUT /customers/me`](#ep-profile-put) | [I] | changed fields (phone, country) → saved profile; edit own account info | REST · PUT | CP-PROFILE-S01 |
| 13 | Profile | [`POST /customers/me/avatar`](#ep-avatar) | [I] | image file → avatar URL; upload + auto-resize an avatar | REST · POST (multipart) | CP-PROFILE-M01 |
| 14 | Premium | [`POST /subscriptions`](#ep-subscriptions) | [I] | Idempotency-Key → PENDING_PAYMENT purchase + Stripe checkout page; buy the $100/yr membership, activated when Stripe's webhook confirms the payment | REST · POST | CP-SUB-S01/S02 |
| 15 | Premium | [`GET /subscriptions/me`](#ep-subscriptions) | [I] | bearer token → current membership status/period + latest purchase status; show entitlement and the Premium payment result | REST · GET | CP-SUB-S02 |
| 16 | Events | [`POST /admin/events`](#ep-events) | [I] | event name, city id, location, start/end time → event id; admin creates a regional event | REST · POST | CP-EVENT-S01 |
| 17 | Events | [`PUT /admin/events/{id}`](#ep-events) | [I] | event id + version + changed fields / CANCELLED → saved event; admin manages or cancels an event | REST · PUT | CP-EVENT-S01, U03 |
| 18 | Events | [`GET /cities`](#ep-events) | [I] | — → CP's copy of PP's city list (id, name, country, time zone); pick an event's city / search city | REST · GET | CP-EVENT-S01, CP-SEARCH-S01 |
| 18a | Search | [`GET /search`](#ep-search-rooms) | [I] → PP | city id, keyword, provider types, room types, amenities, dates, cursor, page size → providers with room summaries + `nextCursor`; CP's backend passes the search to PP (External §4, `catalogue.search`) | REST · GET | CP-SEARCH-S01–S03, M01–M03 |
| 18b | Search | [`GET /providers/{providerId}/rooms`](#ep-search-rooms) | [I] → PP | provider id + the search fields (city, dates, filters) → that provider's room listings; CP's backend passes the call to PP (External §4, `catalogue.provider.get`) | REST · GET | CP-SEARCH-S03 |
| 19 | Events | [`GET /events`](#ep-events) | [I] | bearer token (Premium) + city/date filters → page of events; browse Premium-only events | REST · GET | CP-EVENT-S01/M01 |
| 19a | Events | [`GET /events/favorites`](#ep-events) | [I] | CUSTOMER with active Premium + optional cursor → page of the customer’s favourite events | REST · GET | CP-EVENT-M01 |
| 20 | Events | [`POST /events/{id}/favorite`](#ep-events) | [I] | event id → saved favorite + notification due time; Premium favorites an event | REST · POST | CP-EVENT-M01 |
| 21 | Events | [`DELETE /events/{id}/favorite`](#ep-events) | [I] | event id → 204; signed-in customer removes own favorite, even after Premium expires | REST · DELETE | CP-EVENT-M01 |
| 22 | Reviews | [`POST /reviews`](#ep-reviews) | [I] | provider, booking ref, overall + subcategory stars/feedback → review id; write a review | REST · POST | CP-RATING-S01–S03, M01/M02 |
| 23 | Reviews | [`GET /reviews/me`](#ep-reviews) | [I] | bearer token → own reviews; list/view own reviews | REST · GET | CP-RATING-S02 |
| 24 | Reviews | [`PUT /reviews/{id}`](#ep-reviews) | [I] | review id + version + changed fields → updated review (409 on a stale version); edit own review | REST · PUT | CP-RATING-S02 |
| 25 | Reviews | [`DELETE /reviews/{id}`](#ep-reviews) | [I] | review id → 204; move to the archive, keep references | REST · DELETE | CP-RATING-S04 |
| 25a | Reviews | [`GET /providers/{id}/rating-stats`](#ep-provider-rating) | [I] | provider id → the provider's rating statistics + newest comments (the same response as for one provider on Kafka, External §6b); show ratings on the provider page | REST · GET | CP-RATING-M03, U02 |
| 26 | Booking | [`GET /bookings/me`](#ep-bookings-me) | [I] | bearer token → bookings grouped Pending/Not-reviewed/Past; show booking history | REST · GET | CP-BOOK-S02 |
| 27 | Booking | [`POST /orders`](#ep-orders) | [I] | provider, room, dates, qty, tourist counts → order id + DRAFT + quoted price (subtotal/discount/total) + expiry; CP gets the quote from PP (7a) and keeps it in its own order | REST · POST | CP-BOOK-S01/S02, CP-MONEY-M01 |
| 28 | Booking | [`POST /orders/{id}/cancel`](#ep-order-cancel) | [I] | order id (+ reason) → 202 REQUESTED; CP checks the cancellation window, then cancels at PP (7d); the result arrives via 7d / 7e | REST · POST | CP-MONEY-M02/M03 |
| 29 | Booking | [`GET /orders/{id}`](#ep-order-get) | [I] | order id → one order: booking fields + payment status, exact failure cause, expiry; payment result page and booking details | REST · GET | CP-BOOK-S02, CP-MONEY-M01 |
| 29a | Payment | [`POST /payments`](Team12_API_Contract_External.md#ep-payments) | [I] | CP order id → PENDING + Stripe checkout page; written up once, in the External contract (7b) | REST · POST | CP-MONEY-S01/M01 |
| 30 | Payment | [`POST /webhooks/stripe`](#ep-stripe-webhook) | [I] Stripe→CP | signed Stripe checkout / payment event → 200; brings a payment's final result (booking and Premium); if it is lost, CP asks Stripe itself | REST · POST (webhook) | CP-MONEY-M01, CP-SUB-S01 |
| 31 | Notifications | [`GET /notifications`](#ep-notifications) | [I] | bearer token (+ unread filter, cursor) → page of notifications; the customer's inbox of event suggestions, booking outcomes and membership notices | REST · GET | CP-EVENT-M03, CP-MONEY-M02, CP-SUB-S02 |
| 32 | Notifications | [`POST /notifications/{id}/read`](#ep-notifications) | [I] | notification id → 204; mark a notification as read | REST · POST | CP-EVENT-M03 |
| 33 | Notifications | [`WS /ws/notifications`](#ep-notifications) | [I] | access token → best-effort push after committed publication; real-time in-app notification | WebSocket · push | CP-EVENT-M03, U02/U03, CP-MONEY-M02 |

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
Every CP↔PP exchange (search, event suggestions, rating-stats, booking, cancellation) **goes over
Kafka** (INT-U01/U02/U03), in both directions; the Premium discount comes inside the room details (§4). Also **in scope:**
**SSO (Google)** (REG/LOGIN-U01/U02), the **event 2-month timing** (CP-EVENT-U03), and **shard-scoped
rating reads** (CP-RATING-U02 — reviews sharded by `providerId` per BE-M07).
**Out of scope** (deliberately not implemented): escrow (CP-MONEY-U04), account sharding (CP-REG-U03,
CP-LOGIN-U03/U04, CP-PROFILE-U01/U02), login circuit breaker (CP-LOGIN-U06), and the cross-ecosystem
PMS (BE-U09). Frontend is built at **Medium** (no headless/FE-U).

**Transport rules**

- **Mock (Simplex)** — until PP's system is reachable, CP develops and tests against a standalone mock of PP's
  operations below (CommonRequirements §7.1; INT-S01/S02): first a stub inside CP's backend, then a fake PP that
  answers on a local broker. The mock is replaced by the real PP, not kept.
- **Kafka** — the only way the two portals talk (CommonRequirements §7.3; INT-U01/U02/U03). Every request has a send
  channel and a receive channel; responses correlate to their request; failed requests are resent. Access is the
  Kafka login and the topic permissions below (INT-M03).
- **REST** — not used between CP and PP (agreed with Group 11 on 22 Dec). CP's own frontend calls (the Internal file)
  and the Stripe payment gateway (7b) stay REST.
- **Socket** — only CP frontend ↔ CP backend live push (`WS /ws/notifications`). Event suggestions from PP use
  Kafka instead of PP's Medium socket (PP-EVENT-M01).

**Kafka topics and envelope** _(channel names proposed by Group 11, adopted on 3 Dec)_

Requests and replies each have their own channel, and PP's two kinds of notification to CP (booking outcomes and
return-payout updates) each have one too. The `operation` field says what is asked.

| Channel | Sent by | Carries |
|---|---|---|
| `pp.requests` | CP → PP | requests to PP operations: `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `pp.responses` | PP → CP | PP's replies, matched by `correlationId` |
| `booking.outcome` | PP → CP | booking status changes: `booking.outcome.record` (7e) |
| `payout.status` | PP → CP | return-payout updates: `payout.status.record` (7e) |
| `cp.requests` | PP → CP | requests to CP operations: `rating.stats.get` |
| `cp.responses` | CP → PP | CP's replies, including the acknowledgement of each `booking.outcome` and `payout.status` message |
| `cp.events` | PP → CP | `event.notification` publications; the channel is **created by CP** (PP-EVENT-U01) |

PP named `pp.requests`, `pp.responses`, `booking.outcome` and `payout.status`. `cp.requests`, `cp.responses` and `cp.events`
follow the same style; Group 11 confirmed them on 3 Dec. No `rs.{squad}.v1.` prefix: every message carries `schemaVersion` instead.

**Who creates the channels** _(Group 11's answer, 21 Dec)_: PP creates six (`pp.requests`, `pp.responses`,
`booking.outcome`, `payout.status`, `cp.requests` and `cp.responses`); **CP creates `cp.events`** itself, explicitly,
when its backend starts (PP-EVENT-U01). Automatic topic creation is off on PP's broker. Every topic has **one
partition** until the interview.

```jsonc
// Request envelope (sender → the target portal's requests topic)
{
  "schemaVersion": "1.0",
  "messageId": "string",       // unique per message; a repeat follows its operation's rule (see "Repeats"): a change and a rating request get the saved reply, PP runs a read again
  "correlationId": "string",   // chosen by the requester; the response echoes it (INT-U02)
  "operation": "string",       // e.g. "catalogue.search" — an operation name, not a topic
  "source": "sea:cp|sea:pp",  // Group 11's system names
  "target": "sea:cp|sea:pp",
  "sentAt": "date-time",       // our addition to Group 11's envelope (resends, debugging)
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
  "sentAt": "date-time",       // when the reply was sent
  "ok": "boolean",
  "data": {},                  // null when ok = false
  "error": {}                  // Error type (below) when ok = false, else null; the requester may resend (INT-U03)
}
```

**Resend and repeats** _(agreed with Group 11 at Squad Meeting 2, 11 Dec, and in their answers of 21 Dec; both directions)_

- The requester waits **5 s** for a reply. With no reply it resends up to **3 times**, waiting **1 s, 3 s and 9 s**
  between tries, and every resend keeps the same `messageId` and `correlationId`.
- After the last resend:
  - a **read** (city list, search, room list, review check, rating statistics) or a **quote** is dropped: the
    requester reports the partner as unavailable and ignores a late reply. For a quote, the customer has already been
    told to try again, which asks for a new quote with new ids, and an unused quote simply expires after 15 minutes;
  - a **booking, cancel, booking outcome, payout status or event request** is kept and retried **every 60 seconds for
    up to one hour**; after that a person from each team settles it. For a booking or a cancellation, CP counts this
    hour in sends (64 in all), so it pauses while CP's backend is off: the same message can still arrive later than an
    hour after the first send. PP recognises it by its `messageId` and `cpOrderId`, so nothing is booked or cancelled
    twice.
- **Event requests are the exception** (`event.favorited`): the only answer is `event.notification` on `cp.events`,
  and it can come later than the hour, because PP waits for CP's rating statistics to rank the providers (it retries
  those every 5 minutes, then every hour). CP accepts a late notification and uses it.
- **Repeats — changes** (quote, booking, cancel, event request): the receiver saves the `messageId`, a hash of the body
  and the reply it sent, for at least **7 days**. The same `messageId` again gets the saved reply. The same `messageId`
  with a **different body** is a conflict: the first one is kept and the repeat gets `INVALID_REQUEST`.
- **Repeats — reads** (city list, search, room list, review check): PP doesn't save these. A resend is run again and
  answered with the same `correlationId`; it changes nothing, and the reply carries current prices and availability.
- **CP's side:** a resent `rating.stats.get` gets the saved first reply, so PP resends the same ids only when a
  reply was lost. After a `REVIEW_READ_UNAVAILABLE` reply, a later fresh read needs a new `messageId` and `correlationId`. A `booking.outcome` or `payout.status`
  message is acknowledged with `recorded: true, duplicate: false` the first time and `recorded: true, duplicate: true`
  for a repeat with the same outcome ID and the same data; both mean "stop resending". The same outcome ID with
  **different data** is set aside for a person to check and answered with `INVALID_REQUEST` (the first one is kept).
- When a customer is waiting on the screen (search, room list, quote), CP stops waiting after the first 5 s and answers
  the browser `504 PARTNER_TIMEOUT` (CP's own choice; it does not change what PP does).

**Kafka access** _(agreed at Squad Meeting 2, 11 Dec; details from Group 11's answers, 21 Dec)_

- **Broker:** Group 11 runs `confluentinc/cp-kafka:8.3.3` in KRaft mode. During development each team runs its own
  broker; at the demo CP connects to Group 11's broker over the local network, at the address they send before the
  joint test.
- **Login:** PP creates CP's username and password and sends them privately. The login is **SASL/SCRAM-SHA-512**. Today
  the connection is `SASL_PLAINTEXT`; it moves to `SASL_SSL` with Group 11's CA certificate. CP keeps the protocol and
  the certificate in configuration, so the switch needs no code change.
- **On Kafka, the login and the topic permissions replace the shared header** (`X-Service-Auth`). Nothing else proves
  who is calling, and there are no partner REST calls.
- **Topic permissions:**

  | | Writes | Reads | Consumer groups |
  |---|---|---|---|
  | CP | `pp.requests`, `cp.responses` (and creates `cp.events`) | `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events` | `sea-cp`, or any group starting with `sea-cp.` |
  | PP | `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events` | `pp.requests`, `cp.responses` | `sea-pp.catalogue` and `sea-pp.booking` (two services read `pp.requests` and `cp.responses`) |

- **Joint test:** a temporary topic `test.cp-pp` that both logins can write and read, removed after the test. The test
  is done in two steps: the connection first (log in, send and read on `test.cp-pp`), then one full booking round trip
  (quote, booking, approval, outcome).

**Conventions** _(agreed with Group 11 — see the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md))_

- JSON field names in **`camelCase`** (squad convention, as Group 11). Enum values and error codes
  stay `UPPER_SNAKE`; CP's database columns stay `snake_case`.
- IDs are plain strings minted by their owner, with no `sea:…` prefix: PP mints `providerId`, `roomId`, `quoteId`,
  `bookingRef`; CP mints `customerId`, `cpOrderId`, `reviewId`. An ID never changes once issued.
  CP's ids (`customerId`, `cpOrderId`, `reviewId`, `eventId`) and PP's `providerId`, `roomId` and discount `packageId`
  are UUIDs, sent as lower-case text with hyphens (agreed 3 Dec; room and package ids since 21 Dec).
- Timestamps in ISO-8601, UTC (e.g. `2027-04-12T00:00:00Z`).
- Money as integer **minor units** + ISO-4217 currency code. **Every price is in `USD`**, in cents (`7000` = US$70.00),
  in both countries (Australia and Vietnam), with no conversion: search, quotes, payments and return payouts (agreed
  with Group 11, 21–22 Dec). **Premium** is fixed by the SRS at **USD 100/year** = `{ "amount": 10000, "currency":
  "USD" }`. Any card-side conversion is handled by the payment gateway.
- **Rounding:** PP rounds computed prices (discounts, totals) half-up to the cent.
- Auth: application JWT/JWE in `Authorization: Bearer <token>` for protected internal calls. Public/bootstrap and
  cookie-refresh operations follow their endpoint rules. Between the portals only the Kafka login and the topic
  permissions count (see *Kafka access*).
- **Fixed codes (Squad Meeting 2):** the frontend sends and receives codes and shows its own labels. New codes may
  be added later; existing codes are never renamed or removed. Room types `BUNK`, `SINGLE_TWIN`, `DOUBLE`; amenities
  `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` (four since 22 Dec); provider types `RESORT`, `HOTEL`,
  `MOTEL_HOSTEL`, `HOMESTAY`.

**Shared common types** _(agreed with Group 11, 3 Dec)_

**CP browser REST errors.** Use the Error object below with a safe message and a `details` array, empty when no field is involved. Endpoint-specific codes take precedence. For shared failures use the following defaults.

| Status and code | Meaning |
|---|---|
| 400 `VALIDATION_FAILED` | Invalid fields. Each detail identifies a field and issue. |
| 400 `MALFORMED_REQUEST` | The request could not be parsed (e.g. a path id or query value of the wrong type, a date that isn't a date). |
| 401 `ACCESS_TOKEN_INVALID` | No valid access token on a call that needs one, or a token CP can't verify. Sign in again. |
| 401 `ACCESS_TOKEN_EXPIRED` | The access token has expired. Refresh the session (`POST /auth/refresh`), then retry once. |
| 403 `CSRF_INVALID` | A write without a valid CSRF token, or with a missing or wrong `Origin` (sign-in and registration included). Load a fresh CSRF cookie (`GET /auth/csrf`) and retry once. |
| 403 `FORBIDDEN` | Signed in, but this role can't use the call (e.g. a CUSTOMER on an admin call). |
| 404 `NOT_FOUND` | No matching route or resource. |
| 405 `METHOD_NOT_ALLOWED` | Unsupported HTTP method. Include the `Allow` header. |
| 500 `INTERNAL_ERROR` | Unexpected server error. Omit internal exception details. |
| 429 `SEARCH_RATE_LIMITED` | More than 60 calls a minute from one address on `GET /cities`, `GET /search` and the room list together. `Retry-After` gives the seconds to wait. |
| 502 `PARTNER_UNAVAILABLE` | Provider Portal is unavailable, refused CP's own partner login, or sent an answer CP can't safely use (e.g. a quote that breaks the price rules in 7g). Never makes the customer sign in again. The review check has its own code: `REVIEW_ELIGIBILITY_UNAVAILABLE` (6a). |
| 504 `PARTNER_TIMEOUT` | Provider Portal didn't answer within 5 s while the customer waits (search, room list, quote, review check). |

In local `dev` runs only, a call can also answer `503 DEV_CUSTOMER_UNAVAILABLE` when the fake signed-in customer can't be
loaded. It never appears in a deployed build, so it is not in this table. Every response carries
`Cache-Control: no-store` (the security defaults), so browsers and proxies never keep account or booking data.

Spring can also return `MALFORMED_REQUEST` with the original 4xx status, such as 415 for unsupported media. A handler must preserve any required protocol headers. A browser client should tolerate an empty or non-JSON response from a proxy or failed content negotiation. Never infer that a mutation failed solely because the response could not be parsed.

```jsonc
// Error — JSON error responses
{
  "code": "string",            // machine code, e.g. "DUPLICATE_EMAIL"
  "message": "string",         // human-readable summary
  "details": [                 // always an array, [] when there are no field-level problems
    { "field": "string", "issue": "string" }
  ]
}

// Money
{
  "amount": "integer",         // minor units: cents (×100)
  "currency": "string"         // ISO-4217: "USD" for every price (rooms and Premium)
}

// Page — wraps list responses
{
  "items": [],                 // the rows
  "nextCursor": "string|null",// pass back to fetch the next page
  "total": "integer|null"      // total count where cheap to compute
}
```

**Money examples**

A Sydney room at US$78.00 per night

```json
{ "amount": 7800, "currency": "USD" }
```

A Ho Chi Minh City room at US$70.00 per night

```json
{ "amount": 7000, "currency": "USD" }
```

Annual Premium membership at US$100.00

```json
{ "amount": 10000, "currency": "USD" }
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
passport, password + repeat → new `customerId` and `PENDING_ACTIVATION` status (or `409 DUPLICATE_EMAIL` or `409 DUPLICATE_PHONE`).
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
  "countryOfResidence": "string",  // required · a two-letter code from GET /countries; anything else → 400 VALIDATION_FAILED, issue "invalid" (CP-REG-S04)
  "birthday": "date",                // required · ISO-8601; no age constraint (CP-REG-M04)
  "passportNumber": "string|null",  // optional · at most 32 characters (else 400, issue "too_long")
  "password": "string",              // required · >=8, 1 number + 1 special + 1 upper (CP-REG-M01)
  "repeatPassword": "string"        // required · must equal password
}
// Response 201 → { customerId, status } · Response 409 → Error "DUPLICATE_EMAIL" or "DUPLICATE_PHONE"; database uniqueness is authoritative (CP-REG-S02).
// Response 400 → "VALIDATION_FAILED" (details name each field) or "MALFORMED_REQUEST" (e.g. a birthday that isn't a date)
// Response 403 → "CSRF_INVALID" (no valid CSRF token, or a missing or wrong Origin)
// Response 429 → "AUTH_RATE_LIMITED" with Retry-After: more than 20 registrations a minute from one source. Nothing was
//   saved: keep the form, show the wait, and let the customer try again after it (never automatically).
// Response 503 → "AUTH_DEPENDENCY_UNAVAILABLE": a service CP needs is down and nothing was saved, or the account was
//   saved but the activation email could not be sent. A new try may then get 409 DUPLICATE_EMAIL; the customer asks
//   for a new activation email instead ([resend activation](#ep-activation-resend)).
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
{ "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "status": "PENDING_ACTIVATION" }
```

### <a id="ep-activate"></a>`GET /auth/activate?token=…`  · S
Activate via the emailed link; login is denied until activated (CP-REG-S03).

Email links target the configured FE `/activate?token=...` page. The page waits for an explicit Activate action before calling this GET through `/api`; route prefetch/render must not consume it. Token lifetime is 24 hours, one use; expiry at exactly the deadline is invalid. Atomically activate the account and invalidate its outstanding activation tokens before returning success; do not create a session automatically. Clear the FE token URL after a terminal result. Missing/malformed, unknown, expired, consumed or otherwise unusable token returns `400 ACTIVATION_TOKEN_INVALID`. An infrastructure failure answers `503 AUTH_DEPENDENCY_UNAVAILABLE`. More than 20 activation calls a minute from one source get `429 AUTH_RATE_LIMITED` with `Retry-After`, before the token is used: keep the token and let the customer try again after the wait, never automatically. On an ambiguous result, offer sign-in/checking the original link rather than declaring activation failed. Never log the token; use no-store/no-referrer and redact URL queries. The GET mutation is retained for compatibility and is not a guarantee against all link scanners. A new activation email is a separate call ([resend activation](#ep-activation-resend)).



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
{ "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "status": "ACTIVE" }
```

### <a id="ep-activation-resend"></a>`POST /auth/activation/resend`  · S
Send a new activation email when the first one never arrived or its link expired (CP-REG-S03). Without it, a customer
whose email failed is stuck: a new registration gets `409 DUPLICATE_EMAIL`.

**Protocol · direction:** REST · POST · `[Internal]` (no sign-in; CSRF and exact `Origin` as for registration)
**Data exchanged:** email → `202 Accepted`, always the same answer.
**Purpose:** Let a customer with a pending local account get a working activation link.
**SRS:** CP-REG-S03.

**Rules**
- **Always `202`, with no body**, whether the email belongs to a pending account, an active one, a Google-only one or
  none. The answer never tells who has an account.
- Only a **pending local** account (`PENDING_ACTIVATION`) gets an email. Its unused activation tokens stop working and a
  new one-use token is made, valid 24 hours as at registration; the `ACCOUNT_ACTIVATION` email is sent after the change
  is saved. Every other case sends nothing.
- **Order of work:** the call takes the account's lock (the same one activation and the cleanup use), checks the
  one-email-a-minute limit **before** invalidating anything, then replaces the token and saves the email request in the
  same transaction.
- **If the email fails after that:** the answer is still `202` (every accepted call looks the same). Notifications
  retries the email from its outbox; if it fails for good, the old link is already invalid and the customer simply asks
  again after a minute.
- **Limits:** 20 calls a minute per source in their own window (`429 AUTH_RATE_LIMITED` with `Retry-After`, refused
  before anything is looked up); and at most one email a minute per account: a call inside that minute still answers
  `202` and sends nothing.
- A pending account removed by the cleanup of never-activated registrations gets nothing either; the customer registers
  again.

**Schema**

```jsonc
// Request
{ "email": "string" }                // required · the email used at registration
// Response 202 — no body
// Response 400 → Error "VALIDATION_FAILED" (a missing or malformed email)
// Response 403 → Error "CSRF_INVALID" (no valid CSRF token, or a missing or wrong Origin)
// Response 429 → Error "AUTH_RATE_LIMITED" with Retry-After (nothing was looked up or sent)
// Response 503 → Error "AUTH_DEPENDENCY_UNAVAILABLE" (only when a service CP needs is down before anything was changed — try again)
```

**Example**

```json
// Request
{ "email": "liv.parker@example.com" }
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
`302` to the frontend result page with either a one-time `ticket` and `next` or a single allowed `error`.
**Purpose:** Prove the customer's Google identity on the server, then give the frontend a short-lived ticket it
exchanges for a CP session (`POST /auth/sso/session`) or a new account (`POST /auth/sso/register`).
**SRS:** CP-REG-U01, U02; CP-LOGIN-U01.

**Steps**

1. The frontend sends the browser to `GET /auth/sso/google`. CP creates a random `state`, OIDC nonce, browser binding and PKCE verifier.
   Store the bound flow in Auth Redis for 10 minutes before redirecting to Google with the nonce, state, S256 challenge and `scope=openid email profile`. Keep the verifier private.
2. Google sends the browser to `GET /auth/sso/google/callback`. CP atomically validates and consumes the browser-bound state before exchanging `code` (with the PKCE
   verifier and the client secret, which stays on the backend) for Google's tokens, and verifies the ID token
   (signature, `iss`, `aud`, `exp`, nonce and verified identity).
3. Look up Google's verified `sub` in `sso_identity`. A match selects LOGIN. A new subject requires verified email and no email conflict before REGISTER.
4. CP stores the verified identity, browser-binding digest and LOGIN or REGISTER purpose under a one-time ticket in Auth Redis
   for 10 minutes and redirects the browser to the frontend. Consume only on a matching exchange.

**Schema**

```jsonc
// GET /auth/sso/google — no parameters
// Response 302 → Location: https://accounts.google.com/o/oauth2/v2/auth?client_id=…&redirect_uri=…/auth/sso/google/callback
//                &response_type=code&scope=openid%20email%20profile&state=…&nonce=…&code_challenge=…&code_challenge_method=S256

// GET /auth/sso/google/callback — query parameters from Google
{ "code": "string", "state": "string" }     // or { "error": "string", "state": "string" } when the customer cancels at Google
// Response 302 → Location: {frontend}/auth/sso/result?ticket=…&next=LOGIN|REGISTER   (the frontend's sign-in result page)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_UNAVAILABLE (provider/Redis outage)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_FAILED                (cancelled at Google, bad state, or the ID token failed the check)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_ACCOUNT_CONFLICT (email in use, no ticket)
```

**Example**

```http
GET /auth/sso/google/callback?code=4/0AeanS0b...&state=st_7f3a9c
→ 302 Location: https://app.roomscanner.example/auth/sso/result?ticket=sso_01HQ9AB222&next=REGISTER
```

**Setup:** register the exact callback URI in Google Cloud before enabling the flow. The client
secret stays on the backend.

**Browser binding and failures (#41).** Bind state and ticket to the short-lived `__Host-rs-sso` browser cookie (HttpOnly, Secure, SameSite=Lax, Path=/, no Domain; set by `GET /auth/sso/google` for 10 minutes and renewed by the callback; it is not the refresh cookie). Validate and consume matching state atomically even on cancellation. Wrong-browser callbacks never consume valid state. Encode redirect parameters with a URI builder. The only failure values are `SSO_FAILED`, `SSO_UNAVAILABLE` and `SSO_ACCOUNT_CONFLICT`. Never forward raw provider errors or issue a ticket on failure. Capture the result in memory and immediately remove the entire query using `history.replaceState`. Reject missing, repeated, mixed or unexpected parameters. Suppress query logging and referrers. Do this before ordinary session restoration.

**Ticket exchange.** Serialize CSRF bootstrap, refresh, logout and exchange. Require an explicit account switch for an existing session. Validate the live ticket, browser binding and intended LOGIN or REGISTER purpose before atomic consumption. A mismatch leaves a valid record untouched. Use a fixed ten-minute lifetime and consume only once before database mutation. Restart Google sign-in after a consumed or uncertain result. Never trust a client role, account ID, membership or Google identity. New accounts use verified provider email without CP's local-email regex. Never auto-link by email. An expired activation link does not release the email or phone. The conflict remains until the daily Account cleanup commits. The callback cannot remove an account.

**Pending LOCAL registrations (#41, Sprint 4).** The [agreed cleanup policy](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/50#pullrequestreview-6336183735) applies only to a never-activated LOCAL CUSTOMER still in `PENDING_ACTIVATION`. Under the account lock, verify that at least one link was issued, all links expired, none were consumed and no identity, session or unrelated business record exists. Skip the account if any check fails. A later registration gets a new identity. Do not promise a release time from the expiry of a single link.

### <a id="ep-sso-register"></a>`POST /auth/sso/register`  · U
Register via **Google** SSO, prompt missing fields, **no local-password access**, no local email
validation (CP-REG-U01/U02). The frontend calls it when the sign-in result page gets `next=REGISTER`.
_(Account sharding, CP-REG-U03, is out of scope — see Level strategy.)_

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** the one-time `ticket` from the Google sign-in + the prompted fields (phone, country of residence, birthday)
→ `customerId`, `ACTIVE`,
`authMethod: "SSO"` + a CP session (access JSON + role, HttpOnly refresh cookie), so the customer is signed in straight away.
**Purpose:** Create a persistent SSO account via Google without a local password.
**SRS:** CP-REG-U01, U02.

**Schema**

```jsonc
// Request
{
  "ticket": "string",                      // one-time ticket from GET /auth/sso/google/callback (next=REGISTER)
  "phone": {                                // prompted · Google gives no phone number; validated as in POST /auth/register (CP-REG-M03)
    "callingCode": "string",              // required · e.g. "+84"
    "number": "string"                     // required · digits only, < 13 after the code
  },
  "countryOfResidence": "string",         // required country code
  "birthday": "date"                        // required
}
// Response 201 → { customerId, status, authMethod: "SSO", accessToken, tokenType, expiresIn, role }
//   the session fields are the same as in POST /auth/login
// Response 400: VALIDATION_FAILED before consumption permits correction with the same ticket until original expiry.
// Response 503: SSO_UNAVAILABLE; no automatic ticket retry after unknown/consumed outcome.
// Wrong-purpose or browser-binding mismatch: SSO_TICKET_INVALID without consuming a valid record.
// Response 401 → Error "SSO_TICKET_INVALID" (unknown, already used or older than 10 minutes — sign in with Google again)
// Response 409 → SSO_ACCOUNT_CONFLICT on an email race. Never link by email.
// Response 409 → DUPLICATE_PHONE with one phone detail. Rate-limit the preflight and check the bound REGISTER ticket before disclosing a conflict.
//   {"field":"phone","issue":"already_registered"} only after confirming the ticket is still live. Correct and resubmit before expiry.
//   {"field":"phone","issue":"restart_sso"} for a collision after consumption, including a database uniqueness race.
//   If the hint is missing or the result is uncertain, restart. A country invalidated after consumption gives 401 SSO_TICKET_INVALID.
// Response 409 → Error "SSO_ALREADY_REGISTERED" (this Google account already has a CP account — start a fresh Google flow; the consumed ticket cannot be reused)
```

**Example**

```json
// Request
{ "ticket": "sso_01HQ9AB222", "phone": { "callingCode": "+84", "number": "912345678" }, "countryOfResidence": "VN", "birthday": "2001-04-06" }
```

```json
// Response 201
{
  "customerId": "81d601d9-b891-5da1-be40-01c7def42b7a", "status": "ACTIVE", "authMethod": "SSO",
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "role": "CUSTOMER"
}
```

**To agree with PP:** nothing — internal only.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-REG-U03 — account shard key & placement.** ❌ Skip — requires account sharding; backend is a Medium
  modular monolith, so SSO and local registration are delivered without shard placement.

---

## §2. Customer login & session handling  `[Internal]`
SRS: CP-LOGIN-S01–S02, M01–M04, U01–U06. Purpose: authenticate and manage sessions. No partner.

**Browser session transport (coordinated #49/#58 migration):** access JWE remains memory-only and is sent as `Authorization: Bearer`. Login and both SSO exchanges set `__Host-rs-refresh` with HttpOnly, Secure, SameSite=Lax, Path=/ and no Domain; JSON never includes the refresh credential. Refresh reads/rotates that cookie with no request body. Each family expires absolutely 7 days after login; `expiresIn` is at most 900 seconds and cannot exceed family life. All auth/session responses use `Cache-Control: no-store`. An explicitly dev-only localhost HTTP cookie uses a different name. No access/refresh credential belongs in URLs, browser storage or logs. The existing short-lived activation/SSO query credentials have their separate binding, redaction and URL-cleanup rules.

Browser writes use the CSRF bootstrap/header above and exact trusted Origin. Serialize session-changing operations in one active tab; generation guards prevent stale response application and replay of another account's request but do not undo cookie writes. Unknown refresh outcome requires fresh sign-in, not automatic retry; only guaranteed pre-commit failures are explicitly retryable. A refresh 401 during restoration leaves a guest anonymous on public routes, prompting login only for protected routes. Preserve payment idempotency keys and re-read authoritative payment/order state after Stripe. Multi-tab coordination remains later work.

**Authentication failure/replay contract:** an authentication-layer `401 ACCESS_TOKEN_EXPIRED` permits at most one shared refresh and at most one replay of the original business request, only if rejected before its handler ran and its original session generation is still current. Preserve body and Idempotency-Key. `401 ACCESS_TOKEN_INVALID` is not refreshable. The only auth-endpoint exception is the bounded logout flow below. Never refresh or replay an SSO exchange, 403, 423 or 429 automatically. **One exception:** `403 CSRF_INVALID` is refused before the handler runs, so FE loads a new CSRF cookie and sends that request once more. This does not apply to an SSO exchange: its ticket works only once, so it is never sent again automatically. Never replay a business request after an ambiguous network outcome merely because auth recovered.

Startup sequence is GET `/auth/csrf`, then one POST `/auth/refresh`. A **refresh** 401 sets anonymous state; it is not an expected CSRF-bootstrap result. Public routes remain usable. Dependency failure leaves protected identity unresolved; unknown refresh commit/cookie outcome ends automatic restoration and requires explicit fresh sign-in. Client CSRF bootstrap and subsequent session writes use one coordinator.

### <a id="ep-csrf"></a>`GET /auth/csrf` · browser session bootstrap

**Protocol · direction:** REST GET · `[Internal]`, public, `Cache-Control: no-store`.
**Purpose:** force issuance of the CSRF cookie before browser writes; this does not sign in a user.
See the [#40 security plan](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/blob/dev/docs/security/40-security-plan.md) for decisions S1 and S5 on session credentials and the same-origin proxy.

```jsonc
// Response 200
{ "headerName": "string", "cookieName": "string" }
```

```json
{ "headerName": "X-XSRF-TOKEN", "cookieName": "XSRF-TOKEN" }
```

The backend uses Spring's CookieCsrfTokenRepository with the compatible SPA handler, forces deferred token issuance, and sets a host-only readable `XSRF-TOKEN` cookie (Secure in deployment, Path=/). FE copies the **plain cookie value**, not a masked request-attribute token, into `X-XSRF-TOKEN`. Login, successful SSO exchange and logout invalidate the previous CSRF state. Await a new bootstrap before the next browser write. This cookie is not the HttpOnly refresh credential. Missing/mismatched CSRF or untrusted Origin on browser writes returns `403 CSRF_INVALID` before business work. There are no partner REST callbacks: PP's messages, booking outcomes included, arrive over Kafka. The only write without CSRF is Stripe's exact webhook (`POST /webhooks/stripe`), which is checked by its signature.

### <a id="ep-login"></a>`POST /auth/login`  · S→M
Authenticate an activated local account by **email or phone** + password (CP-LOGIN-S01).

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** `identifier` (email or phone) + optional `callingCode` + `password` → `accessToken`
(JWS at Simplex, **JWE** at Medium) + HttpOnly refresh cookie (U02) + `role` (or `423` when locked).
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
// Response 200 → { accessToken, tokenType, expiresIn, role } · S: JWS, M: JWE (CP-LOGIN-S02/M01)
//   accessToken: short-lived, valid expiresIn seconds (900)
//   Set-Cookie: refresh credential, absolute family lifetime 7 days; rotated by POST /auth/refresh
// Response 423 → account locked: 5 fails / 60s, email+phone combined (CP-LOGIN-M02)
```

| HTTP / code | Meaning |
|---|---|
| 400 `VALIDATION_FAILED` | A missing or malformed `identifier` or `password`; a phone number without `callingCode` is reported on field `phone`. |
| 401 `INVALID_CREDENTIALS` | Unknown account, wrong password, disabled account, or password login against SSO-only account; generic message. |
| 403 `ACCOUNT_NOT_ACTIVATED` | Correct LOCAL password for PENDING_ACTIVATION, no active lock; no session and no password-failure increment. |
| 423 `ACCOUNT_LOCKED` | Fifth failed password in rolling `(now-60s, now]`, or active lock. `Retry-After` is integer remaining seconds; lock lasts 900 seconds from failure five and blocked requests never extend it. Email/phone attempts share the account counter. |
| 429 `LOGIN_RATE_LIMITED` | Before account lookup, admit up to 20 attempts per trusted source in a rolling 60 seconds. Reject excess with integer `Retry-After` seconds. Rejects do not change account counters. Register, activate and refresh each have their own window of the same size (`429 AUTH_RATE_LIMITED`), so a burst on one never uses up another. |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | Required dependency unavailable; no credentials issued and no password failure counted. |

Example lock response: `Retry-After: 900` with `{ "code": "ACCOUNT_LOCKED", "message": "Try again later", "details": [] }`. FE uses the header countdown, not a fixed 04:59. After automatic expiry a fresh failure window begins.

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
  "role": "CUSTOMER"
}
```

### <a id="ep-sso-session"></a>`POST /auth/sso/session`  · U
Log in with an existing Google-linked account (CP-LOGIN-U01). The frontend calls it when the sign-in result page
gets `next=LOGIN` (see [`GET /auth/sso/google`](#ep-sso-google)).

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** the one-time `ticket` from the Google sign-in → the same session as `POST /auth/login`
(application JWE + role, with HttpOnly refresh cookie).
**Purpose:** Turn a verified Google identity into a CP session without the browser ever holding Google's tokens.
**SRS:** CP-LOGIN-U01 (SSO app-JWE), U02.

**Schema**

```jsonc
// Request
{ "ticket": "string" }                  // one-time ticket from GET /auth/sso/google/callback (next=LOGIN)
// Response 200 → { accessToken, tokenType, expiresIn, role } — same as POST /auth/login
// Response 401 → Error "SSO_TICKET_INVALID" (unknown, already used or older than 10 minutes — sign in with Google again)
// Response 403 → Error "SSO_ACCOUNT_UNAVAILABLE" (disabled/non-SSO account; no session)
// Response 503 → Error "SSO_UNAVAILABLE" (dependency unavailable; no automatic ticket replay)
// Response 404 → Error "SSO_NOT_REGISTERED" (no CP account for this Google account — start a fresh Google flow; the consumed ticket cannot be reused)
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
  "role": "CUSTOMER"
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
**Response 204** ends the current session. Revoke the family in SQL first and invalidate in Auth Redis. Clear only the matching family cookie with its original attributes. A partial failure returns 503.

**Expired access on logout.** Pause socket recovery, hide protected data, discard pending business retries and ignore late protected responses. Only a pre-handler `401 ACCESS_TOKEN_EXPIRED` permits one queued refresh and one logout retry with the new bearer and freshly read CSRF cookie. Before returning that code verify JWE integrity, purpose and family against the refresh cookie. A mismatch returns `401 ACCESS_TOKEN_INVALID` and leaves cookies unchanged. An expired bearer cannot authorize logout. Abort if the session generation changes. A second 401 ends recovery.

**Unconfirmed sign-out.** If logout returns 503 or the response is lost, show an unfinished sign-out and keep protected data hidden. Allow explicit same-session cleanup with the same otherwise valid unexpired bearer after CSRF bootstrap. Even for a revoked family this path only repeats revocation and matching-cookie cleanup. A definite pre-commit refresh failure allows manual retry. An ambiguous refresh requires fresh sign-in. Never report successful logout based on local state alone.

### <a id="ep-refresh"></a>`POST /auth/refresh`  · U

**Protocol · direction:** REST · POST · `[Internal]`
**Data exchanged:** HttpOnly refresh cookie → `accessToken`, `tokenType`, `expiresIn`, `role` in JSON plus a rotated cookie; no JSON refresh credential.
**Purpose:** Keep a session alive without re-entering credentials; SSO sessions use the same flow.
**SRS:** CP-LOGIN-U01 (SSO app-JWE), U02 (access/refresh).

Short-lived access + longer-lived refresh tokens; access tokens carrying identity use JWE
(CP-LOGIN-U02). SSO (Google) login returns an application JWE with provider-derived identity + user id +
role (U01). Every refresh **rotates** the refresh token: the old one stops working, and reusing an old one
ends the whole login session, so the customer must log in again. Reuse revocation must commit before returning 401; never roll it back with an exception.

An ordinary same-family refresh validates Origin and CSRF and preserves the readable `XSRF-TOKEN`. If the framework clears it, issue its replacement in the refresh response. Read the current cookie for `X-XSRF-TOKEN` before replay. No second CSRF bootstrap is required for that replay.

**Refresh during sign-out or page restoration (#40, #44).** The client must distinguish a failed logout from a lost
refresh response. Reusing the old cookie after rotation can revoke the entire session.

| Result of `POST /auth/refresh` | Client action |
|---|---|
| 200 in the original session generation | Read the current CSRF cookie. During sign-out, retry logout once and keep protected data hidden. |
| 401 or a changed session generation | Stop recovery. Never send an old request under another session. |
| 429 `AUTH_RATE_LIMITED` | Refused before the cookie was used, so keep the session. FE never retries by itself; the customer may try again after `Retry-After`. Never treat it as an uncertain outcome. |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | CP sends it only when the rotation did not commit and the session is unchanged. The customer may retry by hand. |
| Timeout, lost reply, `503 REFRESH_OUTCOME_UNKNOWN` or another 503 (uncertain commit) | Stop refresh and request a fresh sign-in. Keep protected data hidden. |

CP sends `AUTH_DEPENDENCY_UNAVAILABLE` only for a verified failure before commit; when the commit is uncertain it answers
`503 REFRESH_OUTCOME_UNKNOWN`, and the client follows the uncertain-outcome row. On that path, stop background restoration and abort or settle the outstanding
refresh request before enabling a replacement sign-in. Ignoring stale JSON cannot prevent a late cookie write.
A failed logout itself still follows **Unconfirmed sign-out** above.

_(Shard routing U03/U04 and the login circuit breaker U06 are out of scope — see Level
strategy.)_

**Schema**

```jsonc
// Request
// No request body; refresh credential comes only from the HttpOnly cookie.
// Response 200 → { accessToken, tokenType, expiresIn, role }   // Set-Cookie rotates the refresh credential; JSON contains no refresh token
// Response 401 → Error "REFRESH_TOKEN_INVALID" (unknown, expired, revoked or already used; an already-used
//                token also ends its login session — log in again)
// Response 400 → Error "MALFORMED_REQUEST" (a request body was sent: refresh uses the cookie only)
// Response 403 → Error "CSRF_INVALID" (no valid CSRF token, or a missing or wrong Origin)
// Response 429 → Error "AUTH_RATE_LIMITED" with Retry-After (session unchanged; the customer may try again after the wait)
// Response 503 → Error "AUTH_DEPENDENCY_UNAVAILABLE" (nothing changed; retry by hand) or "REFRESH_OUTCOME_UNKNOWN"
//                (the outcome is unknown; sign in again, never resend the old cookie)
```

**Example**

```http
POST /auth/refresh
Cookie: __Host-rs-refresh=<opaque-refresh>; XSRF-TOKEN=<csrf>
X-XSRF-TOKEN: <csrf>

```

```json
// Response 200
{ "accessToken": "eyJhbGciOiJkaXIi...", "tokenType": "Bearer", "expiresIn": 900, "role": "CUSTOMER" }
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
  "birthday": "date",
  "passportNumberMasked": "string|null",
  "avatarUrl": "string|null"
}
```

**Example**

```json
{
  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
  "email": "liv.parker@example.com",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "birthday": "2001-04-06",
  "passportNumberMasked": null,
  "avatarUrl": "https://cdn.roomscanner.example/avatars/457dc4b2-c157-57ca-8516-15ec868bbb99.jpg"
}
```

Phone uniqueness is enforced after the same validation/canonical representation in registration and profile updates; do not treat the field name phone_e164 as proof of worldwide number normalization.

Birthday and passport are read-only. `passportNumberMasked` is explicit null when absent; otherwise return only the last four characters with preceding characters replaced by `•` (e.g. `•••••1234`), never ciphertext/full passport. Profile data is no-store and is not copied into token claims, partner data, header view models or persistent browser storage.

A signed-in account without a customer record gets `404 NOT_FOUND` from `GET` and `PUT /customers/me`.

### <a id="ep-profile-put"></a>`PUT /customers/me`  · S
Edit permitted fields incl. country of residence; respects identity rules + the SSO no-local-password
restriction (CP-PROFILE-S01).

**Protocol · direction:** REST · PUT · `[Internal]`
**Data exchanged:** changed fields (phone, country of residence) → the saved profile object.
**Purpose:** Let customers update their own contact info and see the saved values.
**SRS:** CP-PROFILE-S01.

**Schema**

```jsonc
// Request — partial update: only phone and countryOfResidence are editable. Empty object is a no-op. Reject null/unknown/non-editable fields with 400 VALIDATION_FAILED (a non-editable field gives issue "not_editable", also a sub-field of phone other than callingCode and number, reported as phone.<name>); duplicate phone is 409 DUPLICATE_PHONE. Commit all changes atomically.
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

**Upload rules (#58):** exactly one multipart part named `file`, with a file name, and no query string (otherwise `400 VALIDATION_FAILED`, issue `one_file_required`); JPEG/PNG only (no WebP/GIF/SVG/animation); the file name must end in `.png`, `.jpg` or `.jpeg` and agree with the bytes, else `415 UNSUPPORTED_FILE_TYPE` (send a real name, e.g. `avatar.jpg`, also for a cropped canvas image); max 5,242,880 file bytes and 6,291,456 total request bytes. Decode/verify content, MIME/extension consistency, positive dimensions no larger than 8,192 each and 16,000,000 total pixels. Apply orientation, centre-crop and resize to 256×256 JPEG; strip metadata. FE sends native FormData without forcing a JSON or multipart boundary header.

Errors: `400 VALIDATION_FAILED` for wrong shape; `413 FILE_TOO_LARGE`; `415 UNSUPPORTED_FILE_TYPE`; `422 INVALID_IMAGE` for corrupt/animated/oversized decoded image; `503 PROFILE_DEPENDENCY_UNAVAILABLE` when storage is unavailable, and also when two avatar uploads are already being processed (with `Retry-After: 1`: try again after a second). Missing/generic MIME is accepted only after signature and decoding confirm JPEG/PNG. The signed-in CUSTOMER is the sole owner; reject customer/object-key overrides.

Store a generated object key in SQL and the processed image in private RustFS. Return a browser-reachable signed GET URL valid 15 minutes, never internal Docker addresses or storage credentials. Upload object before atomically changing the profile pointer; failure keeps the previous pointer, and cleanup must not delete a concurrently referenced object. Signed URLs are not logged. Reconcile ambiguous upload results with GET profile. On image failure, FE may refresh the profile once per failure episode, then use fallback; reset only after successful image load or explicit retry.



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
{ "avatarUrl": "https://cdn.roomscanner.example/avatars/457dc4b2-c157-57ca-8516-15ec868bbb99.jpg" }
```

**To agree with PP:** nothing — internal only.

**Out of scope — skipped Ultimo** _(documented, not implemented)_

- **CP-PROFILE-U01/U02 — shard-persist & account migration** (persist edits in the correct shard; migrate
  the whole account when an edit changes its shard key). ❌ Skip — requires account sharding; profile edits
  simply persist and return the saved values.

---

## §4. Room search & room details  `[Internal → Partner]`
SRS: CP-SEARCH-S01–S03, M01–M03. Added 2026-12-11: the frontend needs these two calls, which were only written up as CP → PP calls.

### <a id="ep-search-rooms"></a>`GET /search` and `GET /providers/{providerId}/rooms`  · S→M
The CP frontend calls the CP backend with **the same fields as query parameters, and gets the same response** as PP's reply to the Kafka operation. The CP backend adds nothing of its own: it checks the request, asks PP over Kafka (`catalogue.search` / `catalogue.provider.get`) and returns PP's answer.

- **Schemas and examples:** [`Team12_API_Contract_External.md` §4](Team12_API_Contract_External.md#ep-search) (`catalogue.search`) and [§4 room list](Team12_API_Contract_External.md#ep-provider-rooms) (`catalogue.provider.get`). They are not copied here, so there is only one version to keep up to date.
- **Query parameters:** list filters (`providerTypes`, `roomTypes`, `amenities`) may be sent comma-joined
  (`roomTypes=BUNK,DOUBLE`) or repeated (`roomTypes=BUNK&roomTypes=DOUBLE`); empty entries are ignored, so
  `providerTypes=,` means no filter.
- **Errors:**
  - CP checks first: a blank `cityId`, a missing `checkIn` or `checkOut`, or a `pageSize` other than 20 →
    `400 VALIDATION_FAILED`, naming the field.
  - **One code for "fix your input" (decided 23 Dec):** when PP answers `INVALID_REQUEST` (a past check-in, more than
    30 nights, a bad cursor), CP answers `400 VALIDATION_FAILED` too, keeping PP's field details.
  - PP's `NOT_FOUND` (an unknown provider on the room list) → `404 NOT_FOUND`.
  - PP unavailable, or refusing CP's partner login → `502 PARTNER_UNAVAILABLE`, so the customer is never asked to sign
    in again. If PP doesn't answer within **5 s**, CP answers `504 PARTNER_TIMEOUT` straight away (the customer is
    waiting on the screen), the same code as for quotes ([7g](#ep-orders)).
- **Order:** the frontend shows the providers in the order PP returns them and never re-sorts them, so pages never repeat or skip a provider.
- **No room count:** search and room lists carry no room count or guest count. The customer picks a room, then enters the number of rooms, adults and children, which go into the quote ([7g](#ep-orders)).
- **Guest access.** Allow `GET /cities`, `GET /search` and `GET /providers/{providerId}/rooms` without signing in, limited to
  **60 calls a minute per address** across the three (every caller counts, signed in or not); more →
  `429 SEARCH_RATE_LIMITED` with `Retry-After`. CP supplies the partner login on the server. Require CUSTOMER sign-in to
  fetch rating statistics or start checkout.

---

## §5. Premium membership — internal endpoints
SRS: CP-SUB-S01/S02, CP-EVENT-S01/M01. Internal purchase + event admin/favorites.

> Partner exchanges for this feature — **Event → provider suggestions** and **Premium room discount** — are in `Team12_API_Contract_External.md` §5.

### <a id="ep-subscriptions"></a>5a. Premium subscription  `[Internal]`  · S
`POST /subscriptions` — buy the $100/yr Premium via a third-party payment sandbox; activate only on
success; persist period and expire at annual end (CP-SUB-S01/S02). The customer pays on **Stripe's hosted checkout
page**, as for a booking (7b). Premium is activated only when Stripe confirms the payment to CP's server (7i).

**Protocol · direction:** REST · POST · `[Internal]` (+ `GET /subscriptions/me`)
**Data exchanged:** no body (Idempotency-Key header) → `PENDING_PAYMENT` purchase + Stripe `checkoutUrl`. After the
webhook: `PREMIUM` tier + `activeFrom`/`activeTo`, read with `GET /subscriptions/me`.
**Purpose:** Sell and activate the annual Premium membership and expose its status.
**SRS:** CP-SUB-S01, S02.

**Schema**

```jsonc
// POST /subscriptions
// Header: Idempotency-Key: <uuid> — required. The browser preserves this purchase key on retry.
//         CP derives a stable Premium payment-attempt key from it and forwards the derived key to Stripe.
//         Reuse the existing purchase and Checkout Session when available.
//         Missing → 400 VALIDATION_FAILED (field Idempotency-Key, issue "required"); not a UUID → issue
//         "invalid_format"; a key another customer already used → issue "already_used" (use a new key).
// Request — no body (the price is fixed: USD 100/year)
// Response 201
{
  "subscriptionId": "string",
  "purchaseStatus": "PENDING_PAYMENT|PAID|FAILED", // PAID or FAILED only when this key's purchase has already finished
  "checkoutUrl": "string|null",          // Stripe's hosted checkout page — send the browser here; null for a finished purchase
  "checkoutExpiresAt": "date-time|null"  // planned closure after 30 minutes. Wait for a confirmed unpaid expiry before reporting FAILED; null for a finished purchase
}
// The same key again on a purchase that has already finished (decided 22 Dec) answers 201 with its real status and
// no checkout page: there is nothing to pay. Go to the result page (or read GET /subscriptions/me).
// A customer who is already Premium may buy again: the new year starts when the current one ends.
// Response 409 → Error "PAYMENT_IN_PROGRESS": another purchase of this customer is still PENDING_PAYMENT.
//   - CP has recorded its checkout link: it blocks until the payment result is known (paid, or Stripe confirms the
//     page expired unpaid). A past checkoutExpiresAt alone proves nothing: a late webhook can still report a payment.
//   - CP has recorded no checkout link (for example, Stripe's answer was lost): it blocks for 35 minutes from its
//     creation. After that it is closed as FAILED with failureReason "checkout_not_opened", and the new purchase starts.
//   Read GET /subscriptions/me.
// Resume only with that purchase's original key. If it was lost, show the pending state and offer Check again.
// The original key again: if CP has saved the Stripe page, it gives that page again, at any time while the page is open.
// If CP has saved none, the key can still open one until 3 minutes after the first try. After that it ends the purchase as
// FAILED ("checkout_not_opened"), without a page: nothing was paid, and a new key can start another one at once.
// Response 502 → PAYMENT_GATEWAY_UNAVAILABLE when Checkout cannot be reached or confirmed.
// Recheck GET /subscriptions/me. Retry this same purchase explicitly with the original key only.
// Reconcile any uncertain Session before another purchase. A 502 does not establish payment failure.
// Stripe sends the browser back to {frontend}/premium/result, or to {frontend}/premium/result?cancelled=true when the
// customer leaves Stripe's page. Match lastPurchase.subscriptionId to this account's saved subscriptionId before
// using the result. Missing or mismatched IDs leave this purchase unresolved. See 7b for recovery.
// For a matching PENDING_PAYMENT, use the bounded checks in 7b. The browser returning from Stripe is
// never taken as proof of payment.

// GET /subscriptions/me — Response 200
{
  "membershipTier": "STANDARD|PREMIUM",
  "activeFrom": "date|null",       // last paid period start (UTC date); null only when never Premium
  "activeTo": "date|null",         // last paid period end (UTC date), retained with STANDARD after expiry; after a renewal, the end of the latest paid year
  "pricePaid": {},                  // Money — always { 10000, "USD" } (USD 100/year, CP-SUB-S01); null when not Premium
  "paymentRef": "string|null",       // current paid period only, null when STANDARD
  "lastPurchase": {                 // latest purchase for this customer, null if none
    "subscriptionId": "string",
    "purchaseStatus": "PENDING_PAYMENT|PAID|FAILED",   // PENDING_PAYMENT until Stripe's webhook (7i) settles it
    "failureReason": "string|null"  // exact gateway cause when FAILED; "checkout_not_opened" when CP never recorded a checkout link
  }
}
```

**Example**

```json
// POST /subscriptions · Idempotency-Key: 6f1c2a9e-1b7d-4c3e-9a51-2f0d8c7b4e10 — Response 201
{
  "subscriptionId": "759f8c90-9a4f-5097-8b93-3f89ae106353", "purchaseStatus": "PENDING_PAYMENT",
  "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_b5C6d7E8...", "checkoutExpiresAt": "2026-11-21T09:30:00Z"
}
```

```json
// GET /subscriptions/me — Response 200, after Stripe's webhook confirmed the payment
{
  "membershipTier": "PREMIUM", "activeFrom": "2026-11-21", "activeTo": "2027-11-21",
  "pricePaid": { "amount": 10000, "currency": "USD" }, "paymentRef": "pi_01HQsub01",
  "lastPurchase": { "subscriptionId": "759f8c90-9a4f-5097-8b93-3f89ae106353", "purchaseStatus": "PAID", "failureReason": null }
}
```

**Expired period with a new purchase pending.** The last paid dates remain visible. The current tier determines
access. Compare the full saved `subscriptionId` for the current account with the returned ID. A return for the
previous purchase in the example above must not display the new purchase as its own.

```json
// GET /subscriptions/me after the previous period expired and a new Checkout started
{
  "membershipTier": "STANDARD", "activeFrom": "2026-11-21", "activeTo": "2027-11-21",
  "pricePaid": null, "paymentRef": null,
  "lastPurchase": { "subscriptionId": "759f8c90-9a4f-5097-8b93-3f89ae106354", "purchaseStatus": "PENDING_PAYMENT", "failureReason": null }
}
```

The server checks current paid-period entitlement on every Premium-only request. A token/front-end status never grants Premium. FE re-reads `/subscriptions/me` after Stripe, on reload and after `403 PREMIUM_REQUIRED`; date-only activeTo is not an exact browser-local expiry timestamp.

**Favourite removal:** DELETE requires a signed-in CUSTOMER and ownership, not active Premium; absent favourite still returns 204. Listing/creating favourites requires current Premium. `GET /events/favorites?cursor=...` lists this customer's favourites across cities using the same Page<Event> shape; `isFavorite` is true on every returned item. No extra city/from filters are promised for that endpoint.

### <a id="ep-events"></a>5b. Event admin & favorites  `[Internal]`  · S→M
- `POST /admin/events` (admin only) — create a regional event with its information and location (CP-EVENT-S01).
- `PUT /admin/events/{eventId}` (admin only) — **manage** an event: edit its fields or cancel it
  (`status: "CANCELLED"`). Send the `version` you last read; a stale one gets `409 VERSION_CONFLICT`. Events are
  cancelled, never hard-deleted, so favorites and sent notifications keep their reference. A changed `startsAt`
  re-schedules the favorites' 2-month notification (CP-EVENT-U03).
- `GET /events/favorites` — same Page<Event> shape and pagination as `GET /events`, restricted to this customer's favourites; **active Premium only**.
  It lists **every** favourite in every city, including cancelled and ended events, each with its `status`, ordered by
  `startsAt` (decided 23 Dec), so the customer sees what happened to an event they saved.
- `GET /events` — list published events. **Active Premium only** (`403 PREMIUM_REQUIRED` otherwise).
  Include ongoing and upcoming events and order them by `startsAt` ascending. The optional `from` is an instant.
  Include an event when `endsAt > from`, using the server's current instant if `from` is absent. An event ending
  exactly at the cutoff is excluded. For example, an event from 09:00 to 11:00 UTC is visible at 10:00 UTC
  and drops out at 11:00 UTC. Favouriting an ongoing event sets `notifyAt` to now (CP-EVENT-U03). Pages hold 20
  events; `total` is always `null` (the pages load more by cursor and never show a count). A `cursor` CP didn't issue →
  `400 VALIDATION_FAILED`; a `from` that isn't an instant → `400 MALFORMED_REQUEST`.
- `GET /cities` — CP's own copy of **PP's city list** (id, name, country, time zone), seeded with the agreed cities and synced from PP over Kafka (`catalogue.cities.list`, decided 23 Dec); used to pick an event's city
  and by the search UI; the same `cityId`s are used with PP.

- `POST /events/{eventId}/favorite` — active-Premium only; favorites are **events**, not cities
  (CP-EVENT-M01). Favoriting an event twice returns the existing favorite.
  An unknown or cancelled event returns `404 EVENT_NOT_FOUND`. Do not create a favourite in either case. An event that
  has already ended but is still published can be favourited: `notifyAt` is then now, and no suggestion is sent
  because the event is over.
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
  "name": "string",                 // required · at most 200 characters
  "cityId": "string",               // required · from GET /cities; same id PP uses, e.g. "VN-VTR"
  "location": "string",              // required · venue / address within the city, at most 300 characters
  "startsAt": "date-time",          // required · ISO-8601 UTC
  "endsAt": "date-time",            // required · ISO-8601 UTC, after startsAt — tells CP when an event is ongoing (CP-EVENT-U03)
  "description": "string|null"       // optional · at most 4000 characters; left out = saved as empty text
}
// Response 201 → Event (status "PUBLISHED", version 1)
// Response 400 → Error "VALIDATION_FAILED", naming the field: issue "required" (missing or blank), "too_long",
//   "unknown_city" (a cityId CP doesn't know), "must_be_after_startsAt" (endsAt not after startsAt)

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
// Response 400 → Error "VALIDATION_FAILED" as for POST, plus a missing version (issue "required")
// Response 403 → Error "FORBIDDEN" (not an admin) · Response 404 → Error "EVENT_NOT_FOUND" (no such event)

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
  "isFavorite": "boolean"           // only in GET /events and GET /events/favorites (true there) — has the caller favorited it; left out of the admin responses
}

// GET /events — Response 200 → Page of Event (published only)
// Optional cityId, from (ISO-8601 instant) and cursor. Omit from to use server time.
// GET /events/favorites — same response shape, optional cursor only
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
// Response 404 → Error "EVENT_NOT_FOUND" for an unknown or cancelled event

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
  "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "version": 1, "name": "Hùng King's Temple Festival",
  "cityId": "VN-VTR", "timeZone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ",
  "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED"
}
```
_(`startsAt` 2027-04-11T17:00Z = 12 April 00:00 in Vietnam, matching the SRS example.)_

```json
// PUT /admin/events/2bff4741-5548-5c50-8846-5fd48e114218 — Request (move the location; version 1 was last read)
{ "version": 1, "location": "Hùng Temple, Phú Thọ (main gate)" }
```

```json
// GET /events?cityId=VN-VTR — Response 200
{
  "items": [
    { "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "version": 2, "name": "Hùng King's Temple Festival",
      "cityId": "VN-VTR", "timeZone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ (main gate)",
      "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
      "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED", "isFavorite": false }
  ],
  "nextCursor": null, "total": null
}
```

```json
// POST /events/2bff4741-5548-5c50-8846-5fd48e114218/favorite — Response 201 (favorited on 20 Jan; the event is more than
// 2 months away; it starts 12 Apr, so the notification is due at 00:00 Hồ Chí Minh time on 11 Feb)
{
  "favoriteId": "6859f622-f58c-516c-8bcb-deb1aa3f8e46", "eventId": "2bff4741-5548-5c50-8846-5fd48e114218",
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

---

## §6. Customer reviews — internal CRUD  `[Internal]`
SRS: CP-RATING-S01–S04, M01/M02. CP owns reviews (Primary Resource); customers write/list/edit/archive.

> The **rating-statistics** service CP supplies to PP, and the **review-eligibility** check CP asks PP for, are in `Team12_API_Contract_External.md` §6. Our own provider page reads the same rating statistics: see [Provider page — rating statistics](#ep-provider-rating) below.

### <a id="ep-reviews"></a>6a. Review CRUD  `[Internal]`  · S→M
Create from the **first day** of the booked stay; eligibility uses PP booking info (CP-RATING-S01).
Validate the client fields, then ask PP to check the requested `bookingRef` against the **signed-in customer's ID** (`Team12_API_Contract_External.md` §6c). Ignore unrelated replies and keep the original deadline.

**CP handling for POST /reviews**

| Result | CP response |
|---|---|
| Missing or invalid input | `400 VALIDATION_FAILED` before calling PP |
| PP times out | `504 PARTNER_TIMEOUT` |
| PP returns `NOT_FOUND` for this booking | Generic `404 NOT_FOUND` |
| PP is unreachable, returns another error or supplies malformed or inconsistent evidence | `502 REVIEW_ELIGIBILITY_UNAVAILABLE`. Never expose the raw reply or trigger customer login or refresh for a PP credential failure. |
| Valid `eligible: false` decision | `403 REVIEW_NOT_ELIGIBLE`. Use `field: "bookingRef"` with issue `STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED` or `NOT_OWNER`. Keep the message generic. |
| Valid `eligible: true` decision for a different provider than the client submitted | `400 VALIDATION_FAILED` with `field: "providerId"` and `issue: "booking_provider_mismatch"`. Do not disclose the expected ID. |

For `eligible: true`, verify that PP's `bookingRef` matches the requested booking, `customerId` matches the signed-in customer and `providerId` identifies a valid PP provider. A missing or mismatched booking or customer is inconsistent evidence. An "eligible" answer must also match CP's own confirmed booking (owner, provider, check-in date and property time zone), and both `checkedAt` and CP's own clock must have reached the first stay day. A "not eligible" answer needs all the §6c fields too, with one of the four reasons, and `STAY_NOT_STARTED` must fit the dates: a complete refusal is a `403`, an incomplete one a `502`. Only after these checks, use **PP's verified provider ID** to select the shard and store the review with its eligibility evidence. No rejected request may create a review or update rating statistics.

For PUT and DELETE, look up the active review for the signed-in customer before checking the version or changing data. `404 REVIEW_NOT_FOUND` covers an unknown, archived or other customer's review. Only a stale edit of an owned active review returns `409 VERSION_CONFLICT`.

**Example of an ineligible stay**

```json
{
  "code": "REVIEW_NOT_ELIGIBLE",
  "message": "This booking cannot be reviewed.",
  "details": [{ "field": "bookingRef", "issue": "STAY_NOT_STARTED" }]
}
```

Feedback option codes (18, by subcategory + star group) are listed in the **Feedback option catalogue** in `Team12_API_Contract_External.md` §6.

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
  "bookingRef": "string",           // CP asks PP to verify this stay for the signed-in customer
  "overall": "integer",              // 1..5, entered independently, no presets (CP-RATING-S02)
  "comment": "string|null",          // optional, <= 1000 words (CP-RATING-S03)
  "subcategories": {                 // M: CP-RATING-M01/M02
    "service":      { "stars": "integer", "feedbackOptions": ["string"] }, // all three required; stars 1..5; 0–2 codes from the matching star group
                                     // (feedback catalogue). A code from another star group → 400 VALIDATION_FAILED
    "friendliness": { "stars": "integer", "feedbackOptions": ["string"] },
    "room":         { "stars": "integer", "feedbackOptions": ["string"] }
  }
}
// Response 201 → Review (version 1)
// Response 400 → Error "VALIDATION_FAILED" if providerId differs from the eligible booking's provider
// Response 403 → Error "REVIEW_NOT_ELIGIBLE" with the bookingRef issue shown above
// Response 404 → Error "NOT_FOUND" for an unknown booking
// Response 409 → Error "REVIEW_EXISTS" (one active review per booking)
// Response 502 → Error "REVIEW_ELIGIBILITY_UNAVAILABLE" · 504 → "PARTNER_TIMEOUT" when PP's check fails or doesn't answer in 5 s

// PUT /reviews/{reviewId} — Request · own review only; send the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {}                // same shape as POST; when sent, all three subcategories are replaced
}
// Response 200 → Review (version + 1) · 409 → Error "VERSION_CONFLICT" (edited elsewhere — reload and retry)

// PUT and DELETE → 404 REVIEW_NOT_FOUND when the caller has no active review with this ID
// DELETE /reviews/{reviewId} — own review only · Response 204
// The review moves to the archive: it leaves GET /reviews/me and the rating statistics (CP-RATING-S04)

// GET /reviews/me?cursor= — Response 200 → Page of Review (active reviews only), newest first
// Response 400 → Error "INVALID_CURSOR": not a cursor of this customer, or older than 15 minutes. Start again from the first page.

// All four calls → 503 "REVIEW_READ_UNAVAILABLE" when CP can't reach the database that holds the review. Never shown as an
// empty list. After a write, read GET /reviews/me before trying again: the change may already be saved.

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
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "17-3f9a0b27c4e1",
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
  "reviewId": "be5befb8-9cda-5131-8b0a-3a8dbce296bd", "version": 1, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "17-3f9a0b27c4e1",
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
// PUT /reviews/be5befb8-9cda-5131-8b0a-3a8dbce296bd — Request (raise Overall; version 1 was last read)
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
    { "reviewId": "be5befb8-9cda-5131-8b0a-3a8dbce296bd", "version": 2, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "17-3f9a0b27c4e1",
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

### <a id="ep-provider-rating"></a>Provider page — rating statistics  `[Internal]`  · M
The provider page shows the provider's rating statistics and newest comments. CP owns and calculates this data
(Primary Resource, CP-RATING-M03), so the frontend reads it from our own backend over REST. It uses the **same
endpoint and response** as the rating-statistics service CP supplies to PP (`Team12_API_Contract_External.md` §6b); no Kafka and nothing from PP.

**Protocol · direction:** REST · GET · `[Internal]` CP frontend → CP backend
**Endpoint:** `GET /providers/{providerId}/rating-stats` (+ optional `scope`, `commentsCursor`, `commentsLimit` 1–20/default 20; same semantics/errors as External §6b)
**Data exchanged:** `providerId` → Overall + Service/Friendliness/Room averages and counts, the percentage per
preset feedback option, `totalReviews`, and up to commentsLimit newest comments with `commentsCursor`.
**Purpose:** Show a provider's ratings and recent comments on the provider page (frontend Provider and Rating modules).
**Auth:** CUSTOMER JWE (`Authorization: Bearer …`) for the frontend. Guests can search and browse rooms and see a sign-in prompt for ratings. Skip the ratings request until signed in. PP doesn't
use this path: it asks over Kafka with `rating.stats.get` (External §6b).
**SRS:** CP-RATING-M03, U02.

- For a fresh read, Review opens a read-only snapshot on the provider's shard and reads `statistics_version`
  before looking up aggregates in Cache Redis (`rating:{provider_id}:{statistics_version}`, 60 s TTL).
  Read requested comments and compute any missing aggregates on that same snapshot. Exclude archived reviews.
- If Redis is unavailable, compute on the shard. If the shard is unavailable, or the stored data can't be trusted, the response is `503 REVIEW_READ_UNAVAILABLE`
  even if an earlier result is cached. See [the rating read plan](../review/36-rating-read-plan.md) for CP-RATING-U02 and CP-RATING-S04.
- The response shape is the one agreed with PP and does not change for this caller. If the provider page ever needs
  more per review (for example each review's subcategory stars), that goes in a separate internal endpoint, not here.

**Example**

All scopes selected, provider with no active reviews (all configured feedback options remain present):

```json
{
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "overall": {
    "average": null,
    "count": 0
  },
  "subcategories": {
    "service": {
      "average": null,
      "count": 0,
      "feedback": [
        {
          "optionCode": "SERVICE_LOW_1",
          "label": "Service was slow",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "SERVICE_LOW_2",
          "label": "Services were unreliable",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "SERVICE_MID_1",
          "label": "Service was adequate",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "SERVICE_MID_2",
          "label": "Service could be more consistent",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "SERVICE_HIGH_1",
          "label": "The food is delicious",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "SERVICE_HIGH_2",
          "label": "The services are highly convenient and efficient",
          "count": 0,
          "percent": 0
        }
      ]
    },
    "friendliness": {
      "average": null,
      "count": 0,
      "feedback": [
        {
          "optionCode": "FRIENDLINESS_LOW_1",
          "label": "Staff were unwelcoming",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "FRIENDLINESS_LOW_2",
          "label": "Staff were unhelpful",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "FRIENDLINESS_MID_1",
          "label": "Staff were polite",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "FRIENDLINESS_MID_2",
          "label": "Help was available when requested",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "FRIENDLINESS_HIGH_1",
          "label": "Staff were welcoming",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "FRIENDLINESS_HIGH_2",
          "label": "Staff went out of their way to help",
          "count": 0,
          "percent": 0
        }
      ]
    },
    "room": {
      "average": null,
      "count": 0,
      "feedback": [
        {
          "optionCode": "ROOM_LOW_1",
          "label": "Room cleanliness needs improvement",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "ROOM_LOW_2",
          "label": "Room facilities were poorly maintained",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "ROOM_MID_1",
          "label": "Room met basic needs",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "ROOM_MID_2",
          "label": "Room comfort was adequate",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "ROOM_HIGH_1",
          "label": "Room was clean and comfortable",
          "count": 0,
          "percent": 0
        },
        {
          "optionCode": "ROOM_HIGH_2",
          "label": "Room facilities were well maintained",
          "count": 0,
          "percent": 0
        }
      ]
    }
  },
  "totalReviews": 0,
  "comments": [],
  "commentsCursor": null
}
```

---

## §7. Booking — internal endpoints  `[Internal]`
SRS: CP-BOOK-S01/S02, CP-MONEY-M01–M03, CP-SUB-S01. The customer-facing booking calls (start checkout, cancel,
the booking list, one order) and the Stripe webhook.

> **Quote, payment, booking create, cancellation and booking outcomes** (CP↔PP) are in `Team12_API_Contract_External.md` §7.
> The calls below are how the frontend starts them: `POST /orders` → 7a quote · `POST /payments` (7b) → Stripe's checkout
> page → 7c booking · `POST /orders/{orderId}/cancel` → 7d. Stripe confirms every payment result through
> `POST /webhooks/stripe`, and `GET /orders/{orderId}` (7j) shows it to the customer.
> For `502 PAYMENT_GATEWAY_UNAVAILABLE` on `POST /payments`, check the order and reuse the original Idempotency-Key for that attempt. See [§7b](Team12_API_Contract_External.md#ep-payments).

### <a id="ep-bookings-me"></a>7f. Booking display groups  · S
`GET /bookings/me` groups bookings as **Pending & Active**, **Not Reviewed**, **Past** (CP-BOOK-S02).

**Protocol · direction:** REST · GET · `[Internal]`
**Data exchanged:** bearer token → bookings split into `pendingActive` / `notReviewed` / `past`. Draft orders (no
confirmed payment yet) are never listed. Inside each group: Pending & Active by check-in, soonest first; Not Reviewed
and Past by check-out, latest first.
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
// reviewId=null alone never proves review eligibility; a missing bookingRef cannot be used to create a review.
// Response 503 → Error "REVIEW_READ_UNAVAILABLE": the customer has a stay that already started, and CP can't read its
// review data. It is never shown as "not reviewed"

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
  "cancellationStatus": "REQUESTED|REJECTED|null",  // the latest cancellation (7h); REJECTED = PP refused it, the booking keeps its status
  "reviewId": "string|null"             // current active review id; null after archive or when none exists
}
```

**Example**

```json
// Response 200
{
  "pendingActive": [
    { "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "17-3f9a0b27c4e1", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
      "providerName": "Saigon Garden Homestay", "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14",
      "quantity": 1, "total": { "amount": 12600, "currency": "USD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": null }
  ],
  "notReviewed": [
    { "orderId": "8bb8dc82-b28e-57f5-a404-5649c49e05d2", "bookingRef": "05-2b7e6a1c3d03", "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428",
      "providerName": "Muong Thanh Hotel", "roomName": "Superior Double", "checkIn": "2027-01-01", "checkOut": "2027-01-03",
      "quantity": 1, "total": { "amount": 9200, "currency": "USD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": null }
  ],
  "past": [
    { "orderId": "c221b465-43c1-5abc-b51b-a3ea34a880e4", "bookingRef": "12-8c1d4e2f9a01", "providerId": "09276ace-c4b5-50f0-8028-9d84632def01",
      "providerName": "Bondi Beach House", "roomName": "Ocean Double", "checkIn": "2026-09-01", "checkOut": "2026-09-04",
      "quantity": 1, "total": { "amount": 36900, "currency": "USD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": "c6aca201-f062-5112-9449-25527205f296" }
  ]
}
```

### <a id="ep-orders"></a>7g. Start checkout — quote + draft order  `[Internal]`  · M
`POST /orders` — the customer has chosen a room, dates, quantity and tourist counts. CP asks PP for the quote
(7a) and creates its own **draft order** holding it, so the customer sees the exact price before paying.
A draft reserves no rooms. CP sends the booking request only after successful payment (7b → 7c).
After `expiresAt`, stop offering payment on the quote and check the existing order (7j).
Offer a replacement order only when CP confirms no attempt started or the attempt failed, with no unresolved creation.
An expired `DRAFT` can still have a pending payment. A successful payment follows the existing order through 7c and 7e.

**Frontend terms:** the frontend's "booking draft" is this draft order (`orderId`, total, `expiresAt`). Its
"booking order" is the booking CP sends to PP after the payment (7c, `booking.create`).

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend (CP then asks PP for the quote over Kafka,
`booking.quote.create` (7a), waiting up to 5 s for the correlated reply)
**Data exchanged:** provider id, room id, dates, quantity, adult/child counts → `orderId` + `DRAFT` + price (subtotal,
discount, total) + property time zone + `expiresAt`. The customer and the membership tier come from the access
token and the Premium module, never from the request.
**Purpose:** Fix the exact amount to pay and give the payment (7b) an `orderId` to charge.
**SRS:** CP-BOOK-S01, S02 (quantity ≤ adults + children), CP-MONEY-M01 / PP-DISCOUNT-S02.

**Schema**

```jsonc
// POST /orders — Request · every field is required
{
  "providerId": "string",              // not blank; from the search result; CP passes it to PP in the quote (7a)
  "roomId": "string",                  // not blank
  "checkIn": "date",
  "checkOut": "date",                  // after checkIn
  "quantity": "integer",               // >= 1, and quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",                 // >= 1
  "children": "integer"                // >= 0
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
// Response 400 → Error "VALIDATION_FAILED" when a rule above is broken (details name the field: checkOut, quantity, …),
//   and also when PP answers INVALID_REQUEST (one code for "fix your input", as in §4)
// Response 404 → Error "NOT_FOUND" (PP doesn't know the provider or room)
// Response 409 → Error "INSUFFICIENT_AVAILABILITY" (from PP's quote)
// Response 502 → Error "PARTNER_UNAVAILABLE" (PP unavailable, or a quote CP can't safely save: for another provider or
//   room, missing or mixed amounts, a total that isn't subtotal − discount, an unknown currency or time zone, a quote id
//   already used, a discount for a Standard customer, missing room names). Nothing is saved; try again.
// Response 504 → Error "PARTNER_TIMEOUT" (PP did not answer in time; no order was created — try again)
```

**Example**

```json
// Request
{ "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1, "adults": 2, "children": 0 }
```

```json
// Response 201 (Premium customer; PP applied the 10% package — same quote as the 7a example)
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "status": "DRAFT",
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Saigon Garden Homestay",
  "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "roomName": "Deluxe Twin",
  "checkIn": "2027-04-12", "checkOut": "2027-04-14", "nights": 2,
  "quantity": 1, "adults": 2, "children": 0,
  "timeZone": "Asia/Ho_Chi_Minh", "membershipAtQuote": "PREMIUM",
  "price": {
    "subtotal": { "amount": 14000, "currency": "USD" },
    "discount": { "amount": 1400, "currency": "USD" },
    "total":    { "amount": 12600, "currency": "USD" }
  },
  "expiresAt": "2027-03-05T04:05:00Z"
}
```

### <a id="ep-order-cancel"></a>7h. Cancel a booking  `[Internal]`  · M
`POST /orders/{orderId}/cancel` — the customer cancels a booking from their booking list. CP checks the rules
below, then sends the cancellation to PP (7d) with the order's `bookingRef`, its `orderId` (as `cpOrderId`) and
the customer's id, so the frontend only ever needs CP's own `orderId`. The result (cancelled, and the return payout's status) comes back from PP (7d reply, 7e
outcomes) and shows in `GET /bookings/me` (7f) and as a notification (§9).

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend (CP then sends 7d to PP; Ultimo:
Kafka `booking.cancel`)
**Data exchanged:** `orderId` (+ optional reason) → `202 Accepted`, cancellation `REQUESTED`.
**Rules checked by CP before anything is sent to PP:**
- the order belongs to the caller;
- PP has accepted it (it has a `bookingRef`) and it is `PENDING_APPROVAL` or `CONFIRMED`;
- it is still before the first stay day in the property's time zone (agreement R7);
- no other cancellation is open for this order.

PP checks the same first-day rule. If it still refuses (`CANCELLATION_CLOSED`, e.g. the request reached PP just after
midnight), the cancel command becomes `REJECTED` and the booking keeps its status. The customer sees this as
`cancellationStatus: "REJECTED"` on the order (7j) and as a BOOKING notification (§9). A refusal carries no new PP
booking version, so this notice has **its own identity**, keyed by the cancel command
(`CANCEL_REFUSED:{commandId}`), and never reuses the confirmed booking's `BOOKING:{orderId}:{version}` notice.

**`cancellationStatus`** (7f, 7j) comes from the order's **latest** CANCEL command:

| Latest CANCEL command | `cancellationStatus` | Booking status |
|---|---|---|
| none | `null` | unchanged |
| `QUEUED`, `SENT` or `UNKNOWN` (waiting for PP) | `REQUESTED` | unchanged |
| `REJECTED` (PP refused) | `REJECTED` | unchanged |
| `ACCEPTED` | `null` | `CANCELLED` (from PP's outcome) |

Seed examples: B11 was cancelled by the customer (CANCEL command accepted) and B12 by the receptionist (no CANCEL
command); both show `CANCELLED` with `cancellationStatus: null`.

**Purpose:** Let the customer cancel with CP's own order id; PP decides the cancellation and the return payout.
**SRS:** CP-MONEY-M02, M03 / PP-MONEY-M02, M03, PP-BOOK-S02.

**Schema**

```jsonc
// POST /orders/{orderId}/cancel — Request  ·  orderId is in the path
{ "reason": "string|null" }            // optional note, at most 500 characters, passed to PP
// Response 202
{
  "orderId": "string",
  "bookingRef": "string",
  "cancellationStatus": "REQUESTED"    // the booking keeps its status until PP replies; the result shows in 7f and §9
}
// Response 400 → Error "VALIDATION_FAILED" (the reason is longer than 500 characters)
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "NOT_CANCELLABLE" (not accepted by PP yet, already cancelled or rejected, or a cancellation is already open)
// Response 409 → Error "CANCELLATION_WINDOW_CLOSED" (the first stay day has started in the property's time zone)
```

**Example**

```json
// POST /orders/89105267-fc78-5eed-98e4-85e09ed719ae/cancel — Request
{ "reason": "Change of plans" }
```

```json
// Response 202
{ "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "17-3f9a0b27c4e1", "cancellationStatus": "REQUESTED" }
```

### <a id="ep-stripe-webhook"></a>7i. Stripe webhook  `[Internal]`  · M
`POST /webhooks/stripe` — Stripe tells CP the result of a checkout page opened by `POST /payments` (7b) or
`POST /subscriptions` (5a). A payment's final result comes **only from Stripe**: the browser coming back from
Stripe is never taken as proof. CP applies each event only once, by Stripe's event id, and never charges again.

**When the webhook doesn't come:** CP asks Stripe's server for the state of the checkout page, and applies the answer by
the same rules as the webhook. It asks when the page's time is up (`checkoutExpiresAt`, checked every minute) and
when the customer sends the same Idempotency-Key again. A webhook that arrives after that changes nothing.

**Protocol · direction:** REST · POST · `[Internal]` Stripe (payment sandbox) → CP backend. No bearer token:
the request is accepted only if its `Stripe-Signature` header verifies against CP's webhook signing secret.
**Data exchanged:** Stripe event `checkout.session.completed` / `checkout.session.expired` /
`payment_intent.payment_failed` → `200` (acknowledged).
**What CP does with each event:**
- `checkout.session.completed` with `payment_status = "paid"` → the attempt is `SUCCEEDED` and `paymentRef` is the
  PaymentIntent id. The time paid (`paidAt` in 7c) is the time of the charge, not the time the event arrived. A booking is then sent to PP (7c); a Premium purchase becomes `PAID` and the membership starts.
- `payment_intent.payment_failed` → CP keeps the decline cause as `failureReason`. The attempt stays `PENDING`,
  because the customer can try another card on Stripe's page. For a lost, stolen or fraud decline CP keeps only
  `card_declined`, as Stripe advises.
- `checkout.session.expired` → the attempt is `FAILED`, with the last decline cause or `checkout_expired`; a Premium
  purchase becomes `FAILED`. No booking is sent.
- An event whose `metadata.system` is `pp` (Team 11's own payments: both teams use one Stripe account), a payment CP
  doesn't know, or any other event type → `200`, nothing changes.
- A missing, wrong or too old signature → `400`, nothing changes. If CP can't save the result → `5xx`, nothing is saved,
  and Stripe sends the event again.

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
      "id": "string",                  // the session id (cs_…) or the PaymentIntent id (pi_…); a session id is matched to the stored checkout_session_id
      "payment_intent": "string|null", // session only — the PaymentIntent id = the paymentRef CP stores and passes to PP (7c)
      "payment_status": "paid|unpaid", // session only — CP records SUCCEEDED only on "paid"
      "amount_total": "integer",       // session only, minor units — must equal the stored attempt's amount
      "currency": "string",            // lower-case in Stripe, e.g. "usd"
      "metadata": {                    // set by CP on the checkout session and on its PaymentIntent
        "system": "cp",                // each team labels its own Stripe objects: cp or pp
        "purpose": "BOOKING|PREMIUM",
        "cpOrderId": "string|null",    // BOOKING only
        "customerId": "string|null",   // BOOKING only
        "quoteId": "string|null",      // BOOKING only
        "subscriptionId": "string|null", // PREMIUM only
        "idempotencyKey": "string"     // payment-attempt key (7b direct, 5a derived from the purchase key)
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
// Response 500 — CP could not apply the event (e.g. a database error): nothing is saved, and Stripe sends it again
```

**Example**

```json
// Request — the customer paid on Stripe's checkout page
// (example ids; the PaymentIntent id is the paymentRef of 7c, and the amount is the order's in 7g / 7j, USD 126.00)
{
  "id": "2f8a58b9-8d6c-5b16-93d8-6c793acf4754",
  "type": "checkout.session.completed",
  "data": { "object": {
    "id": "cs_test_a1B2c3D4", "payment_intent": "pi_01HQd90X", "payment_status": "paid",
    "amount_total": 12600, "currency": "usd",
    "metadata": { "system": "cp", "purpose": "BOOKING", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
                  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "quoteId": "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c",
                  "subscriptionId": null, "idempotencyKey": "0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e" }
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

**CP status mapping.** With no payment attempt return `NOT_STARTED`. Expose internal
`CREATED`, `PENDING` and `UNKNOWN` as `PENDING` until the outcome is resolved. Preserve `SUCCEEDED` and `FAILED`.
A decline on a still-open page, an expired quote or a lost response cannot by itself establish `FAILED`.
The read shows the latest persisted attempt. For example, if attempt A failed and the request for B lost its reply,
the read could still show A's `FAILED`. While creation is unresolved, neither `NOT_STARTED` nor `FAILED` permits
another attempt. Recover B using its original key and order when still payable. If recovery data is missing, check
the existing order and seek reconciliation before issuing a new key.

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
  "status": "DRAFT|AWAITING_PP|PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",  // as in 7f, plus DRAFT = no confirmed payment yet
  "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
  "cancellationStatus": "REQUESTED|REJECTED|null",  // the latest cancellation; REJECTED = PP refused it, the booking keeps its status
  "reviewId": "string|null",
  "paymentStatus": "NOT_STARTED|PENDING|SUCCEEDED|FAILED",  // the latest attempt; PENDING until Stripe's webhook (7i) settles it
  "failureReason": "string|null",       // exact gateway cause when FAILED (CP-MONEY-M01)
  "expiresAt": "date-time"              // quote deadline. Check paymentStatus before offering a replacement (7g)
}
// Response 404 → Error "ORDER_NOT_FOUND" (no such order, it belongs to another customer, or the id isn't a valid order id)
// Response 503 → Error "REVIEW_READ_UNAVAILABLE", as in 7f: only for a booking whose stay has started
```

**Example**

```json
// Response 200 — paid; CP has sent the booking to PP and waits for its answer
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": null, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Saigon Garden Homestay",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 12600, "currency": "USD" }, "status": "AWAITING_PP", "returnPayoutStatus": null,
  "cancellationStatus": null, "reviewId": null, "paymentStatus": "SUCCEEDED", "failureReason": null, "expiresAt": "2027-03-05T04:05:00Z"
}
```

```json
// Response 200 — the checkout page expired after a declined card; no booking was sent
{
  "orderId": "d32c801f-9b42-5c13-911a-ad69d321b1aa", "bookingRef": null, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Saigon Garden Homestay",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 12600, "currency": "USD" }, "status": "DRAFT", "returnPayoutStatus": null,
  "cancellationStatus": null, "reviewId": null, "paymentStatus": "FAILED", "failureReason": "card_declined: insufficient_funds",
  "expiresAt": "2027-03-05T04:20:00Z"
}
```

---

## §9. Customer notifications  `[Internal]`
SRS: CP-EVENT-M03, U02, U03; CP-MONEY-S01, M02; CP-SUB-S02. One inbox for every notification CP shows the
customer — event suggestions, booking outcomes and membership — plus a live push channel so they appear in
real time. No partner: PP's messages arrive through §5c and §7e, and CP turns them into notifications here.

### <a id="ep-ws-protocol"></a>9a.1 Live connection control and recovery

**WebSocket protocol.** The frame formats and close codes below, including `notification.created` in §9a, are the **Sprint 4 contract** for #42 (built in #129 and #130). They can still change until the #88 sending worker, the client reconnect and WSS are tested end to end; any change is written here first. A missed heartbeat (for example a suspended tab) is not a protocol error: CP closes it with **4410**, never with 1008, and the client reconnects with backoff and jitter, without refreshing the session only for that.

External and backend socket path: `/ws/notifications` (separate Upgrade proxy; REST uses `/api`). WSS in deployment, exact allowed browser Origin. Open initially unauthenticated: no data or recipient registration before one valid CUSTOMER JWE in the first text frame within 5 seconds. Never put tokens in URL/subprotocol/cookie authentication or accept a client customer ID. Server derives the destination from validated account/session state. Auth Redis/DB unavailability fails closed.

```jsonc
// Client first frame; accessToken is a string
{ "type": "auth", "accessToken": "<opaque CP JWE>" }
// Server confirms readiness before sending business frames
{ "type": "auth.ok", "expiresAt": "2027-01-01T10:15:00Z" }
// Heartbeat: server then client
{ "type": "ping" }
{ "type": "pong" }
```

`notification.created` contains the complete Notification DTO below, including every required field shown in the complete example. No browser ACK or socket mark-read command; mark-read stays REST. Close codes: 4401 invalid/expired/revoked auth; 4403 wrong role; 4408 auth timeout; 4410 missed pong (reconnect); standard 1009 oversized message, 1008 protocol violation, 1011 internal/dependency failure, 1000/1001 normal close/shutdown. **4429 is reserved for later rate-limit hardening**, with defensive client backoff. Close reasons contain no credentials. Handshake rejection can appear as an opaque browser network failure.

Recheck current account/family/revocation state before sends and during heartbeat; close at expiry/logout. Refresh only through the shared Auth coordinator, then reconnect; no in-band account switching. One consecutive 4401 recovery budget avoids refresh loops; reset only after stable authenticated operation/new explicit login. Use bounded exponential reconnect backoff/jitter; stop on logout/protocol/role rejection. Enforce bounded message/queue sizes and serialized sends; initial topology is one backend process.

On every `auth.ok`, buffer frames while fetching the newest inbox page and merge by `notificationId`. Preserve confirmed `readAt`. A toast does not mark a notice as read. Reconcile on reconnect, focus, opening the inbox and manual refresh. Fetch the unread-filtered total for the bell. Without a periodic inbox poll, a lost frame on a continuously focused tab may wait for the next trigger. Paginate older history normally. Payment and booking pages re-read authoritative state.

Refresh membership on reconciliation. Until an authoritative expiry boundary is available, check only membership every 60 seconds while Premium content is visible. Hide that content and invalidate stale counts on a failed check. On expiry, purge EVENT payloads, including toasts and cached pages, and reload visible counts. Guard frames and REST responses by account, session and entitlement generation so stale responses cannot restore hidden data.

**Visibility (#35; built in #88).** Save an authorized IN_APP notice with immutable `published_at` in the caller's core transaction. It becomes visible on commit, regardless of socket success. EMAIL has no publication time. GET and workers never publish. For EVENT, bind the original favorite instance and expected event version to the outgoing request in CP. Verify that context and current Premium, status and timing through commit. Definitive ineligibility creates no notice. Unknown eligibility before publication or queue acceptance remains retryable. If the worker finds definitive ineligibility after publication but before queue acceptance, suppress the push and preserve the published row and read state.

**Queued EVENT delivery.** The worker calls `NotificationPushEligibility.mayPush(customerId, notificationId)` before queueing. A negative result suppresses the push. An unavailable check is retryable. After acceptance, the socket adapter checks again immediately before sending. A negative result drops the frame. If the check fails, send no payload and close only that socket with code 1011, so the browser recovers through REST. Neither outcome after acceptance changes the worker result, publication time or read state.

List only the customer's published IN_APP notices. Published EVENT history survives unfavorite, is hidden while Premium is inactive and can reappear after confirmed renewal. Apply the same visibility to pages, totals, counts and mark-read. BOOKING and SUBSCRIPTION remain available to standard customers. Keep routing, publication and eligibility metadata private.

For an EVENT notice, resolve `event.cityId` against `GET /cities` and format `event.startsAt` with the matching IANA `timeZone`. The full Event returned by `GET /events` already includes its zone. If the city cannot be resolved, show a clearly labelled UTC time until the lookup succeeds. The browser's local zone may differ from the event's.

### <a id="ep-notifications"></a>9a. Notification inbox & real-time push  `[Internal]`  · M
- `GET /notifications` — 20 newest visible rows per page ordered by `(created_at DESC, notification_id DESC)`. Bind the opaque cursor to the customer and filter. `unreadOnly` defaults to false. Return integer `total` over all visible matching rows before pagination (always a number, never null). Use `unreadOnly=true` for the unread count. `createdAt` is when an in-app notice was published. A cursor that is malformed, belongs to another customer or was issued for the other `unreadOnly` value → `400 VALIDATION_FAILED` (field `cursor`, issue `invalid`); an `unreadOnly` that isn't `true` or `false` → `400 MALFORMED_REQUEST`.
- `POST /notifications/{notificationId}/read` — **204** on first and repeat reads, preserving the first `readAt`. Missing, foreign, EMAIL and currently hidden rows answer `404 NOTIFICATION_NOT_FOUND`; a `notificationId` that isn't a UUID → `400 MALFORMED_REQUEST`.
- `WS /ws/notifications` — WebSocket; CP attempts to push each newly published notification
  (the "real-time in-app notification" of CP-EVENT-M03 and CP-MONEY-M02), after committed publication. Push is best effort; published history remains retrievable via the paged inbox after reconnect, not a guarantee of every toast.
- **Emails** (booking confirmed — CP-MONEY-S01; Premium expiry — CP-SUB-S02) are sent by the CP backend and
  need no endpoint.

**Protocol · direction:** REST · GET/POST + WebSocket push · `[Internal]`
**Data exchanged:** bearer token (+ `unreadOnly`, `cursor`) → page of notifications; notification id → read;
socket → best-effort notification after committed publication.
**Purpose:** Show customers event suggestions and booking/payout outcomes in real time, and keep them as a history.
**SRS:** CP-EVENT-M03, U02, U03; CP-MONEY-S01, M02; CP-SUB-S02.

**Schema**

```jsonc
// GET /notifications?unreadOnly=false&cursor=… — Response 200 → Page of Notification
// POST /notifications/{notificationId}/read — no body · 204 for a visible notice, otherwise 404 NOTIFICATION_NOT_FOUND
// WS /ws/notifications frame — authenticate in the first frame. Server → client after auth.ok
{
  "type": "notification.created",
  "notification": {
    "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca",
    "kind": "BOOKING",
    "title": "Booking cancelled",
    "body": "Your booking was cancelled. Return payout is pending.",
    "createdAt": "2027-03-20T02:10:05Z",
    "readAt": null,
    "booking": {
      "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
      "bookingRef": "17-3f9a0b27c4e1",
      "bookingStatus": "CANCELLED",
      "returnPayoutStatus": "PENDING",
      "cancellationStatus": null
    }
  }
}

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
    { "providerId": "string", "name": "string", "logoUrl": "string",
      "type": "RESORT|HOTEL|MOTEL_HOSTEL|HOMESTAY",
      "overallRating": "number|null",   // null = no ratings yet; the frontend shows "no ratings yet"
      "pricePerNight": {} /* Money */,  // lowest base (undiscounted) nightly price
      "roomName": "string", "roomType": "BUNK|SINGLE_TWIN|DOUBLE" }
  ],                                 // 0–2 providers; may be empty when the city has none
  "searchLink": "string",           // EVENT only, /search?cityId=…
  "booking": {                       // kind = BOOKING only
    "orderId": "string", "bookingRef": "string|null",
    "bookingStatus": "PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
    "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
    "cancellationStatus": "REJECTED|null"  // REJECTED only on the notice for a refused cancellation (7h): the booking
                                           // keeps its status, so bookingStatus alone would read like a confirmation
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
      "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca", "kind": "BOOKING",
      "title": "Booking cancelled", "body": "Your booking was cancelled. Return payout is pending.",
      "createdAt": "2027-03-20T02:10:05Z", "readAt": null,
      "booking": { "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "17-3f9a0b27c4e1",
                   "bookingStatus": "CANCELLED", "returnPayoutStatus": "PENDING",
                   "cancellationStatus": null }
    },
    {
      "notificationId": "c1e954ac-4831-5592-8966-ea03bc500bc4", "kind": "EVENT",
      "title": "Hùng King's Temple Festival is coming up", "body": "Two top-rated places to stay in Viet Tri City.",
      "createdAt": "2027-02-10T17:00:02Z", "readAt": "2027-02-11T01:00:00Z",
      "event": { "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "name": "Hùng King's Temple Festival", "cityId": "VN-VTR",
                 "location": "Hùng Temple, Phú Thọ", "startsAt": "2027-04-11T17:00:00Z" },
      "suggestions": [
        { "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428", "name": "Muong Thanh Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/muong.png",
          "type": "HOTEL", "overallRating": 4.7, "pricePerNight": { "amount": 4600, "currency": "USD" },
          "roomName": "Deluxe Twin", "roomType": "SINGLE_TWIN" },
        { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "name": "Viet Tri Riverside Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png",
          "type": "HOTEL", "overallRating": 4.6, "pricePerNight": { "amount": 3700, "currency": "USD" },
          "roomName": "Standard Double", "roomType": "DOUBLE" }
      ],
      "searchLink": "/search?cityId=VN-VTR"
    }
  ],
  "nextCursor": null, "total": 2
}
```

```json
// WS /ws/notifications frame — server → client
{
  "type": "notification.created",
  "notification": {
    "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca",
    "kind": "BOOKING",
    "title": "Booking cancelled",
    "body": "Your booking was cancelled. Return payout is pending.",
    "createdAt": "2027-03-20T02:10:05Z",
    "readAt": null,
    "booking": {
      "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
      "bookingRef": "17-3f9a0b27c4e1",
      "bookingStatus": "CANCELLED",
      "returnPayoutStatus": "PENDING",
      "cancellationStatus": null
    }
  }
}
```

**To agree with PP:** nothing — internal only.

> **Companion:** the graded external contract → [`Team12_API_Contract_External.md`](Team12_API_Contract_External.md)
