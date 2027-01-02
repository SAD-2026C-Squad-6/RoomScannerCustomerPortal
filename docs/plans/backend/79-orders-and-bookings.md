# Orders and My Bookings (#79, PR 1)

**Card:** #79 · **Owner:** Ngọc Tài · **Reviewers:** Kiếm Minh (backend), Edward (frontend use)
**Status:** design approved 21 Dec 2026; built in PR #114 (22 Dec). Notes on what changed while building are marked _(built)_.

## 1. What and why

Card #79 is the money path behind the booking pages. It is split into three PRs:

| PR | Contents |
|---|---|
| **1 (this document)** | `POST /orders`, `GET /orders/{orderId}`, `GET /bookings/me` |
| 2 | Stripe: `POST /payments`, `POST /webhooks/stripe`, Premium checkout (`paySubscription`), the 5-minute sweep |
| 3 | After a successful payment, send the booking command to the partner (PP) stub |

PR 1 needs no Stripe account, so it can start now. It lets the search pages (#89) create a real draft order, and the
My Bookings page show the seed's bookings from the real backend.

**Not in PR 1:** cancel (`POST /orders/{id}/cancel`, needs the partner link in Sprint 4), payments, the booking
command, reviews (`reviewId` and the Not Reviewed group: #127, `127-reviews-in-my-bookings-plan.md`).

## 2. Contract

- `POST /orders`: Internal 7g. `GET /orders/{orderId}`: Internal 7j. `GET /bookings/me`: Internal 7f.
- The quote CP asks PP for: External 7a, through `PartnerClient.quote` (the stub until Sprint 4).
- **Contract change (decided 21 Dec):** PP's quote reply (External 7a) also returns `providerName`, `roomName`,
  `roomType` and `images`. The order keeps a copy of them in `booking_order.room_snapshot`, and nothing else in the
  request or the quote has them. Our stub returns them now; Team 11 is asked in contract lock 2. If their quote comes
  without them, CP looks them up itself (§4, step 5). _(Changed 27 Dec: the first idea was that the frontend sends the
  names in `POST /orders`. That would let a customer write any name into the order, and it changes the contract.)_
- **Contract change:** `POST /orders` also returns `502 PARTNER_UNAVAILABLE` (PP refused CP's credentials, failed, or
  sent a quote that breaks the rules in §4), next to `504 PARTNER_TIMEOUT`. Goes into contract lock 2.
  _(built)_ The stub answers at once. The Kafka client (#117) waits 5 seconds and then answers `504`.

## 3. Approaches considered

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | A JPA entity saves the order; one SQL query (`JdbcTemplate`) reads the two views; the status and group rules are plain Java | Saving one row is what JPA does well. The views join five tables, which one query shows clearly. The rules get fast unit tests without a database |
| B | JPA for everything | Five mapped tables and their links; "latest payment" and the grouping become awkward |
| C | Plain SQL for everything | Consistent, but no JPA saving to build on in PR 2 |

## 4. `POST /orders`

1. **Customer:** `request.getUserPrincipal()` (the dev filter today, Spring Security after #82); none →
   401 `ACCESS_TOKEN_INVALID` _(built)_. **Tier:**
   `PremiumApi.tierOf(customerId)` through `ObjectProvider<PremiumApi>`; with no `PremiumApi` bean (no `dev`, before
   Edward's #84) the tier is `STANDARD`.
2. **Request checks** (400 `VALIDATION_FAILED`): `providerId` and `roomId` not blank; `checkIn` and `checkOut` given and
   `checkOut` after `checkIn`; `quantity` ≥ 1; `adults` ≥ 1; `children` ≥ 0; `quantity` ≤ `adults` + `children`. Date
   rules beyond that (past dates, at most 30 nights) stay with PP.
3. **Quote:** `PartnerClient.quote`. PP's errors pass through unchanged (404 `NOT_FOUND`, 409
   `INSUFFICIENT_AVAILABILITY`, 400 `INVALID_REQUEST`).
4. **Quote checks** (Minh's PR #103 review; any failure → 502 `PARTNER_UNAVAILABLE`, nothing saved, a warning in the
   log): the quote is for the requested provider and room; subtotal, discount and total have one currency, which is
   in our `currency` table; total = subtotal − discount and total > 0; a discount > 0 has a `discountPolicy`; a
   `STANDARD` customer gets no discount and no `discountPolicy`.
   _(built, from the final review)_ Also refused: a negative discount; a missing price amount; a missing expiry; an
   unknown time zone; a quote id that is blank, longer than 64 characters or already saved.
5. **Names** (`RoomNames`): when the quote has all four fields of §2, nothing happens. Otherwise CP asks PP for them,
   with the dates of the order: the search gives the provider name and the room type, the room list gives the room name
   and the images. The quote has no city, only a time zone, so CP searches our cities in that time zone (ten for
   Vietnam) until a result has this provider **and** this room. The city of the customer's search (`cityId` in the request,
   optional) goes first, so normally one search and one room list are enough. It comes from the browser, so it only counts when it
   is one of these cities. Only missing fields are filled in. Limits: CP reads
   every page of a city (50 providers each) until a cursor comes back, and makes no new call after 5 seconds → 504 `PARTNER_TIMEOUT`. The room list isn't asked when the quote
   has the room name and the images. Names still missing → 502
   `PARTNER_UNAVAILABLE`, nothing saved, a warning in the log.
6. **Save**, if the quote still hasn't expired: the look-up can take seconds, so CP compares the expiry it will save with
   the clock once more. Expired → 502 `PARTNER_UNAVAILABLE`, nothing saved. One `booking_order` row: `status` `DRAFT`, new `order_id`, the quote's id, expiry, time zone, prices and
   policy, `membership_at_quote` = the tier, `room_snapshot` = the four fields.
7. **Answer** 201 with the 7g order; `expiresAt` = the quote's expiry (15 minutes).

No retry key: a second `POST /orders` makes a second draft, as the contract says (a draft reserves no rooms).

## 5. Reading orders: status, payment and groups

One SQL query per view returns one flat row per order: the order, PP's booking copy (`booking_mirror`), the latest
return payout, and the latest payment attempt (by `created_at`). _(built)_ The `CREATE` command row is not read: the
stored order status already says whether it was sent.

**Status** (`BookingStatus`, plain Java):

| Stored order status | Contract status |
|---|---|
| `DRAFT` | `DRAFT` (only `GET /orders/{id}`; `GET /bookings/me` leaves drafts out) |
| `PAID`, `SENT`, `UNKNOWN` | `AWAITING_PP` |
| `REJECTED` | `REJECTED` |
| `ACCEPTED` | PP's copy: `PENDING_APPROVAL`, `CONFIRMED` or `CANCELLED`; `AWAITING_PP` if the copy is missing _(my call)_ |

**Payment status:** no attempt → `NOT_STARTED`; `CREATED`, `PENDING`, `UNKNOWN` → `PENDING`; `SUCCEEDED`, `FAILED` as
they are. `failureReason` is shown only when `FAILED`.

**Groups** (`BookingGroups`, plain Java). "Today" is the date in the hotel's own time zone (`property_time_zone`).

| Status | Group |
|---|---|
| `CANCELLED`, `REJECTED` | Past |
| `AWAITING_PP`, `PENDING_APPROVAL` | Pending & Active before check-out; Past after _(my call: never confirmed, stay is over)_ |
| `CONFIRMED` | Pending & Active before check-out. Also Not Reviewed from check-in while it has no review. After check-out: Not Reviewed if no review, Past if reviewed |

Order inside a group _(my call)_: Pending & Active by check-in, soonest first; Not Reviewed and Past by check-out,
latest first.

**`GET /orders/{orderId}`:** an order that doesn't exist, belongs to someone else, or has an id that isn't a UUID →
404 `ORDER_NOT_FOUND`.

## 6. Code (module `bookingpayment`)

| Package | Classes |
|---|---|
| `controller` | `OrderController` (`/orders`, `/orders/{id}`), `BookingController` (`/bookings/me`) |
| `dto` | request and response records (7g, 7j, 7f) |
| `service` | `OrderService` (quote, checks, save), `BookingReadService` (views), `BookingStatus`, `BookingGroups` |
| `repository` | `BookingOrder` (entity), `BookingOrderRepository`, `BookingReadRepository` (the SQL) |

Only `shared` (partner client, errors, money) and other modules' `api` packages (`PremiumApi`) are used.
`PartnerClient.Quote` and `StubPartnerClient` get the four name fields (§2).

## 7. Tests

- **Unit:** every row of the status and group tables, including the time-zone edge (checked out yesterday in Sydney
  but still today in UTC); every quote check; request validation.
- **Database, `dev` seed:** `GET /bookings/me` for `liv.parker@example.com` puts each seeded booking B1–B12 in the
  expected group (B1, a draft, is left out); `GET /orders/{id}` for B1 shows `FAILED` and
  `card_declined: insufficient_funds`; someone else's order → 404.
- **End to end with the stub:** `POST /orders` for a seeded room → 201 and a `DRAFT` row; a Premium customer on
  the Bondi room (`b0000000-0000-4000-8000-000000000004`) gets the 10 % package; two of the room with one left
  (`b0000000-0000-4000-8000-000000000099`) → 409.

## 8. Left to the builder

Exact SQL, record names, and `LEARN:` comments (kept on Tài's machine and removed before the commit, as on #72).
Run commands for Tài go in the PR description.
