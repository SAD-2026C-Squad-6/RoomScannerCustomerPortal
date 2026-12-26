# RoomScanner API Contract — Customer Portal (CP) · External exchanges

**Status:** Milestone 2. Everything is agreed except items marked **proposed** or **open**, which still need Group 11's confirmation. The rules agreed with Group 11 are listed in the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md).
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-12-22 · **Milestone 2 API-contract deadline:** Fri 1 Jan 2027, 18:00, in the squad repo (Common Req §4 / TW-S06).
**Scope:** The **graded API contract** — the services CP supplies to / consumes from **Provider Portal** (the partner subsystem, TW-S06), plus the cross-ecosystem PMS. CP-only internal endpoints live in the companion file **`Team12_API_Contract_Internal.md`**.
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

> Backend target: **Medium architecture + Ultimo Kafka integration** — every CP↔PP exchange below is planned over Kafka (INT-U01/U02/U03); the Premium discount comes inside the room details. See *Level strategy* for the full in-scope / out-of-scope list.

---

## Operations summary

Legend for Tag: `[P]` Partner (crosses to PP). Direction: `CP→PP` CP calls PP · `PP→CP` PP calls CP.

| # | Feature | Endpoint / operation | Tag | Data exchanged → purpose | Protocol · direction | SRS (CP / PP) |
|---|---------|----------------------|-----|--------------------------|----------------------|---------------|
| 1 | Room search | [`GET /search`](#ep-search) | [P] CP→PP | city, keyword, provider/room types, amenities, dates → matching providers + room summaries in PP's order; find accommodation | REST · GET (U: Kafka) | CP-SEARCH-S01–M03 / PP-SEARCH-S01–U02 |
| 2 | Room search | [`GET /providers/{id}/rooms`](#ep-provider-rooms) | [P] CP→PP | provider id + the search fields (city, dates, filters) → room listings (price, qty, images, amenities, Premium discount); show a provider's rooms | REST · GET | CP-SEARCH-S03 / PP-SEARCH-S03 |
| 3 | Room search | [`GET /cities` → PP](#ep-pp-cities) | [P] CP→PP | — → PP's city list (id, name, country, time zone); the same city ids in search, events and PP branches | REST · GET (U: Kafka) | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |
| 4 | Events | [Event → provider suggestions](#ep-event-suggestions) | [P] CP→PP, PP→CP | event id + city → top-2 providers in that city; suggest stays for a favorited event | Kafka (REST fallback) | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02/M01/U01-02 |
| 5 | Premium | [Premium discount inside room details](#ep-discount) | [P] CP→PP | returned in `GET /providers/{id}/rooms` (no separate call): the room's Premium package (type, value); display only — the charged price comes from the quote | REST · GET (U: Kafka, with room details) | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 6 | Reviews | [`GET /providers/{id}/rating-stats`](#ep-rating-stats) | [P] PP→CP | provider id → CP-calculated Overall + subcategory stats + feedback %; PP displays stats | REST · GET (U: Kafka) | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 7 | Reviews | [Review eligibility → PP](#ep-review-eligibility) | [P] CP→PP | booking ref + customer id → provider, eligible flag, first stay day, time zone, reason; allow reviews only from the first day of a confirmed stay | REST · GET (U: Kafka) | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| 8 | Booking | [`POST /quotes` → PP](#ep-booking-quote) | [P] CP→PP | provider, room, dates, qty, tourist counts, membership → quote id + subtotal/discount/total + policy + property time zone + expiry; fix the price to charge before payment | REST · POST (U: Kafka) | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S01/S02, PP-BOOK-S01 |
| 9 | Payment | [`POST /payments`](#ep-payments) | [I] CP→gateway | CP order id → PENDING + Stripe checkout page; pay first — Stripe's webhook confirms the payment, then the payment ref is passed to PP in the booking order | REST · POST | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 10 | Booking | [`POST /bookings` → PP](#ep-booking-create) | [P] CP→PP | CP order id, customer, membership, room, qty, tourist counts, dates **+ payment ref** → booking ref + PENDING_APPROVAL; reserve rooms only after a successful payment | REST · POST (U: Kafka) | CP-BOOK-S01/S02, CP-MONEY-M01 / PP-BOOK-S01/S02, PP-MONEY-M01 |
| 11 | Booking | [`POST /bookings/{ref}/cancel`](#ep-booking-cancel) | [P] CP→PP | booking ref, order id, customer id → cancelled booking + original payment ref + **return-payout** status (separate provider→customer payout, not a refund) | REST · POST (U: Kafka) | CP-MONEY-M02/M03 / PP-MONEY-M02/M03 |
| 12 | Booking | [`POST /booking-outcomes`](#ep-booking-outcome) | [P] PP→CP | outcome id + version, booking status, payment ref, return payout → ack; PP reports confirmation / cancellation / payout status, CP notifies the customer in real time | REST · POST (U: Kafka) | CP-MONEY-S01/M02/M03 / PP-MONEY-S01/M02/M03 |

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
- Auth: application JWT/JWE in `Authorization: Bearer <token>` for internal calls. Partner REST calls carry the
  shared squad secret in `X-Service-Auth`; Kafka uses the per-team username and password PP issues
  (see *Kafka access* and Cross-cutting).
- **Fixed codes (Squad Meeting 2):** messages carry codes and each portal shows its own labels. New codes may be
  added later; existing codes are never renamed or removed.
  - Room types: `BUNK`, `SINGLE_TWIN`, `DOUBLE`
  - Amenities: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`, `PRIVATE_BATHROOM`, `AIR_CONDITIONING`,
    `DISABLED_FACILITIES`
  - Provider types: `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`

**Shared common types** _(agreed with Group 11, 3 Dec)_

```jsonc
// Error — returned on any 4xx/5xx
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

## §4. Room search & room details  `[Partner — CP→PP]`
SRS: CP-SEARCH-S01–S03, M01–M03. PP owns the catalogue + authoritative availability; CP sends criteria
and renders results. Transport: **REST (Medium)** → **Kafka (Ultimo, planned — PP-SEARCH-U02)**.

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

## §5. Premium benefits — external exchanges
SRS: CP-EVENT-M02/M03, U01–U03; CP §3 "Premium room discounts". PP owns event suggestions + discount packages.

> Internal Premium endpoints (subscription, event admin/favorites) are in `Team12_API_Contract_Internal.md` §5.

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

## §6. Rating statistics — external exchange (PP→CP)
SRS: CP-RATING-M03, U01/U02. CP owns reviews (Primary Resource) and supplies the statistics PP displays.

> The internal review CRUD endpoints are in `Team12_API_Contract_Internal.md` §6.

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

**Frontend calls that drive this flow** (internal, `Team12_API_Contract_Internal.md` §7g–7j): `POST /orders` starts steps 1–2 (quote + draft order) · `POST /payments` opens Stripe's checkout page for step 3; once Stripe's webhook (`POST /webhooks/stripe`) confirms the payment, CP sends 7c by itself · `GET /orders/{orderId}` shows the payment result and one booking · `POST /orders/{orderId}/cancel` starts 7d.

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

> The customer's booking-history view (`GET /bookings/me`) is internal — see `Team12_API_Contract_Internal.md` §7.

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

## Requirement coverage map (external exchanges)

| Exchange | CP SRS IDs | PP-side IDs | Transport |
|---|---|---|---|
| §4 Room search | CP-SEARCH-S01–M03 | PP-SEARCH-S01–U02 | REST (M) → Kafka (U, planned) |
| §5 Event suggestions | CP-EVENT-M02/M03, U01–U03 | PP-EVENT-S02/M01/U01-02 | Kafka (REST fallback) |
| §5 Premium discount | CP §3 Discounts, CP-MONEY-M01 | PP-DISCOUNT-S01/S02 | inside §4 room details |
| §6 Rating-stats + review eligibility | CP-RATING-S01, M03, U01/U02 | PP-RATING-S01/M01/U01, PP-BOOK-S01 | REST (M) → Kafka (U, planned) |
| §7 Quote, booking & payment | CP-BOOK-S01/S02, CP-MONEY-S01–U03 (U04 escrow skipped) | PP-BOOK-S01/S02, PP-MONEY-S01/M01–M03, PP-DISCOUNT-S01/S02 | REST (M) → Kafka (U, planned) |
| §8 Cross-ecosystem PMS | BE-U09 | partnered squad(s) + shared PMS | **Skipped** |

_Contract-format coverage: **TW-S06** (abstract req/resp) ✅ · **TW-M01** (typed JSON) ✅ · **TW-U04** (example JSON per endpoint) ✅ · **INT-U02/U03** (Kafka channels + correlation + resend) ✅._

> **Companion:** CP-only internal endpoints → [`Team12_API_Contract_Internal.md`](Team12_API_Contract_Internal.md)
