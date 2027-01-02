# CP ↔ PP API — agreed ground rules and endpoints

**Between:** Team 12 (Customer Portal) and Team 11 (Provider Portal) · **Agreed:** 2026-11-27 · **Last updated:** 2027-01-02 · what changed when is in the [table at the end](#changes).
**Full contract:** `Team12_API_Contract_External.md` (typed schemas + example JSON for every operation below). The SRS column shows the requirements each endpoint covers. CP-only endpoints (login, profile, CP's own payment call, notifications) are not listed because they don't involve PP.

**SRS codes:** `CP-…` = our SRS (`CustomerPortalSRS_v1.2`), `PP-…` = your SRS (`ProviderPortalSRS_v1.3`), `INT-…` / `BE-…` = Common Requirements. Written as *CP codes / PP codes*.

These are the shared decisions Team 12 and Team 11 agreed on for the CP ↔ PP integration. Team 12's contract and data model already follow them.

> **If anything here doesn't match what you have, or needs changing, tell us the item number (e.g. "E8" or "R3") and what you'd prefer, and we'll update it.** Otherwise both teams build as written.

---

## 1. Cross-cutting conventions — Common Requirements §7 (Integration) + squad conventions

These apply to every endpoint below.

- **G2 — Naming follows your draft:** JSON fields in `camelCase`; enum values and error codes in `UPPER_SNAKE`. *SRS: no SRS rule — squad convention.*
- **G3 — Record IDs are plain strings, no `sea:` prefix** (only the two system names in K2 use `sea:`). PP mints `providerId`, `branchId`, `roomId`, `packageId`, `quoteId`, `bookingRef`, `payoutRef`. CP mints `customerId`, `cpOrderId`, `reviewId`; `paymentRef` is Stripe's payment reference, passed on by CP. An ID never changes once issued. CP's ids (`customerId`, `cpOrderId`, `reviewId`, `eventId`) and your `providerId`, `roomId` and `packageId` are UUIDs, sent as lower-case text with hyphens (room and package ids since your answers of 21 Dec). `quoteId` and `bookingRef` are text of up to 64 characters in your format: a `bookingRef` starts with the number of the database that holds the booking (e.g. `17-…`), and a `quoteId` is a UUID that carries the same number. CP stores them and sends them back unchanged. *SRS: CP-BOOK-S01 / PP-BOOK-S01 (PP-owned booking references); format not set by the SRS.*
- **G4 — Money** is `{ "amount": <integer minor units>, "currency": "USD" }`. **Every price is in USD**, in cents (70.00 USD is `7000`), in both countries: search, quotes, payments and return payouts (your proposal of 21 Dec, agreed 22 Dec). CP's Premium membership stays USD 100. No currency conversion is exchanged. *SRS: CP-SUB-S01 (Premium USD 100); currencies not set by the SRS.*
- **G6 — Dates and times:** ISO-8601 in UTC (`2027-04-12T00:00:00Z`); stay dates as `YYYY-MM-DD`; property time zones as IANA names (`Asia/Ho_Chi_Minh`). *SRS: CP-RATING-S01 / PP-BOOK-S01 (first stay day needs the property time zone).*
- **G7 — Trust between systems:** our portals talk **only over Kafka** (agreed 22 Dec; confirmed for your Catalogue service on 28 Dec and for your Booking service on 30 Dec), so there is no shared header and no REST credential. For the joint test and the demo, CP reaches your broker **over Tailscale** (28 Dec). PP creates CP's username and password and sends them privately; the login is **SASL/SCRAM-SHA-512**, today over `SASL_PLAINTEXT` and later over `SASL_SSL` with your CA certificate (CP keeps both in configuration, so the switch needs no code change). **Topic permissions** (your answers of 21 Dec): CP writes `pp.requests` and `cp.responses` and reads `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests` and `cp.events`; PP writes `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests` and `cp.events` and reads `pp.requests` and `cp.responses`. **Consumer groups:** CP uses `sea-cp` (or any group starting with `sea-cp.`); PP uses `sea-pp.catalogue` and `sea-pp.booking`, because two of your services read `pp.requests` and `cp.responses`. The broker refuses unknown logins. *SRS: INT-M03.*
- **G8 — Error body:** `{ "code": "INSUFFICIENT_AVAILABILITY", "message": "…", "details": [ { "field": "…", "issue": "…" } ] }`, carried as `error` in a reply with `ok: false`. `details` is always an array. Use `[]` when there are no field-level problems. No `retryable` or `recoveryCpOrderId`: your contract v2.1 uses the same object without them (21 Dec). Codes (agreed 3 Dec): `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH`, `QUOTE_EXPIRED`, `CANCELLATION_CLOSED`, `NOT_FOUND`, `INVALID_REQUEST`; the rating codes are under E10. Your code also has `INTERNAL`, for a fault on your side: nothing was decided, so CP counts it as no answer (K3). Their meanings are in the contract. *SRS: no SRS rule (partner integration: INT-U01–U03).*

---

## 2. Kafka — the only way our portals talk — Common Requirements §7.3 (INT-U01–U03)

Your convention. Every operation in the sections below travels over Kafka, with its body in `data`; there are no REST versions (agreed 22 Dec, as in your contract v2.1; for booking outcomes and payouts, E11, confirmed 30 Dec).

- **K1 — Channels:** your names `pp.requests` and `pp.responses` when CP asks PP; `booking.outcome` and `payout.status` for PP's booking-outcome and return-payout messages to CP (replies and acknowledgements go on `cp.responses`). For PP asking CP we use `cp.requests` and `cp.responses`, and event publications go on **`cp.events`**. You confirmed these three on 3 Dec. No `rs.{squad}.v1.` prefix: every message carries `schemaVersion`. **Who creates them** (21 Dec): PP creates six (`pp.requests`, `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.responses`); **CP creates `cp.events`** itself, explicitly (automatic topic creation is off on your broker). Every topic has one partition until the interview. For the joint test, a temporary topic `test.cp-pp` that both logins can write and read, removed afterwards. *SRS: INT-U01, INT-U02; CP creates the event topic: PP SRS §2.10, PP-EVENT-U01.*
- **K2 — Envelope (your shape):** `schemaVersion`, `messageId`, `correlationId`, `operation`, `source` / `target` (`"sea:cp"` / `"sea:pp"`, as in your draft), `sentAt` (our one addition, for resends and debugging), `data`. Responses add `ok`, plus `error` (the G8 body) when `ok` is false. `event.notification` uses the response envelope, because it is the answer to `event.favorited` (E4). *SRS: INT-U02.*
- **K3 — Resends and repeats (agreed 11 Dec; details in your answers of 21 Dec):** the requester waits 5 seconds for a reply, then resends up to 3 times, waiting 1, 3 and 9 seconds between tries, keeping the same `messageId` and `correlationId`. After the last resend a **read** (city list, search, room list, review check, rating statistics) or a **quote** is dropped and late replies are ignored; a **booking, cancel, booking outcome, payout status or event request** is kept and retried every 60 seconds for up to an hour, then a person from each team settles it. `event.favorited` is the exception (E4). **Repeats:** for changes, the receiver saves the `messageId`, a hash of the body and its reply for at least 7 days; the same `messageId` again gets the saved reply, and the same `messageId` with a different body gets `INVALID_REQUEST` (the first one is kept). Reads are not saved on your side: a resend is run again and answered with the same `correlationId`. On CP's side a resent rating request gets the saved first reply, and a booking outcome or payout status is acknowledged `recorded: true, duplicate: false` the first time and `recorded: true, duplicate: true` for a repeat with the same outcome id and data (both mean stop resending); the same outcome id with different data is set aside for a person and answered `INVALID_REQUEST`. The response echoes the request's `correlationId`. *SRS: INT-U02, INT-U03 / PP-RATING-U02.*
- **K4 — Operation names** are listed next to each operation below. *SRS: INT-U01.*

---

## 3. Rooms & search — PP SRS §2.4, §2.5 · CP SRS §2.4

| # | Who calls | Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E1 | CP → PP | `catalogue.search` | `cityId` (required), `keyword` (from CP's search bar, 1–100 characters), `providerTypes[]`, `roomTypes[]`, `amenities[]` (all optional, codes in R10), `checkIn`, `checkOut` (required, dates only), `cursor`, `pageSize` (1–50, default 20; CP sends 20). No room count. | `providers[]`, in PP's order: `providerId`, `name`, `logoUrl`, `type` (`RESORT \| HOTEL \| MOTEL_HOSTEL \| HOMESTAY`), `overallRating` (optional), `amenities[]`, `roomTypes[]`, `roomSummaries[]` (`roomId`, `roomType`, `quantityAvailable`, `pricePerNight`; the last two are `null` while you don't know the price, and CP doesn't show such a room); `nextCursor` for lazy loading. No private provider data. A broken rule → `INVALID_REQUEST`. | CP-SEARCH-S01–M03 / PP-SEARCH-S01–S02, M01–M02, U02 |
| E2 | CP → PP | `catalogue.provider.get` | `providerId` (inside `data`) + the same fields as E1 (`cityId` required, dates, optional filters). No room count. `cursor` and `pageSize` are accepted but ignored for now. | `rooms[]`: `roomId`, `branchId`, `name`, `quantityAvailable`, `pricePerNight` (both `null` without a price, as in E1), `images[]`, `amenities[]`, `premiumDiscount` (see E5); `nextCursor`, always null for now (every matching room comes in one reply). Unknown provider, or one with no room on sale → `NOT_FOUND`. A `cityId` or provider type that doesn't match the provider → an empty `rooms` list, not an error (your answer of 28 Dec). | CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-S05/S06, PP-ROOM-U02 |
| E3 | CP → PP | `catalogue.cities.list` | — | `cities[]`: `cityId`, `name`, `countryCode` (`AU \| VN`), `timeZone` | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |

**Decisions**

- **G9 — Cities:** PP owns the city list, because your providers add branches in new cities. IDs are `{country}-{code}`, e.g. `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`. CP fetches the list (E3) and keeps a copy. Your list has 20 cities (30 Dec); they are in the External contract, §4. *SRS: CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01.*
- **R10 — Codes and dates (updated 11 Dec and 22 Dec):** messages carry codes and each portal shows its own labels; new codes may be added later, existing codes are never renamed or removed. Room types `BUNK`, `SINGLE_TWIN`, `DOUBLE`; amenities `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` (four since your message of 22 Dec: `PRIVATE_BATHROOM`, `AIR_CONDITIONING` and `DISABLED_FACILITIES` were dropped before either portal used them); provider types `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`. Stay dates are `YYYY-MM-DD` with no time: check-in not before today in the city's time zone, check-out after check-in, at most 30 nights. A room matches if at least one is free for every night from `checkIn` to `checkOut`, and PP returns how many are left. Search and room lists carry no room count: the customer picks a room and then enters the number of rooms, adults and children, which CP sends in the quote (E6). PP checks availability again at the quote and the booking. *SRS: CP-SEARCH-S02 / PP-ROOM-S06, PP-SEARCH-S01.*
- **R15 — Search matching (updated 11 Dec):** city and provider type always narrow the results; a provider type counts whether it is picked as a filter or typed in the keyword. Keyword words, room types and amenities combine with **OR**: a room matching any of them is kept, and PP maps typed words to codes ("wifi" → `FREE_WIFI`). Each room scores one point per item it matches; providers are ordered by their best room's score, then by name. CP shows results in PP's order without re-sorting, so pages never repeat or skip a provider. Example: "Single Bed Free WiFi Homestay" in Ho Chi Minh City returns only its homestays, those with single beds and Wi-Fi first. Ratings in search results come from CP's statistics. *SRS: CP-SEARCH-M01 / PP-SEARCH-M01; ratings: PP-RATING-S01.*

---

## 4. Reservations, payment & outcomes — PP SRS §2.6 · CP SRS §2.7

| # | Who calls | Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E7 | CP → PP | `booking.quote.create` | `customerId`, `membershipTier` (`STANDARD \| PREMIUM`), `providerId`, `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut` | `quoteId`, `roomId`, `providerId`, `timeZone` (the property's IANA zone), `nights`, `quantityAvailable` (the same name as in search, 21 Dec), `price` {`subtotal`, `discount`, `total`}, `discountPolicy` {`packageId`, `version`} or null, `expiresAt`. Optional: `providerName`, `roomName`, `roomType` and `images[]`. Your quote doesn't have them, so CP reads them from E1 and E2, and the quoted room must be in both for the same dates. Errors: `INSUFFICIENT_AVAILABILITY`, `NOT_FOUND`, `INVALID_REQUEST`. | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S02, PP-BOOK-S01 |
| E8 | CP → PP | `booking.create` | `cpOrderId`, `quoteId`, `customerId`, `membershipTier`, `guestName` (who checks in, 1–100 characters), `providerId`, `roomId`, `quantity`, `adults`, `children`, `checkIn`, `checkOut`, `payment` {`paymentRef`, `amount`, `paidAt`} — the payment has **already succeeded** | `bookingRef`, `cpOrderId`, `bookingStatus: PENDING_APPROVAL`, `paymentRef`, `version: 1`, `inventory` {`reserved`}. Errors: `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH` or `QUOTE_EXPIRED` (see R3). | CP-BOOK-S01–S02, CP-MONEY-M01, U01 / PP-BOOK-S01–S02, PP-MONEY-M01 |
| E9 | CP → PP | `booking.cancel` | `bookingRef`, `cpOrderId`, `customerId`, `reason` (optional), all inside `data` | `bookingRef`, `bookingStatus: CANCELLED`, `cancelledBy` (`CUSTOMER \| RECEPTIONIST`), `cancelledAt`, `originalPaymentRef`, `version`, `returnPayout` {`payoutRef` (null until issued), `status`, `amount`, `failureReason`}. Error `CANCELLATION_CLOSED` once the first stay day has started (the booking is unchanged and no new version is sent). | CP-MONEY-M03, U03 / PP-MONEY-M02–M03 |
| E11 | PP → CP | two messages: `booking.outcome.record` on `booking.outcome` and `payout.status.record` on `payout.status` | Every booking change, split into its booking part and its payout part, each message with its own `outcomeId`; one `version` counter per order, and each message takes the next number: `outcomeId`, `bookingRef` (null when rejected), `cpOrderId`, `version`, `bookingStatus`, `cancelledBy`, `rejectionReason`, `originalPaymentRef` (booking part); `outcomeId`, `bookingRef`, `cpOrderId`, `version`, `originalPaymentRef`, `returnPayout` (payout part); `occurredAt` in both | acknowledgement on `cp.responses`: `recorded`, `duplicate` (see K3) | CP-MONEY-S01, M02, U02 / PP-MONEY-S01, M03 |

**Decisions**

- **G1 — No escrow on either side.** Medium payment: the customer pays the provider directly through the **Stripe** sandbox **before** CP sends the booking. When money goes back, the provider sends a **separate return payout**, not a refund of the original charge. Both legs use **one shared Stripe test-mode account held for the provider**: CP charges the customer into it, and PP sends the return payout from it. The test keys are shared privately and never committed to a repo. From your payment document of 26 Dec: a second test account, held by us, receives every return payout and stands in for all customers; each team labels its own Stripe objects with `metadata.system` (`cp` or `pp`) and ignores events with the other label. *SRS: CP-MONEY-M01, M03 (escrow CP-MONEY-U04 skipped) / PP-MONEY-M01, M02 (escrow PP-MONEY-U01 skipped).*
- **G10 — Status values:** booking `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`; return payout `PENDING | SUCCEEDED | FAILED`, with the gateway's failure cause when FAILED. *SRS: CP-MONEY-U02 / PP-MONEY-M03.*
- **R1 — Flow order:** quote (E7) → CP charges the customer through Stripe → CP sends the booking with the payment proof (E8) → the receptionist approves **without charging again**. *SRS: CP-MONEY-M01, CP-MONEY-M02 (Simplex: no second capture) / PP-MONEY-M01.*
- **R2 — Quotes:** PP calculates the price including the Premium discount; CP never does. A quote is valid **15 minutes**, and PP honours a quote that was paid before it expired. *SRS: CP-MONEY-M03 ("the selected discount is honored") / PP-DISCOUNT-S02.*
- **R3 — Rooms gone after payment:** PP answers `INSUFFICIENT_AVAILABILITY`, creates no booking, returns the money by return payout, and reports it through E11 as `bookingStatus: "REJECTED"` with `bookingRef: null`. A wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the quote expired (`QUOTE_EXPIRED`) is handled the same way. CP checks the provider, room and quote before payment; if `NOT_FOUND` or `INVALID_REQUEST` still happens after payment, PP sends a `REJECTED` outcome with that code and the two teams return the money by hand. *SRS: CP-MONEY-M01 / PP-MONEY-M01, M02, M03 (the SRS does not cover this case directly).*
- **R4 — PP sends E11 on every change:** receptionist confirmation, receptionist cancellation, rejection, and each return-payout status change. Each message has a unique `outcomeId` (CP ignores repeats) and a `version` from one counter per `cpOrderId`: the accepted booking reply is 1 and every later message takes the next number, so no two messages share one (CP keeps the last number for the booking and for the payout separately and ignores older updates that arrive late). A failed payout that you try again goes from `FAILED` back to `PENDING` with the next number (26 Dec). *SRS: CP-MONEY-S01, M02, U02 / PP-MONEY-S01, M03.*
- **R5 —** A repeated `cpOrderId` in E8 (a retry after a timeout) is the **same booking**, never a second reservation. *SRS: CP-BOOK-S01, INT-U03 / PP-BOOK-S01.*
- **R18 — Your booking shards (3 Dec):** CP sends `providerId` in the quote (E7) and, since 1 Jan, in the paid booking (E8), and always sends `quoteId` (E8) and `bookingRef` (E9) back exactly as you issued them, so you can find the shard from them. *SRS: no CP rule; your booking sharding.*
- **R7 — Customer cancellation:** we follow your rule — only before the first stay day, in the property's time zone (CP gets it from the quote, E7). *SRS: CP-MONEY-M03 / PP-MONEY-S01, PP-BOOK-S02.*
- **R13 — Booking rules on your side:** requested room quantity ≤ adults + children; a pending booking stays reserved with **no automatic expiry**; only the receptionist approves. *SRS: CP-BOOK-S02 / PP-BOOK-S02, PP-MONEY-S01.*
- **R14 — References are kept:** after a cancellation PP still reports the original `paymentRef` and the `payoutRef`. `paymentRef` is Stripe's PaymentIntent id (`pi_…`); `payoutRef` is Stripe's transfer id (`tr_…`) and null until the transfer exists (26 Dec). *SRS: CP-MONEY-U02 / PP-MONEY-M03.*
- **R17 — Stable entry points:** CP always reaches PP's booking operations through the Kafka topics, never a specific server, so your backup booking service can take over without any change on our side. *SRS: PP-BOOK-U01.*

---

## 5. Reviews & rating statistics — PP SRS §2.7 · CP SRS §2.6

| # | Who calls | Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E6 | CP → PP | `booking.eligibility.get` | `bookingRef`, `customerId` | `bookingRef`, `customerId`, `providerId`, `eligible`, `eligibleFrom` (first stay day), `timeZone`, `reason` (`STAY_NOT_STARTED \| BOOKING_CANCELLED \| NOT_CONFIRMED \| NOT_OWNER \| null`), `checkedAt`; every field is there also when `eligible` is false. Unknown booking → `NOT_FOUND`. | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| E10 | PP → CP | `rating.stats.get` (on `cp.requests`, answered on `cp.responses`) | `providerId` (+ optional `scope`: any of `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM`; none = all), optional `commentsCursor`, `commentsLimit` (1–20, default 20); **or** `providerIds` (up to 50) with `scope: ["OVERALL"]` | `providerId`, `overall` {`average`, `count`}, `subcategories` {`service`, `friendliness`, `room` — each `average`, `count`, `feedback[]` (`optionCode`, `starGroup`, `label`, `count`, `percent`; `starGroup` is `STARS_1_2`, `STAR_3` or `STARS_4_5`, as your ratings page reads it)}, `totalReviews`, `comments[]` (`reviewId`, `overallStars`, `comment`, `createdAt`; newest first, up to `commentsLimit` per page) + `commentsCursor`; for `providerIds`: `providers[]` with each `providerId` and its `overall`. **CP calculates; PP displays and never recalculates.** | CP-RATING-M03, U01–U02 / PP-RATING-S01, M01, U01–U02 |

**Decisions**

- **R6 — Review eligibility (E6):** the first stay day starts at **midnight in the property's time zone**, and a **cancelled booking can't be reviewed** (`BOOKING_CANCELLED`). Only a `CONFIRMED` booking can be reviewed. CP sends `bookingRef` and `customerId`, as you proposed on 3 Dec. *SRS: CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01.*
- **R12 — Rating feedback:** the 18 preset codes in the contract (`SERVICE_LOW_1` … `ROOM_HIGH_2`); `percent` = reviews choosing the code ÷ reviews with that subcategory × 100. Reviews that choose no option still count, so a subcategory's percentages can add up to more than 100 % (two picks allowed). *SRS: CP-RATING-M02, M03 / PP-RATING-M01.*

---

> **E10 rules (comment paging agreed 13 Dec; the rest in your answers of 21 Dec).** Invalid limit → `INVALID_COMMENTS_LIMIT`. A cursor that is malformed, from a different query or older than 15 minutes → `INVALID_CURSOR` (expiry is checked first). A valid cursor after a review change → `COMMENTS_CHANGED`. After either cursor error, restart from page one without a cursor, with the same provider, scope and limit. Leaving `scope` out means every category; an empty list or an unknown value → `INVALID_SCOPE`; an id that isn't a UUID → `INVALID_PROVIDER_ID`. A provider with no reviews gets empty statistics (`count: 0`, `average: null`, never 0), not `NOT_FOUND`. If CP can't read its review data → `REVIEW_READ_UNAVAILABLE` (never zero ratings; you show "Ratings are unavailable right now"). CP rounds averages and percentages half-up to one decimal (4.25 → 4.3), and you show them exactly as sent. **Several providers at once:** `providerIds` (1–50) with `scope: ["OVERALL"]` returns one short entry per provider (overall rating and review count), in the order asked, with no comments; another `scope` with `providerIds`, or none → `INVALID_SCOPE`; both `providerId` and `providerIds`, neither, more than 50, the same id twice, or comment fields with `providerIds` → `INVALID_REQUEST`. The message key is the `correlationId`, and if CP can't read one of the providers, the whole request gets `REVIEW_READ_UNAVAILABLE` (your answer of 28 Dec).

## 6. Premium discount packages — PP SRS §2.8 · CP SRS §3 "Premium room discounts"

| # | Who calls | Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E5 | CP → PP | Premium discount — **no separate endpoint**; it is the `premiumDiscount` object inside E2 | — | `packageId`, `name`, `type` (`PERCENT \| FIXED`), `value` (percent, or minor units when FIXED), `currency` (FIXED only), `effectiveUntil`; `null` when the room has none. One package per room, no stacking. **Display only** — the charged price always comes from the quote (E7). | CP §3 Premium room discounts / PP-DISCOUNT-S01–S02 |

**Decisions**

- **G5 — PP calculates prices and rounds half-up** to the cent. *SRS: PP-DISCOUNT-S02 ("teams document the calculation").*
- **R11 — Discount changes:** a quote that was already paid keeps its price; a changed or cancelled package only affects new quotes. *SRS: PP-DISCOUNT-S02 ("effect of changing/cancelling policies on existing bookings").*

---

## 7. Regional events — PP SRS §2.10 · CP SRS §2.5

| # | Who calls | Kafka operation | Request | Response | SRS (CP / PP) |
|---|---|---|---|---|---|
| E4 | CP → PP | Event suggestions · `event.favorited` → `event.notification` | `eventId`, `cityId`, `customerId`, `event` {`name`, `location`, `startsAt`, `endsAt`} | Published on **`cp.events`**: `eventId`, `cityId`, `event` (echoed back: name, location, start/end), `providers[]` — the **2 highest-rated** providers in that city: `providerId`, `name`, `logoUrl`, `type`, `overallRating` (null = no ratings yet), `pricePerNight` (lowest base, undiscounted), and the `roomName` and `roomType` that price is for (all three `null` when no room has a price; CP then leaves the provider out); optional `searchPath`. 0–2 providers; empty when the city has none. | CP-EVENT-M02/M03, U01–U03 / PP-EVENT-S02, M01, U01–U02 |

> **The answer to `event.favorited` (agreed in your answers of 21 Dec).** A single `event.notification` on `cp.events` is the only answer, with no separate acknowledgement on `pp.responses`. It repeats the request's `correlationId`. Success carries `ok: true` and `error: null`, also when `providers: []` (a city with no providers). Failure carries `ok: false`, `data: null` and the error object (`INVALID_REQUEST` for a city you don't know). The same request again gets the same notification; a copy that arrives while the first is still being worked on is ignored, and you send one answer when it is done. You need our rating statistics to rank the providers and retry them every 5 minutes, then every hour, so the notification can come after our one-hour retry limit: **CP accepts a late notification** and uses it.

**Decisions**

- **R8 — Event timing:** CP decides **when**: immediately if the event is ongoing or the 2-month mark has passed, otherwise at 00:00 city time on the day before the 2-month mark (start date − 2 calendar months − 1 day: 12 April → 11 February, as in the SRS example). CP sends `event.favorited` at that moment, and PP publishes the 2 providers **straight away**. PP runs no scheduler. The notification links to CP's own search page `/search?cityId={cityId}`; you may send it as the optional `searchPath` in `event.notification`, and CP builds the same link itself. *SRS: CP-EVENT-U03 / PP-EVENT-U02.*
- **R9 — Top 2 for events (updated 11 Dec):** PP ranks the providers in the event's city by highest `overallRating`, then most reviews, then provider name. If fewer than two have ratings, unrated providers fill the remaining places, marked "no ratings yet". With no providers in the city, PP publishes an empty list and CP still notifies. The price is the lowest base (undiscounted) nightly price; Premium discounts are checked at booking. CP keeps the events and favourites; PP stores no copies. *SRS: CP-EVENT-M02 / PP-EVENT-S02 ("two most highly rated").*

---

## 8. PMS subscription & cross-platform access — PP SRS §2.9 · Common Req BE-U09

- **R16 — Cross-ecosystem PMS (your R19):** out of scope for CP. Please use mock data on your side; the lecturer allows this for dropped scope. *SRS: BE-U09 / PP-PMS-S01, PP-PMS-S02.*

---

## 9. What we need from you

1. ~~Confirm the three channel names `cp.requests`, `cp.responses` and `cp.events`.~~ Confirmed 3 Dec. *SRS: INT-U01.*
2. ~~Your base URL for the REST calls.~~ Not needed: there are no REST calls between us (22 Dec). Instead, **the broker address** before the joint test, **the CA certificate** when your broker moves to TLS, and **the date of the joint test** (planned for Thu 31 Dec, now a new day: the connection first, then one full booking round trip). *SRS: INT-U01.*
3. ~~Three answers from your Booking service: the provider and room names in the quote (E7); every field in your answer to the review check, also when the customer may not review (E6); and every field in the booking and payout messages, `null` when empty (E11).~~ Settled by your public code, 2 Jan. ~~An empty room list for another city or type (E2), and ratings for several providers at once (E10).~~ Answered 28 Dec. ~~No REST for booking outcomes and payouts (E11).~~ Answered 30 Dec. *SRS: CP-BOOK-S01, INT-U01, CP-RATING-S01.*
4. ~~Access to your Tailscale network, for the broker (section 1, G7).~~ Done. *SRS: INT-U01.*
5. **Your answers to the quote (E7) and the paid booking (E8)**, which aren't connected yet: with the package's `version` in `discountPolicy`, and with the end of the quote compared with `payment.paidAt`. *SRS: PP-BOOK-S01, PP-MONEY-M01.*

---

**Again: if any item needs changing, reply with its number and what you'd like instead, and we'll update the contract.**

---

## <a id="changes"></a>Changes

| Date | What changed | Items |
|---|---|---|
| 27 Nov | First agreement | |
| 28 Nov | The quote returns the property's `timeZone` | E7 |
| | Both sides use the Stripe sandbox | G1 |
| | The event day matches the SRS example | R8 |
| 3 Dec | Your channel names; booking outcome and payout status as two Kafka messages | K1, E11 |
| | Your booking shards: `providerId` in the quote, `quoteId` and `bookingRef` sent back unchanged; the review-check input | E7, G3, R18, E6 |
| | The room list takes dates; the cancel request carries `cpOrderId` and `customerId`; `scope` values; error codes | E2, E9, E10, G8 |
| 3 Dec, after your reply | Channel names confirmed, no `rs.{squad}.v1.` prefix; resends and repeats; version numbers | K1, K3, E11, R4 |
| | Other refusals after payment; one shared Stripe test account; optional `searchPath`; our ids are UUIDs | R3, G1, R8, G3 |
| 11 Dec, Squad Meeting 2 | Search fields and the room list; amenity and provider-type codes; how filters combine | E1, E2, R10, R15 |
| | Event ranking and price; resends and Kafka access | R9, E4, K3, G7 |
| 13 Dec | Comment pages: `commentsCursor`, `commentsLimit` (1–20, default 20), `INVALID_COMMENTS_LIMIT`, `INVALID_CURSOR`, `COMMENTS_CHANGED` | E10 |
| 22 Dec, after your answers of 21 Dec | **Every call between our portals goes over Kafka**, no REST versions, no shared header | section 2, G7 |
| | Prices in USD, your UUID room and package ids, your `bookingRef` and `quoteId` formats | G3, G4, G5 |
| | Four amenities; who creates, writes and reads each topic; consumer groups and login | R10, K1, G7 |
| | Repeated reads; the answer to `event.favorited`; the rules you check in search; `quantityAvailable` in the quote | K3, E4, E1, E2, E7 |
| | Cursor expiry, `scope`, empty statistics, rating errors and rounding, several providers at once; `retryable` and `recoveryCpOrderId` dropped | E10, G8 |
| 26 Dec, after your payment document | Stripe's ids as `paymentRef` and `payoutRef`; one test account for returns; labels; a failed payout can go back to `PENDING` | G1, R4, R14 |
| 28 Dec, after your answers in chat | An empty room list for another city or type; `NOT_FOUND` also for a provider with no room on sale | E2 |
| | Several providers at once: at most 50, key `correlationId`, all or nothing | E10 |
| | No REST for your Catalogue service; the broker over Tailscale | section 2, G7 |
| 30 Dec, after your confirmation | Booking outcomes and payouts only over Kafka, so no REST for your Booking service either | section 2, G7, E11 |
| | Your list of 20 cities. CP starts with it, and fetches the list (E3) each time its backend starts | G9, E3 |
| 2 Jan, after reading your public code | The paid booking has `guestName` and `providerId`; `starGroup` in the feedback; `INTERNAL`; rooms without a price; the names in the quote are optional | E8, R18, E10, G8, E1, E2, E4, E7 |
