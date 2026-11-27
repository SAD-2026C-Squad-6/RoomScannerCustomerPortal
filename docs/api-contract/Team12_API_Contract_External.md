# RoomScanner API Contract — Customer Portal (CP) · External exchanges

**Status:** Negotiable skeleton — for team/squad discussion. **Not yet agreed with Provider Portal (PP).**
**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (TW-M02)
**Last updated:** 2026-11-26 · **Milestone 1 submission:** 4 Dec 2026, 18:00 (Common Req) · **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06).
**Scope:** The **graded API contract** — the services CP supplies to / consumes from **Provider Portal** (the partner subsystem, TW-S06), plus the cross-ecosystem PMS. CP-only internal endpoints live in the companion file **`Team12_API_Contract_Internal.md`**.
**Contract depth:** Ultimo — every endpoint has a **typed schema** (TW-M01) **and an example JSON object** (TW-U04); Kafka exchanges document send/receive channels, correlation and resend (INT-U02/U03).

> Backend target: **Medium architecture + Ultimo Kafka integration** — every CP↔PP exchange below is planned over Kafka (INT-U01/U02/U03); the Premium discount stays REST. See *Level strategy* for the full in-scope / out-of-scope list.

---

## Operations summary

Legend for Tag: `[P]` Partner (crosses to PP). Direction: `CP→PP` CP calls PP · `PP→CP` PP calls CP.

