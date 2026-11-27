# Things to agree with Provider Portal (Group 10)

**For:** Team 12 (CP), to take into the next squad meeting with Group 10 · **Prepared:** 2026-11-27 · **Status:** none of these discussed with PP yet

Our contract (`Team12_API_Contract_External.md`) and data model work with **our proposal** for each item below. If PP agrees, nothing changes. If PP picks a different option, the line "If PP disagrees" says what we would have to change.

How to use this: go through **Part A first**. Those items block the contract. Fill in the **Decision** line during the meeting, and afterwards I update the contract and data model to match.

---

## Part A — Must agree (the contract can't be final without these)

### A1. Do we use escrow? (their draft assumes yes)
- **What it is:** Group 10's draft expects CP to hold the customer's money in escrow (states like `CAPTURED_HELD`, messages `payment.action` / `payment.result`). Escrow is CP-MONEY-U04, an Ultimo item we chose **not** to do.
- **Our proposal:** Medium payment. The customer pays the provider directly through the sandbox gateway **before** the booking is sent (CP-MONEY-M01, PP-MONEY-M01). On cancellation, the provider sends the money back as a **separate return payout**, not a refund (PP-MONEY-M02).
- **Ask PP:** "Can you drop the escrow states and accept a `payment_ref` for an already-completed payment in the booking request?"
- **If PP disagrees:** big change. We'd need authorise/capture/release states and a held-funds table. Escrow counts as a bonus item, so arguing for Medium is reasonable.
- **Decision:** ______

### A2. Pay first, then book: the flow order
- **What it is:** quote (7a) → customer pays (7b) → CP sends the booking with the payment reference (7c) → receptionist approves, with **no second charge**.
- **Our proposal:** exactly that order, as the SRS requires on both sides.
- **Ask PP:** "Do you accept the booking request with a `payment` block (`payment_ref`, `amount`, `paid_at`) and a `quote_id`?"
- **Decision:** ______

### A3. Quotes: who calculates the price, and for how long it holds
- **What it is:** before paying, CP asks PP for the exact price including the Premium discount. PP returns a `quote_id`, the total, and an `expires_at` time.
- **Our proposal:** PP calculates. CP never applies the discount itself (PP-DISCOUNT-S02). A quote holds for about **15 minutes**, and PP honours any quote that was paid before it expired.
- **Ask PP:** the endpoint path, the validity window, and the rounding per currency (AUD to the cent, VND to whole đồng).
- **Decision:** ______

### A4. Rooms gone after the customer already paid
- **What it is:** between paying and PP receiving the booking, the last room may be taken by someone else.
- **Our proposal:** PP answers `409 INSUFFICIENT_AVAILABILITY`, creates no booking, sends the money back by return payout, and reports it through the outcome message (7e) as `booking_status: "REJECTED"` with `booking_ref: null`.
- **Ask PP:** "Will you return the money by payout in that case, and push a REJECTED outcome?"
- **If PP disagrees:** they need another way to tell us the money is coming back. Without one, the customer has paid and nothing tells them what happened.
- **Decision:** ______

### A5. PP pushing outcomes back to CP (7e)
- **What it is:** the SRS says CP must show the customer in real time when PP confirms, cancels, or finishes a payout (CP-MONEY-M02). That needs PP to **call us**: `POST /booking-outcomes` (Kafka `cp.booking.outcome` at Ultimo).
- **Our proposal:** every change carries an `outcome_id` (we ignore repeats) and a `version` per order (we ignore older updates that arrive late).
- **Ask PP:** "Can you call this endpoint on every confirmation, cancellation and payout status change?"
- **Decision:** ______

### A6. Status values both sides use
- **Booking:** `PENDING_APPROVAL | CONFIRMED | CANCELLED | REJECTED`
- **Return payout:** `PENDING | SUCCEEDED | FAILED`, with the gateway's exact cause when FAILED
- **Review eligibility reasons:** `STAY_NOT_STARTED | BOOKING_CANCELLED | NOT_CONFIRMED | NOT_OWNER`
- **Ask PP:** confirm these spellings or give theirs. This is quick but must be identical on both sides.
- **Decision:** ______

