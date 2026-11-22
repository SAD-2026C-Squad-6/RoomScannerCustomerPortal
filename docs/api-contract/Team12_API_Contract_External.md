# RoomScanner API Contract — Customer Portal (CP) · External exchanges

**Status:** Negotiable skeleton — for team/squad discussion. **Not yet agreed with Provider Portal (PP).**
**Owner:** _(?)_ · **Reviewer:** _(?)_
**Last updated:** 2026-11-23 · **Milestone 1 submission:** 4 Dec 2026, 18:00 (Common Req) · **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06).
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
| 4 | Premium | [`GET /rooms/{id}/discount`](#ep-discount) | [P] CP→PP | room id + membership → room's discount package (type, value, eligibility); apply Premium discount at booking | REST · GET | CP §3 Discounts, CP-MONEY-M01 / PP-DISCOUNT-S01/S02 |
| 5 | Reviews | [`GET /providers/{id}/rating-stats`](#ep-rating-stats) | [P] PP→CP | provider id → CP-calculated Overall + subcategory stats + feedback %; PP displays stats | REST · GET (U: Kafka) | CP-RATING-M03, U01/U02 / PP-RATING-S01/M01/U01 |
| 6 | Booking | [`POST` booking create → PP](#ep-booking-create) | [P] CP→PP | customer, membership, room, qty, tourist counts, dates → booking ref + reserved status; reserve rooms | REST · POST (U: Kafka) | CP-BOOK-S01/S02 / PP-BOOK-S01/S02 |
| 7 | Payment | [`POST /payments`](#ep-payments) | [P] CP→PP | booking ref + payment token → SUCCEEDED/FAILED + ref; pay via sandbox before the booking order | REST · POST | CP-MONEY-S01/M01 / PP-MONEY-M01 |
| 8 | Payment | [`POST /bookings/{ref}/cancel`](#ep-payments) | [P] CP→PP | booking ref → cancellation + refund state; customer cancels, PP refunds | REST · POST | CP-MONEY-M02/M03 / PP-MONEY-M02 |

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

## §5. Premium benefits — external exchanges
SRS: CP-EVENT-M02/M03, U01–U03; CP §3 "Premium room discounts". PP owns event suggestions + discount packages.

> Internal Premium endpoints (subscription, event admin/favorites) are in `Team12_API_Contract_Internal.md` §5.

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

## §6. Rating statistics — external exchange (PP→CP)
SRS: CP-RATING-M03, U01/U02. CP owns reviews (Primary Resource) and supplies the statistics PP displays.

> The internal review CRUD endpoints are in `Team12_API_Contract_Internal.md` §6.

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

> The customer's booking-history view (`GET /bookings/me`) is internal — see `Team12_API_Contract_Internal.md` §7.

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

## Requirement coverage map (external exchanges)

| Exchange | CP SRS IDs | PP-side IDs | Transport |
|---|---|---|---|
| §4 Room search | CP-SEARCH-S01–M03 | PP-SEARCH-S01–U02 | REST (M) → Kafka (U, planned) |
| §5 Event suggestions | CP-EVENT-M02/M03, U01–U03 | PP-EVENT-S02/M01/U01-02 | REST/socket (M) → Kafka (U, planned) |
| §5 Premium discount | CP §3 Discounts, CP-MONEY-M01 | PP-DISCOUNT-S01/S02 | REST |
| §6 Rating-stats | CP-RATING-M03, U01/U02 | PP-RATING-S01/M01/U01 | REST (M) → Kafka (U, planned) |
| §7 Booking & payment | CP-BOOK-S01/S02, CP-MONEY-S01–U03 (U04 escrow skipped) | PP-BOOK/PP-MONEY-* | REST (M) → Kafka (U, planned) |
| §8 Cross-ecosystem PMS | BE-U09 | partnered squad(s) + shared PMS | **Skipped** |

_Contract-format coverage: **TW-S06** (abstract req/resp) ✅ · **TW-M01** (typed JSON) ✅ · **TW-U04** (example JSON per endpoint) ✅ · **INT-U02/U03** (Kafka channels + correlation + resend) ✅._

> **Companion:** CP-only internal endpoints → [`Team12_API_Contract_Internal.md`](Team12_API_Contract_Internal.md)
