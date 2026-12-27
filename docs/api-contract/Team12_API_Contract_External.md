# RoomScanner API Contract — Customer Portal (CP) · External exchanges

**Status:** Milestone 2. Everything is agreed except items marked **proposed** or **open**, which still need Group 11's confirmation. The rules agreed with Group 11 are listed in the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md).
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-12-25 · **Milestone 2 API-contract deadline:** Fri 1 Jan 2027, 18:00, in the squad repo (Common Req §4 / TW-S06).
**Scope:** The **graded API contract** — the services CP supplies to / consumes from **Provider Portal** (the partner subsystem, TW-S06), plus the cross-ecosystem PMS. CP-only internal endpoints live in the companion file **`Team12_API_Contract_Internal.md`**.
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

> Backend target: **Medium architecture + Ultimo Kafka integration** — **every CP↔PP exchange below goes over Kafka**, in both directions (INT-U01/U02/U03; agreed with Group 11 on 22 Dec, as in their contract v2.1). There are no partner REST calls. The Premium discount comes inside the room details. See *Level strategy* for the full in-scope / out-of-scope list.

---

## Operations summary

Legend for Tag: `[P]` Partner (crosses to PP). Direction: `CP→PP` CP calls PP · `PP→CP` PP calls CP.

| # | Feature | Operation | Tag | Data exchanged → purpose | Channels (request → reply) | SRS (CP / PP) |
|---|---------|-----------|-----|--------------------------|----------------------------|---------------|
| 1 | Room search | [`catalogue.search`](#ep-search) | [P] CP→PP | city, keyword, provider/room types, amenities, dates → matching providers + room summaries in PP's order; find accommodation | Kafka · `pp.requests` → `pp.responses` | CP-SEARCH-S01–M03 / PP-SEARCH-S01–U02 |
| 2 | Room search | [`catalogue.provider.get`](#ep-provider-rooms) | [P] CP→PP | provider id + the search fields (city, dates, filters) → room listings (price, qty, images, amenities, Premium discount); show a provider's rooms | Kafka · `pp.requests` → `pp.responses` | CP-SEARCH-S03 / PP-SEARCH-S03 |
| 3 | Room search | [`catalogue.cities.list`](#ep-pp-cities) | [P] CP→PP | — → PP's city list (id, name, country, time zone); the same city ids in search, events and PP branches | Kafka · `pp.requests` → `pp.responses` | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |
| 4 | Events | [`event.favorited` → `event.notification`](#ep-event-suggestions) | [P] CP→PP, PP→CP | event id + city → top-2 providers in that city; suggest stays for a favorited event | Kafka · `pp.requests` → `cp.events` | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02/M01/U01-02 |
| 5 | Premium | [Premium discount inside the room details](#ep-discount) | [P] CP→PP | returned in `catalogue.provider.get` (no separate operation): the room's Premium package (type, value); display only — the charged price comes from the quote | Kafka · inside the room-list reply | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 6 | Reviews | [`rating.stats.get`](#ep-rating-stats) | [P] PP→CP | provider id (or up to 50 provider ids) → CP-calculated Overall + subcategory stats + feedback %; PP displays stats | Kafka · `cp.requests` → `cp.responses` | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 7 | Reviews | [`booking.eligibility.get`](#ep-review-eligibility) | [P] CP→PP | booking ref + customer id → provider, eligible flag, first stay day, time zone, reason; allow reviews only from the first day of a confirmed stay | Kafka · `pp.requests` → `pp.responses` | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| 8 | Booking | [`booking.quote.create`](#ep-booking-quote) | [P] CP→PP | provider, room, dates, qty, tourist counts, membership → quote id + subtotal/discount/total + policy + property time zone + expiry; fix the price to charge before payment | Kafka · `pp.requests` → `pp.responses` | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S01/S02, PP-BOOK-S01 |
| 9 | Payment | [`POST /payments`](#ep-payments) | [I] CP→gateway | CP order id → PENDING + Stripe checkout page; pay first — Stripe's webhook confirms the payment, then the payment ref is passed to PP in the booking order | REST · POST (CP and the Stripe gateway, not PP) | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 10 | Booking | [`booking.create`](#ep-booking-create) | [P] CP→PP | CP order id, customer, membership, room, qty, tourist counts, dates **+ payment ref** → booking ref + PENDING_APPROVAL; reserve rooms only after a successful payment | Kafka · `pp.requests` → `pp.responses` | CP-BOOK-S01/S02, CP-MONEY-M01 / PP-BOOK-S01/S02, PP-MONEY-M01 |
| 11 | Booking | [`booking.cancel`](#ep-booking-cancel) | [P] CP→PP | booking ref, order id, customer id → cancelled booking + original payment ref + **return-payout** status (separate provider→customer payout, not a refund) | Kafka · `pp.requests` → `pp.responses` | CP-MONEY-M02/M03 / PP-MONEY-M02/M03 |
| 12 | Booking | [`booking.outcome.record` and `payout.status.record`](#ep-booking-outcome) | [P] PP→CP | outcome id + version, booking status, payment ref, return payout → acknowledgement; PP reports confirmation / cancellation / payout status, CP notifies the customer in real time | Kafka · `booking.outcome` and `payout.status` → `cp.responses` | CP-MONEY-S01/M02/M03 / PP-MONEY-S01/M02/M03 |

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
- `quoteId` and `bookingRef` are text of up to 64 characters in PP's own format: a `bookingRef` starts with the number
  of the PP database that holds the booking (e.g. `17-3f9a…`), and a `quoteId` is a UUID that carries the same number.
  CP stores them as received, sends them back unchanged and never reads anything out of them.
- Timestamps in ISO-8601, UTC (e.g. `2027-04-12T00:00:00Z`). Stay dates (`checkIn`, `checkOut`, `eligibleFrom`) as
  `YYYY-MM-DD` in the property's local calendar; time zones as IANA names (e.g. `Asia/Ho_Chi_Minh`).
- Money as integer **minor units** + ISO-4217 currency code. **Every price is in `USD`**, in cents (`7000` = US$70.00),
  in both countries (Australia and Vietnam), with no conversion: search, quotes, payments and return payouts (agreed
  with Group 11, 21–22 Dec). **Premium** is fixed by the SRS at **USD 100/year** = `{ "amount": 10000, "currency":
  "USD" }`. Any card-side conversion is handled by the payment gateway.
- **Rounding:** PP rounds computed prices (discounts, totals) half-up to the cent.
- Auth: application JWT/JWE in `Authorization: Bearer <token>` for CP's own frontend calls. Between the portals only the
  Kafka login and the topic permissions count (see *Kafka access*).
- **Fixed codes (Squad Meeting 2):** messages carry codes and each portal shows its own labels. New codes may be
  added later; existing codes are never renamed or removed.
  - Room types: `BUNK`, `SINGLE_TWIN`, `DOUBLE`
  - Amenities: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` (four since 22 Dec: Group 11 dropped
    `PRIVATE_BATHROOM`, `AIR_CONDITIONING` and `DISABLED_FACILITIES` before either portal used them)
  - Provider types: `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`. Replies use these codes too (a provider's `type`
    is `HOTEL`, not `Hotel`).

**Shared common types** _(agreed with Group 11, 3 Dec)_

```jsonc
// Error — the `error` of a reply with `ok: false` (and the body of CP's own REST errors)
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

**Error codes in partner replies** _(agreed with Group 11, 3 Dec, 13 Dec and 21 Dec)_

The code travels in the reply's `error`, with `ok: false`. There are no HTTP status codes between the portals.

| Code | Used in | Meaning |
|---|---|---|
| `INSUFFICIENT_AVAILABILITY` | 7a, 7c | not enough free rooms; in 7c the paid order is rejected and the money returned (7e `REJECTED`) |
| `AMOUNT_MISMATCH` | 7c | the paid amount is not the quote total; rejected and returned the same way |
| `QUOTE_EXPIRED` | 7c | `paidAt` falls after the quote deadline. PP rejects the order and returns the payment even if Checkout closure was delayed |
| `CANCELLATION_CLOSED` | 7d | the first stay day has started in the property's time zone |
| `NOT_FOUND` | partner lookups | unknown provider, room, quote or booking. A valid provider with no CP reviews is not "not found": it gets empty statistics (6b) |
| `INVALID_REQUEST` | any | a field is missing or wrong (`details[]` names it); also a repeated `messageId` with a different body, and an event request for a city PP doesn't know |
| `INVALID_PROVIDER_ID` | 6b | the provider id is not a valid UUID |
| `INVALID_SCOPE` | 6b | `scope` is an empty list or has an unknown value (leaving `scope` out means every category) |
| `INVALID_COMMENTS_LIMIT` | 6b | `commentsLimit` is outside 1–20 (agreed 13 Dec) |
| `INVALID_CURSOR` | 6b | `commentsCursor` is malformed, belongs to a different query, or is older than 15 minutes (expiry is checked first) |
| `COMMENTS_CHANGED` | 6b | reviews changed between two comment pages: drop the earlier pages and start again without a cursor (agreed 13 Dec) |
| `REVIEW_READ_UNAVAILABLE` | 6b | CP's review database can't be read; never sent as zero ratings (PP shows "Ratings are unavailable right now") |

When a specific code fits, it is used instead of `INVALID_REQUEST`. A login the broker doesn't know is refused at the
connection, so there is no error message for it.

---

## §4. Room search & room details  `[Partner — CP→PP]`
SRS: CP-SEARCH-S01–S03, M01–M03. PP owns the catalogue + authoritative availability; CP sends criteria
and renders results. Transport: **Kafka** — requests on `pp.requests`, replies on `pp.responses`, matched by
`correlationId` (PP-SEARCH-U02, INT-U02); resends as in *Resend and repeats* (INT-U03).

### <a id="ep-search"></a>`catalogue.search` → PP search service  · S→M
CP's frontend calls CP's backend (`GET /search`, Internal file), which asks PP with `catalogue.search`.

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `catalogue.search` · `[Partner]` CP→PP
**Data exchanged:** city id, keyword, provider types, room types, amenities, stay dates, paging cursor and page size →
matching providers with room summaries (price, rooms left, rating), in PP's order. No room count: the number of
rooms and guests is sent later, in the quote (7a).
**Purpose:** Find accommodation providers at the destination and lazy-load more results.
**SRS:** CP-SEARCH-S01–S03, M01–M03 / PP-SEARCH-S01–S03, M01/M02, U02.

**Schema**

```jsonc
// CP → PP: the request's data (operation "catalogue.search" on pp.requests)
{
  "cityId": "string",              // required · agreed city id, e.g. "VN-HCM", "AU-SYD"
  "keyword": "string|null",         // optional · 1–100 characters, the text from CP's search bar, e.g. "single bed free wifi" (CP-SEARCH-S01)
  "providerTypes": ["string"],      // optional · 0+ of RESORT | HOTEL | MOTEL_HOSTEL | HOMESTAY
  "roomTypes": ["string"],          // optional · 0+ of BUNK | SINGLE_TWIN | DOUBLE
  "amenities": ["string"],          // optional · 0+ of the 4 amenity codes (CP-SEARCH-S02)
  "checkIn": "date",                // required · YYYY-MM-DD, not before today in the city's time zone
  "checkOut": "date",               // required · after checkIn; at most 30 nights
  "cursor": "string|null",          // from the last reply's nextCursor (CP-SEARCH-M02)
  "pageSize": "integer"             // 1–50, default 20; CP sends 20
}
```

```jsonc
// PP → CP: the data of an ok reply (pp.responses)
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
// Errors (ok = false): INVALID_REQUEST when a rule above is broken (a missing city or date, a past check-in, more
// than 30 nights, an unknown code, a bad cursor); details[] names the field.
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

**Example — Kafka messages**

```json
// → pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_7f01", "correlationId": "req_search_1c90",
  "operation": "catalogue.search", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-01-10T09:00:00Z",
  "data": { "cityId": "VN-HCM", "keyword": "single bed free wifi",
            "providerTypes": ["HOMESTAY"], "roomTypes": ["SINGLE_TWIN"], "amenities": ["FREE_WIFI"],
            "checkIn": "2027-01-15", "checkOut": "2027-01-18", "cursor": null, "pageSize": 20 }
}
```

```json
// → pp.responses
{
  "schemaVersion": "1.0", "messageId": "msg_7f02", "correlationId": "req_search_1c90",
  "operation": "catalogue.search", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-01-10T09:00:01Z",
  "ok": true,
  "data": {
    "providers": [
      {
        "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "name": "Saigon Garden Homestay",
        "logoUrl": "https://cdn.roomscanner.example/logos/saigon_garden.png",
        "type": "HOMESTAY", "overallRating": 4.5,
        "amenities": ["FREE_WIFI", "KITCHEN"], "roomTypes": ["SINGLE_TWIN", "DOUBLE"],
        "roomSummaries": [
          { "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "roomType": "SINGLE_TWIN",
            "quantityAvailable": 3, "pricePerNight": { "amount": 7000, "currency": "USD" } }
        ]
      }
    ],
    "nextCursor": "eyJvZmZzZXQiOjIwfQ"
  },
  "error": null
}
```

### <a id="ep-provider-rooms"></a>`catalogue.provider.get` → PP  · S
Room listings for a selected provider; open a room's details (CP-SEARCH-S03).

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `catalogue.provider.get` · `[Partner]` CP→PP
**Data exchanged:** `providerId` + the same fields as the search (`cityId` required, stay dates, optional filters) → that provider's room listings (branch, name, rooms left, price, images, amenities, Premium discount package). No room count: it is sent in the quote (7a).
**Purpose:** Show the available rooms when a customer opens a provider, then drill into room details.
**SRS:** CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-U02.

**Schema**

```jsonc
// CP → PP: the request's data (operation "catalogue.provider.get" on pp.requests)
// The same fields as catalogue.search, plus providerId (agreed at Squad Meeting 2; the id travels inside data).
{
  "providerId": "string",     // required
  "cityId": "string",         // required
  "checkIn": "date",          // required · YYYY-MM-DD; quantityAvailable counts rooms free on every night (as in search)
  "checkOut": "date",         // required
  "keyword": "string|null", "providerTypes": ["string"], "roomTypes": ["string"], "amenities": ["string"],  // optional, as in search
  "cursor": "string|null", "pageSize": "integer"   // accepted, but ignored for now: PP sends every matching room in one reply
}
// PP → CP: the data of an ok reply (pp.responses)
{
  "rooms": [
    { "roomId": "string", "branchId": "string", "name": "string", "quantityAvailable": "integer",
      "pricePerNight": {} /* Money */, "images": ["string"],
      "amenities": ["string"],    // the 4 amenity codes (same codes as the search filter)
      "premiumDiscount": {        // the room's Premium package (5d) — display only; null when none is set
        "packageId": "string", "name": "string",
        "type": "PERCENT|FIXED",  // PERCENT = percent off; FIXED = Money off
        "value": "number",        // percent (e.g. 10) when PERCENT; minor units when FIXED
        "currency": "string|null",// set when FIXED
        "effectiveUntil": "date|null" } }
  ],
  "nextCursor": "string|null"   // always null for now (every matching room comes in one reply), as in search otherwise
}
// Errors (ok = false): NOT_FOUND for an unknown providerId; INVALID_REQUEST for a broken rule, as in search.
// Proposed (asked of Group 11 on 23 Dec): a cityId or provider type that doesn't match this provider gives an ok
// reply with an empty rooms list, not an error.
```

**Example — the data of a request and its reply**

```json
// → pp.requests, data of catalogue.provider.get
{ "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "cityId": "VN-HCM", "checkIn": "2027-04-10", "checkOut": "2027-04-14" }
```

```json
// → pp.responses, data of the ok reply
{
  "rooms": [
    {
      "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "branchId": "br_saigon_garden_d1", "name": "Deluxe Twin",
      "quantityAvailable": 3, "pricePerNight": { "amount": 7000, "currency": "USD" },
      "images": ["https://cdn.roomscanner.example/rooms/deluxe_twin_1.jpg"],
      "amenities": ["FREE_WIFI", "KITCHEN"],
      "premiumDiscount": { "packageId": "8c3f1e2d-6b7a-4c9e-a1d2-3e4f5a6b7c8d", "name": "Spring Premium 10%",
                           "type": "PERCENT", "value": 10, "currency": null, "effectiveUntil": "2027-06-30" }
    }
  ],
  "nextCursor": null
}
```

### <a id="ep-pp-cities"></a>`catalogue.cities.list` → PP  · S
PP owns the city list, because providers add branches in new cities (PP-ROOM-S01). CP keeps its own copy, which its
own `GET /cities` (internal, §5b) serves to the CP frontend. The copy starts from the agreed seed cities and is synced
from PP with this operation.

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `catalogue.cities.list` · `[Partner]` CP→PP
**Data exchanged:** — → every city PP has branches in (id, name, country, time zone).
**Purpose:** Use the same `cityId`s in search, events and PP branches.
**SRS:** CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01.

**Schema**

```jsonc
// CP → PP: the request's data is {} (no fields)
// PP → CP: the data of an ok reply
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

**Agreed with Group 11 (Squad Meeting 2, 11 Dec, and their answers of 21 Dec):**
- The operation names, the fields above (ids travel inside `data`), and cursor paging with `nextCursor` (CP-SEARCH-M02).
- The rules PP checks: `cityId`, `checkIn` and `checkOut` required; `keyword` 1–100 characters; the fixed codes in
  *Conventions* (4 amenities, 3 room types, 4 provider types); check-in not before today in the city's time zone;
  at most 30 nights; `pageSize` 1–50, default 20. Anything else gets `INVALID_REQUEST`.
- The filters combine as in *How the filters combine*.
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

**Protocol · direction:** Kafka · `[Partner]` CP→PP `event.favorited` on `pp.requests`, then PP→CP
`event.notification` on CP's topic `cp.events`. That notification is **the only answer**: nothing comes on
`pp.responses`, and there is no REST version.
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
// The event.notification envelope is a reply: it repeats the request's correlationId, with ok = true and
// error = null on success (also when providers is empty), or ok = false, data = null and the error on failure
// (INVALID_REQUEST for a city PP doesn't know).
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
  "ok": true,
  "data": {
    "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "cityId": "VN-VTR",
    "event": { "name": "Hùng King's Temple Festival", "location": "Hùng Temple, Phú Thọ",
               "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z" },
    "providers": [
      { "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428", "name": "Muong Thanh Hotel",
        "logoUrl": "https://cdn.roomscanner.example/logos/muong.png", "type": "HOTEL",
        "overallRating": 4.7, "pricePerNight": { "amount": 4600, "currency": "USD" },
        "roomName": "Deluxe Twin", "roomType": "SINGLE_TWIN" },
      { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "name": "Viet Tri Riverside Hotel",
        "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png", "type": "HOTEL",
        "overallRating": 4.6, "pricePerNight": { "amount": 3700, "currency": "USD" },
        "roomName": "Standard Double", "roomType": "DOUBLE" }
    ]
  },
  "error": null
}
```

**Agreed with Group 11 (21 Dec):**
- `event.notification` on `cp.events` is the only answer to `event.favorited`, for success and failure; no separate
  acknowledgement. Both repeat the request's `correlationId`.
- A city with no providers: `ok: true` with an empty `providers` list. A city PP doesn't know: `ok: false` with
  `INVALID_REQUEST`.
- The same request again (same `messageId`): PP publishes the same notification again. If the first is still being
  worked on, PP ignores the copy and sends one answer when it is done.
- **A late notification is accepted.** PP needs CP's rating statistics to rank the providers; if they don't come, PP
  keeps the request and retries every 5 minutes, then every hour, so the answer can come after CP's one-hour retry
  limit. CP uses it when it arrives.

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
in the room listings (§4 `catalogue.provider.get`). It is **display only**: the price actually charged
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
change meaning; labels are CP's UI wording (each portal shows its own labels for the codes). Rating statistics (6b) report a count and percentage per code:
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

**Rules for rating requests** _(agreed with Group 11: comment paging on 13 Dec; cursor expiry, scope, empty results,
errors, rounding and several providers at once on 21 Dec)_

- **Fields:** one `providerId`, or `providerIds` (several providers at once, below); optional `scope` (`OVERALL`,
  `SERVICE`, `FRIENDLINESS`, `ROOM`; left out = every category; a value given twice counts once; an empty list or an
  unknown value → `INVALID_SCOPE`); optional `commentsCursor` (opaque) and `commentsLimit` (1–20, default 20). Keep
  internal shard and version fields private.
- **Comment pages:** the reply carries the next `commentsCursor`, or null on the last page. An unsupported limit gets
  `INVALID_COMMENTS_LIMIT`. A cursor that is malformed, belongs to another query or is **older than 15 minutes** gets
  `INVALID_CURSOR` (expiry is checked first, even if reviews also changed). An otherwise valid cursor from before a
  review changed gets `COMMENTS_CHANGED`. After either error, drop the earlier pages and ask for page one without
  `commentsCursor`, with the same provider, scope and limit, as a new request (fresh `messageId`).
- **Scope and empty results:** when `scope` leaves out `OVERALL`, `overall`, `comments` and `commentsCursor` are null; a
  supplied cursor is then invalid, and `commentsLimit` is checked, then ignored. With `OVERALL`, `comments` is an
  array, possibly empty. A selected category with no ratings has `count: 0` and `average: null` (never 0). Categories
  not selected are null. Category feedback lists all six options with counts and percentages, zeros included; Overall
  has no preset feedback. Percentages use the category's review count as the denominator, so options can add up to
  more than 100 %. Only active reviews count.
- **A provider with no reviews** gets empty statistics (`count: 0`, `average: null`), not `NOT_FOUND`: only PP knows
  whether the provider exists.
- **Errors:** `INVALID_PROVIDER_ID` (not a UUID), `INVALID_SCOPE`, `INVALID_COMMENTS_LIMIT`, `INVALID_CURSOR`,
  `COMMENTS_CHANGED`, and `REVIEW_READ_UNAVAILABLE` when CP can't read its review data (a database or shard down, or
  stored data CP can't trust). CP never sends zero ratings in place of a failed read; PP shows "Ratings are unavailable
  right now".
- **Rounding:** CP rounds averages and percentages once, half-up to one decimal (4.25 → 4.3). PP shows the numbers
  exactly as sent and never recalculates or rounds them, so both portals match.
- **Several providers at once** (to rank a city's providers for an event): `providerIds` (1–50 distinct provider ids)
  with `scope: ["OVERALL"]`. The reply has one short entry per requested provider, in the order asked, with no
  comments. Any other `scope` with `providerIds` → `INVALID_SCOPE`; both `providerId` and `providerIds`, neither, or
  more than 50 → `INVALID_REQUEST`; an id that isn't a UUID → `INVALID_PROVIDER_ID`.

```jsonc
// PP → CP: the request's data (operation "rating.stats.get" on cp.requests)
// one provider: optional cursor (omit for the first page) and limit (1..20, default 20)
{ "providerId": "string", "scope": ["OVERALL"], "commentsCursor": "string", "commentsLimit": "integer" }
// several providers at once: overall only
{ "providerIds": ["string"], "scope": ["OVERALL"] }
// CP → PP: the data of an ok reply to providerIds
{ "providers": [ { "providerId": "string", "overall": { "average": "number|null", "count": "integer" } } ] }
```

```json
{ "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "scope": ["OVERALL"], "commentsLimit": 10 }
```

```json
{
  "providers": [
    { "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428", "overall": { "average": 4.7, "count": 128 } },
    { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "overall": { "average": null, "count": 0 } }
  ]
}
```

### <a id="ep-rating-stats"></a>6b. Rating statistics service  `[Partner — PP→CP]`
PP requests CP-calculated provider-level statistics (PP must not recalculate them).

**Protocol · direction:** Kafka · `cp.requests` → `cp.responses` · operation `rating.stats.get` · `[Partner]` PP→CP
**Data exchanged:** `providerId` (+ optional `scope`: `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM`) → CP-calculated Overall + Service/Friendliness/Room
means, counts, and per-preset-feedback counts/percentages; or up to 50 `providerIds` → each one's Overall.
**Purpose:** Let PP display authoritative, CP-owned rating statistics without recalculating them.
**SRS:** CP-RATING-M03, U01, U02 / PP-RATING-S01, M01, U01.

**Schema**

```jsonc
// PP → CP: the request's data as in "Rules for rating requests" above (one providerId)
// scope: optional, any of OVERALL | SERVICE | FRIENDLINESS | ROOM; left out = all. OVERALL includes the comments;
//        parts not asked for come back as null.
// CP → PP: the data of an ok reply on cp.responses (CP-RATING-M03)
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
  "commentsCursor": "string|null"       // pass back as commentsCursor for older comments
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

**Kafka:** PP sends operation `rating.stats.get` on `cp.requests`; CP replies on `cp.responses`, correlated by
`correlationId` (CP-RATING-U01, INT-U02/U03). No real-time push. **Shard-scoped retrieval:** reviews are sharded by `providerId` (BE-M07), so stats read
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
// → cp.responses  (data = the rating-statistics object above)
{
  "schemaVersion": "1.0", "messageId": "msg_r202", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-02T10:15:01Z", "ok": true,
  "data": { "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "overall": { "average": null, "count": 0 },
    "subcategories": { "service": null, "friendliness": null, "room": null },
    "totalReviews": 0, "comments": [], "commentsCursor": null }, "error": null
}
```

**Message keys.** A request for one provider has `providerId` as its key; a request with `providerIds` has its `correlationId`
(waiting for Team 11's answer); every reply on `cp.responses` has the request's `correlationId`. A resend keeps the key.

**All or nothing** (waiting for Team 11's answer): if CP can't read the ratings of one of the `providerIds`, the whole request
gets `REVIEW_READ_UNAVAILABLE`. A provider with no reviews isn't a failure.

**Retrying a Kafka rating request (K3).** If the reply is lost, resend the original request with unchanged IDs and data.
CP returns the stored reply even if a review has changed since that read. To get current ratings or restart after
`COMMENTS_CHANGED`, issue a new request with fresh IDs and omit the cursor. For example, if a review is added
after `msg_r201` was handled, retrying `msg_r201` still returns the empty result above. A fresh read includes the review.

**Agreed with Group 11:**
- CP calculates and PP displays the result (PP-RATING-M01), with the rules above (expiry, scope, empty results,
  errors, rounding and several providers at once agreed on 21 Dec).
- The 18 feedback codes/labels and the percentage denominator in the Feedback option catalogue.
- PP's requests are authenticated by its own Kafka login and the topic permissions; there is no REST version.
- **Provider level (Squad Meeting 2):** ratings are per provider, with no branch (a request names one `providerId`, or up to 50 `providerIds`). A review is about
  the provider as a whole, so all its branches share one rating; PP's booking details carry no branch either.

### <a id="ep-review-eligibility"></a>6c. Review eligibility  `[Partner — CP→PP]`
Before CP accepts a new review, it asks PP whether the customer may review that provider for that booking.
PP owns booking evidence, so only PP can confirm that the booking **belongs to the customer**, is
**confirmed and not cancelled**, and that its **first stay day** has arrived in the property's time zone.
CP stores PP's answer with the review as eligibility evidence.

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `booking.eligibility.get` · `[Partner]` CP→PP
**Data exchanged:** `bookingRef` + `customerId` → provider id, eligible flag, first eligible day,
property time zone, and the reason when not eligible.
**Purpose:** Allow reviews only from the first day of a confirmed stay, for the customer's own booking.
**SRS:** CP-RATING-S01 / PP-BOOK-S01 ("supply provider and booking period information needed to establish
eligibility"), PP-RATING-S01.

**Schema**

```jsonc
// CP → PP: the request's data is { "bookingRef": "string", "customerId": "string" }
// PP → CP: the data of an ok reply on pp.responses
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
// PP → CP, data of the ok reply — stay has started, review allowed
{
  "bookingRef": "17-3f9a0b27c4e1", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "eligible": true, "eligibleFrom": "2027-04-12", "timeZone": "Asia/Ho_Chi_Minh",
  "reason": null, "checkedAt": "2027-04-12T03:00:00Z"
}
```

```json
// PP → CP, data of the ok reply — too early, CP rejects the review
{
  "bookingRef": "17-3f9a0b27c4e1", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "eligible": false, "eligibleFrom": "2027-04-12", "timeZone": "Asia/Ho_Chi_Minh",
  "reason": "STAY_NOT_STARTED", "checkedAt": "2027-04-10T08:00:00Z"
}
```

**Open (waiting for Team 11's answer):** PP sends **every** field above also when `eligible` is `false`. If one is missing, CP
can't check the answer and refuses the review.

**What the customer's browser gets** (only between CP's backend and its own pages; PP receives no error for it):
- an incomplete or unusable answer, an error from PP other than `NOT_FOUND`, or PP can't be reached: `502 REVIEW_ELIGIBILITY_UNAVAILABLE`;
- no answer within 5 seconds: `504 PARTNER_TIMEOUT`.

**Decided:**
- The operation above (`booking.eligibility.get`); PP returns `eligibleFrom` and `timeZone`, not the full stay dates.
  An unknown `bookingRef` gets `NOT_FOUND` (`ok: false`). A resend is run again, not answered from a saved reply.
- **First stay day:** the first stay day starts at **midnight in the property's time zone**, and a **cancelled booking
  is not reviewable** (`reason: BOOKING_CANCELLED`). Reason codes as in the schema.

---

## §7. Booking requests, payment & customer outcomes  `[Partner — CP→PP / PP→CP]`
SRS: CP-BOOK-S01–S02, CP-MONEY-S01/M01–M03/U01–U03 (U04 escrow out of scope) / PP-BOOK-S01–S02,
PP-MONEY-S01/M01–M03. PP owns reservations/bookings; CP is the payer/customer team. Transport: **Kafka** —
CP's requests on `pp.requests`, PP's replies on `pp.responses`, and PP's outcomes on `booking.outcome` and
`payout.status` (CP-MONEY-U01). Only the payment (7b) is REST, between CP and the Stripe gateway.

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
for **15 minutes**, and amounts are rounded as in Conventions — half-up to the cent.
The quote also returns the property's `timeZone`; CP stores it with the order to apply the
customer cancellation window (R7) and the booking groups.

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `booking.quote.create` · `[Partner]` CP→PP
**Data exchanged:** provider id, room id, dates, quantity, adult/child counts, membership tier → `quoteId`, subtotal,
discount, total, applied discount policy (id + version), rooms available, the property's time zone, expiry, and
(proposed) the provider and room names and images.
**Purpose:** Fix the price to charge before payment, honouring PP-owned Premium discount packages.
**SRS:** CP-BOOK-S01, CP-MONEY-M01 (discount honoured), CP §3 "Premium room discounts" / PP-DISCOUNT-S01,
S02, PP-BOOK-S01.

**Schema**

```jsonc
// CP → PP: the request's data (operation "booking.quote.create" on pp.requests)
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
// PP → CP: the data of an ok reply on pp.responses
{
  "quoteId": "string",
  "roomId": "string",
  "providerId": "string",
  "providerName": "string",               // proposed (asked of Group 11 on 23 Dec): the provider and room as shown,
  "roomName": "string",                   //   because CP keeps a copy of the room with the order (My Bookings shows it
  "roomType": "BUNK|SINGLE_TWIN|DOUBLE",  //   even if the room changes later) and the quote is the only answer CP
  "images": ["string"],                   //   has at that moment
  "timeZone": "string",                   // IANA zone of the property (its branch); CP stores it with the order
  "nights": "integer",
  "quantityAvailable": "integer",         // the same name as in search and the room list (renamed 21 Dec)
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
// Errors (ok = false): INSUFFICIENT_AVAILABILITY; NOT_FOUND (unknown provider or room); INVALID_REQUEST
```

**Example**

```json
// CP → PP request
{
  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "membershipTier": "PREMIUM", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d",
  "quantity": 1, "adults": 2, "children": 0, "checkIn": "2027-04-12", "checkOut": "2027-04-14"
}
```

```json
// PP → CP, data of the ok reply (Premium 10% package applied)
{
  "quoteId": "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c", "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d",
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "providerName": "Saigon Garden Homestay", "roomName": "Deluxe Twin", "roomType": "SINGLE_TWIN",
  "images": ["https://cdn.roomscanner.example/rooms/deluxe_twin_1.jpg"],
  "timeZone": "Asia/Ho_Chi_Minh", "nights": 2, "quantityAvailable": 3,
  "price": {
    "subtotal": { "amount": 14000, "currency": "USD" },
    "discount": { "amount": 1400, "currency": "USD" },
    "total":    { "amount": 12600, "currency": "USD" }
  },
  "discountPolicy": { "packageId": "8c3f1e2d-6b7a-4c9e-a1d2-3e4f5a6b7c8d", "version": 1 },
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
   when the checkout page expires unpaid. If the webhook never comes, CP asks Stripe itself (7i).
5. CP schedules Checkout closure at the order's `expiresAt` (the 15-minute quote deadline). Closure can race with payment.
   Confirm the gateway outcome separately. PP evaluates `paidAt` against the quote deadline under R2/R3. A late payment follows `QUOTE_EXPIRED` rejection and return payout.
   To do this, and to hand the same page back to a retry, CP keeps the Checkout Session id and its expiry on the
   payment attempt (`checkout_session_id`, `checkout_expires_at`).
6. Stripe's page shows the order's own amount and currency only; Stripe's currency conversion is switched off.

**The payment result page**

- On a normal return with `paymentStatus` still `PENDING`, the page asks `GET /orders/{orderId}` (7j) again: every **2 seconds** for the
  first 30 seconds, then every **5 seconds**, for at most **2 minutes**. It stops as soon as the status is
  `SUCCEEDED` or `FAILED`. Stripe's webhook usually arrives within a few seconds.
- After 2 minutes it stops asking and says the payment is still being confirmed, with a **Check again** button.
  Once the payment is confirmed, a paid booking also shows in `GET /bookings/me` (7f). When a webhook is lost, that
  can take until just after `checkoutExpiresAt`, when CP asks Stripe.
- While the browser tab is hidden it pauses, and asks once when the tab is shown again.
- **CP handling after a Checkout return.** On `cancelled=true`, restore the session and read the order once.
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
- **Premium recovery (5a).** Read `GET /subscriptions/me` on return. Use `lastPurchase.purchaseStatus` for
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
  "paymentStatus": "PENDING|FAILED", // PENDING: the result comes later (7i); read it with GET /orders/{orderId} (7j).
                                     // FAILED only when this key's attempt has already failed
  "amount": {},                      // Money to be charged = the quote total
  "checkoutUrl": "string|null",     // Stripe's hosted checkout page — send the browser here; null when FAILED
  "checkoutExpiresAt": "date-time|null" // planned CP closure deadline = order expiresAt. Verify actual closure separately; null when FAILED
}
// The same key again on an attempt that has already failed answers 201 with "FAILED" and no checkout page (as 5a does):
// go to the result page. To pay again, use a new key under the rule above.
// Response 400 → VALIDATION_FAILED, field Idempotency-Key: missing → issue "required"; not a UUID → "invalid_format";
//   already used for another order or purchase → "already_used" (use a new key)
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "ORDER_EXPIRED" (quote deadline passed, or the order's total isn't in USD). Check the existing order and attempt as above.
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
  "amount": { "amount": 12600, "currency": "USD" },
  "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_a1B2c3D4...",
  "checkoutExpiresAt": "2027-03-05T04:05:00Z"
}
```

The final result (`SUCCEEDED` with `paymentRef`, or `FAILED` with the exact cause, e.g.
`"card_declined: insufficient_funds"`) is shown by `GET /orders/{orderId}` (7j) once the payment has a result (7i).

### <a id="ep-booking-create"></a>7c. Create booking → PP, `booking.create` (after successful payment)  · S→M

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `booking.create` · `[Partner]` CP→PP
**Data exchanged:** CP order id, quote id, customer id, membership tier, room id, quantity, adult/child counts, dates
**+ the successful payment reference and amount** → `bookingRef` + `PENDING_APPROVAL` + reserved inventory.
**Purpose:** Hand PP a paid booking order so it reserves the rooms (qty ≤ adults + children) pending
receptionist approval. Approval confirms the booking **without a second charge**.
**SRS:** CP-BOOK-S01, S02, CP-MONEY-M01 / PP-BOOK-S01, S02, PP-MONEY-M01.

**Schema**

```jsonc
// CP → PP: the request's data (operation "booking.create" on pp.requests)
{
  "cpOrderId": "string",           // CP order this booking fulfils (idempotency key for retries; also the message key)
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
    "paymentRef": "string",          // Stripe's PaymentIntent id (pi_…)
    "amount": {},                    // Money charged in 7b
    "paidAt": "date-time"            // when Stripe charged the card, not when CP sends the booking
  }
}
// PP → CP: the data of an ok reply on pp.responses
{
  "bookingRef": "string",              // PP's format, text up to 64 characters; CP stores it and sends it back unchanged
  "cpOrderId": "string",
  "bookingStatus": "PENDING_APPROVAL",  // reserved, no auto-expiry; only the receptionist approves (CP-BOOK-S02)
  "paymentRef": "string",               // original payment ref, preserved by PP (PP-MONEY-M03)
  "version": "integer",                  // outcome version; increases on every change (see 7e)
  "inventory": { "reserved": "integer" }
}
// Errors (ok = false): "INSUFFICIENT_AVAILABILITY": rooms became unavailable after payment;
//   "AMOUNT_MISMATCH": the paid amount is not the quote total; "QUOTE_EXPIRED": paid after the quote expired.
//   No booking is created. PP returns the paid amount through a return payout and reports it via 7e
//   as an outcome with bookingStatus "REJECTED", bookingRef null and the code as rejectionReason.
// NOT_FOUND / INVALID_REQUEST: CP checks the provider, room and quote before taking payment (7a), so these should
//   not happen after payment. If one does, PP still sends a REJECTED outcome with that code as rejectionReason,
//   and the two teams return the money by hand (agreed 3 Dec).
```

**Example**

```json
// CP → PP, data of booking.create
{
  "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "quoteId": "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
  "membershipTier": "PREMIUM", "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "quantity": 1, "adults": 2, "children": 0,
  "checkIn": "2027-04-12", "checkOut": "2027-04-14",
  "payment": {
    "paymentRef": "pi_01HQd90X",
    "amount": { "amount": 12600, "currency": "USD" },
    "paidAt": "2027-03-05T03:59:12Z"
  }
}
```

```json
// PP → CP, data of the ok reply
{
  "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
  "bookingStatus": "PENDING_APPROVAL", "paymentRef": "pi_01HQd90X",
  "version": 1, "inventory": { "reserved": 1 }
}
```

### <a id="ep-booking-cancel"></a>7d. Customer cancellation  · M
`booking.cancel` — the customer requests cancellation; PP cancels the reservation and
the provider issues a **separate return payout** to the customer (CP-MONEY-M03, PP-MONEY-M02). The
cancellation and the money return are reported **separately**: a cancelled booking can have a pending,
failed or successful payout (PP-MONEY-M03).

**Protocol · direction:** Kafka · `pp.requests` → `pp.responses` · operation `booking.cancel` · `[Partner]` CP→PP
**Data exchanged:** `bookingRef` + `cpOrderId` + `customerId` (+ optional reason) → cancelled booking + original payment ref +
return-payout status (ref, amount, failure cause).
**Purpose:** Let the customer cancel and see the actual cancellation and return-payout outcome.
**SRS:** CP-MONEY-M02, M03 / PP-MONEY-M02, M03.

**Schema**

```jsonc
// CP → PP: the request's data (operation "booking.cancel" on pp.requests); the ids travel inside data
{
  "bookingRef": "string",            // PP's booking, sent back exactly as PP issued it
  "cpOrderId": "string",             // the CP order of this booking (also the message key)
  "customerId": "string",            // the customer cancelling; PP checks the booking is theirs
  "reason": "string|null"            // optional customer-supplied note, at most 500 characters
}
// PP → CP: the data of an ok reply on pp.responses
{
  "bookingRef": "string",
  "bookingStatus": "CANCELLED",
  "cancelledBy": "CUSTOMER|RECEPTIONIST",
  "cancelledAt": "date-time",
  "originalPaymentRef": "string",     // preserved after cancellation (PP-MONEY-M03)
  "version": "integer",
  "returnPayout": {                    // separate provider → customer payout, NOT a refund (PP-MONEY-M02)
    "payoutRef": "string|null",        // Stripe's transfer id (tr_…); null until the transfer exists
    "status": "PENDING|SUCCEEDED|FAILED",
    "amount": {},                       // Money returned
    "failureReason": "string|null"     // gateway cause when FAILED (PP-MONEY-M03)
  }
}
// Errors (ok = false): "CANCELLATION_CLOSED": the first stay day has started (property time zone).
//   The booking is unchanged and PP sends no new version; CP records the refusal on its own cancel command.
```

**Example**

```json
// CP → PP, data of booking.cancel
{ "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "reason": null }
```

```json
// PP → CP, data of the ok reply — cancelled; payout still pending (final status arrives via 7e)
{
  "bookingRef": "17-3f9a0b27c4e1", "bookingStatus": "CANCELLED",
  "cancelledBy": "CUSTOMER", "cancelledAt": "2027-03-20T02:10:00Z",
  "originalPaymentRef": "pi_01HQd90X", "version": 3,
  "returnPayout": {
    "payoutRef": null, "status": "PENDING",
    "amount": { "amount": 12600, "currency": "USD" }, "failureReason": null
  }
}
```

```json
// PP → CP, data of the ok reply — cancelled; payout failed with the gateway cause
{
  "bookingRef": "17-3f9a0b27c4e1", "bookingStatus": "CANCELLED",
  "cancelledBy": "CUSTOMER", "cancelledAt": "2027-03-20T02:10:00Z",
  "originalPaymentRef": "pi_01HQd90X", "version": 3,
  "returnPayout": {
    "payoutRef": null, "status": "FAILED",
    "amount": { "amount": 12600, "currency": "USD" },
    "failureReason": "payout_failed: recipient_account_invalid"
  }
}
```

### <a id="ep-booking-outcome"></a>7e. Booking outcome  `[Partner — PP→CP]`  · S→M
`booking.outcome.record` and `payout.status.record` — PP pushes every booking state change to CP: receptionist
**confirmation**, receptionist **cancellation**, **rejection of a paid order** (rooms gone after payment, 7c
`INSUFFICIENT_AVAILABILITY`), and
**return-payout status updates** (PENDING → SUCCEEDED/FAILED). CP updates
the booking, shows a **real-time in-app notification** (CP-MONEY-M02) and emails the customer on
confirmation (CP-MONEY-S01).

**Protocol · direction:** Kafka · `[Partner]` PP→CP · two messages, `booking.outcome.record` on `booking.outcome` and `payout.status.record` on `payout.status`; CP acknowledges each on `cp.responses`
**Data exchanged:** outcome id + version, booking/order refs, booking status, original payment ref,
return payout (if any) → acknowledgement with duplicate detection.
**Purpose:** Keep CP's view of each booking authoritative and notify the customer of the actual outcome.
**SRS:** CP-MONEY-S01, M02, M03, U02 / PP-MONEY-S01, M02, M03.

**Schema**

```jsonc
// The fields of an outcome. They travel in two messages, one per channel (below).
{
  "outcomeId": "string",               // unique per message; a repeat is acknowledged as a duplicate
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
// CP → PP: the data of the ok acknowledgement on cp.responses
{ "recorded": "boolean", "duplicate": "boolean" }  // first time: true, false; a repeat with the same outcomeId and data: true, true
// Errors (ok = false): INVALID_REQUEST (a field is missing or wrong, details[] names it; or the same outcomeId with
//   different data: CP keeps the first, sets the new one aside for a person to check); NOT_FOUND (no CP order
//   with this cpOrderId).
```

**The outcome is sent as two messages**, one on each channel:

- `booking.outcome.record` on `booking.outcome` — the booking part: `outcomeId`, `bookingRef`, `cpOrderId`, `version`,
  `bookingStatus`, `cancelledBy`, `rejectionReason`, `originalPaymentRef`, `occurredAt`.
- `payout.status.record` on `payout.status` — the payout part: `outcomeId`, `bookingRef`, `cpOrderId`, `version`,
  `originalPaymentRef`, `returnPayout` (`payoutRef`, `status`, `amount`, `failureReason`), `occurredAt`.
- **`outcomeId`** is unique per message, so the two messages caused by one change have different ids. CP ignores a repeated `outcomeId`.
- **`version`:** PP keeps one counter per `cpOrderId`. The accepted booking reply (7c) is 1; every later message about the order,
  booking outcome or payout status, takes the next number, so no two messages share a number. Cancelled by the customer: accepted 1 → confirmed 2 → `booking.cancel`
  reply 3 (it already carries the pending payout) → payout succeeded 4. Cancelled by the receptionist: accepted 1 → confirmed 2 →
  cancelled 3 → payout pending 4 → payout succeeded 5. A failed payout that PP tries again goes from `FAILED` back to `PENDING`, with the next number. A rejected order starts at 1 with its `REJECTED` outcome. CP keeps the last
  `version` it applied for the booking part and for the payout part separately, and ignores a message whose `version` is not higher
  than that part's last one (agreed 3 Dec).
- CP replies `{ recorded, duplicate }` to each message on `cp.responses`, with the same `correlationId`. Both
  `duplicate: false` and `duplicate: true` mean "recorded, stop resending" (agreed 21 Dec).

**Example**

```json
// → booking.outcome, data of booking.outcome.record — receptionist approved (no second charge)
{
  "outcomeId": "out_01HQe001", "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
  "version": 2, "bookingStatus": "CONFIRMED", "cancelledBy": null, "rejectionReason": null,
  "originalPaymentRef": "pi_01HQd90X",
  "occurredAt": "2027-03-05T06:30:00Z"
}
```

```json
// → payout.status, data of payout.status.record — return payout completed after the receptionist cancelled
{
  "outcomeId": "out_01HQf9ZZ", "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
  "version": 5,
  "originalPaymentRef": "pi_01HQd90X",
  "returnPayout": {
    "payoutRef": "tr_01HQf3AB", "status": "SUCCEEDED",
    "amount": { "amount": 12600, "currency": "USD" }, "failureReason": null
  },
  "occurredAt": "2027-03-21T09:00:00Z"
}
```

```json
// → booking.outcome, data of booking.outcome.record — paid order rejected (rooms sold out after payment);
//   the money goes back by return payout, reported next in a payout.status.record with version 2
{
  "outcomeId": "out_01HQd9R1", "bookingRef": null, "cpOrderId": "87c52a68-3bbc-50a3-b472-cfaa296d47d3",
  "version": 1, "bookingStatus": "REJECTED", "cancelledBy": null,
  "rejectionReason": "INSUFFICIENT_AVAILABILITY",
  "originalPaymentRef": "pi_01HQd92Z",
  "occurredAt": "2027-03-05T04:00:03Z"
}
```

```json
// → cp.responses, data of CP's acknowledgement
{ "recorded": true, "duplicate": false }
```

> The customer's booking-history view (`GET /bookings/me`) is internal — see `Team12_API_Contract_Internal.md` §7.

### Kafka messages for §7  · U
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
    "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "quoteId": "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
    "membershipTier": "PREMIUM", "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "quantity": 1, "adults": 2, "children": 0,
    "checkIn": "2027-04-12", "checkOut": "2027-04-14",
    "payment": { "paymentRef": "pi_01HQd90X",
                 "amount": { "amount": 12600, "currency": "USD" }, "paidAt": "2027-03-05T03:59:12Z" }
  }
}
```

```json
// → pp.responses
{
  "schemaVersion": "1.0", "messageId": "msg_b302", "correlationId": "req_booking_7a1",
  "operation": "booking.create", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-05T04:00:02Z", "ok": true,
  "data": { "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
            "bookingStatus": "PENDING_APPROVAL", "paymentRef": "pi_01HQd90X", "version": 1,
            "inventory": { "reserved": 1 } },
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
  "data": { "outcomeId": "out_01HQe001", "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
            "version": 2, "bookingStatus": "CONFIRMED", "cancelledBy": null, "rejectionReason": null,
            "originalPaymentRef": "pi_01HQd90X", "occurredAt": "2027-03-05T06:30:00Z" }
}
```

```json
// → payout.status  (the payout part, after the receptionist cancelled)
{
  "schemaVersion": "1.0", "messageId": "msg_b305", "correlationId": "out_01HQe004",
  "operation": "payout.status.record", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-20T02:10:05Z",
  "data": { "outcomeId": "out_01HQe004", "bookingRef": "17-3f9a0b27c4e1", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
            "version": 4, "originalPaymentRef": "pi_01HQd90X",
            "returnPayout": { "payoutRef": null, "status": "PENDING",
                              "amount": { "amount": 12600, "currency": "USD" }, "failureReason": null },
            "occurredAt": "2027-03-20T02:10:05Z" }
}
```

**Agreed with Group 11** _(see the [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md))_:
- Pay first, then book; no escrow on either side.
- Quote: PP calculates, valid **15 minutes**, and PP honours a quote paid before it expires; rounding as in Conventions.
- Rooms gone after payment: `INSUFFICIENT_AVAILABILITY`, no booking, money returned by return payout, reported
  through 7e as `REJECTED` with `bookingRef: null`. A wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the
  quote expired (`QUOTE_EXPIRED`) is handled the same way (agreed 3 Dec). Any other refusal after payment
  (`NOT_FOUND`, `INVALID_REQUEST`) still gets a `REJECTED` outcome, and the money is returned by hand.
- Outcome delivery (7e): `outcomeId` de-duplication and `version` ordering per `cpOrderId` (confirmed 21 Dec: one
  counter per order, CP keeps the last number for the booking part and the payout part separately); a repeated
  `cpOrderId` in 7c is the same booking.
- Status enums: booking `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`; return payout
  `PENDING | SUCCEEDED | FAILED` with the gateway's cause when FAILED.
- Customer cancellation only before the first stay day, in the property's time zone.
- Payment gateway: **Stripe** test mode, in **one shared Stripe test account held for the provider** (agreed 3 Dec):
  CP charges the customer into it (7b) and PP sends return payouts from it (7d/7e). The test keys are shared privately
  between the teams and kept only in local settings, never in a repo.

- Booking create operation: **`booking.create`**.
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

- **Inter-subsystem auth (INT-M03) — decided:** PP creates CP's Kafka username and password (SASL/SCRAM-SHA-512,
  plain now and TLS later) and the topic permissions in *Kafka access*: who writes and reads each of the 7 topics,
  and the consumer groups (agreed 11 Dec, details 21 Dec). The broker **rejects untrusted callers**. There are no
  partner REST calls, so no shared header. This is separate from the end-user JWT.
- **Naming + Kafka — decided:** `camelCase` JSON; channels named as PP proposed (`pp.requests`, `pp.responses`,
  `booking.outcome`, `payout.status`; CP's `cp.requests`, `cp.responses`, `cp.events` in the same style); the `operation` field selects the operation; `correlationId`
  correlation and resend (INT-U02/U03). See *Kafka topics and envelope*.
- **Shared ID ownership — decided:** PP mints `providerId`, `roomId`, `packageId`, `quoteId`, `bookingRef`; CP mints
  `customerId`, `cpOrderId`, `reviewId`. Plain strings, never changed once issued; `quoteId` and `bookingRef` are up to
  64 characters in PP's format and CP sends them back unchanged.
- **City IDs — decided:** PP owns the city list (`catalogue.cities.list`, §4). IDs are `{country}-{code}`, e.g.
  `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`; CP keeps a copy for events and search.
- **Money — decided:** integer minor units + ISO currency; **every price in `USD`** (rooms and Premium, agreed
  21–22 Dec); rounding half-up to the cent. No FX conversion is exchanged.
- **Error format — agreed 3 Dec:** the `Error` type and the partner error codes under *Shared common types*.
- **Stable entry points (PP-BOOK-U01):** CP always reaches PP through the Kafka topics, never a specific server, so
  PP's backup booking service can take over without any change on CP's side.
- **Broker address:** Group 11 sends it before the joint test. No versioning in names — every Kafka message carries
  `schemaVersion`.

---

## Requirement coverage map (external exchanges)

| Exchange | CP SRS IDs | PP-side IDs | Transport |
|---|---|---|---|
| §4 Room search | CP-SEARCH-S01–M03 | PP-SEARCH-S01–U02 | Kafka |
| §5 Event suggestions | CP-EVENT-M02/M03, U01–U03 | PP-EVENT-S02/M01/U01-02 | Kafka |
| §5 Premium discount | CP §3 Discounts, CP-MONEY-M01 | PP-DISCOUNT-S01/S02 | inside §4 room details |
| §6 Rating-stats + review eligibility | CP-RATING-S01, M03, U01/U02 | PP-RATING-S01/M01/U01, PP-BOOK-S01 | Kafka |
| §7 Quote, booking & payment | CP-BOOK-S01/S02, CP-MONEY-S01–U03 (U04 escrow skipped) | PP-BOOK-S01/S02, PP-MONEY-S01/M01–M03, PP-DISCOUNT-S01/S02 | Kafka (payment: REST to the Stripe gateway) |
| §8 Cross-ecosystem PMS | BE-U09 | partnered squad(s) + shared PMS | **Skipped** |

_Contract-format coverage: **TW-S06** (abstract req/resp) ✅ · **TW-M01** (typed JSON) ✅ · **TW-U04** (example JSON per endpoint) ✅ · **INT-U02/U03** (Kafka channels + correlation + resend) ✅._

> **Companion:** CP-only internal endpoints → [`Team12_API_Contract_Internal.md`](Team12_API_Contract_Internal.md)
