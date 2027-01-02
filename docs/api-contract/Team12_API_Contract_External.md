# RoomScanner API Contract · External (CP ↔ PP)

What **CP** (Customer Portal, Team 12) and **PP** (Provider Portal, Team 11) ask each other. Everything runs over
**Kafka**.

- **Read first:** [Shared rules](Team12_API_Shared_Rules.md) (envelope, topics, resends, IDs, money, error codes).
- Each operation shows its topics and message key, the rules, a typed schema and an example. Schemas and short
  examples show the `data` inside the envelope.
- The rules both teams agreed, with their item numbers: [CP–PP Agreement](CP-PP-Agreement.md).

| Part | Operations |
|---|---|
| [§4 Search and rooms](#4-search-and-rooms) | [`catalogue.search`](#ep-search) · [`catalogue.provider.get`](#ep-provider-rooms) · [`catalogue.cities.list`](#ep-pp-cities) |
| [§5 Events and discounts](#5-events-and-premium-discounts) | [`event.favorited` → `event.notification`](#ep-event-suggestions) · [Premium discount](#ep-discount) |
| [§6 Reviews and ratings](#6-reviews-and-ratings) | [`rating.stats.get`](#ep-rating-stats) · [`booking.eligibility.get`](#ep-review-eligibility) |
| [§7 Booking and payment](#7-booking-and-payment) | [`booking.quote.create`](#ep-booking-quote) · [payment](#ep-payments) · [`booking.create`](#ep-booking-create) · [`booking.cancel`](#ep-booking-cancel) · [`booking.outcome.record`, `payout.status.record`](#ep-booking-outcome) |

### <a id="open-points"></a>Open points with Team 11

**No field in this file is open any more** (2 Jan). The last questions were settled by PP's public code: it already fits, or CP handles the
difference, as written at each operation. PP doesn't answer two operations yet, and has to build these points into them:

| Where | What PP still has to build |
|---|---|
| [`booking.quote.create`](#ep-booking-quote) | The answer itself, with the package's `version` in `discountPolicy` |
| [`booking.create`](#ep-booking-create) | The answer itself, with `providerId` and `guestName`, and the end of the quote compared with `payment.paidAt` |

---

## 4. Search and rooms

PP owns the rooms and their availability. CP sends the criteria and shows the results.

### <a id="ep-search"></a>`catalogue.search`: find providers

**CP asks PP** · `pp.requests` → `pp.responses` · key `correlationId` · **SRS** CP-SEARCH-S01–S03, M01–M03 /
PP-SEARCH-S01–S03, M01, M02, U02

Finds the providers with free rooms in a city, page by page. CP's own `GET /search` starts it.

- **City and provider type always narrow** the results. A provider type counts whether it is in `providerTypes` or
  typed in `keyword` (e.g. "homestay").
- **Keyword words, room types and amenities combine with OR:** a room matching any of them is kept. PP maps typed
  words to codes ("wifi" → `FREE_WIFI`).
- Each room scores one point per item it matches. Providers are ordered by their best room's score, then by name. **CP
  shows them in PP's order and never re-sorts them**, so pages never repeat or skip a provider.
- **Dates:** PP keeps only rooms that are free on every night of the stay and returns how many are left. It checks
  again at the quote (7a) and the booking (7c), so a number shown in search never causes a double booking.
- **No room or guest count here:** the customer picks a room first; the numbers go into the quote (7a).
- PP leaves private provider and account data out of the results (PP-SEARCH-S02).
- **A room without a price:** `quantityAvailable` and `pricePerNight` are `null` while PP doesn't know the price. CP doesn't show such a
  room, nor a provider that has no other.

Example: "single bed free wifi" with `providerTypes: ["HOMESTAY"]` in `VN-HCM` returns only Ho Chi Minh City
homestays. Those with single beds and Wi-Fi come first, those with only one of the two follow.

**Schema**

```jsonc
// CP → PP: the request's data (operation "catalogue.search" on pp.requests)
{
  "cityId": "string",              // required · e.g. "VN-HCM", "AU-SYD"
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
          "quantityAvailable": "integer|null",       // rooms free on every night of the stay; null when the price isn't known
          "pricePerNight": {} /* Money, or null */ }
      ]
    }
  ],
  "nextCursor": "string|null"
}
// Errors (ok = false): INVALID_REQUEST when a rule above is broken (a missing city or date, a past check-in, more
// than 30 nights, an unknown code, a bad cursor); details[] names the field.
```

**Example**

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

### <a id="ep-provider-rooms"></a>`catalogue.provider.get`: the rooms of one provider

**CP asks PP** · `pp.requests` → `pp.responses` · key `correlationId` · **SRS** CP-SEARCH-S03 / PP-SEARCH-S03,
PP-ROOM-U02

Shows a provider's free rooms when the customer opens it, with prices, images, amenities and the Premium discount.

- **Another city or provider type** than the provider's own gives an empty `rooms` list, not an error.
- **`NOT_FOUND`:** the provider doesn't exist, or it has no room on sale at the moment.
- **A room without a price** has `null` in both fields, and CP doesn't show it, as in search.

**Schema**

```jsonc
// CP → PP: the request's data (operation "catalogue.provider.get" on pp.requests)
// The same fields as catalogue.search, plus providerId (the id travels inside data).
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
    { "roomId": "string", "branchId": "string", "name": "string", "quantityAvailable": "integer|null",
      "pricePerNight": {} /* Money, or null */, "images": ["string"],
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
// Errors (ok = false): NOT_FOUND for an unknown providerId or a provider with no room on sale;
// INVALID_REQUEST for a broken rule, as in search.
```

**Example**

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

### <a id="ep-pp-cities"></a>`catalogue.cities.list`: PP's cities

**CP asks PP** · `pp.requests` → `pp.responses` · key `correlationId` · **SRS** CP-SEARCH-S01, CP-EVENT-S01 /
PP-ROOM-S01, PP-EVENT-S01

PP answers with its city list. It owns the list, because its providers add branches in new cities. City ids are
`{country}-{code}`, and both portals use the same ones in search, events and branches.

CP keeps a copy in its own database and serves it to its frontend (`GET /cities`). The copy starts with the 20 cities below.
CP asks for the list once, each time its backend starts, and takes over what PP changed: new cities, names and time zones. A
city that PP no longer lists stays in the copy, because events can use it. Without an answer, CP keeps using its copy.
A city that CP can't use is skipped, and the others count: one that is listed twice, or whose ID, country or time zone doesn't fit.

**The list (PP, 30 Dec): 20 cities.** The names are only for display. PP's list came without time zones, so CP filled them
in. When PP's answer has another one, PP's counts.

| Vietnam | Name | Time zone | Australia | Name | Time zone |
|---|---|---|---|---|---|
| `VN-HAN` | Hanoi | Asia/Ho_Chi_Minh | `AU-SYD` | Sydney | Australia/Sydney |
| `VN-HCM` | Ho Chi Minh City | Asia/Ho_Chi_Minh | `AU-MEL` | Melbourne | Australia/Melbourne |
| `VN-DAD` | Da Nang | Asia/Ho_Chi_Minh | `AU-BNE` | Brisbane | Australia/Brisbane |
| `VN-HOI` | Hoi An | Asia/Ho_Chi_Minh | `AU-OOL` | Gold Coast | Australia/Brisbane |
| `VN-HUE` | Hue | Asia/Ho_Chi_Minh | `AU-CNS` | Cairns | Australia/Brisbane |
| `VN-NHA` | Nha Trang | Asia/Ho_Chi_Minh | `AU-PER` | Perth | Australia/Perth |
| `VN-HLG` | Ha Long | Asia/Ho_Chi_Minh | `AU-ADL` | Adelaide | Australia/Adelaide |
| `VN-DLI` | Da Lat | Asia/Ho_Chi_Minh | `AU-CBR` | Canberra | Australia/Sydney |
| `VN-PQC` | Phu Quoc | Asia/Ho_Chi_Minh | `AU-HBA` | Hobart | Australia/Hobart |
| `VN-VTR` | Viet Tri | Asia/Ho_Chi_Minh | `AU-DRW` | Darwin | Australia/Darwin |

**Schema**

```jsonc
// CP → PP: the request's data is {} (no fields)
// PP → CP: the data of an ok reply
{ "cities": [ { "cityId": "string",        // "{country}-{code}", e.g. "VN-VTR"
                "name": "string", "countryCode": "AU|VN",
                "timeZone": "string" } ] } // IANA zone
```

**Example** (the first four)

```json
{
  "cities": [
    { "cityId": "VN-HCM", "name": "Ho Chi Minh City", "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "VN-VTR", "name": "Viet Tri",         "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "AU-SYD", "name": "Sydney",           "countryCode": "AU", "timeZone": "Australia/Sydney" },
    { "cityId": "AU-MEL", "name": "Melbourne",        "countryCode": "AU", "timeZone": "Australia/Melbourne" }
  ]
}
```

---

## 5. Events and Premium discounts

### <a id="ep-event-suggestions"></a>5c. `event.favorited` → `event.notification`: where to stay for an event

**CP asks PP** on `pp.requests`, **PP answers** on `cp.events` · key `eventId` · **SRS** CP-EVENT-M02, M03, U01–U03 /
PP-EVENT-S02, M01, U01, U02

When a Premium customer's favourite event is due, CP asks PP for the two best-rated providers in the event's city.

**When (CP decides).** CP stores `notifyAt` with the favourite: now, if the event is under way or starts within two
months; otherwise 00:00 city time on the start date − 2 calendar months − 1 day (12 April → 11 February, as in the SRS
example). At that moment CP checks again that the customer is Premium, then sends `event.favorited`. PP runs no
scheduler and publishes straight away.

**Which providers (PP decides).** The highest `overallRating` in the city, then the most reviews, then the name. If
fewer than two have ratings, unrated providers fill the places. The price is each provider's lowest **base** nightly
price, without discount, with the name and type of that room; discounts are checked at booking.
A room whose price PP doesn't know doesn't count. If a provider has no other, `pricePerNight`, `roomName` and `roomType` are `null`,
and CP leaves this provider out of the notice.

**The answer.** `event.notification` is the only one, with no separate acknowledgement on `pp.responses`. It repeats
the request's `correlationId`.

| Case | Answer |
|---|---|
| Providers found, or none in the city | `ok: true` with 0–2 `providers` |
| A city PP doesn't know | `ok: false` with `INVALID_REQUEST` |
| The same request again (same `messageId`) | The same notification again. While the first is still being worked on, PP ignores the copy. |
| CP's ratings don't come | PP keeps the request and tries again, so the answer can be late. CP uses it whenever it arrives. |

**After an `ok: true` answer** CP shows an in-app notification with the event, the providers and a link to its own
search page (`/search?cityId=VN-VTR`), only to customers who are still Premium. It is sent also when `providers` is
empty. PP may send the same link as `searchPath`. CP keeps the events and favourites; PP stores no copies.

**Schema**

```jsonc
// CP → PP  event.favorited  (data) — the event and its city (CP-EVENT-U01)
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
      "pricePerNight": {} /* Money, or null */,  // the lowest base (undiscounted) nightly price
      "roomName": "string|null", "roomType": "BUNK|SINGLE_TWIN|DOUBLE|null" }   // the room the price is for
  ],                                    // 0–2 providers; empty when the city has none
  "searchPath": "string|null"   // optional, PP's SRS: "/search?cityId={cityId}"; CP builds the same link itself
}
// The event.notification envelope is a reply: it repeats the request's correlationId, with ok = true and
// error = null on success (also when providers is empty), or ok = false, data = null and the error on failure
// (INVALID_REQUEST for a city PP doesn't know).
```

**Example**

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

### <a id="ep-discount"></a>5d. Premium discount: inside the room list

**No operation of its own** · `premiumDiscount` in [`catalogue.provider.get`](#ep-provider-rooms) · **SRS** CP §3
"Premium room discounts", CP-MONEY-M01 / PP-DISCOUNT-S01, S02

- **For display only.** The price that is charged comes from the quote (7a), where PP applies the discount. CP never
  calculates it.
- One package per room, never added together, for Premium customers only: `PERCENT` or `FIXED`.
- A quote that is already paid keeps its price. A changed or cancelled package only affects new quotes and bookings.

---

## 6. Reviews and ratings

CP owns the reviews and calculates the statistics. PP shows them.

### <a id="feedback-catalogue"></a>Feedback codes

For each subcategory a review picks **0 to 2 codes**, only from the group that matches its stars (CP-RATING-M02).
Overall has no codes. Codes never change meaning; the labels are CP's wording, and each portal may show its own.

| Subcategory | Stars | Codes and labels |
|---|---|---|
| Service | 1–2 | `SERVICE_LOW_1` Service was slow<br>`SERVICE_LOW_2` Services were unreliable |
| Service | 3 | `SERVICE_MID_1` Service was adequate<br>`SERVICE_MID_2` Service could be more consistent |
| Service | 4–5 | `SERVICE_HIGH_1` The food is delicious<br>`SERVICE_HIGH_2` The services are highly convenient and efficient |
| Friendliness | 1–2 | `FRIENDLINESS_LOW_1` Staff were unwelcoming<br>`FRIENDLINESS_LOW_2` Staff were unhelpful |
| Friendliness | 3 | `FRIENDLINESS_MID_1` Staff were polite<br>`FRIENDLINESS_MID_2` Help was available when requested |
| Friendliness | 4–5 | `FRIENDLINESS_HIGH_1` Staff were welcoming<br>`FRIENDLINESS_HIGH_2` Staff went out of their way to help |
| Room | 1–2 | `ROOM_LOW_1` Room cleanliness needs improvement<br>`ROOM_LOW_2` Room facilities were poorly maintained |
| Room | 3 | `ROOM_MID_1` Room met basic needs<br>`ROOM_MID_2` Room comfort was adequate |
| Room | 4–5 | `ROOM_HIGH_1` Room was clean and comfortable<br>`ROOM_HIGH_2` Room facilities were well maintained |

### <a id="ep-rating-stats"></a>6b. `rating.stats.get`: rating statistics

**PP asks CP** · `cp.requests` → `cp.responses` · key `providerId` (reply: `correlationId`) · **SRS** CP-RATING-M03,
U01, U02 / PP-RATING-S01, M01, U01

Gives PP the averages, counts, feedback percentages and comments of a provider. Ratings are per provider, never per
branch: all its branches share one rating. CP reads only the review database that holds this provider (CP-RATING-U02),
which it works out from the lower-case `providerId` with hyphens (BE-M07). PP sends no shard number, and CP's shard
and version numbers stay private. There is no live push.

**Fields**

- `providerId`, or `providerIds` for several at once (below).
- `scope` (optional): any of `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM`. Left out means all; a value given twice
  counts once. With `providerIds` it is required (below).
- `commentsLimit` (optional): 1–20, default 20. `commentsCursor` (optional): the one from the last reply; leave it out
  for the first page.
- A field you don't use can be left out or sent as `null`: both mean the same, also in a resend.
- **Message key:** the `providerId`. Another key, or none → `INVALID_REQUEST`. For several providers, see below.

**Results**

- **Only active reviews count.** Averages and percentages are rounded once, half-up to one decimal (4.25 → 4.3). PP
  shows the numbers exactly as sent.
- **`starGroup`** says which stars an option belongs to: `STARS_1_2` (codes with `LOW`), `STAR_3` (`MID`) or
  `STARS_4_5` (`HIGH`). PP's ratings page groups the options by it.
- `percent` = reviews with this code ÷ reviews with that subcategory × 100. Reviews without a code still count, and a
  customer can pick two, so the options can add up to more than 100 %. All six codes of a subcategory are listed,
  zeros included.
- **No ratings:** `count: 0` and `average: null`, never 0. That is also the answer for a provider with no reviews:
  only PP knows whether the provider exists.
- **A category that wasn't asked for** is null. Without `OVERALL`, `overall`, `comments` and `commentsCursor` are
  null; a cursor is then invalid, and `commentsLimit` is checked but not used. With `OVERALL`, `comments` is always a
  list, possibly empty, and `commentsCursor` in the reply is null on the last page.

**Comment pages.** A cursor is valid for 15 minutes. After `INVALID_CURSOR` (expiry is checked first) or
`COMMENTS_CHANGED` (a review changed in between), drop the earlier pages and ask for page one again, as a new request
(new `messageId` and `correlationId`) without a cursor, with the same provider, scope and limit.

**A resend** keeps its IDs, data and key and gets the saved reply, even if a review changed since. For current
numbers, send a new request: if a review is added after `msg_r201` below, resending `msg_r201` still returns the empty
result, and a new request includes the review. Different data under the same IDs → `INVALID_REQUEST`, with one exception:
a request that CP refused because a field is there twice in `data` may be sent again, corrected, with the same
`messageId`, `correlationId` and key. With another `correlationId` or key → `INVALID_REQUEST`, and PP can still send
the correction with the first ones.

**Several providers at once,** to rank a city's providers for an event: `providerIds` (1–50 different ids) with
`scope: ["OVERALL"]`. The reply has one short entry per provider, in the order asked, without comments.

- Another `scope`, or none → `INVALID_SCOPE`. Both `providerId` and `providerIds`, neither, more than 50, the same id
  twice, or a `commentsCursor` or `commentsLimit` with `providerIds` → `INVALID_REQUEST`.
- **Message key:** the `correlationId`. CP also answers with another key, but no key → `INVALID_REQUEST`.
- **All or nothing:** if CP can't read one provider's ratings, the whole request gets `REVIEW_READ_UNAVAILABLE`. A
  provider without reviews isn't a failure.

**Schema**

```jsonc
// PP → CP: the request's data (operation "rating.stats.get" on cp.requests)
// one provider: optional cursor (omit for the first page) and limit (1..20, default 20)
{ "providerId": "string", "scope": ["OVERALL"], "commentsCursor": "string", "commentsLimit": "integer" }
// several providers at once: overall only
{ "providerIds": ["string"], "scope": ["OVERALL"] }
// CP → PP: the data of an ok reply to providerIds
{ "providers": [ { "providerId": "string", "overall": { "average": "number|null", "count": "integer" } } ] }
```

```jsonc
// PP → CP: the request's data as above (one providerId)
// scope: optional, any of OVERALL | SERVICE | FRIENDLINESS | ROOM; left out = all. OVERALL includes the comments;
//        parts not asked for come back as null.
// CP → PP: the data of an ok reply on cp.responses (CP-RATING-M03)
{
  "providerId": "string",
  "overall": { "average": "number|null", "count": "integer" },   // or null when OVERALL not selected; independent 1..5
  "subcategories": {
    "service": {
      "average": "number|null", "count": "integer",
      "feedback": [ { "optionCode": "string", "starGroup": "STARS_1_2|STAR_3|STARS_4_5", "label": "string", "count": "integer", "percent": "number" } ]  // all 6 codes of the subcategory
    },
    "friendliness": { "average": "number|null", "count": "integer", "feedback": [ { "optionCode": "string", "starGroup": "STARS_1_2|STAR_3|STARS_4_5", "label": "string", "count": "integer", "percent": "number" } ] }, // all 6 codes, or whole category null when not selected
    "room":         { "average": "number|null", "count": "integer", "feedback": [ { "optionCode": "string", "starGroup": "STARS_1_2|STAR_3|STARS_4_5", "label": "string", "count": "integer", "percent": "number" } ] } // all 6 codes, or whole category null when not selected
  },
  "totalReviews": "integer",            // reviews with no preset selected are still counted
  "comments": [                         // newest first, up to `commentsLimit` per page — PP displays CP's comments (PP-RATING-S01)
    { "reviewId": "string", "overallStars": "integer", "comment": "string", "createdAt": "date-time" }
  ],
  "commentsCursor": "string|null"       // pass back as commentsCursor for older comments
}
```

**Example**

One provider, Overall only, no reviews yet:

```json
// → cp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_r201", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-02T10:15:00Z",
  "data": { "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "scope": ["OVERALL"], "commentsLimit": 10 }
}
```

```json
// → cp.responses  (data = the rating statistics)
{
  "schemaVersion": "1.0", "messageId": "msg_r202", "correlationId": "req_rating_8f2a",
  "operation": "rating.stats.get", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-02T10:15:01Z", "ok": true,
  "data": { "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "overall": { "average": null, "count": 0 },
    "subcategories": { "service": null, "friendliness": null, "room": null },
    "totalReviews": 0, "comments": [], "commentsCursor": null }, "error": null
}
```

Several providers, the `data` of the reply:

```json
{
  "providers": [
    { "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428", "overall": { "average": 4.7, "count": 128 } },
    { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "overall": { "average": null, "count": 0 } }
  ]
}
```

Every category, no reviews yet (all feedback codes are listed):

```json
{
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
  "overall": {"average": null, "count": 0},
  "subcategories": {
    "service": { "average": null, "count": 0, "feedback": [
      { "optionCode": "SERVICE_LOW_1", "starGroup": "STARS_1_2", "label": "Service was slow", "count": 0, "percent": 0 },
      { "optionCode": "SERVICE_LOW_2", "starGroup": "STARS_1_2", "label": "Services were unreliable", "count": 0, "percent": 0 },
      { "optionCode": "SERVICE_MID_1", "starGroup": "STAR_3", "label": "Service was adequate", "count": 0, "percent": 0 },
      { "optionCode": "SERVICE_MID_2", "starGroup": "STAR_3", "label": "Service could be more consistent", "count": 0, "percent": 0 },
      { "optionCode": "SERVICE_HIGH_1", "starGroup": "STARS_4_5", "label": "The food is delicious", "count": 0, "percent": 0 },
      { "optionCode": "SERVICE_HIGH_2", "starGroup": "STARS_4_5", "label": "The services are highly convenient and efficient", "count": 0, "percent": 0 }
    ] },
    "friendliness": { "average": null, "count": 0, "feedback": [
      { "optionCode": "FRIENDLINESS_LOW_1", "starGroup": "STARS_1_2", "label": "Staff were unwelcoming", "count": 0, "percent": 0 },
      { "optionCode": "FRIENDLINESS_LOW_2", "starGroup": "STARS_1_2", "label": "Staff were unhelpful", "count": 0, "percent": 0 },
      { "optionCode": "FRIENDLINESS_MID_1", "starGroup": "STAR_3", "label": "Staff were polite", "count": 0, "percent": 0 },
      { "optionCode": "FRIENDLINESS_MID_2", "starGroup": "STAR_3", "label": "Help was available when requested", "count": 0, "percent": 0 },
      { "optionCode": "FRIENDLINESS_HIGH_1", "starGroup": "STARS_4_5", "label": "Staff were welcoming", "count": 0, "percent": 0 },
      { "optionCode": "FRIENDLINESS_HIGH_2", "starGroup": "STARS_4_5", "label": "Staff went out of their way to help", "count": 0, "percent": 0 }
    ] },
    "room": { "average": null, "count": 0, "feedback": [
      { "optionCode": "ROOM_LOW_1", "starGroup": "STARS_1_2", "label": "Room cleanliness needs improvement", "count": 0, "percent": 0 },
      { "optionCode": "ROOM_LOW_2", "starGroup": "STARS_1_2", "label": "Room facilities were poorly maintained", "count": 0, "percent": 0 },
      { "optionCode": "ROOM_MID_1", "starGroup": "STAR_3", "label": "Room met basic needs", "count": 0, "percent": 0 },
      { "optionCode": "ROOM_MID_2", "starGroup": "STAR_3", "label": "Room comfort was adequate", "count": 0, "percent": 0 },
      { "optionCode": "ROOM_HIGH_1", "starGroup": "STARS_4_5", "label": "Room was clean and comfortable", "count": 0, "percent": 0 },
      { "optionCode": "ROOM_HIGH_2", "starGroup": "STARS_4_5", "label": "Room facilities were well maintained", "count": 0, "percent": 0 }
    ] }
  },
  "totalReviews": 0,
  "comments": [],
  "commentsCursor": null
}
```

If CP can't read its review data, the answer is `REVIEW_READ_UNAVAILABLE`, and PP shows "Ratings are unavailable right
now" (CP-RATING §3 / PP-RATING-U01).

### <a id="ep-review-eligibility"></a>6c. `booking.eligibility.get`: may this customer review?

**CP asks PP** · `pp.requests` → `pp.responses` · key `bookingRef` · **SRS** CP-RATING-S01 / PP-BOOK-S01,
PP-RATING-S01

Before CP saves a review, PP confirms that the booking belongs to the customer, is confirmed and not cancelled, and
that the first stay day has started. CP keeps the answer with the review as evidence.

- The first stay day starts at **midnight in the property's time zone**. A cancelled booking can't be reviewed.
- An unknown `bookingRef` → `NOT_FOUND`.
- **Every field is always there,** also when `eligible` is false, as in the second example. If one is missing, CP can't
  check the answer and refuses the review. PP gets no error for that; what CP's own page shows is in
  [Internal 6a](Team12_API_Contract_Internal.md#ep-reviews).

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
  "reason": "STAY_NOT_STARTED|BOOKING_CANCELLED|NOT_CONFIRMED|NOT_OWNER|null",  // null when eligible, never left out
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

---

## 7. Booking and payment

PP owns the bookings. The customer pays **before** the booking is sent, and nobody holds the money in between (no
escrow).

1. **Quote (7a).** CP asks PP for the exact price, valid 15 minutes, and saves it in its own order.
2. **Payment (7b).** The customer pays exactly that total on Stripe's page. If it fails, nothing is sent to PP.
3. **Booking (7c).** CP sends the paid booking. PP reserves the rooms, and the receptionist approves it **without
   charging again**.
4. **Cancelling (7d).** PP cancels the booking and sends the money back as a **separate return payout**, not a refund.
5. **Outcomes (7e).** PP reports every change to CP, and CP tells the customer.

| | Values |
|---|---|
| Booking | `PENDING_APPROVAL`, `CONFIRMED`, `CANCELLED`, `REJECTED` |
| Return payout | `PENDING`, `SUCCEEDED`, `FAILED` (with the exact cause) |

### <a id="ep-booking-quote"></a>7a. `booking.quote.create`: the exact price

**CP asks PP** · `pp.requests` → `pp.responses` · key `correlationId` · **SRS** CP-BOOK-S01, CP-MONEY-M01, CP §3
"Premium room discounts" / PP-DISCOUNT-S01, S02, PP-BOOK-S01

PP calculates the final price, with the Premium discount, and honours it until `expiresAt` (**15 minutes**). CP
charges exactly `total` and sends the `quoteId` with the booking, so the paid and the reserved price always match.

- A quote that was paid before `expiresAt` is honoured, even if the booking arrives later.
- CP stores `timeZone` with the order: it decides until when the customer can cancel.
- PP finds its booking database from `providerId` here and in the booking (7c), and later from `bookingRef`.
- **`providerName`, `roomName`, `roomType` and `images` are optional.** CP keeps a copy of the room with the order, so My
  Bookings still shows it if the room changes later. PP's quote doesn't have them, so CP reads them from PP's search and
  room list, first in the city the customer searched in: usually one search and one room list for each order. The quoted room
  must be in both for the same dates.

**Mapping to PP's code** (names as in PP's public code on 1 Jan)

| Contract | PP's code |
|---|---|
| `membershipTier`: `PREMIUM` or `STANDARD` | `premium`: `true` or `false` |
| `quantity` | `roomQuantity` |
| `price.subtotal` | `nightlyRate` × nights × `roomQuantity` |
| `price.discount` | `discountAmount`, 0 without a package |
| `price.total` | `totalAmount` |
| `discountPolicy` | `null` when `packageId` is `null` |
| `discountPolicy.packageId` | `packageId` |
| `discountPolicy.version` | `version` of the discount package at that moment. The saved quote doesn't have it yet |
| `timeZone` | `timeZone` of the room |
| Error `INSUFFICIENT_AVAILABILITY` | `SOLD_OUT`. CP understands both names here |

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
  "providerName": "string",               // optional, like the next three: the provider and room as shown.
  "roomName": "string",                   //   CP reads what is missing from the search and the room list
  "roomType": "BUNK|SINGLE_TWIN|DOUBLE",
  "images": ["string"],
  "timeZone": "string",                   // IANA zone of the property (its branch); CP stores it with the order
  "nights": "integer",
  "quantityAvailable": "integer",         // the same name as in search and the room list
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

### <a id="ep-payments"></a>7b. Payment: what PP needs to know

**Between CP and Stripe only; PP isn't called** · **SRS** CP-MONEY-S01, M01 / PP-MONEY-M01 · the endpoint itself:
[`POST /payments` in Internal](Team12_API_Contract_Internal.md#ep-payments)

- **One shared Stripe test account**, managed by PP, stands in for the provider. CP charges the customer into it, and
  PP sends return payouts from it. It settles in USD.
- **One test account for the returns**, managed by CP, receives every return payout and stands in for all customers.
- `paymentRef` is Stripe's PaymentIntent id (`pi_…`). `payoutRef` is Stripe's transfer id (`tr_…`).
- **Labels:** each team sets `metadata.system` on its own Stripe objects and ignores webhook events with the other
  label. CP sets `cp`, plus `cpOrderId`, `customerId` and `quoteId` on a booking payment. PP sets `pp`.
- The keys are shared privately and never go into a repository.

### <a id="ep-booking-create"></a>7c. `booking.create`: a paid booking

**CP asks PP** · `pp.requests` → `pp.responses` · key `cpOrderId` · **SRS** CP-BOOK-S01, S02, CP-MONEY-M01, U01 /
PP-BOOK-S01, S02, PP-MONEY-M01

Sent only after a successful payment. PP reserves the rooms as `PENDING_APPROVAL`, with no automatic expiry; only the
receptionist approves. The same `cpOrderId` again is the same booking, never a second one.

**`providerId`** is the one of the quote: PP finds the database of the booking with it. **`guestName`** is the person who checks in,
often but not always the customer.

**Mapping to PP's code** (names as in PP's public code on 1 Jan)

| Contract (`data`) | PP's order |
|---|---|
| `cpOrderId`, `quoteId`, `providerId`, `guestName` | the same names |
| `customerId` | `guestId` |
| `payment.paymentRef` | `paymentReference` |
| `payment.amount` | `paid` |
| `payment.paidAt` | `orderedAt`. Please take `paidAt`, not the `sentAt` of the message: it can reach PP later than the customer paid |
| `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut`, `membershipTier` | not needed again, PP reads them from its quote |

**Refused after payment.** PP creates no booking and reports `REJECTED` through 7e, with `bookingRef: null` and the
code as `rejectionReason`:

| Code | How the money goes back |
|---|---|
| `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH`, `QUOTE_EXPIRED` | PP sends a return payout |
| `NOT_FOUND`, `INVALID_REQUEST` | The two teams return it by hand. CP checks the provider, room and quote before the payment, so this shouldn't happen. |

PP has more reasons of its own. They are sent as the nearest code, as PP's code for refused orders already does (on a branch, 2 Jan):

| PP's reason | Code for CP |
|---|---|
| `SOLD_OUT`, `OFF_SALE` | `INSUFFICIENT_AVAILABILITY` |
| `WRONG_AMOUNT` | `AMOUNT_MISMATCH` |
| `QUOTE_EXPIRED`, `STAY_OVER`, `QUOTE_USED` | `QUOTE_EXPIRED` |

CP doesn't know PP's own names here, also not `SOLD_OUT`: after a payment, please send only the codes on the right.

**Schema**

```jsonc
// CP → PP: the request's data (operation "booking.create" on pp.requests)
{
  "cpOrderId": "string",           // CP order this booking fulfils (idempotency key for retries; also the message key)
  "quoteId": "string",              // quote from 7a; PP reserves at that price
  "customerId": "string",
  "membershipTier": "STANDARD|PREMIUM",
  "guestName": "string",             // who checks in, as the customer typed it; 1 to 100 characters, never blank
  "providerId": "string",            // the provider of the quote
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
//   and the two teams return the money by hand.
```

**Example**

```json
// → pp.requests
{
  "schemaVersion": "1.0", "messageId": "msg_b301", "correlationId": "req_booking_7a1",
  "operation": "booking.create", "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-03-05T04:00:00Z",
  "data": {
    "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "quoteId": "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c", "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
    "membershipTier": "PREMIUM", "guestName": "Trần Thị Lan", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
    "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "quantity": 1, "adults": 2, "children": 0,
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

### <a id="ep-booking-cancel"></a>7d. `booking.cancel`: the customer cancels

**CP asks PP** · `pp.requests` → `pp.responses` · key `cpOrderId` · **SRS** CP-MONEY-M02, M03, U03 / PP-MONEY-M02, M03

Possible until the first stay day starts in the property's time zone; after that PP answers `CANCELLATION_CLOSED`. The
cancellation and the return payout are reported **separately**: a cancelled booking can have a pending, failed or
successful payout. PP keeps both the original `paymentRef` and the `payoutRef`.

**An ok reply always has `returnPayout` with all four fields**, and `status` is `PENDING` while the money is on its way.
Only `payoutRef` and `failureReason` can be `null`, and they are never left out (the same rule as in 7e). When `status` is
`FAILED`, `failureReason` says why and is never `null` or empty. CP can't use a reply that breaks these rules: the
cancellation stays open until PP sends the complete reply with the same `correlationId`.

**A booking that is already cancelled:** PP answers with the existing cancellation, with its own `cancelledBy` and `version`, and
nothing changes.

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
    "failureReason": "string|null"     // the gateway's cause when FAILED (PP-MONEY-M03), otherwise null
  }
}
// Errors (ok = false): "CANCELLATION_CLOSED": the first stay day has started (property time zone).
//   The booking is unchanged and PP sends no new version; CP records the refusal on its own cancel command.
//   Also NOT_FOUND (PP doesn't know the booking) and INVALID_REQUEST (a field is missing or wrong).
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

### <a id="ep-booking-outcome"></a>7e. `booking.outcome.record` and `payout.status.record`: every change

**PP tells CP** on `booking.outcome` and `payout.status`, **CP acknowledges** on `cp.responses` · key `cpOrderId`
(acknowledgement: `correlationId`) · **SRS** CP-MONEY-S01, M02, M03, U02 / PP-MONEY-S01, M02, M03

PP reports each confirmation, cancellation and rejection, and each change of a return payout. CP updates the booking,
notifies the customer in the app in real time, and emails them when a booking is confirmed. Pending and cancelled are
always shown apart from completed.

| Message | Carries |
|---|---|
| `booking.outcome.record` | `outcomeId`, `bookingRef`, `cpOrderId`, `version`, `bookingStatus`, `cancelledBy`, `rejectionReason`, `originalPaymentRef`, `occurredAt` |
| `payout.status.record` | `outcomeId`, `bookingRef`, `cpOrderId`, `version`, `originalPaymentRef`, `returnPayout`, `occurredAt` |

- **`outcomeId`** is unique per message, so one change that causes two messages has two ids. CP ignores one it already
  has.
- **`version`** is one counter per `cpOrderId`, and every message takes the next number:

  | Case | Versions |
  |---|---|
  | The customer cancels | accepted 1 → confirmed 2 → reply to `booking.cancel` 3 (with the pending payout) → payout succeeded 4 |
  | The receptionist cancels | accepted 1 → confirmed 2 → cancelled 3 → payout pending 4 → payout succeeded 5 |
  | Refused after payment | rejected 1 → payout pending 2 → … |

- **Order:** the two topics can arrive in any order. CP keeps the last `version` of the booking part and of the payout
  part separately, and ignores a message that isn't newer than its own part.
- **A failed payout can be tried again:** it goes from `FAILED` back to `PENDING`, with a higher `version`.
- **A failed payout says why:** with `FAILED`, `failureReason` is the gateway's cause, and `null` or an empty text →
  `INVALID_REQUEST`. With `PENDING` or `SUCCEEDED` it is `null`.
- **Every field in the table is always there.** One that has nothing to say is `null`, never left out. The same goes for
  the four fields inside `returnPayout`. A field that is left out → `INVALID_REQUEST`.
- **Only over Kafka:** outcomes and payouts never come by REST (agreed 30 Dec).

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
    "failureReason": "string|null"      // the gateway's cause when FAILED, otherwise null
  },
  "occurredAt": "date-time"
}
// CP → PP: the data of the ok acknowledgement on cp.responses
{ "recorded": "boolean", "duplicate": "boolean" }  // first time: true, false; a repeat with the same outcomeId and data: true, true
// Errors (ok = false): INVALID_REQUEST (a field is missing or wrong, details[] names it; or the same outcomeId with
//   different data: CP keeps the first, sets the new one aside for a person to check); NOT_FOUND (no CP order
//   with this cpOrderId).
```

**Example**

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
// → cp.responses, data of CP's acknowledgement
{ "recorded": true, "duplicate": false }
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
