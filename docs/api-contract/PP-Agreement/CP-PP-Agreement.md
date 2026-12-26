# CP ↔ PP API — agreed ground rules and endpoints

**Between:** Team 12 (Customer Portal) and Group 11 (Provider Portal) · **Agreed:** 2026-11-27 · **Updated:** 2026-11-28 — E7 now also returns the property's `timeZone`; both sides use the Stripe sandbox (G1); event trigger day matches the SRS example (R8) · **Updated:** 2026-12-03 — your channel names (K1); the booking outcome and payout status as two Kafka messages (E11); your booking-sharding update: `providerId` in E7, `quoteId` and `bookingRef` sent back unchanged (G3, R18), the E6 input; the room list takes dates (E2); the cancel request carries `cpOrderId` and `customerId` (E9); `scope` values (E10); error codes (G8) · **Updated:** 2026-12-03, after your reply — channel names confirmed, no `rs.{squad}.v1.` prefix (K1); resend and repeat rules (K3); version numbering (E11, R4); other refusals after payment (R3); one shared Stripe test account (G1); optional `searchPath` (R8); our ids are UUIDs (G3) · **Updated:** 2026-12-11, Squad Meeting 2 — search fields and the room list (E1, E2), the 7 amenity codes and provider-type codes (R10), how filters combine (R15), event ranking and price (R9, E4), resends and Kafka access (K3, G7) · **Updated:** 2026-12-13 — comment paging on the rating statistics: `commentsCursor` and `commentsLimit` (1–20, default 20), with `INVALID_COMMENTS_LIMIT`, `INVALID_CURSOR` and `COMMENTS_CHANGED` (E10) · **Still open (16 Dec):** the reply to `event.favorited` (E4, K2); which team writes to and reads from each Kafka topic, and the consumer groups (G7); the REST credential (G7); the 15-minute comment-cursor expiry (E10); keeping `retryable` and `recoveryCpOrderId` in the error object (G8); both base URLs.
**Full contract:** `Team12_API_Contract_External.md` (typed schemas + example JSON for every endpoint below). The SRS column shows the requirements each endpoint covers. CP-only endpoints (login, profile, CP's own payment call, notifications) are not listed because they don't involve PP.

**SRS codes:** `CP-…` = our SRS (`CustomerPortalSRS_v1.2`), `PP-…` = your SRS (`ProviderPortalSRS_v1.3`), `INT-…` / `BE-…` = Common Requirements. Written as *CP codes / PP codes*.

These are the shared decisions Team 12 and Group 11 agreed on for the CP ↔ PP integration. Team 12's contract and data model already follow them.

> **If anything here doesn't match what you have, or needs changing, tell us the item number (e.g. "E8" or "R3") and what you'd prefer, and we'll update it.** Otherwise both teams build as written.

---

## 1. Cross-cutting conventions — Common Requirements §7 (Integration) + squad conventions

These apply to every endpoint below.

- **G2 — Naming follows your draft:** JSON fields in `camelCase`; enum values and error codes in `UPPER_SNAKE`. *SRS: no SRS rule — squad convention.*
- **G3 — Record IDs are plain strings, no `sea:` prefix** (only the two system names in K2 use `sea:`). PP mints `providerId`, `branchId`, `roomId`, `quoteId`, `bookingRef`, `payoutRef`. CP mints `customerId`, `cpOrderId`, `reviewId`; `paymentRef` is Stripe's payment reference, passed on by CP. An ID never changes once issued. CP's ids (`customerId`, `cpOrderId`, `reviewId`, `eventId`) and your `providerId` are UUIDs, sent as lower-case text with hyphens. `quoteId` and `bookingRef` are text of up to 64 characters in your format; CP stores them and sends them back unchanged. *SRS: CP-BOOK-S01 / PP-BOOK-S01 (PP-owned booking references); format not set by the SRS.*
- **G4 — Money** is `{ "amount": <integer minor units>, "currency": "AUD" | "VND" | "USD" }`. Rooms are priced in the property's currency (AUD or VND); USD is only for CP's Premium membership. No currency conversion is exchanged. *SRS: CP-SUB-S01 (Premium USD 100); currencies not set by the SRS.*
- **G6 — Dates and times:** ISO-8601 in UTC (`2027-04-12T00:00:00Z`); stay dates as `YYYY-MM-DD`; property time zones as IANA names (`Asia/Ho_Chi_Minh`). *SRS: CP-RATING-S01 / PP-BOOK-S01 (first stay day needs the property time zone).*
- **G7 — Trust between systems:** on **Kafka**, PP creates CP's username and password (a SASL login; the SCRAM variant and whether TLS is used are still open) and sends them to CP; each team writes only to its own request topics and reads only its own reply topics (agreed 11 Dec). On **REST**, every partner call carries the shared squad secret in an `X-Service-Auth` header until we agree the REST credential (token or API key) at the next squad meeting. Both sides reject calls without valid credentials. *SRS: INT-M03.* **Open correction.** The 11 Dec shorthand only covers the caller. Responders also need permission to consume requests and publish replies. For example, CP reads `cp.requests` and writes `cp.responses` for rating statistics. Before deployment, both teams must confirm the topics, permitted operations and consumer groups for each Kafka principal.
- **G8 — Error body:** `{ "code": "INSUFFICIENT_AVAILABILITY", "message": "…", "details": [ { "field": "…", "issue": "…" } ] }`. `details` is always an array. Use `[]` when there are no field-level problems. Your draft's error object also has `retryable` (and `recoveryCpOrderId`); if you want those kept, tell us and we'll add them. Codes (agreed 3 Dec): `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH`, `QUOTE_EXPIRED`, `CANCELLATION_CLOSED` (409), `NOT_FOUND` (404), `INVALID_REQUEST` (400), `UNAUTHORIZED` (401); their meanings are in the contract. *SRS: no SRS rule (partner APIs: INT-M01, INT-M02).*

---

## 2. Kafka (Ultimo) — Common Requirements §7.3 (INT-U01–U03)

Your convention. The REST endpoints in the sections below are the Medium version of the same operations; over Kafka, the same body travels in `data`.

- **K1 — Channels:** your names `pp.requests` and `pp.responses` when CP asks PP; `booking.outcome` and `payout.status` for PP's booking-outcome and return-payout messages to CP (replies and acknowledgements go on `cp.responses`). For PP asking CP we use `cp.requests` and `cp.responses`, and event publications go on **`cp.events`**, which CP creates. You confirmed these three on 3 Dec. No `rs.{squad}.v1.` prefix: every message carries `schemaVersion`. *SRS: INT-U01, INT-U02; CP creates the event topic: PP SRS §2.10, PP-EVENT-U01.*
- **K2 — Envelope (your shape):** `schemaVersion`, `messageId`, `correlationId`, `operation`, `source` / `target` (`"sea:cp"` / `"sea:pp"`, as in your draft), `sentAt` (our one addition, for resends and debugging), `data`. Responses add `ok`, plus `error` (the G8 body) when `ok` is false. The envelope for `event.notification` is still open under E4. *SRS: INT-U02.*
- **K3 — Resends (agreed 11 Dec, Kafka and REST alike):** the requester waits 5 seconds for a reply, then resends up to 3 times, waiting 1, 3 and 9 seconds between tries, keeping the same `messageId` and `correlationId`. The receiver never does the work twice and returns the stored reply. After the last resend the requester reports the partner as unavailable and ignores late replies; event requests are kept and retried later so no notification is lost. The response echoes the request's `correlationId`. *SRS: INT-U02, INT-U03 / PP-RATING-U02.*
- **K4 — Operation names** are listed next to each endpoint below. If you already have names for them, send them and we'll use yours. *SRS: INT-U01.*

---

## 3. Rooms & search — PP SRS §2.4, §2.5 · CP SRS §2.4

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E1 | CP → PP | `GET /search` · `catalogue.search` | `cityId` (required), `keyword` (from CP's search bar), `providerTypes[]`, `roomTypes[]`, `amenities[]` (all optional, codes in R10), `checkIn`, `checkOut` (dates only), `cursor`, `pageSize` (20). No room count. | `providers[]`, in PP's order: `providerId`, `name`, `logoUrl`, `type` (`RESORT \| HOTEL \| MOTEL_HOSTEL \| HOMESTAY`), `overallRating` (optional), `amenities[]`, `roomTypes[]`, `roomSummaries[]` (`roomId`, `roomType`, `quantityAvailable`, `pricePerNight`); `nextCursor` for lazy loading. No private provider data. | CP-SEARCH-S01–M03 / PP-SEARCH-S01–S02, M01–M02, U02 |
| E2 | CP → PP | `GET /providers/{providerId}/rooms` · `catalogue.provider.get` | `providerId` + the same fields as E1 (`cityId` required, dates, optional filters). No room count. | `rooms[]`: `roomId`, `branchId`, `name`, `quantityAvailable`, `pricePerNight`, `images[]`, `amenities[]`, `premiumDiscount` (see E5) | CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-S05/S06, PP-ROOM-U02 |
| E3 | CP → PP | `GET /cities` · `catalogue.cities.list` | — | `cities[]`: `cityId`, `name`, `countryCode` (`AU \| VN`), `timeZone` | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |

**Decisions**

- **G9 — Cities:** PP owns the city list, because your providers add branches in new cities. IDs are `{country}-{code}`, e.g. `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`. CP fetches the list (E3) and keeps a copy. *SRS: CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01.*
- **R10 — Codes and dates (updated 11 Dec):** messages carry codes and each portal shows its own labels; new codes may be added later, existing codes are never renamed or removed. Room types `BUNK`, `SINGLE_TWIN`, `DOUBLE`; amenities `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`, `PRIVATE_BATHROOM`, `AIR_CONDITIONING`, `DISABLED_FACILITIES`; provider types `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`. Stay dates are `YYYY-MM-DD` with no time: check-in not before today in the city's time zone, check-out after check-in, at most 30 nights. A room matches if at least one is free for every night from `checkIn` to `checkOut`, and PP returns how many are left. Search and room lists carry no room count: the customer picks a room and then enters the number of rooms, adults and children, which CP sends in the quote (E6). PP checks availability again at the quote and the booking. *SRS: CP-SEARCH-S02 / PP-ROOM-S06, PP-SEARCH-S01.*
- **R15 — Search matching (updated 11 Dec):** city and provider type always narrow the results; a provider type counts whether it is picked as a filter or typed in the keyword. Keyword words, room types and amenities combine with **OR**: a room matching any of them is kept, and PP maps typed words to codes ("wifi" → `FREE_WIFI`). Each room scores one point per item it matches; providers are ordered by their best room's score, then by name. CP shows results in PP's order without re-sorting, so pages never repeat or skip a provider. Example: "Single Bed Free WiFi Homestay" in Ho Chi Minh City returns only its homestays, those with single beds and Wi-Fi first. Ratings in search results come from CP's statistics. *SRS: CP-SEARCH-M01 / PP-SEARCH-M01; ratings: PP-RATING-S01.*

---

## 4. Reservations, payment & outcomes — PP SRS §2.6 · CP SRS §2.7

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E7 | CP → PP | `POST /quotes` · `booking.quote.create` | `customerId`, `membershipTier` (`STANDARD \| PREMIUM`), `providerId`, `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut` | **201:** `quoteId`, `roomId`, `providerId`, `timeZone` (the property's IANA zone), `nights`, `availableQuantity`, `price` {`subtotal`, `discount`, `total`}, `discountPolicy` {`packageId`, `version`} or null, `expiresAt`. **409** `INSUFFICIENT_AVAILABILITY`. | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S02, PP-BOOK-S01 |
| E8 | CP → PP | `POST /bookings` · `booking.create` | `cpOrderId`, `quoteId`, `customerId`, `membershipTier`, `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut`, `payment` {`paymentRef`, `amount`, `paidAt`} — the payment has **already succeeded** | **201:** `bookingRef`, `cpOrderId`, `bookingStatus: PENDING_APPROVAL`, `paymentRef`, `version: 1`, `inventory` {`reserved`}. **409** `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH` or `QUOTE_EXPIRED` (see R3). | CP-BOOK-S01–S02, CP-MONEY-M01, U01 / PP-BOOK-S01–S02, PP-MONEY-M01 |
| E9 | CP → PP | `POST /bookings/{bookingRef}/cancel` · `booking.cancel` | `bookingRef` (path), `cpOrderId`, `customerId`, `reason` (optional) | **200:** `bookingRef`, `bookingStatus: CANCELLED`, `cancelledBy` (`CUSTOMER \| RECEPTIONIST`), `cancelledAt`, `originalPaymentRef`, `version`, `returnPayout` {`payoutRef` (null until issued), `status`, `amount`, `failureReason`}. **409** `CANCELLATION_CLOSED` once the first stay day has started. | CP-MONEY-M03, U03 / PP-MONEY-M02–M03 |
| E11 | PP → CP | `POST /booking-outcomes` · over Kafka two messages: `booking.outcome.record` on `booking.outcome` and `payout.status.record` on `payout.status` | Every booking change (REST sends both parts in one call; Kafka splits them, each with its own `outcomeId`; one `version` counter per order, and each message takes the next number): `outcomeId`, `bookingRef` (null when rejected), `cpOrderId`, `version`, `bookingStatus`, `cancelledBy`, `rejectionReason`, `originalPaymentRef`, `returnPayout` (or null), `occurredAt` | `recorded`, `duplicate` | CP-MONEY-S01, M02, U02 / PP-MONEY-S01, M03 |

**Decisions**

- **G1 — No escrow on either side.** Medium payment: the customer pays the provider directly through the **Stripe** sandbox **before** CP sends the booking. When money goes back, the provider sends a **separate return payout**, not a refund of the original charge. Both legs use **one shared Stripe test-mode account held for the provider**: CP charges the customer into it, and PP sends the return payout from it. The test keys are shared privately and never committed to a repo. *SRS: CP-MONEY-M01, M03 (escrow CP-MONEY-U04 skipped) / PP-MONEY-M01, M02 (escrow PP-MONEY-U01 skipped).*
- **G10 — Status values:** booking `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`; return payout `PENDING | SUCCEEDED | FAILED`, with the gateway's failure cause when FAILED. *SRS: CP-MONEY-U02 / PP-MONEY-M03.*
- **R1 — Flow order:** quote (E7) → CP charges the customer through Stripe → CP sends the booking with the payment proof (E8) → the receptionist approves **without charging again**. *SRS: CP-MONEY-M01, CP-MONEY-M02 (Simplex: no second capture) / PP-MONEY-M01.*
- **R2 — Quotes:** PP calculates the price including the Premium discount; CP never does. A quote is valid **15 minutes**, and PP honours a quote that was paid before it expired. *SRS: CP-MONEY-M03 ("the selected discount is honored") / PP-DISCOUNT-S02.*
- **R3 — Rooms gone after payment:** PP answers `409 INSUFFICIENT_AVAILABILITY`, creates no booking, returns the money by return payout, and reports it through E11 as `bookingStatus: "REJECTED"` with `bookingRef: null`. A wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the quote expired (`QUOTE_EXPIRED`) is handled the same way. CP checks the provider, room and quote before payment; if `NOT_FOUND` or `INVALID_REQUEST` still happens after payment, PP sends a `REJECTED` outcome with that code and the two teams return the money by hand. *SRS: CP-MONEY-M01 / PP-MONEY-M01, M02, M03 (the SRS does not cover this case directly).*
- **R4 — PP calls E11 on every change:** receptionist confirmation, receptionist cancellation, rejection, and each return-payout status change. Each call has a unique `outcomeId` (CP ignores repeats) and a `version` from one counter per `cpOrderId`: the accepted booking reply is 1 and every later message takes the next number, so no two messages share one (CP keeps the last number for the booking and for the payout separately and ignores older updates that arrive late). *SRS: CP-MONEY-S01, M02, U02 / PP-MONEY-S01, M03.*
- **R5 —** A repeated `cpOrderId` in E8 (a retry after a timeout) is the **same booking**, never a second reservation. *SRS: CP-BOOK-S01, INT-U03 / PP-BOOK-S01.*
- **R18 — Your booking shards (3 Dec):** CP sends `providerId` in the quote (E7) and always sends `quoteId` (E8) and `bookingRef` (E9) back exactly as you issued them, so you can find the shard from them. *SRS: no CP rule; your booking sharding.*
- **R7 — Customer cancellation:** we follow your rule — only before the first stay day, in the property's time zone (CP gets it from the quote, E7). *SRS: CP-MONEY-M03 / PP-MONEY-S01, PP-BOOK-S02.*
- **R13 — Booking rules on your side:** requested room quantity ≤ adults + children; a pending booking stays reserved with **no automatic expiry**; only the receptionist approves. *SRS: CP-BOOK-S02 / PP-BOOK-S02, PP-MONEY-S01.*
- **R14 — References are kept:** after a cancellation PP still reports the original `paymentRef` and the `payoutRef`. *SRS: CP-MONEY-U02 / PP-MONEY-M03.*
- **R17 — Stable entry points:** CP always calls PP's booking operations through your normal base URL and Kafka topics, never a specific server, so your backup booking service can take over without any change on our side. *SRS: PP-BOOK-U01.*

---

## 5. Reviews & rating statistics — PP SRS §2.7 · CP SRS §2.6

| # | Who calls | Endpoint · Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E6 | CP → PP | `GET /bookings/{bookingRef}/review-eligibility?customerId=…` · `booking.eligibility.get` | `bookingRef`, `customerId` | `bookingRef`, `customerId`, `providerId`, `eligible`, `eligibleFrom` (first stay day), `timeZone`, `reason` (`STAY_NOT_STARTED \| BOOKING_CANCELLED \| NOT_CONFIRMED \| NOT_OWNER \| null`), `checkedAt` | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| E10 | PP → CP | `GET /providers/{providerId}/rating-stats` · `rating.stats.get` | `providerId` (+ optional `scope`: any of `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM`; none = all), optional `commentsCursor`, `commentsLimit` (1–20, default 20) | `providerId`, `overall` {`average`, `count`}, `subcategories` {`service`, `friendliness`, `room` — each `average`, `count`, `feedback[]` (`optionCode`, `label`, `count`, `percent`)}, `totalReviews`, `comments[]` (`reviewId`, `overallStars`, `comment`, `createdAt`; newest first, up to `commentsLimit` per page) + `commentsCursor`. **CP calculates; PP displays and never recalculates.** | CP-RATING-M03, U01–U02 / PP-RATING-S01, M01, U01–U02 |

**Decisions**

- **R6 — Review eligibility (E6):** the first stay day starts at **midnight in the property's time zone**, and a **cancelled booking can't be reviewed** (`BOOKING_CANCELLED`). Only a `CONFIRMED` booking can be reviewed. CP sends `bookingRef` and `customerId`, as you proposed on 3 Dec. *SRS: CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01.*
- **R12 — Rating feedback:** the 18 preset codes in the contract (`SERVICE_LOW_1` … `ROOM_HIGH_2`); `percent` = reviews choosing the code ÷ reviews with that subcategory × 100. Reviews that choose no option still count, so a subcategory's percentages can add up to more than 100 % (two picks allowed). *SRS: CP-RATING-M02, M03 / PP-RATING-M01.*

---

> **E10 comment paging (agreed on 13 Dec).** REST and Kafka accept the same `commentsCursor` and `commentsLimit`. Invalid limit → `INVALID_COMMENTS_LIMIT` (400 REST). Invalid cursor → `INVALID_CURSOR` (400). A valid cursor after a review change → `COMMENTS_CHANGED` (409). **Proposed clarification for Team 11** — at or after 15 minutes, expiry takes precedence and returns `INVALID_CURSOR`. Restart from page one without a cursor after either cursor error, preserving provider, scope and limit. Kafka uses the error code without an HTTP status.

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
| E4 | CP → PP | Event suggestions · `event.favorited` → `event.notification` | `eventId`, `cityId`, `customerId`, `event` {`name`, `location`, `startsAt`, `endsAt`} | Published on **`cp.events`**: `eventId`, `cityId`, `event` (echoed back: name, location, start/end), `providers[]` — the **2 highest-rated** providers in that city: `providerId`, `name`, `logoUrl`, `type`, `overallRating` (null = no ratings yet), `pricePerNight` (lowest base, undiscounted), and the `roomName` and `roomType` that price is for; optional `searchPath`. 0–2 providers; empty when the city has none. | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02, M01, U01–U02 |

> **Open correction.** CP and PP still need to confirm the reply to `event.favorited`. CP proposes a single `event.notification` on `cp.events` with no separate acknowledgement on `pp.responses`. Success carries `ok: true` and `error: null`, including when `providers: []`. Failure carries `ok: false`, `data: null` and the error object. Both repeat the request’s `correlationId`.

**Decisions**

- **R8 — Event timing:** CP decides **when**: immediately if the event is ongoing or the 2-month mark has passed, otherwise at 00:00 city time on the day before the 2-month mark (start date − 2 calendar months − 1 day: 12 April → 11 February, as in the SRS example). CP sends `event.favorited` at that moment, and PP publishes the 2 providers **straight away**. PP runs no scheduler. The notification links to CP's own search page `/search?cityId={cityId}`; you may send it as the optional `searchPath` in `event.notification`, and CP builds the same link itself. *SRS: CP-EVENT-U03 / PP-EVENT-U02.*
- **R9 — Top 2 for events (updated 11 Dec):** PP ranks the providers in the event's city by highest `overallRating`, then most reviews, then provider name. If fewer than two have ratings, unrated providers fill the remaining places, marked "no ratings yet". With no providers in the city, PP publishes an empty list and CP still notifies. The price is the lowest base (undiscounted) nightly price; Premium discounts are checked at booking. CP keeps the events and favourites; PP stores no copies. *SRS: CP-EVENT-M02 / PP-EVENT-S02 ("two most highly rated").*

---

## 8. PMS subscription & cross-platform access — PP SRS §2.9 · Common Req BE-U09

- **R16 — Cross-ecosystem PMS (your R19):** out of scope for CP. Please use mock data on your side; the lecturer allows this for dropped scope. *SRS: BE-U09 / PP-PMS-S01, PP-PMS-S02.*

---

## 9. Two things we need from you

1. ~~Confirm the three channel names `cp.requests`, `cp.responses` and `cp.events`.~~ Confirmed 3 Dec. *SRS: INT-U01.*
2. Your base URL for the REST calls, before the Milestone 2 deployment; we'll send ours too. No URL versioning — every Kafka message carries `schemaVersion`. *SRS: INT-M01.*

---

**Again: if any item needs changing, reply with its number and what you'd like instead, and we'll update the contract.**
