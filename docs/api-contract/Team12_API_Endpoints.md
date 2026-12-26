# RoomScanner API Contract — Customer Portal (CP)

**Status:** Milestone 2. Everything is agreed except items marked **proposed** or **open**, which still need Group 11's confirmation. The rules agreed with Group 11 are listed in the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md).
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-12-22 · **Milestone 2 API-contract deadline:** Fri 1 Jan 2027, 18:00, in the squad repo (Common Req §4 / TW-S06).
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

> This file documents the Customer Portal subsystem's API surface, organized **feature by feature
> following the CP SRS §2.1 → §2.7**. Internal endpoints are included for completeness (TW-M01/TW-U04 ask
> us to document *every* endpoint); the **[Partner]** endpoints are the cross-team contract the squad
> must agree (TW-S06). Items marked **proposed** or **open** still need confirmation — do not treat them as final.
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
| 6 | Registration | [`POST /auth/sso/register`](#ep-sso-register) | [I] | one-time ticket + missing fields → SSO customer id + session (access JSON + HttpOnly refresh cookie); register via Google | REST · POST | CP-REG-U01/U02 |
| 6a | Login | [`GET /auth/csrf`](#ep-csrf) | [I] | public browser request → CSRF cookie and header/cookie names for subsequent writes | REST · GET | Browser security |
| 7 | Login | [`POST /auth/login`](#ep-login) | [I] | email or phone + password → access token (JWS→JWE) + HttpOnly refresh cookie + role; authenticate a local account | REST · POST | CP-LOGIN-S01/S02, M01/M02 |
| 8 | Login | [`POST /auth/sso/session`](#ep-sso-session) | [I] | one-time ticket → access token (JWE) + HttpOnly refresh cookie + role; log in with a Google-linked account | REST · POST | CP-LOGIN-U01/U02 |
| 9 | Login | [`POST /auth/logout`](#ep-logout) | [I] | bearer token → 204; revoke the token in Redis and end the login session (its refresh token stops working) | REST · POST | CP-LOGIN-M03/M04 |
| 10 | Login | [`POST /auth/refresh`](#ep-refresh) | [I] | HttpOnly refresh cookie → new access JSON + rotated HttpOnly cookie; keep the session alive without re-login | REST · POST | CP-LOGIN-U01/U02 |
| 11 | Profile | [`GET /customers/me`](#ep-profile-get) | [I] | bearer token → own profile (contact info, country, avatar; the membership tier comes from `GET /subscriptions/me`); show account/contact info | REST · GET | CP-PROFILE-S01 |
| 12 | Profile | [`PUT /customers/me`](#ep-profile-put) | [I] | changed fields (phone, country) → saved profile; edit own account info | REST · PUT | CP-PROFILE-S01 |
| 13 | Profile | [`POST /customers/me/avatar`](#ep-avatar) | [I] | image file → avatar URL; upload + auto-resize an avatar | REST · POST (multipart) | CP-PROFILE-M01 |
| 14 | Room search | [`GET /search`](#ep-search) | [I] + [P] CP→PP | city, keyword, provider/room types, amenities, dates → matching providers + room summaries in PP's order; find accommodation | REST · GET (U: Kafka) | CP-SEARCH-S01–M03 / PP-SEARCH-S01–U02 |
| 15 | Room search | [`GET /providers/{id}/rooms`](#ep-provider-rooms) | [I] + [P] CP→PP | provider id + the search fields (city, dates, filters) → room listings (price, qty, images, amenities, Premium discount); show a provider's rooms | REST · GET | CP-SEARCH-S03 / PP-SEARCH-S03 |
| 16 | Room search | [`GET /cities` → PP](#ep-pp-cities) | [P] CP→PP | — → PP's city list (id, name, country, time zone); the same city ids in search, events and PP branches | REST · GET (U: Kafka) | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |
| 17 | Premium | [`POST /subscriptions`](#ep-subscriptions) | [I] | Idempotency-Key → PENDING_PAYMENT purchase + Stripe checkout page; buy the $100/yr membership, activated when Stripe's webhook confirms the payment | REST · POST | CP-SUB-S01/S02 |
| 18 | Premium | [`GET /subscriptions/me`](#ep-subscriptions) | [I] | bearer token → current membership status/period + latest purchase status; show entitlement and the Premium payment result | REST · GET | CP-SUB-S02 |
| 19 | Events | [`POST /admin/events`](#ep-events) | [I] | event name, city id, location, start/end time → event id; admin creates a regional event | REST · POST | CP-EVENT-S01 |
| 20 | Events | [`PUT /admin/events/{id}`](#ep-events) | [I] | event id + version + changed fields / CANCELLED → saved event; admin manages or cancels an event | REST · PUT | CP-EVENT-S01, U03 |
| 21 | Events | [`GET /cities`](#ep-events) | [I] | — → CP's copy of PP's city list (id, name, country, time zone); pick an event's city / search city | REST · GET | CP-EVENT-S01, CP-SEARCH-S01 |
| 22 | Events | [`GET /events`](#ep-events) | [I] | bearer token (Premium) + city/date filters → page of events; browse Premium-only events | REST · GET | CP-EVENT-S01/M01 |
| 22a | Events | [`GET /events/favorites`](#ep-events) | [I] | CUSTOMER with active Premium + optional cursor → page of the customer’s favourite events | REST · GET | CP-EVENT-M01 |
| 23 | Events | [`POST /events/{id}/favorite`](#ep-events) | [I] | event id → saved favorite + notification due time; Premium favorites an event | REST · POST | CP-EVENT-M01 |
| 24 | Events | [`DELETE /events/{id}/favorite`](#ep-events) | [I] | event id → 204; signed-in customer removes own favorite, even after Premium expires | REST · DELETE | CP-EVENT-M01 |
| 25 | Events | [Event → provider suggestions](#ep-event-suggestions) | [P] CP→PP, PP→CP | event id + city → top-2 providers in that city; suggest stays for a favorited event | Kafka (REST fallback) | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02/M01/U01-02 |
| 26 | Premium | [Premium discount inside room details](#ep-discount) | [P] CP→PP | returned in `GET /providers/{id}/rooms` (no separate call): the room's Premium package (type, value); display only — the charged price comes from the quote | REST · GET (U: Kafka, with room details) | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 27 | Reviews | [`POST /reviews`](#ep-reviews) | [I] | provider, booking ref, overall + subcategory stars/feedback → review id; write a review | REST · POST | CP-RATING-S01–S03, M01/M02 |
| 28 | Reviews | [`GET /reviews/me`](#ep-reviews) | [I] | bearer token → own reviews; list/view own reviews | REST · GET | CP-RATING-S02 |
| 29 | Reviews | [`PUT /reviews/{id}`](#ep-reviews) | [I] | review id + version + changed fields → updated review (409 on a stale version); edit own review | REST · PUT | CP-RATING-S02 |
| 30 | Reviews | [`DELETE /reviews/{id}`](#ep-reviews) | [I] | review id → 204; move to the archive, keep references | REST · DELETE | CP-RATING-S04 |
| 31 | Reviews | [`GET /providers/{id}/rating-stats`](#ep-rating-stats) | [P] PP→CP · [I] | provider id → CP-calculated Overall + subcategory stats + feedback %; PP displays stats, and CP's own provider page shows them ([same endpoint, customer JWE](#ep-provider-rating)) | REST · GET (U: Kafka) | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 32 | Reviews | [Review eligibility → PP](#ep-review-eligibility) | [P] CP→PP | booking ref + customer id → provider, eligible flag, first stay day, time zone, reason; allow reviews only from the first day of a confirmed stay | REST · GET (U: Kafka) | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| 33 | Booking | [`POST /quotes` → PP](#ep-booking-quote) | [P] CP→PP | provider, room, dates, qty, tourist counts, membership → quote id + subtotal/discount/total + policy + property time zone + expiry; fix the price to charge before payment | REST · POST (U: Kafka) | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S01/S02, PP-BOOK-S01 |
| 34 | Payment | [`POST /payments`](#ep-payments) | [I] CP→gateway | CP order id → PENDING + Stripe checkout page; pay first — Stripe's webhook confirms the payment, then the payment ref is passed to PP in the booking order | REST · POST | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 35 | Booking | [`POST /bookings` → PP](#ep-booking-create) | [P] CP→PP | CP order id, customer, membership, room, qty, tourist counts, dates **+ payment ref** → booking ref + PENDING_APPROVAL; reserve rooms only after a successful payment | REST · POST (U: Kafka) | CP-BOOK-S01/S02, CP-MONEY-M01 / PP-BOOK-S01/S02, PP-MONEY-M01 |
| 36 | Booking | [`POST /bookings/{ref}/cancel`](#ep-booking-cancel) | [P] CP→PP | booking ref, order id, customer id → cancelled booking + original payment ref + **return-payout** status (separate provider→customer payout, not a refund) | REST · POST (U: Kafka) | CP-MONEY-M02/M03 / PP-MONEY-M02/M03 |
| 37 | Booking | [`POST /booking-outcomes`](#ep-booking-outcome) | [P] PP→CP | outcome id + version, booking status, payment ref, return payout → ack; PP reports confirmation / cancellation / payout status, CP notifies the customer in real time | REST · POST (U: Kafka) | CP-MONEY-S01/M02/M03 / PP-MONEY-S01/M02/M03 |
| 38 | Booking | [`GET /bookings/me`](#ep-bookings-me) | [I] | bearer token → bookings grouped Pending/Not-reviewed/Past; show booking history | REST · GET | CP-BOOK-S02 |
| 39 | Booking | [`POST /orders`](#ep-orders) | [I] | provider, room, dates, qty, tourist counts → order id + DRAFT + quoted price (subtotal/discount/total) + expiry; CP gets the quote from PP (7a) and keeps it in its own order | REST · POST | CP-BOOK-S01/S02, CP-MONEY-M01 |
| 40 | Booking | [`POST /orders/{id}/cancel`](#ep-order-cancel) | [I] | order id (+ reason) → 202 REQUESTED; CP checks the cancellation window, then cancels at PP (7d); the result arrives via 7d / 7e | REST · POST | CP-MONEY-M02/M03 |
| 41 | Booking | [`GET /orders/{id}`](#ep-order-get) | [I] | order id → one order: booking fields + payment status, exact failure cause, expiry; payment result page and booking details | REST · GET | CP-BOOK-S02, CP-MONEY-M01 |
| 42 | Payment | [`POST /webhooks/stripe`](#ep-stripe-webhook) | [I] Stripe→CP | signed Stripe checkout / payment event → 200; the only source of a payment's final result (booking and Premium) | REST · POST (webhook) | CP-MONEY-M01, CP-SUB-S01 |
| 43 | Notifications | [`GET /notifications`](#ep-notifications) | [I] | bearer token (+ unread filter, cursor) → page of notifications; the customer's inbox of event suggestions, booking outcomes and membership notices | REST · GET | CP-EVENT-M03, CP-MONEY-M02, CP-SUB-S02 |
| 44 | Notifications | [`POST /notifications/{id}/read`](#ep-notifications) | [I] | notification id → 204; mark a notification as read | REST · POST | CP-EVENT-M03 |
| 45 | Notifications | [`WS /ws/notifications`](#ep-notifications) | [I] | access token → best-effort push after committed publication; real-time in-app notification | WebSocket · push | CP-EVENT-M03, U02/U03, CP-MONEY-M02 |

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
Kafka** (INT-U01/U02/U03); the Premium discount comes inside the room details (§4). Also **in scope:**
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

**Who creates the channels:** PP creates the four it sends on or serves (`pp.requests`, `pp.responses`, `booking.outcome`,
`payout.status`); CP creates `cp.requests`, `cp.responses` and the event channel `cp.events`.

```jsonc
// Request envelope (sender → the target portal's requests topic)
{
  "schemaVersion": "1.0",
  "messageId": "string",       // unique per message; a repeated messageId is not processed twice — the same reply is sent again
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

**Resend and repeats** _(agreed with Team 11 at Squad Meeting 2, 11 Dec; both directions, Kafka and REST alike)_

- The requester waits **5 s** for a reply. With no reply it resends up to **3 times**, waiting **1 s, 3 s and 9 s**
  between tries, and every resend keeps the same `messageId` and `correlationId`.
- The receiver never does the work twice: for a repeated `messageId` it sends the stored reply again.
- After the last resend the requester reports the partner as unavailable and ignores any late reply. Event requests
  (`event.favorited`) are kept and retried later, so no notification is lost.
- When a customer is waiting on the screen (search, room list), CP stops waiting after the first 5 s and answers
  the browser `504 PARTNER_TIMEOUT` (CP's own choice; it does not change what PP does).

**Kafka access** _(agreed at Squad Meeting 2, 11 Dec)_

- PP creates CP's Kafka username and password and sends them to CP (a SASL login). **Open with Group 11:** which SCRAM
  variant, and whether TLS is used on the local network. During development each team runs its own broker; the two
  portals connect to Group 11's broker over the local network at the demo.
- Topic permissions: each team writes only to its own request topics and reads only its own reply topics. **Open correction.** The 11 Dec shorthand only covers the caller. Responders also need permission to consume requests and publish replies. For example, CP reads `cp.requests` and writes `cp.responses` for rating statistics. Before deployment, both teams must confirm the topics, permitted operations and consumer groups for each Kafka principal.
- REST partner calls keep the `X-Service-Auth` header until the squad agrees the REST credential (token or API key).

**Conventions** _(agreed with Group 11 — see the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md))_

- JSON field names in **`camelCase`** (squad convention, as Group 11). Enum values and error codes
  stay `UPPER_SNAKE`; CP's database columns stay `snake_case`.
- IDs are plain strings minted by their owner, with no `sea:…` prefix: PP mints `providerId`, `roomId`, `quoteId`,
  `bookingRef`; CP mints `customerId`, `cpOrderId`, `reviewId`. An ID never changes once issued.
  CP's ids (`customerId`, `cpOrderId`, `reviewId`, `eventId`) and PP's `providerId` are UUIDs, sent as lower-case
  text with hyphens (agreed 3 Dec).
- `quoteId` and `bookingRef` are text of up to 64 characters in PP's own format (PP builds its booking shard into
  them, e.g. `17-3f9a…`). CP stores them as received, sends them back unchanged and never reads anything out of them.
- Timestamps in ISO-8601, UTC (e.g. `2027-04-12T00:00:00Z`). Stay dates (`checkIn`, `checkOut`, `eligibleFrom`) as
  `YYYY-MM-DD` in the property's local calendar; time zones as IANA names (e.g. `Asia/Ho_Chi_Minh`).
- Money as integer **minor units** + ISO-4217 currency code. Our two countries are **Australia and
  Vietnam**: rooms are priced and charged in the **property's local currency** — `AUD` (2 decimals, so
  `18900` = A$189.00) or `VND` (zero-decimal, so `1800000` = 1,800,000 ₫). **Premium** is fixed by the SRS at
  **USD 100/year** = `{ "amount": 10000, "currency": "USD" }`. No conversion rates are stored; any
  card-side conversion is handled by the payment gateway.
- **Rounding:** PP rounds computed prices (discounts, totals) half-up — `AUD`/`USD` to the cent,
  `VND` to the nearest **1,000 ₫** (still sent in whole đồng, e.g. `3240000`).
- Auth: application JWT/JWE in `Authorization: Bearer <token>` for protected internal calls. Public/bootstrap and cookie-refresh operations follow their endpoint rules. Partner REST calls carry the
  shared squad secret in `X-Service-Auth`; Kafka uses the per-team username and password PP issues
  (see *Kafka access* and Cross-cutting).
- **Fixed codes (Squad Meeting 2):** messages carry codes and each portal shows its own labels. New codes may be
  added later; existing codes are never renamed or removed.
  - Room types: `BUNK`, `SINGLE_TWIN`, `DOUBLE`
  - Amenities: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`, `PRIVATE_BATHROOM`, `AIR_CONDITIONING`,
    `DISABLED_FACILITIES`
  - Provider types: `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`

**Shared common types** _(agreed with Group 11, 3 Dec)_

**CP browser REST errors.** Use the Error object below with a safe message and a `details` array, empty when no field is involved. Endpoint-specific codes take precedence. For shared failures use the following defaults.

| Status and code | Meaning |
|---|---|
| 400 `VALIDATION_FAILED` | Invalid fields. Each detail identifies a field and issue. |
| 400 `MALFORMED_REQUEST` | The request could not be parsed. |
| 403 `FORBIDDEN` | Signed in, but this role can't use the call (e.g. a CUSTOMER on an admin call). |
| 404 `NOT_FOUND` | No matching route or resource. |
| 405 `METHOD_NOT_ALLOWED` | Unsupported HTTP method. Include the `Allow` header. |
| 500 `INTERNAL_ERROR` | Unexpected server error. Omit internal exception details. |
| 502 `PARTNER_UNAVAILABLE` | Provider Portal is down, answered with a 5xx, or refused CP's own partner credentials. Never makes the customer sign in again. |
| 504 `PARTNER_TIMEOUT` | Provider Portal didn't answer within 5 s while the customer waits (search, room list, quote, review check). |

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

**Money examples**

A Sydney room at A$189.00 per night

```json
{ "amount": 18900, "currency": "AUD" }
```

A Ho Chi Minh City room at 1,800,000 ₫ per night

```json
{ "amount": 1800000, "currency": "VND" }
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

**Error codes in partner replies** _(agreed with Group 11, 3 Dec)_

| Code | HTTP | Used in | Meaning |
|---|---|---|---|
| `INSUFFICIENT_AVAILABILITY` | 409 | 7a, 7c | not enough free rooms; in 7c the paid order is rejected and the money returned (7e `REJECTED`) |
| `AMOUNT_MISMATCH` | 409 | 7c | the paid amount is not the quote total; rejected and returned the same way |
| `QUOTE_EXPIRED` | 409 | 7c | `paidAt` falls after the quote deadline. PP rejects the order and returns the payment even if Checkout closure was delayed |
| `CANCELLATION_CLOSED` | 409 | 7d | the first stay day has started in the property's time zone |
| `NOT_FOUND` | 404 | partner resource lookups | Unknown provider, room, quote or booking. Under the proposed [E10 rule](#ep-rating-stats), a valid provider ID with no CP reviews returns empty statistics. |
| `INVALID_REQUEST` | 400 | any | a field is missing or wrong; `details[]` names it |
| `UNAUTHORIZED` | 401 | any | REST: `X-Service-Auth` is missing or wrong (Kafka refuses unknown users at connection) |
| `INVALID_COMMENTS_LIMIT` | 400 | 6b | `commentsLimit` is outside 1–20 (agreed 13 Dec) |
| `INVALID_CURSOR` | 400 | 6b | `commentsCursor` is malformed or belongs to a different query (agreed 13 Dec) |
| `COMMENTS_CHANGED` | 409 | 6b | reviews changed between two comment pages: drop the earlier pages and start again without a cursor (agreed 13 Dec) |

When a specific code fits, it is used instead of `INVALID_REQUEST`. The other rating codes in 6b (`INVALID_PROVIDER_ID`,
`INVALID_SCOPE`, `REVIEW_READ_UNAVAILABLE`, `REVIEW_DATA_INTEGRITY`) are still proposals to Group 11, so they are not in
this table yet.

On Kafka the same code travels in the response's `error` (with `ok: false`).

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
  "countryOfResidence": "string",  // required · a code from GET /countries (CP-REG-S04)
  "birthday": "date",                // required · ISO-8601; no age constraint (CP-REG-M04)
  "passportNumber": "string|null",  // optional
  "password": "string",              // required · >=8, 1 number + 1 special + 1 upper (CP-REG-M01)
  "repeatPassword": "string"        // required · must equal password
}
// Response 201 → { customerId, status } · Response 409 → Error "DUPLICATE_EMAIL" or "DUPLICATE_PHONE"; database uniqueness is authoritative (CP-REG-S02).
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

Email links target the configured FE `/activate?token=...` page. The page waits for an explicit Activate action before calling this GET through `/api`; route prefetch/render must not consume it. Token lifetime is 24 hours, one use; expiry at exactly the deadline is invalid. Atomically activate the account and invalidate its outstanding activation tokens before returning success; do not create a session automatically. Clear the FE token URL after a terminal result. Missing/malformed, unknown, expired, consumed or otherwise unusable token returns `400 ACTIVATION_TOKEN_INVALID`. The proposed response to an infrastructure failure is `503 AUTH_DEPENDENCY_UNAVAILABLE`. On an ambiguous result, offer sign-in/checking the original link rather than declaring activation failed. Never log the token; use no-store/no-referrer and redact URL queries. The GET mutation is retained for compatibility and is not a guarantee against all link scanners. Resend/recovery is a separate unresolved flow.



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

**Authentication failure/replay contract:** an authentication-layer `401 ACCESS_TOKEN_EXPIRED` permits at most one shared refresh and at most one replay of the original business request, only if rejected before its handler ran and its original session generation is still current. Preserve body and Idempotency-Key. `401 ACCESS_TOKEN_INVALID` is not refreshable. The only auth-endpoint exception is the bounded logout flow below. Never refresh or replay an SSO exchange, 403, 423 or 429 automatically. Never replay a business request after an ambiguous network outcome merely because auth recovered.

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

The backend uses Spring's CookieCsrfTokenRepository with the compatible SPA handler, forces deferred token issuance, and sets a host-only readable `XSRF-TOKEN` cookie (Secure in deployment, Path=/). FE copies the **plain cookie value**, not a masked request-attribute token, into `X-XSRF-TOKEN`. Login, successful SSO exchange and logout invalidate the previous CSRF state. Await a new bootstrap before the next browser write. This cookie is not the HttpOnly refresh credential. Missing/mismatched CSRF or untrusted Origin on browser writes returns `403 CSRF_INVALID` before business work. Separately matched service-only partner callbacks (including `POST /booking-outcomes`) require service credentials rather than browser cookies/CSRF; Stripe's exact webhook uses its signature.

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
| 401 `INVALID_CREDENTIALS` | Unknown account, wrong password, disabled account, or password login against SSO-only account; generic message. |
| 403 `ACCOUNT_NOT_ACTIVATED` | Correct LOCAL password for PENDING_ACTIVATION, no active lock; no session and no password-failure increment. |
| 423 `ACCOUNT_LOCKED` | Fifth failed password in rolling `(now-60s, now]`, or active lock. `Retry-After` is integer remaining seconds; lock lasts 900 seconds from failure five and blocked requests never extend it. Email/phone attempts share the account counter. |
| 429 `LOGIN_RATE_LIMITED` | Before account lookup, admit up to 20 attempts per trusted source in a rolling 60 seconds (proposed staging limit). Reject excess with integer `Retry-After` seconds. Rejects do not change account counters. |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` (proposed) | Required dependency unavailable; no credentials issued and no password failure counted. |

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
| 503 with the CP error `AUTH_DEPENDENCY_UNAVAILABLE` (proposed for refresh) | Allow manual retry only if CP guarantees that rotation did not commit and the session is unchanged. |
| Timeout, lost reply, generic 503 or uncertain commit | Stop refresh and request a fresh sign-in. Keep protected data hidden. |

Reserve the proposed refresh error for a verified failure before commit. If CP cannot make that guarantee, the client
must follow the uncertain-outcome row. On that path, stop background restoration and abort or settle the outstanding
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

### <a id="ep-profile-put"></a>`PUT /customers/me`  · S
Edit permitted fields incl. country of residence; respects identity rules + the SSO no-local-password
restriction (CP-PROFILE-S01).

**Protocol · direction:** REST · PUT · `[Internal]`
**Data exchanged:** changed fields (phone, country of residence) → the saved profile object.
**Purpose:** Let customers update their own contact info and see the saved values.
**SRS:** CP-PROFILE-S01.

**Schema**

```jsonc
// Request — partial update: only phone and countryOfResidence are editable. Empty object is a no-op. Reject null/unknown/non-editable fields with 400 VALIDATION_FAILED (a non-editable field gives issue "not_editable"); duplicate phone is 409 DUPLICATE_PHONE. Commit all changes atomically.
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

**Upload rules (#58):** one multipart `file`, JPEG/PNG only in Sprint 3 (no WebP/GIF/SVG/animation); max 5,242,880 file bytes and 6,291,456 total request bytes. Decode/verify content, MIME/extension consistency, positive dimensions no larger than 8,192 each and 16,000,000 total pixels. Apply orientation, centre-crop and resize to 256×256 JPEG; strip metadata. FE sends native FormData without forcing a JSON or multipart boundary header.

Errors: `400 VALIDATION_FAILED` for wrong shape; `413 FILE_TOO_LARGE`; `415 UNSUPPORTED_FILE_TYPE`; `422 INVALID_IMAGE` for corrupt/animated/oversized decoded image; `503 PROFILE_DEPENDENCY_UNAVAILABLE`. Missing/generic MIME is accepted only after signature and decoding confirm JPEG/PNG. The signed-in CUSTOMER is the sole owner; reject customer/object-key overrides.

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

## §4. Room search & room details  `[Partner — CP→PP]`
SRS: CP-SEARCH-S01–S03, M01–M03. PP owns the catalogue + authoritative availability; CP sends criteria
and renders results. Transport: **REST (Medium)** → **Kafka (Ultimo, planned — PP-SEARCH-U02)**.

**Browser → CP leg** `[Internal]`: the CP frontend calls `GET /search` and `GET /providers/{providerId}/rooms` on the
CP backend with the same path, query and response as the CP → PP call below; CP checks the request and passes it on.
- **Errors:** PP's `400` and `404` are passed on; PP's `401` (CP's own partner credentials) and `5xx` become
  `502 PARTNER_UNAVAILABLE`; no answer within 5 s → `504 PARTNER_TIMEOUT`.
- **Guest access:** `GET /cities`, `GET /search` and the room list work without signing in, with throttling.
  Rating statistics and checkout need a signed-in CUSTOMER.
- **No room count:** search and room lists carry no room or guest count; those go into the quote (7g).
- **Order:** the frontend shows providers in PP's order and never re-sorts them.

### <a id="ep-search"></a>`GET /search` → PP search service  · S→M
CP frontend calls CP backend, which calls **PP's search API**.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka operation `catalogue.search`)
**Data exchanged:** city id, keyword, provider types, room types, amenities, stay dates, paging cursor and page size →
matching providers with room summaries (price, rooms left, rating), in PP's order. No room count: the number of
rooms and guests is sent later, in the quote (7a).
**Purpose:** Find accommodation providers at the destination and lazy-load more results.
**SRS:** CP-SEARCH-S01–S03, M01–M03 / PP-SEARCH-S01–S03, M01/M02, U02.

**Schema**

```jsonc
// CP → PP request (query params)
{
  "cityId": "string",              // required · agreed city id, e.g. "VN-HCM", "AU-SYD"
  "keyword": "string|null",         // optional · the text from CP's search bar, e.g. "single bed free wifi" (CP-SEARCH-S01)
  "providerTypes": ["string"],      // optional · 0+ of RESORT | HOTEL | MOTEL_HOSTEL | HOMESTAY
  "roomTypes": ["string"],          // optional · 0+ of BUNK | SINGLE_TWIN | DOUBLE
  "amenities": ["string"],          // optional · 0+ of the 7 amenity codes (CP-SEARCH-S02 needs >= 4)
  "checkIn": "date",                // YYYY-MM-DD, no time; CP always sends the stay dates
  "checkOut": "date",               // after checkIn; at most 30 nights
  "cursor": "string|null",          // from the last reply's nextCursor (CP-SEARCH-M02)
  "pageSize": "integer"             // 20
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
      "type": "string",                              // exactly one of: RESORT | HOTEL | MOTEL_HOSTEL | HOMESTAY
      "overallRating": "number|null",                // optional: the PP SRS requires ratings only for provider-side searches; CP shows it on result cards when PP sends it
      "amenities": ["string"],                       // services the provider offers (PP-SEARCH-S02)
      "roomTypes": ["string"],                       // room types it offers, e.g. ["SINGLE_TWIN","DOUBLE"] (PP-SEARCH-S02)
      "roomSummaries": [
        { "roomId": "string", "roomType": "string",
          "quantityAvailable": "integer",            // rooms free on every night of the stay
          "pricePerNight": {} /* Money */ }
      ]
    }
  ],
  "nextCursor": "string|null"
}
```

**How the filters combine (agreed at Squad Meeting 2, 11 Dec)**

- **City and provider type always narrow** the results. A provider type counts whether it is picked in
  `providerTypes` or typed in `keyword` (e.g. "homestay").
- **Keyword words, room types and amenities combine with OR:** a room matching any of them is kept. PP maps typed
  words to codes (e.g. "wifi" → `FREE_WIFI`).
- Each room scores one point per item it matches. Providers are ordered by their best room's score, then by name.
- **CP shows the results in PP's order and never re-sorts them**, so pages never repeat or skip a provider.
- Example: "single bed free wifi" with `providerTypes: ["HOMESTAY"]` in `VN-HCM` returns only Ho Chi Minh City
  homestays; those with single beds and Wi-Fi come first, those with only one of the two follow.
- **Dates:** PP keeps only rooms free on every night from `checkIn` to `checkOut` and returns how many are left.
  Check-in is not before today in the city's time zone, check-out is after check-in, and a stay is at most 30 nights.
  PP checks availability again at the quote (7a) and the booking (7c), so a number shown in search never causes a
  double booking.

**Example**

```json
// CP → PP request  (GET /search?cityId=VN-HCM&keyword=single%20bed%20free%20wifi&providerTypes=HOMESTAY&roomTypes=SINGLE_TWIN&amenities=FREE_WIFI&checkIn=2027-01-15&checkOut=2027-01-18&pageSize=20)
{
  "cityId": "VN-HCM", "keyword": "single bed free wifi",
  "providerTypes": ["HOMESTAY"], "roomTypes": ["SINGLE_TWIN"], "amenities": ["FREE_WIFI"],
  "checkIn": "2027-01-15", "checkOut": "2027-01-18", "cursor": null, "pageSize": 20
}
```

```json
// PP → CP response 200
{
  "providers": [
    {
      "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "name": "Saigon Garden Homestay",
      "logoUrl": "https://cdn.roomscanner.example/logos/saigon_garden.png",
      "type": "HOMESTAY", "overallRating": 4.5,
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
**Data exchanged:** `providerId` + the same fields as the search (`cityId` required, stay dates, optional filters) → that provider's room listings (branch, name, rooms left, price, images, amenities, Premium discount package). No room count: it is sent in the quote (7a).
**Purpose:** Show the available rooms when a customer opens a provider, then drill into room details.
**SRS:** CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-U02 (Kafka).

**Schema**

```jsonc
// GET /providers/{providerId}/rooms?cityId=…&checkIn=…&checkOut=… — CP → PP request (query params)
// The same fields as GET /search, plus providerId in the path (agreed at Squad Meeting 2).
{
  "cityId": "string",         // required
  "checkIn": "date",          // YYYY-MM-DD; quantityAvailable counts rooms free on every night (as in search)
  "checkOut": "date",
  "keyword": "string|null", "providerTypes": ["string"], "roomTypes": ["string"], "amenities": ["string"],  // optional, as in search
  "cursor": "string|null", "pageSize": "integer"
}
// PP → CP response 200
{
  "rooms": [
    { "roomId": "string", "branchId": "string", "name": "string", "quantityAvailable": "integer",
      "pricePerNight": {} /* Money */, "images": ["string"],
      "amenities": ["string"],    // the 7 amenity codes (same codes as the search filter)
      "premiumDiscount": {        // the room's Premium package (5d) — display only; null when none is set
        "packageId": "string", "name": "string",
        "type": "PERCENT|FIXED",  // PERCENT = percent off; FIXED = Money off
        "value": "number",        // percent (e.g. 10) when PERCENT; minor units when FIXED
        "currency": "string|null",// set when FIXED
        "effectiveUntil": "date|null" } }
  ],
  "nextCursor": "string|null"   // pass back as `cursor` for the next page; null on the last page (as in search)
}
```

**Example**

```json
// CP → PP request  (GET /providers/9daf4ec4-f022-5c60-857c-7075316d9512/rooms?cityId=VN-HCM&checkIn=2027-04-10&checkOut=2027-04-14)
{ "cityId": "VN-HCM", "checkIn": "2027-04-10", "checkOut": "2027-04-14" }
```

```json
// PP → CP response 200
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
  ],
  "nextCursor": null
}
```

### <a id="ep-pp-cities"></a>`GET /cities` → PP  · S
PP owns the city list, because providers add branches in new cities (PP-ROOM-S01). CP fetches the list from PP and
keeps a copy; CP's own `GET /cities` (internal, §5b) serves that copy to the CP frontend.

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
Operation `catalogue.search` on `pp.requests`, reply on `pp.responses`, correlated by
`correlationId` (PP-SEARCH-U02, INT-U02). Resend on failure (INT-U03). Room listings use `catalogue.provider.get`
and the city list `catalogue.cities.list` the same way.

**Example — Kafka messages (data uses the schemas above)**

```json
// → pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_7f01", "correlationId": "req_search_1c90",
  "operation": "catalogue.search", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-01-10T09:00:00Z",
  "data": { "cityId": "VN-HCM", "keyword": "wifi", "amenities": ["FREE_WIFI"],
            "checkIn": "2027-01-15", "checkOut": "2027-01-18", "cursor": null, "pageSize": 20 }
}
```

```json
// → pp.responses
{
  "schemaVersion": "1.0", "messageId": "msg_7f02", "correlationId": "req_search_1c90",
  "operation": "catalogue.search", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-01-10T09:00:01Z",
  "ok": true, "data": { "providers": [], "nextCursor": null }, "error": null
}
```

**Agreed with Team 11 (updated at Squad Meeting 2, 11 Dec):**
- The path, query params and result fields above; cursor paging with `nextCursor` and `pageSize` 20 (CP-SEARCH-M02).
- The filters use the fixed codes in *Conventions* (7 amenities, 3 room types, 4 provider types), and combine as in
  *How the filters combine*.
- PP leaves private provider/account data out of the results (PP-SEARCH-S02).
- **Date range (R10):** a room matches if at least one is free for every night from `checkIn` to `checkOut`.
- **From search to quote:** search and room lists carry no room count. The customer picks a room and enters the
  number of rooms, adults and children; CP sends these in the quote (7a), and PP returns the price.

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
// Header: Idempotency-Key: <uuid> — required. The browser preserves this purchase key on retry.
//         CP derives a stable Premium payment-attempt key from it and forwards the derived key to Stripe.
//         Reuse the existing purchase and Checkout Session when available.
// Request — no body (the price is fixed: USD 100/year)
// Response 201
{
  "subscriptionId": "string",
  "purchaseStatus": "PENDING_PAYMENT",
  "checkoutUrl": "string",          // Stripe's hosted checkout page — send the browser here
  "checkoutExpiresAt": "date-time"  // planned closure after 30 minutes. Wait for a confirmed unpaid expiry before reporting FAILED
}
// Response 409 → Error "PAYMENT_IN_PROGRESS": another purchase of this customer is still PENDING_PAYMENT.
//   - CP has recorded its checkout link: it blocks until the payment result is known (paid, or Stripe confirms the
//     page expired unpaid). A past checkoutExpiresAt alone proves nothing: a late webhook can still report a payment.
//   - CP has recorded no checkout link (for example, Stripe's answer was lost): it blocks for 35 minutes from its
//     creation. After that it is closed as FAILED with failureReason "checkout_not_opened", and the new purchase starts.
//   Read GET /subscriptions/me.
// Resume only with that purchase's original key. If it was lost, show the pending state and offer Check again.
// If the first try never opened a page, the original key can still open it for 3 minutes. After that the same key ends
// the purchase as FAILED ("checkout_not_opened"), without a page: nothing was paid, and a new key can start another one
// at once.
// Response 502 → PAYMENT_GATEWAY_UNAVAILABLE when Checkout cannot be reached or confirmed.
// Recheck GET /subscriptions/me. Retry this same purchase explicitly with the original key only.
// Reconcile any uncertain Session before another purchase. A 502 does not establish payment failure.
// Stripe sends the browser back to {frontend}/premium/result, or to {frontend}/premium/result?cancelled=true when the
// customer leaves Stripe's page. Match lastPurchase.subscriptionId to this account's saved subscriptionId before
// using the result. Missing or mismatched IDs leave this purchase unresolved. See 7b for proposed recovery.
// For a matching PENDING_PAYMENT, use the bounded checks in 7b. The browser returning from Stripe is
// never taken as proof of payment.

// GET /subscriptions/me — Response 200
{
  "membershipTier": "STANDARD|PREMIUM",
  "activeFrom": "date|null",       // last paid period start; null only when never Premium
  "activeTo": "date|null",         // last paid period end, retained with STANDARD after expiry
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
  "pricePaid": { "amount": 10000, "currency": "USD" }, "paymentRef": "pay_01HQsub01",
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
- `GET /events` — list published events. **Active Premium only** (`403 PREMIUM_REQUIRED` otherwise).
  Include ongoing and upcoming events and order them by `startsAt` ascending. The optional `from` is an instant.
  Include an event when `endsAt > from`, using the server's current instant if `from` is absent. An event ending
  exactly at the cutoff is excluded. For example, an event from 09:00 to 11:00 UTC is visible at 10:00 UTC
  and drops out at 11:00 UTC. Favouriting an ongoing event sets `notifyAt` to now (CP-EVENT-U03).
- `GET /cities` — CP's copy of **PP's city list** (id, name, country, time zone; synced from PP's `GET /cities`), used to pick an event's city
  and by the search UI; the same `cityId`s are used with PP.

- `POST /events/{eventId}/favorite` — active-Premium only; favorites are **events**, not cities
  (CP-EVENT-M01). Favoriting an event twice returns the existing favorite.
  An unknown or cancelled event returns `404 EVENT_NOT_FOUND`. Do not create a favourite in either case.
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
  "isFavorite": "boolean"           // GET /events and GET /events/favorites (true there) — has the caller favorited it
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
  "nextCursor": null, "total": 1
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

### <a id="ep-event-suggestions"></a>5c. Event → provider suggestions  `[Partner]`
When a Premium customer's favorite is due, CP asks PP for the two top-rated providers in the event's city; PP
publishes them back on CP's event topic.

**Protocol · direction:** Kafka · `[Partner]` CP→PP `event.favorited`, then PP→CP `event.notification`
on CP's topic `cp.events`. REST (PP-EVENT-S02) stays as the fallback with the same data.
**Data exchanged:** favorited `eventId` + `cityId` + event info (name, location, start/end) → the same event info + the
top-2 providers in that city (name, logo, type, rating, price per night, and the name and type of the room that
price is for). CP adds the search-UI link.
**Purpose:** Suggest places to stay for a favorited event and notify eligible Premium customers at the right time.
**SRS:** CP-EVENT-M02, M03, U01–U03 / PP-EVENT-S02, M01, U01, U02.

**Who does what.** **CP decides when:** it stores `notifyAt` on the favorite — immediately if the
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
      "type": "RESORT|HOTEL|MOTEL_HOSTEL|HOMESTAY",
      "overallRating": "number|null",   // null = no ratings yet (CP shows "no ratings yet")
      "pricePerNight": {} /* Money */,  // the lowest base (undiscounted) nightly price
      "roomName": "string", "roomType": "BUNK|SINGLE_TWIN|DOUBLE" }   // the room the price is for
  ],                                    // 0–2 providers; empty when the city has none
  "searchPath": "string|null"   // optional, PP's SRS: "/search?cityId={cityId}"; CP builds the same link itself
}
```

**Example — Kafka messages**

```json
// → pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_e101", "correlationId": "req_evt_55",
  "operation": "event.favorited", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-02-10T17:00:00Z",
  "data": { "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "cityId": "VN-VTR", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
            "event": { "name": "Hùng King's Temple Festival", "location": "Hùng Temple, Phú Thọ",
                       "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z" } }
}
```

```json
// → cp.events  (topic created by CP)
{
  "schemaVersion": "1.0", "messageId": "msg_e102", "correlationId": "req_evt_55",
  "operation": "event.notification", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-02-10T17:00:02Z",
  "data": {
    "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "cityId": "VN-VTR",
    "event": { "name": "Hùng King's Temple Festival", "location": "Hùng Temple, Phú Thọ",
               "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z" },
    "providers": [
      { "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428", "name": "Muong Thanh Hotel",
        "logoUrl": "https://cdn.roomscanner.example/logos/muong.png", "type": "HOTEL",
        "overallRating": 4.7, "pricePerNight": { "amount": 1200000, "currency": "VND" },
        "roomName": "Deluxe Twin", "roomType": "SINGLE_TWIN" },
      { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "name": "Viet Tri Riverside Hotel",
        "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png", "type": "HOTEL",
        "overallRating": 4.6, "pricePerNight": { "amount": 950000, "currency": "VND" },
        "roomName": "Standard Double", "roomType": "DOUBLE" }
    ]
  }
}
```

**Open correction.** CP and PP still need to confirm the reply to `event.favorited`. CP proposes a single `event.notification` on `cp.events` with no separate acknowledgement on `pp.responses`. Success carries `ok: true` and `error: null`, including when `providers: []`. Failure carries `ok: false`, `data: null` and the error object. Both repeat the request’s `correlationId`. The example above retains the current format pending agreement.

On success, CP shows an in-app notification with event info, up to two providers and a link into the search UI
for the event city (CP-EVENT-M03), e.g. `/search?cityId=VN-VTR`. It is delivered only to eligible
active-Premium favorites (CP-EVENT-U02).

**Decided:**
- **Top 2 (R9, updated at Squad Meeting 2):** PP ranks the providers in the event's city by highest `overallRating`,
  then most reviews, then provider name. If fewer than two have ratings, unrated providers fill the remaining places
  with `overallRating: null`, and CP labels them "no ratings yet". With no providers in the city, PP still publishes an
  empty `providers` list, and CP still sends the notification.
- **Timing:** a notification is due at once if the event is under way or starts within two months; otherwise on the
  date two months before it starts (an event starting 12 April 2027 → 11 February 2027). CP sends `event.favorited`
  only when it is due, and PP publishes straight away. CP keeps the events and favourites; PP stores no copies.
- **Search link:** CP's own frontend route `/search?cityId={cityId}`. PP may send it as the optional `searchPath`
  (PP's SRS expects it in the message, agreed 3 Dec); CP accepts it and builds the same link itself.
- **Price shown (3 Dec; base price confirmed 11 Dec):** each provider's lowest **base (undiscounted)** nightly price,
  with the name and type of the room it belongs to (`roomName`, `roomType`). Premium eligibility and discounts are
  checked at booking (quote, 7a), because membership or the discount package may change before then.

### <a id="ep-discount"></a>5d. Premium room discount — inside the room details  `[Partner — CP→PP]`
There is **no separate discount call**. PP returns each room's Premium package as `premiumDiscount`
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
Validate the client fields, then ask PP to check the requested `bookingRef` against the **signed-in customer's ID** ([§6c](#ep-review-eligibility)). Ignore unrelated replies and keep the original deadline.

**Proposed CP handling for POST /reviews**

| Result | CP response |
|---|---|
| Missing or invalid input | `400 VALIDATION_FAILED` before calling PP |
| PP times out | `504 PARTNER_TIMEOUT` |
| PP returns `NOT_FOUND` for this booking | Generic `404 NOT_FOUND` |
| PP is unreachable, returns another error or supplies malformed or inconsistent evidence | Proposed `502 REVIEW_ELIGIBILITY_UNAVAILABLE`. Never expose the raw reply or trigger customer login or refresh for a PP credential failure. |
| Valid `eligible: false` decision | `403 REVIEW_NOT_ELIGIBLE`. Use `field: "bookingRef"` with issue `STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED` or `NOT_OWNER`. Keep the message generic. |
| Valid `eligible: true` decision for a different provider than the client submitted | `400 VALIDATION_FAILED` with `field: "providerId"` and `issue: "booking_provider_mismatch"`. Do not disclose the expected ID. |

For `eligible: true`, verify that PP's `bookingRef` matches the requested booking, `customerId` matches the signed-in customer and `providerId` identifies a valid PP provider. A missing or mismatched booking or customer is inconsistent evidence. Only after these checks, use **PP's verified provider ID** to select the shard and store the review with its eligibility evidence. No rejected request may create a review or update rating statistics.

For PUT and DELETE, look up the active review for the signed-in customer before checking the version or changing data. The proposed `404 REVIEW_NOT_FOUND` response covers an unknown, archived or other customer's review. Only a stale edit of an owned active review returns `409 VERSION_CONFLICT`.

**Example of an ineligible stay**

```json
{
  "code": "REVIEW_NOT_ELIGIBLE",
  "message": "This booking cannot be reviewed.",
  "details": [{ "field": "bookingRef", "issue": "STAY_NOT_STARTED" }]
}
```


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
// Proposed response 404 → Error "NOT_FOUND" for an unknown booking
// Response 409 → Error "REVIEW_EXISTS" (one active review per booking)
// Proposed CP errors for a failed check → 502 REVIEW_ELIGIBILITY_UNAVAILABLE or 504 PARTNER_TIMEOUT

// PUT /reviews/{reviewId} — Request · own review only; send the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {}                // same shape as POST; when sent, all three subcategories are replaced
}
// Response 200 → Review (version + 1) · 409 → Error "VERSION_CONFLICT" (edited elsewhere — reload and retry)

// Proposed for PUT and DELETE → 404 REVIEW_NOT_FOUND when the caller has no active review with this ID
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
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "bkg_20270412_0007",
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
  "reviewId": "be5befb8-9cda-5131-8b0a-3a8dbce296bd", "version": 1, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "bkg_20270412_0007",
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
    { "reviewId": "be5befb8-9cda-5131-8b0a-3a8dbce296bd", "version": 2, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "bkg_20270412_0007",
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

**Rating comment pagination (agreed on 13 Dec).** The REST query and Kafka `rating.stats.get` payload both accept optional `commentsCursor` (opaque string) and `commentsLimit` (integer 1–20, default 20). Keep `providerId` and any `scope` unchanged. The response carries the next `commentsCursor` or null. An unsupported limit returns `INVALID_COMMENTS_LIMIT` (400 REST). A malformed cursor or one from a different query returns `INVALID_CURSOR` (400 REST). If reviews change between pages, return `COMMENTS_CHANGED` (409 REST). Discard earlier pages and restart without a cursor. Kafka uses the same codes in its error envelope. Keep internal shard and version fields private.

**Proposed cursor expiry rule.** At or after the 15-minute cursor expiry return `400 INVALID_CURSOR`, even if reviews also changed. Reserve `409 COMMENTS_CHANGED` for an otherwise valid cursor from an older generation. For either error discard the old pages and request page one without `commentsCursor`, preserving provider, scope and limit. Use a fresh request identity for a new Kafka read. The error envelope carries the code without an HTTP status field.

**Proposed scope and empty results.** When scope excludes `OVERALL`, `overall`, `comments` and `commentsCursor` are null. A supplied cursor is invalid. Validate `commentsLimit` if supplied, then ignore it. When `OVERALL` is selected, `comments` is an array, possibly empty. A selected category with zero ratings has a null average and count 0. Unselected categories are null.

Category feedback includes all six configured options with counts and percentages, including zeros. Overall has no preset feedback. Percentages use the category review count as the denominator, so options can sum above 100%. Only active reviews count for eligibility. Deleting a review permits a later review for the booking.

```jsonc
// Kafka rating.stats.get request payload; same optional fields on REST query
// optional cursor: omit for first page; optional limit: 1..20, default 20
{ "providerId": "string", "scope": ["OVERALL"], "commentsCursor": "string", "commentsLimit": "integer" }
```

```json
{ "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "scope": ["OVERALL"], "commentsLimit": 10 }
```

**Proposed rating errors and rounding, pending agreement between CP and PP.**
- An invalid UUID returns `400 INVALID_PROVIDER_ID`. An empty or unknown scope returns `400 INVALID_SCOPE`. Omitting scope selects all categories. Duplicate valid scopes count once.
- An otherwise valid provider ID with no local review data returns empty statistics. Only PP can establish whether that provider exists.
- An unavailable database or shard route returns `503 REVIEW_READ_UNAVAILABLE`. Inconsistent stored data returns `500 REVIEW_DATA_INTEGRITY`. Never substitute empty statistics for a failed read.
- Kafka returns the same code in the error envelope without an HTTP status.
- CP rounds averages and percentages once, to one decimal place using HALF_UP (4.25 → 4.3).

### <a id="ep-rating-stats"></a>6b. Rating statistics service  `[Partner — PP→CP]`
PP requests CP-calculated provider-level statistics (PP must not recalculate them).

**Protocol · direction:** REST · GET · `[Partner]` PP→CP  (Ultimo: Kafka operation `rating.stats.get`)
**Data exchanged:** `providerId` (+ optional `scope`: `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM`) → CP-calculated Overall + Service/Friendliness/Room
means, counts, and per-preset-feedback counts/percentages.
**Purpose:** Let PP display authoritative, CP-owned rating statistics without recalculating them.
**SRS:** CP-RATING-M03, U01, U02 / PP-RATING-S01, M01, U01.

**Medium — REST:** `GET /providers/{providerId}/rating-stats`

**Schema**

```jsonc
// GET /providers/{providerId}/rating-stats?commentsLimit=20 — PP → CP request (query params)
// scope: optional, any of OVERALL | SERVICE | FRIENDLINESS | ROOM; left out = all. OVERALL includes the comments;
//        parts not asked for come back as null.
// PP → CP response 200 (CP-RATING-M03)
{
  "providerId": "string",
  "overall": { "average": "number|null", "count": "integer" },   // or null when OVERALL not selected; independent 1..5
  "subcategories": {
    "service": {
      "average": "number|null", "count": "integer",
      "feedback": [ { "optionCode": "string", "label": "string", "count": "integer", "percent": "number" } ]  // all 6 codes of the subcategory
    },
    "friendliness": { "average": "number|null", "count": "integer", "feedback": [ { "optionCode": "string", "label": "string", "count": "integer", "percent": "number" } ] }, // all 6 codes, or whole category null when not selected
    "room":         { "average": "number|null", "count": "integer", "feedback": [ { "optionCode": "string", "label": "string", "count": "integer", "percent": "number" } ] } // all 6 codes, or whole category null when not selected
  },
  "totalReviews": "integer",            // reviews with no preset selected are still counted
  "comments": [                         // newest first, up to `commentsLimit` per page — PP displays CP's comments (PP-RATING-S01)
    { "reviewId": "string", "overallStars": "integer", "comment": "string", "createdAt": "date-time" }
  ],
  "commentsCursor": "string|null"       // pass back as ?commentsCursor= for older comments
}
```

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

**Ultimo — planned  · U · Kafka:** PP sends operation `rating.stats.get` on `cp.requests`; CP
replies on `cp.responses`, correlated by `correlationId` (CP-RATING-U01, INT-U02/U03). No
real-time push. **Shard-scoped retrieval:** reviews are sharded by `providerId` (BE-M07), so stats read
from only the relevant shard (CP-RATING-U02). PP sends `providerId` (a provider UUID) with optional `scope`, `commentsCursor` and `commentsLimit` and no shard number;
CP works out the shard from the lower-case, hyphenated form of `providerId`, so the same provider always lands on
the same shard. Ultimo rating requests continue through a redundant service
when the primary fails (CP-RATING §3 / PP-RATING-U01).

**Example — Kafka messages**

```json
// → cp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_r201", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-02T10:15:00Z",
  "data": { "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "scope": ["OVERALL"], "commentsLimit": 10 }
}
```

```json
// → cp.responses  (data = the REST rating-stats object above)
{
  "schemaVersion": "1.0", "messageId": "msg_r202", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-02T10:15:01Z", "ok": true,
  "data": { "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "overall": { "average": null, "count": 0 },
    "subcategories": { "service": null, "friendliness": null, "room": null },
    "totalReviews": 0, "comments": [], "commentsCursor": null }, "error": null
}
```

**Retrying a Kafka rating request (K3).** If the reply is lost, resend the original request with unchanged IDs and data.
CP returns the stored reply even if a review has changed since that read. To get current ratings or restart after
`COMMENTS_CHANGED`, issue a new request with fresh IDs and omit the cursor. For example, if a review is added
after `msg_r201` was handled, retrying `msg_r201` still returns the empty result above. A fresh read includes the review.

**Agreed with Group 11:**
- CP calculates and PP displays the result (PP-RATING-M01). Team 11 still needs to review the draft expiry, rounding, null and error refinements.
- The 18 feedback codes/labels and the percentage denominator in the Feedback option catalogue.
- PP's REST calls are authenticated with `X-Service-Auth`; on Kafka, PP's own username and password. REST stays the fallback for the Kafka operation.
- **Provider level (Squad Meeting 2):** a rating request names one `providerId` only, with no branch. A review is about
  the provider as a whole, so all its branches share one rating; PP's booking details carry no branch either.

### <a id="ep-provider-rating"></a>Provider page — rating statistics  `[Internal]`  · M
The provider page shows the provider's rating statistics and newest comments. CP owns and calculates this data
(Primary Resource, CP-RATING-M03), so the frontend reads it from our own backend over REST. It uses the **same
endpoint and response** as the rating-statistics service CP supplies to PP ([§6b](#ep-rating-stats)); no Kafka and nothing from PP.

**Protocol · direction:** REST · GET · `[Internal]` CP frontend → CP backend
**Endpoint:** `GET /providers/{providerId}/rating-stats` (+ optional `scope`, `commentsCursor`, `commentsLimit` 1–20/default 20; same semantics/errors as [§6b](#ep-rating-stats))
**Data exchanged:** `providerId` → Overall + Service/Friendliness/Room averages and counts, the percentage per
preset feedback option, `totalReviews`, and up to commentsLimit newest comments with `commentsCursor`.
**Purpose:** Show a provider's ratings and recent comments on the provider page (frontend Provider and Rating modules).
**Auth:** CUSTOMER JWE (`Authorization: Bearer …`) for the frontend. Guests can search and browse rooms and see a sign-in prompt for ratings. Skip the ratings request until signed in. PP calls the same
path with `X-Service-Auth`, or uses the Kafka operation `rating.stats.get`.
**SRS:** CP-RATING-M03, U02.

- For a fresh read, Review opens a read-only snapshot on the provider's shard and reads `statistics_version`
  before looking up aggregates in Cache Redis (`rating:{provider_id}:{statistics_version}`, 60 s TTL).
  Read requested comments and compute any missing aggregates on that same snapshot. Exclude archived reviews.
- If Redis is unavailable, compute on the shard. If the shard is unavailable, the proposed response is `503 REVIEW_READ_UNAVAILABLE`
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
  "bookingRef": "bkg_20270412_0007", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "eligible": true, "eligibleFrom": "2027-04-12", "timeZone": "Asia/Ho_Chi_Minh",
  "reason": null, "checkedAt": "2027-04-12T03:00:00Z"
}
```

```json
// PP → CP response 200 — too early, CP rejects the review
{
  "bookingRef": "bkg_20270412_0007", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "eligible": false, "eligibleFrom": "2027-04-12", "timeZone": "Asia/Ho_Chi_Minh",
  "reason": "STAY_NOT_STARTED", "checkedAt": "2027-04-10T08:00:00Z"
}
```

**Decided:**
- The path and Kafka operation above (`booking.eligibility.get`); PP returns `eligibleFrom` and `timeZone`, not the full stay dates.
- **First stay day:** the first stay day starts at **midnight in the property's time zone**, and a **cancelled booking
  is not reviewable** (`reason: BOOKING_CANCELLED`). Reason codes as in the schema.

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
for **15 minutes**, and amounts are rounded as in Conventions — AUD/USD to the cent, VND to the nearest 1,000 ₫.
The quote also returns the property's `timeZone`; CP stores it with the order to apply the
customer cancellation window (R7) and the booking groups.

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka operation `booking.quote.create`)
**Data exchanged:** provider id, room id, dates, quantity, adult/child counts, membership tier → `quoteId`, subtotal,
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
  "providerId": "string",                 // from the search result; PP uses it to pick its booking shard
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
  "expiresAt": "date-time"                // quote deadline for payment.paidAt (7b). Resolve any prior attempt before requesting a replacement quote
}
// PP → CP response 409 — Error "INSUFFICIENT_AVAILABILITY"
```

**Example**

```json
// CP → PP request
{
  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "membershipTier": "PREMIUM", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "roomId": "room_twin_01",
  "quantity": 1, "adults": 2, "children": 0, "checkIn": "2027-04-12", "checkOut": "2027-04-14"
}
```

```json
// PP → CP response 201 (Premium 10% package applied)
{
  "quoteId": "qte_01HQd7K1", "roomId": "room_twin_01", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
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
- **M:** CP charges the order via a third-party sandbox (**Stripe**) as a **direct customer →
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
5. CP schedules Checkout closure at the order's `expiresAt` (the 15-minute quote deadline). Closure can race with payment.
   Confirm the gateway outcome separately. PP evaluates `paidAt` against the quote deadline under R2/R3. A late payment follows `QUOTE_EXPIRED` rejection and return payout.
   To do this, and to hand the same page back to a retry, CP keeps the Checkout Session id and its expiry on the
   payment attempt (`checkout_session_id`, `checkout_expires_at`).

**The payment result page**

- On a normal return with `paymentStatus` still `PENDING`, the page asks `GET /orders/{orderId}` (7j) again: every **2 seconds** for the
  first 30 seconds, then every **5 seconds**, for at most **2 minutes**. It stops as soon as the status is
  `SUCCEEDED` or `FAILED`. Stripe's webhook usually arrives within a few seconds.
- After 2 minutes it stops asking and says the payment is still being confirmed, with a **Check again** button.
  Once the webhook arrives, a paid booking also shows in `GET /bookings/me` (7f).
- While the browser tab is hidden it pauses, and asks once when the tab is shown again.
- **Proposed CP handling after a Checkout return.** On `cancelled=true`, restore the session and read the order once.
  The flag only means the customer left Checkout. Show the result of that read even if it contradicts the redirect.
  Do not start another attempt automatically.

  | Result of the order read | What the customer sees |
  |---|---|
  | `SUCCEEDED` | Payment received. Show the separate booking status and any payout. |
  | `PENDING` | Payment still being checked. Offer **Check again** on this order. |
  | `FAILED` or `NOT_STARTED` while another creation request is unresolved | Keep checking the existing order. Do not create another attempt. |
  | `FAILED` with no unresolved creation request | Show the confirmed failure. Offer a retry only if the order is still payable. |
  | `NOT_STARTED` with no unresolved request | No payment started. Return to checkout only while the quote is valid. |
  | No authoritative result | Keep the result unconfirmed. Restore access or retry the read before offering payment. |

- **Back to payment** can resume an existing open Session while the order is payable. Resend `POST /payments`
  with the original order and Idempotency-Key. A different key gets `409 PAYMENT_IN_PROGRESS` while the Session is open.
  If the key is missing, do not manufacture a replacement to resume the attempt. For a retry with a new key, require
  a confirmed `FAILED` attempt, no unresolved creation request and a still-payable order.
- **Quote expiry.** Stop offering payment on this quote. Read `GET /orders/{orderId}` before offering a replacement.
  A deadline or `409 ORDER_EXPIRED` alone cannot establish failure. If the attempt is pending or its outcome is
  unknown, use the bounded checks above for the existing order. If it succeeded, show that order and any PP rejection or return payout.
  Offer a fresh order only after CP confirms there was no attempt or that it failed, with no unresolved creation.
- **Proposed Premium recovery (5a).** Read `GET /subscriptions/me` on return. Use `lastPurchase.purchaseStatus` for
  this purchase only when `lastPurchase.subscriptionId` matches the saved `subscriptionId` for the current account.
  A missing or mismatched ID leaves the original attempt unresolved. Do not infer its outcome from a later purchase.
  Use the original purchase key only for explicit recovery of that same purchase. Do not start another purchase
  while the result is uncertain. Premium has no booking quote deadline. On `cancelled=true`, make the same
  authenticated status read before showing a result. A matching `PAID` confirms this purchase. Use the current
  `membershipTier` separately for access. If the key was lost, check status without generating a replacement key.

**Schema**

```jsonc
// POST /payments — Request
// Header: Idempotency-Key: <uuid> — required; one key per payment attempt, forwarded to Stripe. A retry with the same
//         key reuses the same attempt and existing Session when available.
//         After failure, use a new key only if no creation request is unresolved and the order remains payable.
{
  "orderId": "string"               // CP checkout order holding the quote (7a)
}                                    // amount = the quote total, read server-side, never from the client
// Response 201
{
  "orderId": "string",
  "paymentStatus": "PENDING",       // the result arrives by webhook (7i); read it with GET /orders/{orderId} (7j)
  "amount": {},                      // Money to be charged = the quote total
  "checkoutUrl": "string",          // Stripe's hosted checkout page — send the browser here
  "checkoutExpiresAt": "date-time"  // planned CP closure deadline = order expiresAt. Verify actual closure separately.
}
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "ORDER_EXPIRED" (quote deadline passed). Check the existing order and attempt as above.
// Response 409 → Error "ALREADY_PAID" (the order already has a successful payment)
// Response 409 → Error "PAYMENT_IN_PROGRESS" (an attempt with another key is still open — resend that key to get its page back)
// Response 502 → PAYMENT_GATEWAY_UNAVAILABLE when Checkout cannot be reached or confirmed.
// Recheck GET /orders/{orderId}. Retry the same payable attempt explicitly with the original key and order.
// Resolve any uncertain Session first. A 502 alone never proves failure or authorizes a fresh charge.
```

**Example**

```json
// Request  ·  Idempotency-Key: 0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e
{ "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae" }
```

```json
// Response 201
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "paymentStatus": "PENDING",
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
  "bookingRef": "string",              // PP's format, text up to 64 characters; CP stores it and sends it back unchanged
  "cpOrderId": "string",
  "bookingStatus": "PENDING_APPROVAL",  // reserved, no auto-expiry; only the receptionist approves (CP-BOOK-S02)
  "paymentRef": "string",               // original payment ref, preserved by PP (PP-MONEY-M03)
  "version": "integer",                  // outcome version; increases on every change (see 7e)
  "inventory": { "reserved": "integer" }
}
// PP → CP response 409 — Error "INSUFFICIENT_AVAILABILITY": rooms became unavailable after payment;
//   "AMOUNT_MISMATCH": the paid amount is not the quote total; "QUOTE_EXPIRED": paid after the quote expired.
//   No booking is created. PP returns the paid amount through a return payout and reports it via 7e
//   as an outcome with bookingStatus "REJECTED", bookingRef null and the code as rejectionReason.
// NOT_FOUND / INVALID_REQUEST: CP checks the provider, room and quote before taking payment (7a), so these should
//   not happen after payment. If one does, PP still sends a REJECTED outcome with that code as rejectionReason,
//   and the two teams return the money by hand (agreed 3 Dec).
```

**Example**

```json
// CP → PP request
{
  "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "quoteId": "qte_01HQd7K1", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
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
  "bookingRef": "bkg_20270412_0007", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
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
**Data exchanged:** `bookingRef` + `cpOrderId` + `customerId` (+ optional reason) → cancelled booking + original payment ref +
return-payout status (ref, amount, failure cause).
**Purpose:** Let the customer cancel and see the actual cancellation and return-payout outcome.
**SRS:** CP-MONEY-M02, M03 / PP-MONEY-M02, M03.

**Schema**

```jsonc
// POST /bookings/{bookingRef}/cancel — Request  ·  bookingRef is in the path
{
  "cpOrderId": "string",             // the CP order of this booking
  "customerId": "string",            // the customer cancelling; PP checks the booking is theirs
  "reason": "string|null"            // optional customer-supplied note
}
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
// PP → CP response 409 — Error "CANCELLATION_CLOSED": the first stay day has started (property time zone).
//   The booking is unchanged and PP sends no new version; CP records the refusal on its own cancel command.
```

**Example**

```json
// CP → PP request  (POST /bookings/bkg_20270412_0007/cancel)
{ "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "reason": null }
```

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

**Protocol · direction:** REST · POST · `[Partner]` PP→CP  (Ultimo: two Kafka messages, `booking.outcome.record` on `booking.outcome` and `payout.status.record` on `payout.status`)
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
  "version": "integer",                 // per cpOrderId; CP ignores an update whose version is not higher than the one it has
  "bookingStatus": "CONFIRMED|CANCELLED|REJECTED",  // REJECTED = refused after payment (7c); PENDING_APPROVAL comes only in the 7c reply
  "cancelledBy": "CUSTOMER|RECEPTIONIST|null",
  "rejectionReason": "string|null",    // REJECTED only: INSUFFICIENT_AVAILABILITY | AMOUNT_MISMATCH | QUOTE_EXPIRED (or NOT_FOUND | INVALID_REQUEST, money returned by hand)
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
// CP → PP response 400 → Error "INVALID_REQUEST" (a field is missing or wrong; `details[]` names it)
// CP → PP response 401 → Error "UNAUTHORIZED" (REST: `X-Service-Auth` missing or wrong)
// CP → PP response 404 → Error "NOT_FOUND" (no CP order with this cpOrderId)
// The answer to a repeated outcomeId that carries different data is still open with Group 11 (Kafka rules).
```

**On Kafka the outcome is sent as two messages** (PP uses a separate channel for each; REST sends both parts in one call, as above):

- `booking.outcome.record` on `booking.outcome` — the booking part: `outcomeId`, `bookingRef`, `cpOrderId`, `version`,
  `bookingStatus`, `cancelledBy`, `rejectionReason`, `originalPaymentRef`, `occurredAt`.
- `payout.status.record` on `payout.status` — the payout part: `outcomeId`, `bookingRef`, `cpOrderId`, `version`,
  `originalPaymentRef`, `returnPayout` (`payoutRef`, `status`, `amount`, `failureReason`), `occurredAt`.
- **`outcomeId`** is unique per message, so the two messages caused by one change have different ids. CP ignores a repeated `outcomeId`.
- **`version`:** PP keeps one counter per `cpOrderId`. The accepted booking reply (7c) is 1; every later message about the order,
  booking outcome or payout status, takes the next number, so no two messages share a number (e.g. accepted 1 → confirmed 2 →
  cancelled 3 → payout pending 4 → payout succeeded 5). A rejected order starts at 1 with its `REJECTED` outcome. CP keeps the last
  `version` it applied for the booking part and for the payout part separately, and ignores a message whose `version` is not higher
  than that part's last one (agreed 3 Dec).
- CP replies `{ recorded, duplicate }` to each message on `cp.responses`, with the same `correlationId`.

**Example**

```json
// PP → CP request — receptionist approved (no second charge)
{
  "outcomeId": "out_01HQe001", "bookingRef": "bkg_20270412_0007", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
  "version": 2, "bookingStatus": "CONFIRMED", "cancelledBy": null, "rejectionReason": null,
  "originalPaymentRef": "pay_01HQd90X", "returnPayout": null,
  "occurredAt": "2027-03-05T06:30:00Z"
}
```

```json
// PP → CP request — return payout completed after a cancellation
{
  "outcomeId": "out_01HQf9ZZ", "bookingRef": "bkg_20270412_0007", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
  "version": 5, "bookingStatus": "CANCELLED", "cancelledBy": "CUSTOMER", "rejectionReason": null,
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
  "outcomeId": "out_01HQd9R1", "bookingRef": null, "cpOrderId": "87c52a68-3bbc-50a3-b472-cfaa296d47d3",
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
// reviewId=null alone never proves review eligibility; a missing bookingRef cannot be used to create a review.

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
    { "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "bkg_20270412_0007", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
      "providerName": "Sheraton Hotel", "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14",
      "quantity": 1, "total": { "amount": 3240000, "currency": "VND" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": null }
  ],
  "notReviewed": [
    { "orderId": "8bb8dc82-b28e-57f5-a404-5649c49e05d2", "bookingRef": "bkg_20270101_0003", "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428",
      "providerName": "Muong Thanh Hotel", "roomName": "Superior Double", "checkIn": "2027-01-01", "checkOut": "2027-01-03",
      "quantity": 1, "total": { "amount": 2400000, "currency": "VND" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": null }
  ],
  "past": [
    { "orderId": "c221b465-43c1-5abc-b51b-a3ea34a880e4", "bookingRef": "bkg_20260901_0001", "providerId": "09276ace-c4b5-50f0-8028-9d84632def01",
      "providerName": "Bondi Beach House", "roomName": "Ocean Double", "checkIn": "2026-09-01", "checkOut": "2026-09-04",
      "quantity": 1, "total": { "amount": 56700, "currency": "AUD" }, "status": "CONFIRMED",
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

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend (CP then sends 7a to PP; Ultimo:
Kafka `booking.quote.create`, waiting for the correlated reply)
**Data exchanged:** provider id, room id, dates, quantity, adult/child counts → `orderId` + `DRAFT` + price (subtotal,
discount, total) + property time zone + `expiresAt`. The customer and the membership tier come from the access
token and the Premium module, never from the request.
**Purpose:** Fix the exact amount to pay and give the payment (7b) an `orderId` to charge.
**SRS:** CP-BOOK-S01, S02 (quantity ≤ adults + children), CP-MONEY-M01 / PP-DISCOUNT-S02.

**Schema**

```jsonc
// POST /orders — Request
{
  "providerId": "string",              // from the search result; CP passes it to PP in the quote (7a)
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
{ "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "roomId": "room_twin_01", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1, "adults": 2, "children": 0 }
```

```json
// Response 201 (Premium customer; PP applied the 10% package — same quote as the 7a example)
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "status": "DRAFT",
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Sheraton Hotel",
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
// POST /orders/89105267-fc78-5eed-98e4-85e09ed719ae/cancel — Request
{ "reason": "Change of plans" }
```

```json
// Response 202
{ "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "bkg_20270412_0007", "cancellationStatus": "REQUESTED" }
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
      "id": "string",                  // the session id (cs_…) or the PaymentIntent id (pi_…); a session id is matched to the stored checkout_session_id
      "payment_intent": "string|null", // session only — the PaymentIntent id = the paymentRef CP stores and passes to PP (7c)
      "payment_status": "paid|unpaid", // session only — CP records SUCCEEDED only on "paid"
      "amount_total": "integer",       // session only, minor units — must equal the stored attempt's amount
      "currency": "string",            // lower-case in Stripe, e.g. "vnd"
      "metadata": {                    // set by CP on the checkout session and on its PaymentIntent
        "purpose": "BOOKING|PREMIUM",
        "orderId": "string|null",      // BOOKING only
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
// (real Stripe ids start with "evt_" / "cs_" / "pi_"; the PaymentIntent id reuses the 7c placeholder)
{
  "id": "2f8a58b9-8d6c-5b16-93d8-6c793acf4754",
  "type": "checkout.session.completed",
  "data": { "object": {
    "id": "cs_test_a1B2c3D4", "payment_intent": "pay_01HQd90X", "payment_status": "paid",
    "amount_total": 3240000, "currency": "vnd",
    "metadata": { "purpose": "BOOKING", "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "subscriptionId": null,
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

**Proposed CP status mapping for review.** With no payment attempt return `NOT_STARTED`. Expose internal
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
// Response 404 → Error "ORDER_NOT_FOUND" (no such order, or it belongs to another customer)
```

**Example**

```json
// Response 200 — paid; CP has sent the booking to PP and waits for its answer
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": null, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Sheraton Hotel",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 3240000, "currency": "VND" }, "status": "AWAITING_PP", "returnPayoutStatus": null,
  "cancellationStatus": null, "reviewId": null, "paymentStatus": "SUCCEEDED", "failureReason": null, "expiresAt": "2027-03-05T04:05:00Z"
}
```

```json
// Response 200 — the checkout page expired after a declined card; no booking was sent
{
  "orderId": "d32c801f-9b42-5c13-911a-ad69d321b1aa", "bookingRef": null, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Sheraton Hotel",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 3240000, "currency": "VND" }, "status": "DRAFT", "returnPayoutStatus": null,
  "reviewId": null, "paymentStatus": "FAILED", "failureReason": "card_declined: insufficient_funds",
  "expiresAt": "2027-03-05T04:20:00Z"
}
```

### Ultimo — planned  · U · Kafka
CP sends `booking.quote.create`, `booking.create` and `booking.cancel` on `pp.requests`; PP replies on
`pp.responses` (CP-MONEY-U01). PP reports outcomes (confirmation, cancellation, rejection) as `booking.outcome.record` on `booking.outcome`
and return-payout status as `payout.status.record` on `payout.status`, and CP acknowledges each on `cp.responses`,
clearly distinguishing pending/cancelled from completed (CP-MONEY-U02/U03). _(Escrow, CP-MONEY-U04, is out of scope.)_

**Example — Kafka messages (data uses the schemas above)**

```json
// → pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_b301", "correlationId": "req_booking_7a1",
  "operation": "booking.create", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-05T04:00:00Z",
  "data": {
    "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "quoteId": "qte_01HQd7K1", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
    "membershipTier": "PREMIUM", "roomId": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
    "checkIn": "2027-04-12", "checkOut": "2027-04-14",
    "payment": { "paymentRef": "pay_01HQd90X",
                 "amount": { "amount": 3240000, "currency": "VND" }, "paidAt": "2027-03-05T03:59:12Z" }
  }
}
```

```json
// → pp.responses
{
  "schemaVersion": "1.0", "messageId": "msg_b302", "correlationId": "req_booking_7a1",
  "operation": "booking.create", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-05T04:00:02Z", "ok": true,
  "data": { "bookingRef": "bkg_20270412_0007", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
            "bookingStatus": "PENDING_APPROVAL", "paymentRef": "pay_01HQd90X", "version": 1 },
  "error": null
}
```

```json
// → pp.responses — rooms gone after payment: no booking; a REJECTED outcome follows (7e)
{
  "schemaVersion": "1.0", "messageId": "msg_b303", "correlationId": "req_booking_7a2",
  "operation": "booking.create", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-05T04:00:03Z", "ok": false, "data": null,
  "error": { "code": "INSUFFICIENT_AVAILABILITY", "message": "Requested quantity is unavailable.", "details": [] }
}
```

```json
// → booking.outcome  (the booking part of the 7e outcome)
{
  "schemaVersion": "1.0", "messageId": "msg_b304", "correlationId": "out_01HQe001",
  "operation": "booking.outcome.record", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-05T06:30:00Z",
  "data": { "outcomeId": "out_01HQe001", "bookingRef": "bkg_20270412_0007", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
            "version": 2, "bookingStatus": "CONFIRMED" }
}
```

```json
// → payout.status  (the payout part, after a customer cancellation)
{
  "schemaVersion": "1.0", "messageId": "msg_b305", "correlationId": "out_01HQe004",
  "operation": "payout.status.record", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-20T02:10:05Z",
  "data": { "outcomeId": "out_01HQe004", "bookingRef": "bkg_20270412_0007", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
            "version": 4, "originalPaymentRef": "pay_01HQd90X",
            "returnPayout": { "payoutRef": null, "status": "PENDING",
                              "amount": { "amount": 3240000, "currency": "VND" }, "failureReason": null },
            "occurredAt": "2027-03-20T02:10:05Z" }
}
```

**Agreed with Group 11** _(see the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md))_:
- Pay first, then book; no escrow on either side.
- Quote: PP calculates, valid **15 minutes**, and PP honours a quote paid before it expires; rounding as in Conventions.
- Rooms gone after payment: `409 INSUFFICIENT_AVAILABILITY`, no booking, money returned by return payout, reported
  through 7e as `REJECTED` with `bookingRef: null`. A wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the
  quote expired (`QUOTE_EXPIRED`) is handled the same way (agreed 3 Dec). Any other refusal after payment
  (`NOT_FOUND`, `INVALID_REQUEST`) still gets a `REJECTED` outcome, and the money is returned by hand.
- Outcome delivery (7e): `outcomeId` de-duplication and `version` ordering per `cpOrderId`; a repeated
  `cpOrderId` in 7c is the same booking.
- Status enums: booking `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`; return payout
  `PENDING | SUCCEEDED | FAILED` with the gateway's cause when FAILED.
- Customer cancellation only before the first stay day, in the property's time zone.
- Payment gateway: **Stripe** test mode, in **one shared Stripe test account held for the provider** (agreed 3 Dec):
  CP charges the customer into it (7b) and PP sends return payouts from it (7d/7e). The test keys are shared privately
  between the teams and kept only in local settings, never in a repo.

- Booking create path: **`POST /bookings`**.
- Booking shards on PP's side (Group 11, 3 Dec): CP sends `providerId` in the quote (7a); PP finds the shard from
  `quoteId` in 7c and from `bookingRef` in 7d, so CP always sends both back unchanged.

**Still to agree with PP:** nothing for this section.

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

### <a id="ep-ws-protocol"></a>9a.1 Live connection control and recovery

**Proposed WebSocket protocol.** The frame formats and close codes below, including `notification.created` in §9a, are pending review.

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

`notification.created` contains the complete Notification DTO below, including every required field shown in the complete example. No browser ACK or socket mark-read command; mark-read stays REST. Proposed close codes: 4401 invalid/expired/revoked auth; 4403 wrong role; 4408 auth timeout; standard 1009 oversized message, 1008 protocol violation, 1011 internal/dependency failure, 1000/1001 normal close/shutdown. **4429 is reserved for later rate-limit hardening**, with defensive client backoff. Close reasons contain no credentials. Handshake rejection can appear as an opaque browser network failure.

Recheck current account/family/revocation state before sends and during heartbeat; close at expiry/logout. Refresh only through the shared Auth coordinator, then reconnect; no in-band account switching. One consecutive 4401 recovery budget avoids refresh loops; reset only after stable authenticated operation/new explicit login. Use bounded exponential reconnect backoff/jitter; stop on logout/protocol/role rejection. Enforce bounded message/queue sizes and serialized sends; initial topology is one backend process.

On every `auth.ok`, buffer frames while fetching the newest inbox page and merge by `notificationId`. Preserve confirmed `readAt`. A toast does not mark a notice as read. Reconcile on reconnect, focus, opening the inbox and manual refresh. Fetch the unread-filtered total for the bell. Without a periodic inbox poll, a lost frame on a continuously focused tab may wait for the next trigger. Paginate older history normally. Payment and booking pages re-read authoritative state.

Refresh membership on reconciliation. Until an authoritative expiry boundary is available, check only membership every 60 seconds while Premium content is visible. Hide that content and invalidate stale counts on a failed check. On expiry, purge EVENT payloads, including toasts and cached pages, and reload visible counts. Guard frames and REST responses by account, session and entitlement generation so stale responses cannot restore hidden data.

**Proposed visibility (#35 and #42).** Save an authorized IN_APP notice with immutable `published_at` in the caller's core transaction. It becomes visible on commit, regardless of socket success. EMAIL has no publication time. GET and workers never publish. For EVENT, bind the original favorite instance and expected event version to the outgoing request in CP. Verify that context and current Premium, status and timing through commit. Definitive ineligibility creates no notice. Unknown eligibility before publication or queue acceptance remains retryable. If the worker finds definitive ineligibility after publication but before queue acceptance, suppress the push and preserve the published row and read state.

**Queued EVENT delivery.** The worker calls `NotificationPushEligibility.mayPush(customerId, notificationId)` before queueing. A negative result suppresses the push. An unavailable check is retryable. After acceptance, the socket adapter checks again immediately before sending. A negative result drops the frame. If the check fails, send no payload and close only that socket with the proposed code 1011 for REST recovery. Neither outcome after acceptance changes the worker result, publication time or read state.

List only the customer's published IN_APP notices. Published EVENT history survives unfavorite, is hidden while Premium is inactive and can reappear after confirmed renewal. Apply the same visibility to pages, totals, counts and mark-read. BOOKING and SUBSCRIPTION remain available to standard customers. Keep routing, publication and eligibility metadata private.

For an EVENT notice, resolve `event.cityId` against `GET /cities` and format `event.startsAt` with the matching IANA `timeZone`. The full Event returned by `GET /events` already includes its zone. If the city cannot be resolved, show a clearly labelled UTC time until the lookup succeeds. The browser's local zone may differ from the event's.

### <a id="ep-notifications"></a>9a. Notification inbox & real-time push  `[Internal]`  · M
- `GET /notifications` — 20 newest visible rows per page ordered by `(created_at DESC, notification_id DESC)`. Bind the opaque cursor to the customer and filter. `unreadOnly` defaults to false. Return integer `total` over all visible matching rows before pagination. Use `unreadOnly=true` for the unread count.
- `POST /notifications/{notificationId}/read` — **204** on first and repeat reads, preserving the first `readAt`. The proposed response for missing, foreign, EMAIL and currently hidden rows is `404 NOTIFICATION_NOT_FOUND`.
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
// POST /notifications/{notificationId}/read — no body · 204 for a visible notice, otherwise 404 NOTIFICATION_NOT_FOUND (proposed)
// Proposed WS /ws/notifications frame — authenticate in the first frame. Server → client after auth.ok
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
      "bookingRef": "bkg_20270412_0007",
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
      "booking": { "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "bkg_20270412_0007",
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
          "type": "HOTEL", "overallRating": 4.7, "pricePerNight": { "amount": 1200000, "currency": "VND" },
          "roomName": "Deluxe Twin", "roomType": "SINGLE_TWIN" },
        { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "name": "Viet Tri Riverside Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png",
          "type": "HOTEL", "overallRating": 4.6, "pricePerNight": { "amount": 950000, "currency": "VND" },
          "roomName": "Standard Double", "roomType": "DOUBLE" }
      ],
      "searchLink": "/search?cityId=VN-VTR"
    }
  ],
  "nextCursor": null, "total": 2
}
```

```json
// Proposed WS /ws/notifications frame — server → client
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
      "bookingRef": "bkg_20270412_0007",
      "bookingStatus": "CANCELLED",
      "returnPayoutStatus": "PENDING",
      "cancellationStatus": null
    }
  }
}
```

**To agree with PP:** nothing — internal only.

---

## Cross-cutting items to agree with PP

_Agreed between Team 12 and Group 11 — the signed list is [`CP-PP-Agreement.md`](PP-Agreement/CP-PP-Agreement.md)._

- **Inter-subsystem auth (INT-M03):** **Kafka** — PP creates CP's username and password (a SASL login; the variant and TLS are still open) and
  topic permissions (agreed 11 Dec). **Open correction:** which team writes to and reads from each of the 7 topics,
  and the consumer groups, are still being agreed with Group 11 (each side must also be able to answer the other's
  requests).
  **REST** — every partner call carries the shared squad secret in an `X-Service-Auth` header until the squad
  agrees the REST credential (token or API key) at the next squad meeting. Both subsystems **reject untrusted
  callers**. This is separate from the end-user JWT.
- **Naming + Kafka — decided:** `camelCase` JSON; channels named as PP proposed (`pp.requests`, `pp.responses`,
  `booking.outcome`, `payout.status`; CP's `cp.requests`, `cp.responses`, `cp.events` in the same style); the `operation` field selects the operation; `correlationId`
  correlation and resend (INT-U02/U03). See *Kafka topics and envelope*.
- **Shared ID ownership — decided:** PP mints `providerId`, `roomId`, `quoteId`, `bookingRef`; CP mints
  `customerId`, `cpOrderId`, `reviewId`. Plain strings, never changed once issued; `quoteId` and `bookingRef` are up to
  64 characters and CP sends them back unchanged.
- **City IDs — decided:** PP owns the city list (`GET /cities` → PP, §4). IDs are `{country}-{code}`, e.g.
  `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`; CP keeps a copy for events and search.
- **Money — decided:** integer minor units + ISO currency; rooms in the property's currency (`AUD`, `VND`);
  Premium in `USD`; rounding as in Conventions. No FX conversion is exchanged.
- **Error format — agreed 3 Dec:** the `Error` type and the partner error codes under *Shared common types*.
- **Stable entry points (PP-BOOK-U01):** CP always calls PP through PP's normal base URL and Kafka topics, never a
  specific server, so PP's backup booking service can take over without any change on CP's side.
- **Base URLs:** each team shares its base URL before the Milestone 2 deployment. No URL versioning — every Kafka
  message carries `schemaVersion`.

---

## Team meeting agenda (decisions to make)

1. ~~Assign **Owner** and **Reviewer**~~ — done (Owner: Ngọc Tài; Reviewers: rest of the team). Repo: `SharedDocumentation` (squad org) is the official copy (TW-S02/S06).
2. ~~Agree conventions~~ — agreed with Group 11: camelCase, ISO-8601 UTC, Money + rounding, `X-Service-Auth`. Error format and code list agreed with Group 11 on 3 Dec.
3. ~~Agree Kafka topic names~~ — Group 11's channel names (3 Dec) + `operation` + `correlationId`.
4. ~~Confirm the **rating-stats** (PP→CP) and **event topics** (CP-owned) directions as CP's to expose~~ — done: CP answers rating requests (6b) and owns `cp.events`.
5. ~~Decide the Medium payment provider~~ — Stripe.
6. ~~Split who writes the PP half of each partner exchange~~ — done: each team writes its own side; Group 11's side is in their External contract.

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
