# Things to agree with Provider Portal (Group 11)

> **Archived 26 Dec 2026.** No longer kept up to date. The current contract starts at [docs/api-contract](../../api-contract/README.md).

> **Historical record (16 Dec 2026, banner updated 23 Dec).** These are the decisions from 27 Nov to 3 Dec. Several have
> changed since: the search field names and the Kafka channels (11 Dec); and on 22 Dec **every call between the portals
> goes over Kafka** (no REST versions, no `X-Service-Auth` header: the Kafka login and topic permissions replace it),
> **every price is in USD** (no AUD or VND rounding), and the amenities are **four** again. The current rules are in
> [`CP-PP-Agreement.md`](../../api-contract/PP-Agreement/CP-PP-Agreement.md); where the two differ, the Agreement wins.

**For:** Team 12 (CP), to take into the next squad meeting with Group 11 · **Prepared:** 2026-11-27 · **Status:** agreed between Team 12 and Group 11 · **Decided:** 2026-11-27

Our contract (`Team12_API_Contract_External.md`) and data model work with **our proposal** for each item below. If PP agrees, nothing changes. If PP picks a different option, the line "If PP disagrees" says what we would have to change.

How to use this: the **Decision** lines record what Team 12 and Group 11 agreed (2026-11-27). If either team later wants a change, it is updated here first, then in the contract and data model.

**SRS references:** each item lists the requirement IDs it comes from. `CP-…` is from `CustomerPortalSRS_v1.2.md`, `PP-…` from `ProviderPortalSRS_v1.3.md`, and `INT-…` / `BE-…` from `CommonRequirements_v1.1.md` (the IDs were written against v1.0 and are unchanged in these versions). "No SRS rule" means the SRS leaves it to the two teams, so we just have to pick together.

> **Two numbering slips in our CP SRS** (worth mentioning so nobody gets confused when quoting IDs):
> - `CP-BOOK-S02` appears twice. The first is room quantity ≤ adults + children. The second is the three booking groups in the UI.
> - `CP-MONEY-M02` appears twice. The Simplex one is "leave approval/cancellation/refund to PP, don't capture again". The Medium one is "CP is informed of cancellation and shows a real-time notification".
>
> Below, these are written as `CP-BOOK-S02 (quantity)` / `CP-BOOK-S02 (groups)` and `CP-MONEY-M02 (Simplex)` / `CP-MONEY-M02 (Medium)`.

---

## Part A — Must agree (the contract can't be final without these)

### A1. Do we use escrow? (their draft assumes yes)
- **SRS:** escrow is `CP-MONEY-U04` / `PP-MONEY-U01` (Ultimo, optional). Medium direct payment is `CP-MONEY-M01`, `CP-MONEY-M03` / `PP-MONEY-M01`, `PP-MONEY-M02`. PP SRS §2.6: "Escrow payment is an Ultimo replacement to the direct payment method in Medium."
- **What it is:** Group 11's draft expects CP to hold the customer's money in escrow (states like `CAPTURED_HELD`, messages `payment.action` / `payment.result`). We chose **not** to do escrow.
- **Our proposal:** Medium payment. The customer pays the provider directly through the sandbox gateway **before** the booking is sent. On cancellation, the provider sends the money back as a **separate return payout**, not a refund.
- **Ask PP:** "Can you drop the escrow states and accept a `paymentRef` for an already-completed payment in the booking request?"
- **If PP disagrees:** big change. We'd need authorise/capture/release states and a held-funds table. Escrow is an optional Ultimo item, so arguing for Medium is reasonable.
- **Decision:** Agreed — **no escrow on either side**. Medium direct payment + separate return payout.

### A2. Pay first, then book: the flow order
- **SRS:** `CP-MONEY-M01` ("A booking order is sent only after a successful payment"), `PP-MONEY-M01` ("CP sends the booking order only after payment succeeds… Approval confirms the booking without charging the customer again"), `CP-MONEY-M02 (Simplex)` (no second capture), `CP-BOOK-S01` / `PP-BOOK-S01` (booking creation service).
- **What it is:** quote (7a) → customer pays (7b) → CP sends the booking with the payment reference (7c) → receptionist approves, with **no second charge**.
- **Our proposal:** exactly that order, as both SRSs require.
- **Ask PP:** "Do you accept the booking request with a `payment` block (`paymentRef`, `amount`, `paidAt`) and a `quoteId`?"
- **Decision:** Agreed — PP follows quote → pay → book, accepting `quoteId` and the `payment` block.