### A7. Review eligibility (6c)
- **What it is:** a customer may review a provider only from the **first day** of a confirmed stay (CP-RATING-S01). Only PP knows the booking, so CP asks PP before saving a review.
- **Our proposal:** `GET /bookings/{booking_ref}/review-eligibility?customer_id=…`, answering eligible yes/no, the first stay day, the property's time zone, and a reason.
- **Ask PP:** does "first day" start at **midnight in the property's time zone**? Can a booking that was cancelled after the stay started still be reviewed?
- **Decision:** ______

### A8. Customer cancellation window
- **What it is:** Group 10 only allows a customer to cancel **before the first stay day**, in the property's time zone.
- **Our proposal:** accept their rule. It changes only a validation in our cancel button, not the tables.
- **Decision:** ______

### A9. Naming style and Kafka topics
- **What it is:** our contract uses `snake_case` fields and one topic pair per feature (`cp.booking.request` / `cp.booking.response`). Group 10 uses `camelCase`, one topic pair per portal (`rs.{squad}.v1…`) and namespaced IDs (`sea:customer:…`).
- **Our proposal:** one style for the whole squad. We can switch to theirs; it's renaming, not redesign. **Pick before the contract deadline**, because every example changes.
- **Ask PP:** "Which style do we both use?" and "Who creates the topics?" (The SRS says CP creates the event topics.)
- **Decision:** ______

### A10. How the two systems trust each other (INT-M03)
- **Our proposal:** each partner call carries a shared squad secret in an `X-Service-Auth` header, and both sides reject calls without it.
- **Ask PP:** that header, or mTLS?
- **Decision:** ______

---

## Part B — Should agree (details, quick to settle)

| # | Topic | Our proposal | Ask PP |
|---|---|---|---|
| B1 | **City list** | `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL` (`{country}-{code}`), used by search, events and PP branches | Final list, and whether PP stores the same IDs |
| B2 | **Room amenities / search filters** | PP's four fixed amenities: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` (PP-ROOM-S06) | Same codes? Note CP-SEARCH-S02 lists different examples (Private Bathroom, Air-conditioning…); we need at least 4 |
| B3 | **Event scheduling (2-month rule)** | CP decides when to notify (stored in `event_favorite.notify_at`) | Group 10 proposed PP runs the scheduler (`event.schedule`). One owner only |
| B4 | **Event suggestions transport (Medium)** | REST call | REST or socket? And the "top 2" ranking rule |
| B5 | **Premium discount display** (5d) | `GET /rooms/{id}/discount`, display only; the charged price comes from the quote | Path; percent or fixed amount; can packages stack? |
| B6 | **Rating statistics** (6b) | PP calls CP; CP returns averages and the percentage per feedback code. PP never recalculates | Path; confirm the 18 feedback codes and labels |
| B7 | **Search** | Cursor paging; result fields as in §4 | Param names; which fields are private to PP (PP-SEARCH-S02) |
| B8 | **ID formats** | PP mints `provider_id`, `room_id`, `booking_ref`, `quote_id`; CP mints `customer_id`, `cp_order_id`, `review_id` | OK? These must never change once issued (our data model stores them) |
| B9 | **Error format** | `{ code, message, details[] }` | Same shape and a shared code list |
| B10 | **Payment gateway** | Stripe sandbox | Stripe or PayPal? How the provider's payout account is set up |
| B11 | **Their R19 (PMS customer context)** | Out of our scope: cross-ecosystem PMS (BE-U09) is skipped | Can they drop it, or does it block them? |

---

## Part C — Nothing to agree (internal to CP, FYI only)
Notifications inbox and live push (§9), event edit/cancel and unfavourite, review edit/delete with version checks, the booking history groups, and the payment `Idempotency-Key`. These don't cross to PP.

---

_After the meeting: tell Claude the decisions (or fill in the Decision lines). Then update the contract, the data dictionary §6 and the tracker, sync to `SharedDocumentation`, and log the meeting in the minutes (#13)._
