# CP ↔ PP API — agreed ground rules and endpoints

**Between:** Team 12 (Customer Portal) and Group 10 (Provider Portal) · **Agreed:** 2026-11-27 · **Updated:** 2026-11-28 — E7 now also returns the property's `timeZone`; both sides use the Stripe sandbox (G1); event trigger day matches the SRS example (R8)
**Full contract:** `Team12_API_Contract_External.md` (typed schemas + example JSON for every endpoint below). The SRS column shows the requirements each endpoint covers. CP-only endpoints (login, profile, CP's own payment call, notifications) are not listed because they don't involve PP.

**SRS codes:** `CP-…` = our SRS (`CustomerPortalSRS_v1.0`), `PP-…` = your SRS (`ProviderPortalSRS_v1.0`), `INT-…` / `BE-…` = Common Requirements. Written as *CP codes / PP codes*.

These are the shared decisions Team 12 and Group 10 agreed on for the CP ↔ PP integration. Team 12's contract and data model already follow them.

> **If anything here doesn't match what you have, or needs changing, tell us the item number (e.g. "E8" or "R3") and what you'd prefer, and we'll update it.** Otherwise both teams build as written.

---

## 1. Cross-cutting conventions — Common Requirements §7 (Integration) + squad conventions

These apply to every endpoint below.

- **G2 — Naming follows your draft:** JSON fields in `camelCase`; enum values and error codes in `UPPER_SNAKE`. *SRS: no SRS rule — squad convention.*
- **G3 — Record IDs are plain strings, no `sea:` prefix** (only the two system names in K2 use `sea:`). PP mints `providerId`, `branchId`, `roomId`, `quoteId`, `bookingRef`, `payoutRef`. CP mints `customerId`, `cpOrderId`, `reviewId`; `paymentRef` is Stripe's payment reference, passed on by CP. An ID never changes once issued. *SRS: CP-BOOK-S01 / PP-BOOK-S01 (PP-owned booking references); format not set by the SRS.*
- **G4 — Money** is `{ "amount": <integer minor units>, "currency": "AUD" | "VND" | "USD" }`. Rooms are priced in the property's currency (AUD or VND); USD is only for CP's Premium membership. No currency conversion is exchanged. *SRS: CP-SUB-S01 (Premium USD 100); currencies not set by the SRS.*
- **G6 — Dates and times:** ISO-8601 in UTC (`2027-04-12T00:00:00Z`); stay dates as `YYYY-MM-DD`; property time zones as IANA names (`Asia/Ho_Chi_Minh`). *SRS: CP-RATING-S01 / PP-BOOK-S01 (first stay day needs the property time zone).*
- **G7 — Trust between systems:** every partner call carries the shared squad secret in an `X-Service-Auth` header; both sides reject calls without it. *SRS: INT-M03.*
- **G8 — Error body:** `{ "code": "INSUFFICIENT_AVAILABILITY", "message": "…", "details": [ { "field": "…", "issue": "…" } ] }`. Your draft's error object also has `retryable` (and `recoveryCpOrderId`); if you want those kept, tell us and we'll add them. *SRS: no SRS rule (partner APIs: INT-M01, INT-M02).*

---

## 2. Kafka (Ultimo) — Common Requirements §7.3 (INT-U01–U03)

Your convention. The REST endpoints in the sections below are the Medium version of the same operations; over Kafka, the same body travels in `data`.

- **K1 — One topic pair per portal:** `rs.{squad}.v1.pp.requests` / `rs.{squad}.v1.pp.responses` when CP asks PP, and `rs.{squad}.v1.cp.requests` / `rs.{squad}.v1.cp.responses` when PP asks CP. Event publications go on **`rs.{squad}.v1.cp.events`**, which CP creates. Each portal creates the pair for the operations it serves: PP creates `rs.{squad}.v1.pp.*`, CP creates `rs.{squad}.v1.cp.*` and the event topic. *SRS: INT-U01, INT-U02; CP creates the event topic: PP SRS §2.10, PP-EVENT-U01.*
- **K2 — Envelope (your shape):** `schemaVersion`, `messageId`, `correlationId`, `operation`, `source` / `target` (`"sea:cp"` / `"sea:pp"`, as in your draft), `sentAt` (our one addition, for resends and debugging), `data`. Responses add `ok`, plus `error` (the G8 body) when `ok` is false. *SRS: INT-U02.*
- **K3 —** A receiver ignores a repeated `messageId`. The requester resends a request that got no response; the response echoes the request's `correlationId`. *SRS: INT-U02, INT-U03 / PP-RATING-U02.*
- **K4 — Operation names** are listed next to each endpoint below. If you already have names for them, send them and we'll use yours. *SRS: INT-U01.*

---

## 3. Rooms & search — PP SRS §2.4, §2.5 · CP SRS §2.4

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E1 | CP → PP | `GET /search` · `catalogue.search` | `cityId`, `term` (case-insensitive substring), `roomType` (`BUNK \| SINGLE_TWIN \| DOUBLE`, optional), `services[]`, `checkIn`, `checkOut`, `guests`, `cursor` | `providers[]`: `providerId`, `name`, `logoUrl`, `type` (Resort \| Hotel \| Motel/Hostel \| Homestay), `overallRating`, `amenities[]`, `roomTypes[]`, `roomSummaries[]` (`roomId`, `roomType`, `quantityAvailable`, `pricePerNight`); `nextCursor` for lazy loading. No private provider data. | CP-SEARCH-S01–M03 / PP-SEARCH-S01–S02, M01–M02, U02 |
| E2 | CP → PP | `GET /providers/{providerId}/rooms` · `catalogue.provider.get` | `providerId` | `rooms[]`: `roomId`, `branchId`, `name`, `quantityAvailable`, `pricePerNight`, `images[]`, `amenities[]`, `premiumDiscount` (see E5) | CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-S05/S06, PP-ROOM-U02 |
| E3 | CP → PP | `GET /cities` · `catalogue.cities.list` | — | `cities[]`: `cityId`, `name`, `countryCode` (`AU \| VN`), `timeZone` | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |

**Decisions**

- **G9 — Cities:** PP owns the city list, because your providers add branches in new cities. IDs are `{country}-{code}`, e.g. `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`. CP fetches the list (E3) and keeps a copy. *SRS: CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01.*
- **R10 — Search filters:** your four amenity codes `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`. A room matches a date range if at least one is free for every night from `checkIn` to `checkOut`. *SRS: CP-SEARCH-S02 / PP-ROOM-S06, PP-SEARCH-S01.*
- **R15 — Search matching:** multi-field full-text search combined with the room-type and amenity filters using **OR** semantics, as in the SRS example: "Single Bed Free WiFi Homestay" returns all Homestay providers offering Single Bed and Free WiFi. Ratings in search results come from CP's statistics. *SRS: CP-SEARCH-M01 / PP-SEARCH-M01; ratings: PP-RATING-S01.*

---

## 4. Reservations, payment & outcomes — PP SRS §2.6 · CP SRS §2.7

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E7 | CP → PP | `POST /quotes` · `booking.quote.create` | `customerId`, `membershipTier` (`STANDARD \| PREMIUM`), `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut` | **201:** `quoteId`, `roomId`, `providerId`, `timeZone` (the property's IANA zone), `nights`, `availableQuantity`, `price` {`subtotal`, `discount`, `total`}, `discountPolicy` {`packageId`, `version`} or null, `expiresAt`. **409** `INSUFFICIENT_AVAILABILITY`. | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S02, PP-BOOK-S01 |
| E8 | CP → PP | `POST /bookings` · `booking.create` | `cpOrderId`, `quoteId`, `customerId`, `membershipTier`, `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut`, `payment` {`paymentRef`, `amount`, `paidAt`} — the payment has **already succeeded** | **201:** `bookingRef`, `cpOrderId`, `bookingStatus: PENDING_APPROVAL`, `paymentRef`, `version: 1`, `inventory` {`reserved`}. **409** `INSUFFICIENT_AVAILABILITY` (see R3). | CP-BOOK-S01–S02, CP-MONEY-M01, U01 / PP-BOOK-S01–S02, PP-MONEY-M01 |
| E9 | CP → PP | `POST /bookings/{bookingRef}/cancel` · `booking.cancel` | `bookingRef` (path), `reason` (optional) | **200:** `bookingRef`, `bookingStatus: CANCELLED`, `cancelledBy` (`CUSTOMER \| RECEPTIONIST`), `cancelledAt`, `originalPaymentRef`, `version`, `returnPayout` {`payoutRef` (null until issued), `status`, `amount`, `failureReason`} | CP-MONEY-M03, U03 / PP-MONEY-M02–M03 |
| E11 | PP → CP | `POST /booking-outcomes` · `booking.outcome.record` | Every booking change: `outcomeId`, `bookingRef` (null when rejected), `cpOrderId`, `version`, `bookingStatus`, `cancelledBy`, `rejectionReason`, `originalPaymentRef`, `returnPayout` (or null), `occurredAt` | `recorded`, `duplicate` | CP-MONEY-S01, M02, U02 / PP-MONEY-S01, M03 |

**Decisions**

- **G1 — No escrow on either side.** Medium payment: the customer pays the provider directly through the **Stripe** sandbox **before** CP sends the booking. When money goes back, the provider sends a **separate return payout**, not a refund of the original charge. Both legs use the **Stripe** sandbox: CP takes the payment, PP sends the return payout from its own Stripe sandbox. *SRS: CP-MONEY-M01, M03 (escrow CP-MONEY-U04 skipped) / PP-MONEY-M01, M02 (escrow PP-MONEY-U01 skipped).*
- **G10 — Status values:** booking `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`; return payout `PENDING | SUCCEEDED | FAILED`, with the gateway's failure cause when FAILED. *SRS: CP-MONEY-U02 / PP-MONEY-M03.*
- **R1 — Flow order:** quote (E7) → CP charges the customer through Stripe → CP sends the booking with the payment proof (E8) → the receptionist approves **without charging again**. *SRS: CP-MONEY-M01, CP-MONEY-M02 (Simplex: no second capture) / PP-MONEY-M01.*
- **R2 — Quotes:** PP calculates the price including the Premium discount; CP never does. A quote is valid **15 minutes**, and PP honours a quote that was paid before it expired. *SRS: CP-MONEY-M03 ("the selected discount is honored") / PP-DISCOUNT-S02.*
- **R3 — Rooms gone after payment:** PP answers `409 INSUFFICIENT_AVAILABILITY`, creates no booking, returns the money by return payout, and reports it through E11 as `bookingStatus: "REJECTED"` with `bookingRef: null`. *SRS: CP-MONEY-M01 / PP-MONEY-M01, M02, M03 (the SRS does not cover this case directly).*
- **R4 — PP calls E11 on every change:** receptionist confirmation, receptionist cancellation, rejection, and each return-payout status change. Each call has a unique `outcomeId` (CP ignores repeats) and a `version` that goes up for each `cpOrderId` (CP ignores older updates that arrive late). *SRS: CP-MONEY-S01, M02, U02 / PP-MONEY-S01, M03.*
- **R5 —** A repeated `cpOrderId` in E8 (a retry after a timeout) is the **same booking**, never a second reservation. *SRS: CP-BOOK-S01, INT-U03 / PP-BOOK-S01.*
- **R7 — Customer cancellation:** we follow your rule — only before the first stay day, in the property's time zone (CP gets it from the quote, E7). *SRS: CP-MONEY-M03 / PP-MONEY-S01, PP-BOOK-S02.*
- **R13 — Booking rules on your side:** requested room quantity ≤ adults + children; a pending booking stays reserved with **no automatic expiry**; only the receptionist approves. *SRS: CP-BOOK-S02 / PP-BOOK-S02, PP-MONEY-S01.*
- **R14 — References are kept:** after a cancellation PP still reports the original `paymentRef` and the `payoutRef`. *SRS: CP-MONEY-U02 / PP-MONEY-M03.*
- **R17 — Stable entry points:** CP always calls PP's booking operations through your normal base URL and Kafka topics, never a specific server, so your backup booking service can take over without any change on our side. *SRS: PP-BOOK-U01.*

---

## 5. Reviews & rating statistics — PP SRS §2.7 · CP SRS §2.6

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E6 | CP → PP | `GET /bookings/{bookingRef}/review-eligibility?customerId=…` · `booking.eligibility.get` | `bookingRef`, `customerId` | `bookingRef`, `customerId`, `providerId`, `eligible`, `eligibleFrom` (first stay day), `timeZone`, `reason` (`STAY_NOT_STARTED \| BOOKING_CANCELLED \| NOT_CONFIRMED \| NOT_OWNER \| null`), `checkedAt` | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| E10 | PP → CP | `GET /providers/{providerId}/rating-stats` · `rating.stats.get` | `providerId` (+ optional `scope`) | `providerId`, `overall` {`average`, `count`}, `subcategories` {`service`, `friendliness`, `room` — each `average`, `count`, `feedback[]` (`optionCode`, `label`, `count`, `percent`)}, `totalReviews`, `comments[]` (`reviewId`, `overallStars`, `comment`, `createdAt`; newest first, 20 per page) + `commentsCursor`. **CP calculates; PP displays and never recalculates.** | CP-RATING-M03, U01–U02 / PP-RATING-S01, M01, U01–U02 |

**Decisions**

- **R6 — Review eligibility (E6):** the first stay day starts at **midnight in the property's time zone**, and a **cancelled booking can't be reviewed** (`BOOKING_CANCELLED`). *SRS: CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01.*
- **R12 — Rating feedback:** the 18 preset codes in the contract (`SERVICE_LOW_1` … `ROOM_HIGH_2`); `percent` = reviews choosing the code ÷ reviews with that subcategory × 100. *SRS: CP-RATING-M02, M03 / PP-RATING-M01.*

---

## 6. Premium discount packages — PP SRS §2.8 · CP SRS §3 "Premium room discounts"

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E5 | CP → PP | Premium discount — **no separate endpoint**; it is the `premiumDiscount` object inside E2 | — | `packageId`, `name`, `type` (`PERCENT \| FIXED`), `value` (percent, or minor units when FIXED), `currency` (FIXED only), `effectiveUntil`; `null` when the room has none. One package per room, no stacking. **Display only** — the charged price always comes from the quote (E7). | CP §3 Premium room discounts / PP-DISCOUNT-S01–S02 |

**Decisions**

- **G5 — PP calculates prices and rounds half-up:** AUD/USD to the cent; VND to the nearest 1,000 ₫ (still sent in whole đồng, e.g. `3240000`). *SRS: PP-DISCOUNT-S02 ("teams document the calculation").*
- **R11 — Discount changes:** a quote that was already paid keeps its price; a changed or cancelled package only affects new quotes. *SRS: PP-DISCOUNT-S02 ("effect of changing/cancelling policies on existing bookings").*

---

## 7. Regional events — PP SRS §2.10 · CP SRS §2.5

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E4 | CP → PP | Event suggestions · `event.favorited` → `event.notification` | `eventId`, `cityId`, `customerId`, `event` {`name`, `location`, `startsAt`, `endsAt`} | Published on **`rs.{squad}.v1.cp.events`**: `eventId`, `cityId`, `event` (echoed back: name, location, start/end), `providers[]` — the **2 highest-rated** providers in that city: `providerId`, `name`, `logoUrl`, `type`, `overallRating`, `pricePerNight` | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02, M01, U01–U02 |

**Decisions**

- **R8 — Event timing:** CP decides **when**: immediately if the event is ongoing or the 2-month mark has passed, otherwise at 00:00 city time on the day before the 2-month mark (start date − 2 calendar months − 1 day: 12 April → 11 February, as in the SRS example). CP sends `event.favorited` at that moment, and PP publishes the 2 providers **straight away**. PP runs no scheduler. The notification links to CP's own search page `/search?cityId={cityId}` (a CP frontend route; nothing for PP to do). *SRS: CP-EVENT-U03 / PP-EVENT-U02.*
- **R9 — Top 2 for events:** the 2 providers in the event's city with the highest `overallRating`; a tie goes to the one with more reviews. *SRS: CP-EVENT-M02 / PP-EVENT-S02 ("two most highly rated").*

---

## 8. PMS subscription & cross-platform access — PP SRS §2.9 · Common Req BE-U09

- **R16 — Cross-ecosystem PMS (your R19):** out of scope for CP. Please use mock data on your side; the lecturer allows this for dropped scope. *SRS: BE-U09 / PP-PMS-S01, PP-PMS-S02.*

---

## 9. Two things we need from you

1. The squad code that replaces `{squad}` in the topic names. *SRS: INT-U01.*
2. Your base URL for the REST calls, before the Milestone 2 deployment; we'll send ours too. No URL versioning — Kafka is already versioned (`v1` topics, `schemaVersion`). *SRS: INT-M01.*

---

**Again: if any item needs changing, reply with its number and what you'd like instead, and we'll update the contract.**