### A3. Quotes: who calculates the price, and for how long it holds
- **SRS:** `PP-DISCOUNT-S02` ("provide the selected room-policy information needed for booking/payment. Teams document the calculation, eligibility timing…"), CP SRS §3 "Premium room discounts", and the `CP-MONEY-M03` evidence line "the selected discount is honored". The **15-minute validity and rounding are not in the SRS**; they're our proposal.
- **What it is:** before paying, CP asks PP for the exact price including the Premium discount. PP returns a `quoteId`, the total, and an `expiresAt` time.
- **Our proposal:** PP calculates. CP never applies the discount itself. A quote holds for about **15 minutes**, and PP honours any quote that was paid before it expired.
- **Ask PP:** the endpoint path, the validity window, and the rounding per currency (AUD to the cent, VND to whole đồng).
- **Decision:** Agreed — PP calculates; a quote is valid **15 minutes**; rounding half-up: **AUD/USD to the cent**, **VND to the nearest 1,000 ₫** (amounts still sent in whole đồng).

### A4. Rooms gone after the customer already paid
- **SRS:** follows from `CP-MONEY-M01` + `PP-MONEY-M01` (pay before booking) and `PP-MONEY-M02` / `PP-MONEY-M03` (return payout, report its status). **No SRS rule covers this case directly**, which is why we must agree it.
- **What it is:** between paying and PP receiving the booking, the last room may be taken by someone else.
- **Our proposal:** PP answers `409 INSUFFICIENT_AVAILABILITY`, creates no booking, sends the money back by return payout, and reports it through the outcome message (7e) as `bookingStatus: "REJECTED"` with `bookingRef: null`.
- **Ask PP:** "Will you return the money by payout in that case, and push a REJECTED outcome?"
- **If PP disagrees:** they need another way to tell us the money is coming back. Without one, the customer has paid and nothing tells them what happened.
- **Decision:** Agreed — `409 INSUFFICIENT_AVAILABILITY`, no booking, money returned by payout, reported to CP through 7e as `REJECTED` (`bookingRef: null`).

### A5. PP pushing outcomes back to CP (7e)
- **SRS:** `CP-MONEY-M02 (Medium)` ("CP is informed when the cancellation is successful and display a real-time notification"), `PP-MONEY-S01` ("Notify the CP when a room is booked or cancelled, and return the outcomes needed for CP's customer confirmation email"), `PP-MONEY-M03` (report confirmation/cancellation and return-payout status), `CP-MONEY-S01` (confirmation email), `CP-MONEY-U02` (Ultimo: receive actual outcome).
- **What it is:** to show the customer changes in real time, PP must **call us**: `POST /booking-outcomes` (Kafka `cp.booking.outcome` at Ultimo).
- **Our proposal:** every change carries an `outcomeId` (we ignore repeats) and a `version` per order (we ignore older updates that arrive late).
- **Ask PP:** "Can you call this endpoint on every confirmation, cancellation and payout status change?"
- **Decision:** Agreed — `outcomeId` (ignore repeats) + `version` per order (ignore older updates).

### A6. Status values both sides use
- **SRS:** `PP-MONEY-M03` ("Distinguish a cancelled booking from a pending, failed or successful return payout. Report the payment provider's failure cause"), `CP-MONEY-U02` ("distinguish pending or cancelled order from final completion"), `CP-RATING-S01` (eligibility reasons). The exact spellings are **not in the SRS**.
- **Booking:** `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`
- **Return payout:** `PENDING | SUCCEEDED | FAILED`, with the gateway's exact cause when FAILED
- **Review eligibility reasons:** `STAY_NOT_STARTED | BOOKING_CANCELLED | NOT_CONFIRMED | NOT_OWNER`
- **Ask PP:** confirm these spellings or give theirs. This is quick but must be identical on both sides.
- **Decision:** Agreed on our side — use these values; PP to confirm the spellings.