| # | Feature | Endpoint / operation | Tag | Data exchanged → purpose | Protocol · direction | SRS (CP / PP) |
|---|---------|----------------------|-----|--------------------------|----------------------|---------------|
| 1 | Room search | [`GET /search`](#ep-search) | [P] CP→PP | city, term, room type, services, dates → matching providers + room summaries; find accommodation | REST · GET (U: Kafka) | CP-SEARCH-S01–M03 / PP-SEARCH-S01–U02 |
| 2 | Room search | [`GET /providers/{id}/rooms`](#ep-provider-rooms) | [P] CP→PP | provider id → room listings (price, qty, images, amenities); show a provider's rooms | REST · GET | CP-SEARCH-S03 / PP-SEARCH-S03 |
| 3 | Events | [Event → provider suggestions](#ep-event-suggestions) | [P] CP→PP, PP→CP | event id + city → top-2 providers in that city; suggest stays for a favorited event | REST/socket (U: Kafka) | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02/M01/U01-02 |
| 4 | Premium | [`GET /rooms/{id}/discount`](#ep-discount) | [P] CP→PP | room id + membership → room's discount package (type, value, eligibility); display the Premium package on room details (the charged price comes from the quote) | REST · GET | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 5 | Reviews | [`GET /providers/{id}/rating-stats`](#ep-rating-stats) | [P] PP→CP | provider id → CP-calculated Overall + subcategory stats + feedback %; PP displays stats | REST · GET (U: Kafka) | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 6 | Reviews | [Review eligibility → PP](#ep-review-eligibility) | [P] CP→PP | booking ref + customer id → provider, eligible flag, first stay day, time zone, reason; allow reviews only from the first day of a confirmed stay | REST · GET (U: Kafka) | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| 7 | Booking | [`POST /quotes` → PP](#ep-booking-quote) | [P] CP→PP | room, dates, qty, tourist counts, membership → quote id + subtotal/discount/total + policy + expiry; fix the price to charge before payment | REST · POST (U: Kafka) | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S01/S02, PP-BOOK-S01 |
| 8 | Payment | [`POST /payments`](#ep-payments) | [I] CP→gateway | CP order id + payment token → SUCCEEDED/FAILED + payment ref + exact cause; pay first — the ref is passed to PP in the booking order | REST · POST | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 9 | Booking | [`POST` booking create → PP](#ep-booking-create) | [P] CP→PP | CP order id, customer, membership, room, qty, tourist counts, dates **+ payment ref** → booking ref + PENDING_APPROVAL; reserve rooms only after a successful payment | REST · POST (U: Kafka) | CP-BOOK-S01/S02, CP-MONEY-M01 / PP-BOOK-S01/S02, PP-MONEY-M01 |
| 10 | Booking | [`POST /bookings/{ref}/cancel`](#ep-booking-cancel) | [P] CP→PP | booking ref → cancelled booking + original payment ref + **return-payout** status (separate provider→customer payout, not a refund) | REST · POST (U: Kafka) | CP-MONEY-M02/M03 / PP-MONEY-M02/M03 |
| 11 | Booking | [`POST /booking-outcomes`](#ep-booking-outcome) | [P] PP→CP | outcome id + version, booking status, payment ref, return payout → ack; PP reports confirmation / cancellation / payout status, CP notifies the customer in real time | REST · POST (U: Kafka) | CP-MONEY-S01/M02/M03 / PP-MONEY-S01/M02/M03 |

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

## §4. Room search & room details  `[Partner — CP→PP]`
SRS: CP-SEARCH-S01–S03, M01–M03. PP owns the catalogue + authoritative availability; CP sends criteria
and renders results. Transport: **REST (Medium)** → **Kafka (Ultimo, planned — PP-SEARCH-U02)**.

### <a id="ep-search"></a>`GET /search` → PP search service  · S→M
CP frontend calls CP backend, which calls **PP's search API**.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka `cp.search.request/response`)
**Data exchanged:** city id, search term, room type, service filters, dates, paging cursor → matching
providers with room summaries (price, quantity, rating). PP performs FTS/shard retrieval.
**Purpose:** Find accommodation providers at the destination and lazy-load more results.
**SRS:** CP-SEARCH-S01–S03, M01–M03 / PP-SEARCH-S01–S03, M01/M02, U02.

**Schema**

```jsonc
// CP → PP request (query params)
{
  "city_id": "string",                               // required · agreed city id, e.g. "VN-HCM", "AU-SYD"
  "term": "string",                                  // case-insensitive substring (CP-SEARCH-S01)
  "room_type": "BUNK|SINGLE_TWIN|DOUBLE|null",       // optional
  "services": ["string"],                            // 0+ of PP's four amenities: FREE_WIFI | KITCHEN | WASHING_MACHINE | PETS_ALLOWED (CP-SEARCH-S02 needs >= 4; PP-ROOM-S06)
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
// CP → PP request  (GET /search?city_id=VN-HCM&term=he&room_type=SINGLE_TWIN&services=FREE_WIFI,KITCHEN)
{
  "city_id": "VN-HCM", "term": "he", "room_type": "SINGLE_TWIN",
  "services": ["FREE_WIFI", "KITCHEN"],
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
      "amenities": ["string"] }  // FREE_WIFI | KITCHEN | WASHING_MACHINE | PETS_ALLOWED (PP-ROOM-S06; same codes as the search filter)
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
      "amenities": ["FREE_WIFI", "KITCHEN"]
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
  "payload": { "city_id": "VN-HCM", "term": "he", "services": ["FREE_WIFI"] }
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

## §5. Premium benefits — external exchanges
SRS: CP-EVENT-M02/M03, U01–U03; CP §3 "Premium room discounts". PP owns event suggestions + discount packages.

> Internal Premium endpoints (subscription, event admin/favorites) are in `Team12_API_Contract_Internal.md` §5.

### <a id="ep-event-suggestions"></a>5c. Event → provider suggestions  `[Partner]`
On favorite, CP obtains the two top-rated providers in the event's city from PP.

**Protocol · direction:** REST or socket · `[Partner]` CP→PP then PP→CP  (Ultimo: Kafka
`cp.event.favorited` / `cp.event.notification`)
**Data exchanged:** favorited `event_id` + `city_id` → top-2 providers in that city (name, logo, type,
rating, price). CP adds the event info + a search-UI link.
**Purpose:** Suggest places to stay for a favorited event and notify eligible Premium customers; at
Ultimo, notify immediately if the event is ongoing or within 2 months, else at the 2-month mark.
**SRS:** CP-EVENT-M02, M03, U01–U03 / PP-EVENT-S02, M01, U01, U02.

**Medium — REST (PP-EVENT-S02) or socket (PP-EVENT-M01)**

**Schema**

```jsonc
// CP → PP request
{ "event_id": "string", "city_id": "string" }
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
{ "event_id": "evt_hung_king_2027", "city_id": "VN-VTR" }
```

```json
// PP → CP response (top 2)
{
  "providers": [
    { "provider_id": "prov_muong", "name": "Muong Thanh Hotel",
      "logo_url": "https://cdn.roomscanner.example/logos/muong.png", "type": "Hotel",
      "overall_rating": 4.7, "price_per_night": { "amount": 1200000, "currency": "VND" } },
    { "provider_id": "prov_vtr_riverside", "name": "Viet Tri Riverside Hotel",
      "logo_url": "https://cdn.roomscanner.example/logos/vtr_riverside.png", "type": "Hotel",
      "overall_rating": 4.6, "price_per_night": { "amount": 950000, "currency": "VND" } }
  ]
}
```

CP then shows an in-app notification with event info + the two providers + a link into CP's search UI
for the event city (CP-EVENT-M03), e.g. `/search?city_id=VN-VTR`.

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
  "payload": { "event_id": "evt_hung_king_2027", "city_id": "VN-VTR", "customer_id": "cus_01HQ8Z3M7K" }
}
```

```json
// → cp.event.notification
{
  "request_id": "req_evt_55", "status": "OK", "error": null,
  "payload": {
    "event_id": "evt_hung_king_2027", "city_id": "VN-VTR",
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

> **Display only.** This call shows a room's Premium package on the room details page. The price actually charged comes from the **booking quote** (§7a), which applies the policy and fixes the total before payment.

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
- Discount model: percent vs. fixed Money, stacking rules, and rounding per currency (AUD cents, whole VND).
- How a cancelled/changed package affects existing bookings (PP-DISCOUNT-S02 timing).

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
      "feedback": [ { "option_code": "string", "label": "string", "count": "integer", "percent": "number" } ]  // all 6 codes of the subcategory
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
        { "option_code": "SERVICE_HIGH_1", "label": "The food is delicious", "count": 77, "percent": 60.2 },
        { "option_code": "SERVICE_HIGH_2", "label": "The services are highly convenient and efficient", "count": 44, "percent": 34.4 }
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
- Confirm the feedback catalogue codes/labels and the percentage denominator (see Feedback option catalogue).
- Confirm the Kafka rating channel names; REST stays the fallback.

### <a id="ep-review-eligibility"></a>6c. Review eligibility  `[Partner — CP→PP]`
Before CP accepts a new review, it asks PP whether the customer may review that provider for that booking.
PP owns booking evidence, so only PP can confirm that the booking **belongs to the customer**, is
**confirmed and not cancelled**, and that its **first stay day** has arrived in the property's time zone.
CP stores PP's answer with the review as eligibility evidence.

**Protocol · direction:** REST · GET · `[Partner]` CP→PP  (Ultimo: Kafka `cp.booking.eligibility.request/response`)
**Data exchanged:** `booking_ref` + `customer_id` → provider id, eligible flag, first eligible day,
property time zone, and the reason when not eligible.
**Purpose:** Allow reviews only from the first day of a confirmed stay, for the customer's own booking.
**SRS:** CP-RATING-S01 / PP-BOOK-S01 ("supply provider and booking period information needed to establish
eligibility"), PP-RATING-S01.

**Schema**

```jsonc
// GET /bookings/{booking_ref}/review-eligibility?customer_id=… — CP → PP
// PP → CP response 200
{
  "booking_ref": "string",
  "customer_id": "string",
  "provider_id": "string",                 // the provider the review will target
  "eligible": "boolean",
  "eligible_from": "date",                 // first stay day (check-in), property-local
  "time_zone": "string",                   // IANA zone of the property, e.g. "Asia/Ho_Chi_Minh"
  "reason": "STAY_NOT_STARTED|BOOKING_CANCELLED|NOT_CONFIRMED|NOT_OWNER|null",
  "checked_at": "date-time"
}
```

**Example**

```json
// PP → CP response 200 — stay has started, review allowed
{
  "booking_ref": "bkg_20270412_0007", "customer_id": "cus_01HQ8Z3M7K", "provider_id": "prov_sheraton",
  "eligible": true, "eligible_from": "2027-04-12", "time_zone": "Asia/Ho_Chi_Minh",
  "reason": null, "checked_at": "2027-04-12T03:00:00Z"
}
```

```json
// PP → CP response 200 — too early, CP rejects the review
{
  "booking_ref": "bkg_20270412_0007", "customer_id": "cus_01HQ8Z3M7K", "provider_id": "prov_sheraton",
  "eligible": false, "eligible_from": "2027-04-12", "time_zone": "Asia/Ho_Chi_Minh",
  "reason": "STAY_NOT_STARTED", "checked_at": "2027-04-10T08:00:00Z"
}
```

**To agree with PP:**
- Path/channel names and whether PP also returns the stay dates for display.
- The reason codes, and the "first stay day" boundary (property-local midnight).
- Whether a cancelled booking that had already started stays reviewable.

---

## §7. Booking requests, payment & customer outcomes  `[Partner — CP→PP / PP→CP]`
SRS: CP-BOOK-S01–S02, CP-MONEY-S01/M01–M03/U01–U03 (U04 escrow out of scope) / PP-BOOK-S01–S02,
PP-MONEY-S01/M01–M03. PP owns reservations/bookings; CP is the payer/customer team. Transport: **REST
(Medium)** → **Kafka (Ultimo, planned — CP-MONEY-U01)**.

**Flow — quote, pay, then book (CP-MONEY-M01, PP-MONEY-M01, PP-DISCOUNT-S02):**

1. **7a** CP asks PP for a **quote**: the exact price incl. any Premium discount, valid until `expires_at`.
2. Customer confirms → CP creates its own **order** (`order_id`) holding the quote, room, dates, quantity
   and tourist counts.
3. **7b** CP charges exactly the quote total through the payment-gateway sandbox (direct customer → provider
   payment). On failure, the exact cause is shown and **no booking order is sent**.
4. **7c** Only after a successful payment, CP sends the booking order to PP **with the quote id and payment
   reference**. PP reserves the rooms pending receptionist approval.
5. Receptionist approval confirms the booking **without charging again**. Any cancellation (**7d**) is
   followed by a **separate provider → customer return payout**, not a refund of the original charge
   (PP-MONEY-M02).
6. **7e** PP reports every outcome (confirmation, cancellation, return-payout status) back to CP, which
   shows it to the customer in real time.

### <a id="ep-booking-quote"></a>7a. Booking quote → PP  · M
Before the customer pays, CP asks PP for the **exact, final price** of the selected booking. PP applies the
room's Premium discount policy and returns a **quote** it promises to honour until `expires_at`. CP charges
exactly the quote's `total` (7b) and sends the `quote_id` with the booking order (7c), so the charged amount
and the reserved price always match. CP never calculates the discount itself (PP-DISCOUNT-S02).

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka `cp.booking.quote.request/response`)
**Data exchanged:** room id, dates, quantity, adult/child counts, membership tier → `quote_id`, subtotal,
discount, total, applied discount policy (id + version), available quantity, expiry.
**Purpose:** Fix the price to charge before payment, honouring PP-owned Premium discount packages.
**SRS:** CP-BOOK-S01, CP-MONEY-M01 (discount honoured), CP §3 "Premium room discounts" / PP-DISCOUNT-S01,
S02, PP-BOOK-S01.

**Schema**

```jsonc
// POST /quotes — CP → PP request
{
  "customer_id": "string",
  "membership_tier": "STANDARD|PREMIUM",   // CP-verified membership; eligibility is fixed at quote time
  "room_id": "string",
  "quantity": "integer",                   // quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",
  "children": "integer",
  "check_in": "date",
  "check_out": "date"
}
// PP → CP response 201
{
  "quote_id": "string",
  "room_id": "string",
  "provider_id": "string",
  "nights": "integer",
  "available_quantity": "integer",
  "price": {
    "subtotal": {},                        // Money — nightly price × nights × quantity
    "discount": {},                        // Money — 0 when no policy applies
    "total": {}                            // Money — the amount CP charges in 7b
  },
  "discount_policy": {                     // null when the customer is Standard or no policy applies
    "package_id": "string",
    "version": "integer"
  },
  "expires_at": "date-time"                // CP must charge before this time, or request a new quote
}
// PP → CP response 409 — Error "INSUFFICIENT_AVAILABILITY"
```

**Example**

```json
// CP → PP request
{
  "customer_id": "cus_01HQ8Z3M7K", "membership_tier": "PREMIUM", "room_id": "room_twin_01",
  "quantity": 1, "adults": 2, "children": 0, "check_in": "2027-04-12", "check_out": "2027-04-14"
}
```

```json
// PP → CP response 201 (Premium 10% package applied)
{
  "quote_id": "qte_01HQd7K1", "room_id": "room_twin_01", "provider_id": "prov_sheraton",
  "nights": 2, "available_quantity": 3,
  "price": {
    "subtotal": { "amount": 3600000, "currency": "VND" },
    "discount": { "amount": 360000, "currency": "VND" },
    "total":    { "amount": 3240000, "currency": "VND" }
  },
  "discount_policy": { "package_id": "disc_spring10", "version": 1 },
  "expires_at": "2027-03-05T04:05:00Z"
}
```

### <a id="ep-payments"></a>7b. Pay for the order  · S→M
- **S:** CP issues a simulated transaction order (no third party); PP issues completion/cancellation;
  CP emails the customer on confirmation (CP-MONEY-S01).
- **M:** CP charges the order via a third-party sandbox (e.g. Stripe/PayPal) as a **direct customer →
  provider payment**. The booking order (7c) is sent **only after** a successful payment; a failure reports
  the exact gateway cause (CP-MONEY-M01).

**Protocol · direction:** REST · POST · `[Internal]` CP frontend → CP backend → payment-gateway sandbox
(PP is **not** called here; the resulting `payment_ref` is passed to PP in 7c)
**Data exchanged:** CP `order_id` + `payment_token` → `payment_ref` + `SUCCEEDED/FAILED` + charged
amount + exact `failure_reason`.
**Purpose:** Take the payment before any reservation exists, so a booking order only follows a successful charge.
**SRS:** CP-MONEY-S01, M01 / PP-MONEY-M01.

**Schema**

```jsonc
// POST /payments — Request
// Header: Idempotency-Key: <uuid> — required; one key per payment attempt. A retry with the same key (e.g. after a
//         timeout) returns the first result and never charges twice. A new attempt after FAILED uses a new key.
{
  "order_id": "string",              // CP checkout order holding the quote (7a)
  "payment_token": "string"          // from the payment-sandbox widget
}                                    // amount = the quote total, read server-side, never from the client
// Response 200
{
  "order_id": "string",
  "payment_ref": "string",           // gateway payment reference, passed to PP in 7c
  "status": "SUCCEEDED|FAILED",
  "amount": {},                      // Money actually charged
  "failure_reason": "string|null"    // exact gateway cause on failure (CP-MONEY-M01)
}
```

**Example**

```json
// Request  ·  Idempotency-Key: 0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e
{ "order_id": "ord_01HQd8Q2", "payment_token": "tok_sandbox_visa_4242" }
```

```json
// Response 200 (success)
{
  "order_id": "ord_01HQd8Q2", "payment_ref": "pay_01HQd90X", "status": "SUCCEEDED",
  "amount": { "amount": 3240000, "currency": "VND" }, "failure_reason": null
}
```

```json
// Response 200 (failure — exact cause; no booking order is sent)
{
  "order_id": "ord_01HQd8Q2", "payment_ref": "pay_01HQd91Y", "status": "FAILED",
  "amount": { "amount": 3240000, "currency": "VND" },
  "failure_reason": "card_declined: insufficient_funds"
}
```

### <a id="ep-booking-create"></a>7c. Create booking → PP (after successful payment)  · S→M

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka `cp.booking.request/response`)
**Data exchanged:** CP order id, quote id, customer id, membership tier, room id, quantity, adult/child counts, dates
**+ the successful payment reference and amount** → `booking_ref` + `PENDING_APPROVAL` + reserved inventory.
**Purpose:** Hand PP a paid booking order so it reserves the rooms (qty ≤ adults + children) pending
receptionist approval. Approval confirms the booking **without a second charge**.
**SRS:** CP-BOOK-S01, S02, CP-MONEY-M01 / PP-BOOK-S01, S02, PP-MONEY-M01.

**Schema**

```jsonc
// CP → PP request
{
  "cp_order_id": "string",           // CP order this booking fulfils (idempotency key for retries)
  "quote_id": "string",              // quote from 7a; PP reserves at that price
  "customer_id": "string",
  "membership_tier": "STANDARD|PREMIUM",
  "room_id": "string",
  "quantity": "integer",             // enforce quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",
  "children": "integer",
  "check_in": "date",
  "check_out": "date",
  "payment": {                       // proof of the successful direct payment (PP-MONEY-M01)
    "payment_ref": "string",
    "amount": {},                    // Money charged in 7b
    "paid_at": "date-time"
  }
}
// PP → CP response 201
{
  "booking_ref": "string",
  "cp_order_id": "string",
  "booking_status": "PENDING_APPROVAL",  // reserved, no auto-expiry; only the receptionist approves (CP-BOOK-S02)
  "payment_ref": "string",               // original payment ref, preserved by PP (PP-MONEY-M03)
  "version": "integer",                  // outcome version; increases on every change (see 7e)
  "inventory": { "reserved": "integer" }
}
// PP → CP response 409 — Error "INSUFFICIENT_AVAILABILITY": rooms became unavailable after payment.
//   No booking is created. PP returns the paid amount through a return payout and reports it via 7e
//   as an outcome with booking_status "REJECTED" and booking_ref null.
```

**Example**

```json
// CP → PP request
{
  "cp_order_id": "ord_01HQd8Q2", "quote_id": "qte_01HQd7K1", "customer_id": "cus_01HQ8Z3M7K",
  "membership_tier": "PREMIUM", "room_id": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
  "check_in": "2027-04-12", "check_out": "2027-04-14",
  "payment": {
    "payment_ref": "pay_01HQd90X",
    "amount": { "amount": 3240000, "currency": "VND" },
    "paid_at": "2027-03-05T03:59:12Z"
  }
}
```

```json
// PP → CP response 201
{
  "booking_ref": "bkg_20270412_0007", "cp_order_id": "ord_01HQd8Q2",
  "booking_status": "PENDING_APPROVAL", "payment_ref": "pay_01HQd90X",
  "version": 1, "inventory": { "reserved": 1 }
}
```

### <a id="ep-booking-cancel"></a>7d. Customer cancellation  · M
`POST /bookings/{booking_ref}/cancel` — the customer requests cancellation; PP cancels the reservation and
the provider issues a **separate return payout** to the customer (CP-MONEY-M03, PP-MONEY-M02). The
cancellation and the money return are reported **separately**: a cancelled booking can have a pending,
failed or successful payout (PP-MONEY-M03).

**Protocol · direction:** REST · POST · `[Partner]` CP→PP  (Ultimo: Kafka `cp.booking.request/response`)
**Data exchanged:** `booking_ref` (+ optional reason) → cancelled booking + original payment ref +
return-payout status (ref, amount, failure cause).
**Purpose:** Let the customer cancel and see the actual cancellation and return-payout outcome.
**SRS:** CP-MONEY-M02, M03 / PP-MONEY-M02, M03.

**Schema**

```jsonc
// POST /bookings/{booking_ref}/cancel — Request  ·  booking_ref is in the path
{ "reason": "string|null" }          // optional customer-supplied note
// PP → CP response 200
{
  "booking_ref": "string",
  "booking_status": "CANCELLED",
  "cancelled_by": "CUSTOMER|RECEPTIONIST",
  "cancelled_at": "date-time",
  "original_payment_ref": "string",     // preserved after cancellation (PP-MONEY-M03)
  "version": "integer",
  "return_payout": {                    // separate provider → customer payout, NOT a refund (PP-MONEY-M02)
    "payout_ref": "string|null",        // null until the gateway issues one
    "status": "PENDING|SUCCEEDED|FAILED",
    "amount": {},                       // Money returned
    "failure_reason": "string|null"     // gateway cause when FAILED (PP-MONEY-M03)
  }
}
```

**Example**

```json
// Response 200 — cancelled; payout still pending (final status arrives via 7e)
{
  "booking_ref": "bkg_20270412_0007", "booking_status": "CANCELLED",
  "cancelled_by": "CUSTOMER", "cancelled_at": "2027-03-20T02:10:00Z",
  "original_payment_ref": "pay_01HQd90X", "version": 3,
  "return_payout": {
    "payout_ref": null, "status": "PENDING",
    "amount": { "amount": 3240000, "currency": "VND" }, "failure_reason": null
  }
}
```

```json
// Response 200 — cancelled; payout failed with the gateway cause
{
  "booking_ref": "bkg_20270412_0007", "booking_status": "CANCELLED",
  "cancelled_by": "CUSTOMER", "cancelled_at": "2027-03-20T02:10:00Z",
  "original_payment_ref": "pay_01HQd90X", "version": 3,
  "return_payout": {
    "payout_ref": "po_01HQf3AB", "status": "FAILED",
    "amount": { "amount": 3240000, "currency": "VND" },
    "failure_reason": "payout_failed: recipient_account_invalid"
  }
}
```

### <a id="ep-booking-outcome"></a>7e. Booking outcome  `[Partner — PP→CP]`  · S→M
`POST /booking-outcomes` — PP pushes every booking state change to CP: receptionist **confirmation**,
receptionist **cancellation**, **rejection of a paid order** (rooms gone after payment, 7c 409), and
**return-payout status updates** (PENDING → SUCCEEDED/FAILED). CP updates
the booking, shows a **real-time in-app notification** (CP-MONEY-M02) and emails the customer on
confirmation (CP-MONEY-S01).

**Protocol · direction:** REST · POST · `[Partner]` PP→CP  (Ultimo: Kafka `cp.booking.outcome`)
**Data exchanged:** outcome id + version, booking/order refs, booking status, original payment ref,
return payout (if any) → acknowledgement with duplicate detection.
**Purpose:** Keep CP's view of each booking authoritative and notify the customer of the actual outcome.
**SRS:** CP-MONEY-S01, M02, M03, U02 / PP-MONEY-S01, M02, M03.

**Schema**

```jsonc
// PP → CP request
{
  "outcome_id": "string",               // unique per update; CP ignores a repeated id (duplicate)
  "booking_ref": "string|null",         // null when PP rejected the paid order (no booking was created)
  "cp_order_id": "string",              // always present — CP matches the outcome to its order by this id
  "version": "integer",                 // per cp_order_id; CP ignores an update older than the one it has
  "booking_status": "PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",  // REJECTED = refused after payment (7c 409)
  "cancelled_by": "CUSTOMER|RECEPTIONIST|null",
  "rejection_reason": "string|null",    // REJECTED only, e.g. "INSUFFICIENT_AVAILABILITY"
  "original_payment_ref": "string",
  "return_payout": {                    // null when no money is being returned
    "payout_ref": "string|null",
    "status": "PENDING|SUCCEEDED|FAILED",
    "amount": {},                       // Money
    "failure_reason": "string|null"
  },
  "occurred_at": "date-time"
}
// CP → PP response 200
{ "recorded": "boolean", "duplicate": "boolean" }
```

**Example**

```json
// PP → CP request — receptionist approved (no second charge)
{
  "outcome_id": "out_01HQe001", "booking_ref": "bkg_20270412_0007", "cp_order_id": "ord_01HQd8Q2",
  "version": 2, "booking_status": "CONFIRMED", "cancelled_by": null, "rejection_reason": null,
  "original_payment_ref": "pay_01HQd90X", "return_payout": null,
  "occurred_at": "2027-03-05T06:30:00Z"
}
```

```json
// PP → CP request — return payout completed after a cancellation
{
  "outcome_id": "out_01HQf9ZZ", "booking_ref": "bkg_20270412_0007", "cp_order_id": "ord_01HQd8Q2",
  "version": 4, "booking_status": "CANCELLED", "cancelled_by": "CUSTOMER", "rejection_reason": null,
  "original_payment_ref": "pay_01HQd90X",
  "return_payout": {
    "payout_ref": "po_01HQf3AB", "status": "SUCCEEDED",
    "amount": { "amount": 3240000, "currency": "VND" }, "failure_reason": null
  },
  "occurred_at": "2027-03-21T09:00:00Z"
}
```

```json
// PP → CP request — paid order rejected (rooms sold out after payment); money goes back by return payout
{
  "outcome_id": "out_01HQd9R1", "booking_ref": null, "cp_order_id": "ord_01HQd8Q3",
  "version": 1, "booking_status": "REJECTED", "cancelled_by": null,
  "rejection_reason": "INSUFFICIENT_AVAILABILITY",
  "original_payment_ref": "pay_01HQd92Z",
  "return_payout": {
    "payout_ref": null, "status": "PENDING",
    "amount": { "amount": 18900, "currency": "AUD" }, "failure_reason": null
  },
  "occurred_at": "2027-03-05T04:00:03Z"
}
```

```json
// CP → PP response 200
{ "recorded": true, "duplicate": false }
```

> The customer's booking-history view (`GET /bookings/me`) is internal — see `Team12_API_Contract_Internal.md` §7.

### Ultimo — planned  · U · Kafka
Booking create and cancellation over channels `cp.booking.request` / `cp.booking.response`
(CP-MONEY-U01); PP publishes outcomes (confirmation, cancellation, return-payout status) on
`cp.booking.outcome`, clearly distinguishing pending/cancelled from completed (CP-MONEY-U02/U03).
_(Escrow, CP-MONEY-U04, is out of scope.)_

**Example — Kafka messages (payloads use the schemas above)**

```json
// → cp.booking.request
{
  "request_id": "req_booking_7a1", "reply_channel": "cp.booking.response",
  "sent_at": "2027-03-05T04:00:00Z",
  "payload": {
    "cp_order_id": "ord_01HQd8Q2", "quote_id": "qte_01HQd7K1", "customer_id": "cus_01HQ8Z3M7K",
    "membership_tier": "PREMIUM", "room_id": "room_twin_01", "quantity": 1, "adults": 2, "children": 0,
    "check_in": "2027-04-12", "check_out": "2027-04-14",
    "payment": { "payment_ref": "pay_01HQd90X",
                 "amount": { "amount": 3240000, "currency": "VND" }, "paid_at": "2027-03-05T03:59:12Z" }
  }
}
```

```json
// → cp.booking.response
{ "request_id": "req_booking_7a1", "status": "OK", "error": null,
  "payload": { "booking_ref": "bkg_20270412_0007", "cp_order_id": "ord_01HQd8Q2",
               "booking_status": "PENDING_APPROVAL", "payment_ref": "pay_01HQd90X", "version": 1 } }
```

```json
// → cp.booking.outcome  (payload = the 7e outcome object)
{ "request_id": "out_01HQe001", "reply_channel": "cp.booking.outcome.ack",
  "sent_at": "2027-03-05T06:30:00Z",
  "payload": { "booking_ref": "bkg_20270412_0007", "version": 2, "booking_status": "CONFIRMED" } }
```

**To agree with PP:**
- Quote: path, validity window (`expires_at`), and that PP honours a quote paid before it expires.
- Booking-create path and exact request fields, incl. `quote_id`, the `payment` block and `cp_order_id` idempotency.
- What happens when rooms become unavailable **after** payment (409 + return payout of the paid amount, reported
  through 7e as `REJECTED` with `booking_ref: null`).
- Booking status enum (`PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`) and return-payout status enum
  (`PENDING | SUCCEEDED | FAILED`), incl. payout failure causes.
- Outcome delivery (7e): `outcome_id` de-duplication and `version` ordering per `cp_order_id`.
- `Idempotency-Key` on payments is CP-internal, but PP should treat a repeated `cp_order_id` in 7c as the same booking.
- Medium payment provider (Stripe vs. PayPal) and how the provider's payout account is set up.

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
- **Money representation:** integer minor units + ISO currency; rooms in the property's currency (`AUD` 2-dp,
  `VND` 0-dp); Premium in `USD`. Agree the maximum amounts and that no FX conversion is exchanged.
- **City IDs:** one squad-agreed list (`{country}-{code}`, e.g. `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`) used
  by search, events, and PP branches — exposed to the CP frontend by `GET /cities`.

---

## Requirement coverage map (external exchanges)

| Exchange | CP SRS IDs | PP-side IDs | Transport |
|---|---|---|---|
| §4 Room search | CP-SEARCH-S01–M03 | PP-SEARCH-S01–U02 | REST (M) → Kafka (U, planned) |
| §5 Event suggestions | CP-EVENT-M02/M03, U01–U03 | PP-EVENT-S02/M01/U01-02 | REST/socket (M) → Kafka (U, planned) |
| §5 Premium discount | CP §3 Discounts, CP-MONEY-M01 | PP-DISCOUNT-S01/S02 | REST |
| §6 Rating-stats + review eligibility | CP-RATING-S01, M03, U01/U02 | PP-RATING-S01/M01/U01, PP-BOOK-S01 | REST (M) → Kafka (U, planned) |
| §7 Quote, booking & payment | CP-BOOK-S01/S02, CP-MONEY-S01–U03 (U04 escrow skipped) | PP-BOOK-S01/S02, PP-MONEY-S01/M01–M03, PP-DISCOUNT-S01/S02 | REST (M) → Kafka (U, planned) |
| §8 Cross-ecosystem PMS | BE-U09 | partnered squad(s) + shared PMS | **Skipped** |

_Contract-format coverage: **TW-S06** (abstract req/resp) ✅ · **TW-M01** (typed JSON) ✅ · **TW-U04** (example JSON per endpoint) ✅ · **INT-U02/U03** (Kafka channels + correlation + resend) ✅._

> **Companion:** CP-only internal endpoints → [`Team12_API_Contract_Internal.md`](Team12_API_Contract_Internal.md)