### A7. Review eligibility (6c)
- **SRS:** `CP-RATING-S01` ("create a review… from the first day of the relevant booked stay, using booking information from Provider Portal"), `PP-BOOK-S01` ("Supply provider and booking period information needed to establish eligibility"), `PP-RATING-S01` evidence line, CP SRS §3 "Reviews and rating statistics → Consumes… booking eligibility information".
- **What it is:** a customer may review a provider only from the **first day** of a confirmed stay. Only PP knows the booking, so CP asks PP before saving a review.
- **Our proposal:** `GET /bookings/{bookingRef}/review-eligibility?customerId=…`, answering eligible yes/no, the first stay day, the property's time zone, and a reason.
- **Ask PP:** does "first day" start at **midnight in the property's time zone**? Can a booking that was cancelled after the stay started still be reviewed? (The SRS doesn't say.)
- **Decision:** Agreed — our proposal; first stay day starts at **midnight, property time zone**; a **cancelled booking is not reviewable** (`BOOKING_CANCELLED`).

### A8. Customer cancellation window
- **SRS:** `CP-MONEY-M03` (customer cancellation coordinated with PP), `PP-MONEY-S01` ("permitted customer/receptionist cancellation"), `PP-BOOK-S02` ("coordinate provider's booking cancellation with the CP"). The **"before the first stay day" rule is Group 11's choice, not in the SRS**.
- **What it is:** Group 11 only allows a customer to cancel **before the first stay day**, in the property's time zone.
- **Our proposal:** accept their rule. It changes only a validation in our cancel button, not the tables.
- **Decision:** Agreed — accept Group 11's rule (cancel only before the first stay day).

### A9. Naming style and Kafka topics
- **SRS:** `INT-U01`, `INT-U02` (send + receive channel per request, correlated), `INT-U03` (resend on failure). Topic ownership: PP SRS §2.10 ("Customer Portal… creates the topics; Provider Portal publishes") and `PP-EVENT-U01` ("Kafka topic created by CP"). Field naming style is **not in the SRS**.
- **What it is:** our contract uses `snake_case` fields and one topic pair per feature (`cp.booking.request` / `cp.booking.response`). Group 11 uses `camelCase`, one topic pair per portal (`rs.{squad}.v1…`) and namespaced IDs (`sea:customer:…`).
- **Our proposal:** one style for the whole squad. We can switch to theirs; it's renaming, not redesign. **Pick before the contract deadline**, because every example changes.
- **Ask PP:** "Which style do we both use?" and "Who creates the topics?" (The SRS says CP creates the event topics.)
- **Decision:** Agreed — **camelCase** and **one topic pair per portal** (Group 11 style), with an `operation` field and `correlationId`. IDs stay plain strings (no `sea:` prefix).
- **Changed 3 Dec:** Team 12 adopted PP's own channel names from their API contract draft: `pp.requests`, `pp.responses`, `booking.outcome`, `payout.status`, replacing the `rs.{squad}.v1.…` names. `cp.requests`, `cp.responses` and `cp.events` follow the same style, to be confirmed with PP. Booking outcome and payout status are now two Kafka messages.
- **Group 11's reply, 3 Dec:** they confirmed `cp.requests`, `cp.responses` and `cp.events`, and we agreed on plain names with no `rs.{squad}.v1.` prefix. Also agreed: resends after 1 s, 3 s and 9 s with the same `messageId` and `correlationId`, then an alert and a later retry; a repeat gets the same reply, without the work being done twice; `X-Service-Auth` as a Kafka header; one version counter per order, with every message taking the next number; a `REJECTED` outcome for any refusal after payment (`NOT_FOUND` / `INVALID_REQUEST` money returned by hand); an optional `searchPath` in `event.notification`; one shared Stripe test account for the provider (test keys shared privately); CP's ids are UUIDs.

### A10. How the two systems trust each other
- **SRS:** `INT-M03` ("Authenticate and authorize access to partner-integration APIs. Allow only the trusted partner subsystem and reject requests from untrusted systems"). The method is **not specified**.
- **Our proposal:** each partner call carries a shared squad secret in an `X-Service-Auth` header, and both sides reject calls without it.
- **Ask PP:** that header, or mTLS?
- **Decision:** Agreed — shared squad secret in `X-Service-Auth`; both sides reject calls without it.

---

## Part B — Should agree (details, quick to settle)

| # | Topic | SRS | Our proposal | Ask PP | Decision |
|---|---|---|---|---|---|
| B1 | **City list** | `PP-ROOM-S01` (branch city/country in the squad's subregion), `PP-EVENT-S01` (agreed event and city info), `CP-SEARCH-S01` (search by selected city) | `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL` (`{country}-{code}`), used by search, events and PP branches | Final list, and whether PP stores the same IDs | PP owns the list; CP fetches it (`GET /cities` → PP) and keeps a copy. IDs `{country}-{code}` |
| B2 | **Room amenities / search filters** | `PP-ROOM-S06` (four amenities), `PP-ROOM-M01` (fixed classifications), `CP-SEARCH-S02` / `PP-SEARCH-S01` (filter on at least 4 services) | PP's four fixed amenities: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` | Same codes? Note `CP-SEARCH-S02` / `PP-SEARCH-S01` list different examples (Private Bathroom, Air-conditioning…); we need at least 4 | Keep PP's four amenities |
| B3 | **Event scheduling (2-month rule)** | `CP-EVENT-U03` (CP "coordinate with PP… within two months"), `PP-EVENT-U02` (PP "coordinate publication and delivery") | CP decides when to notify (stored in `event_favorite.notify_at`) | Group 11 proposed PP runs the scheduler (`event.schedule`). Both SRSs say "coordinate", so either can own it, but only one | CP decides **when** (`notifyAt`, Premium re-check); PP publishes **how** (top 2, immediately on request). No PP scheduler |
| B4 | **Event suggestions transport** | `PP-EVENT-S02` (REST at Simplex), **`PP-EVENT-M01` (real-time socket at Medium)**, `PP-EVENT-U01` / `CP-EVENT-U01`, `CP-EVENT-U02` (Kafka at Ultimo), `CP-EVENT-M02`, `CP-EVENT-M03` (content shown) | REST call | ⚠ PP's SRS asks for a **socket** at Medium, so REST alone may only count as Simplex for them. Agree on socket (or REST + socket) and the "top 2" ranking rule | **Kafka** (`event.favorited` → `event.notification` on CP's topic); REST kept as fallback |
| B5 | **Premium discount display** (5d) | `PP-DISCOUNT-S01`, `PP-DISCOUNT-S02`, CP SRS §3 "Premium room discounts" | `GET /rooms/{id}/discount`, display only; the charged price comes from the quote | Path; percent or fixed amount; can packages stack? | **No separate call** — `premiumDiscount` inside the room details; one package per room, no stacking; display only |
| B6 | **Rating statistics** (6b) | `CP-RATING-M03`, `CP-RATING-U01`, `CP-RATING-U02` / `PP-RATING-S01`, `PP-RATING-M01`, `PP-RATING-U01`, `PP-RATING-U02` ("PP must not compute these statistics") | PP calls CP; CP returns averages and the percentage per feedback code. PP never recalculates | Path; confirm the 18 feedback codes and labels (`CP-RATING-M02`) | Our proposal |
| B7 | **Search** | `CP-SEARCH-S01`–`M03` / `PP-SEARCH-S01`–`U02` (`PP-SEARCH-M02` lazy load, `PP-SEARCH-U02` Kafka) | Cursor paging; result fields as in §4 | Param names; which fields are private to PP (`PP-SEARCH-S02`) | Our proposal |
| B8 | **ID formats** | `CP-BOOK-S01` / `PP-BOOK-S01` (PP-owned booking references), CP SRS §3 "Booking creation… Consumes PP-owned reservation/booking references". Format **not in SRS** | PP mints `providerId`, `roomId`, `bookingRef`, `quoteId`; CP mints `customerId`, `cpOrderId`, `reviewId` | OK? These must never change once issued (our data model stores them) | Our proposal |
| B9 | **Error format** | No SRS rule (general partner APIs: `INT-M01`, `INT-M02`) | `{ code, message, details[] }` | Same shape and a shared code list | Agreed 3 Dec: Group 11 adopted the shape and the shared code list (contract, *Shared common types*) |
| B10 | **Payment gateway** | `CP-MONEY-M01` ("e.g., Stripe or Paypal"), `CP-SUB-S01` (Premium payment), `PP-MONEY-M01`, `PP-MONEY-M02` (provider's payout) | Stripe sandbox | Stripe or PayPal? How the provider's payout account is set up | **Stripe** sandbox on both sides: CP for the payment, PP for the return payout (PP's own Stripe setup, not part of the exchange) |
| B11 | **Their R19 (PMS customer context)** | `PP-PMS-S01`, `PP-PMS-S02`, `BE-U09` (PMS via message broker), CP SRS §3 "Cross-ecosystem PMS" | Out of our scope: cross-ecosystem PMS is skipped | Can they drop it, or does it block them? | Skipped; PP mocks the data (allowed by the lecturer) |

---

## Part C — Nothing to agree (internal to CP, FYI only)
Notifications inbox and live push (§9: `CP-EVENT-M03`, `CP-MONEY-M02 (Medium)`), event edit/cancel and unfavourite (`CP-EVENT-S01`, `CP-EVENT-M01`), review edit/delete with version checks (`CP-RATING-S02`, `CP-RATING-S04`), the booking history groups (`CP-BOOK-S02 (groups)`), the payment `Idempotency-Key` (`CP-MONEY-M01`, `CP-SUB-S01`), and the calls our own frontend uses to start a booking and cancel it (`POST /orders`, `POST /orders/{orderId}/cancel`) plus the Stripe webhook (`POST /webhooks/stripe`) (`CP-BOOK-S01`, `CP-MONEY-M01–M03`). These don't cross to PP: for booking, CP still talks to PP only through the agreed E7, E8, E9 and E11 exchanges.

---

_Decisions applied to the contract and data model on 2026-11-27. Synced to `SharedDocumentation` on 2026-11-27. Next: log the agreement in the meeting minutes; if Group 11 raises a change, update it here first. Also decided on 2026-11-27: top 2 = highest `overallRating`, tie → more reviews (5c); date range = a room free for every night (§4); a paid quote keeps its price when a package changes (5d); booking create = `POST /bookings`; envelope `source`/`target` = `sea:cp`/`sea:pp`; each portal creates its own topic pair; `branchId` added to rooms; no URL versioning. Added from the SRS check: rating statistics include review `comments[]` (PP-RATING-S01) and search results include each provider's `amenities[]` and `roomTypes[]` (PP-SEARCH-S02). Still open: B9 error format (Tài to ask), the squad code and both base URLs. The shared summary for both teams is [`CP-PP-Agreement.md`](../../api-contract/PP-Agreement/CP-PP-Agreement.md). **2026-11-28:** the E7 quote also returns the property's `timeZone`, which CP stores with the order for the cancellation window (R7) and the booking groups. **2026-11-28:** Group 11 confirmed they also use the Stripe sandbox for the return payout, so the payout setup is no longer an open item (B10, G1). The event trigger day now follows the SRS example: 00:00 city time on start date − 2 months − 1 day (12 April → 11 February), CP-side only (B3). Re-synced to `SharedDocumentation` on 2026-11-28. **2026-11-30:** CP's frontend booking calls and the Stripe webhook were added to the internal contract (Part C); nothing changes for PP. Re-synced to `SharedDocumentation` on 2026-11-30._

_**2026-12-03:** adopted Group 11's channel names (A9), so the squad code is no longer needed; the 7e outcome goes as two Kafka messages with one version counter per order. Group 11's booking-sharding update: `providerId` added to the quote request (7a); `quoteId` and `bookingRef` (text up to 64 characters) are sent back unchanged; the eligibility input (`bookingRef`, `customerId`) is agreed. From our review of their draft: the room list takes optional dates and guests, the cancel request carries `cpOrderId` and `customerId`, the rating `scope` values are set, and the error code list is proposed (B9). The review for Group 11 is `Team11_contract_review.md` (sent to them directly). Re-synced to `SharedDocumentation` on 2026-12-03._
