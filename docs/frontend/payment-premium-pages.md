# Payment and Premium pages — components and API calls (#43)

**Card:** #43 · **Owner:** Edward · **Reviewer:** Nhật Anh
**Sources:** FE Payment component diagram (`docs/diagram/FE docs/FE-component-diagrams.md` §4), API contract
(External 7b; Internal 5a, 7j), wireframes §07 Payments and §10 Premium membership (`docs/ui-ux/sections/`).
**Mocks:** `frontend/src/mocks/handlers/payment.js`, `frontend/src/mocks/handlers/membership.js`.

This is the plan the pages are built from in Sprint 3. Each page lists its components by layer, the API calls it
makes, what it reads or writes in Shared state, and the states the wireframe shows.

---

## 1. Pages at a glance

| Page | Route | Module | Wireframe | API calls |
|---|---|---|---|---|
| Payment checkout (booking) | `/payment` | Payment | §07 frame 1 | `POST /payments` |
| Payment result | `/payment/result?orderId=…[&cancelled=true]` | Payment | §07 frame 2 | `GET /orders/{orderId}`, `POST /payments` (retry) |
| Membership plans | `/premium` | Membership | §10 frames 1, 3, 5 | `GET /subscriptions/me` |
| Premium checkout | `/premium/checkout` *(new)* | Payment (Premium mode) | §10 frame 2 | `POST /subscriptions` |
| Premium result | `/premium/result[?cancelled=true]` | Membership | §10 frame 4 | `GET /subscriptions/me`, `POST /subscriptions` (retry) |

- The two result routes are fixed by the contract: Stripe sends the browser back to them.
- `/premium/checkout` is a frontend-only route. It renders the same **PaymentPage** in Premium mode, so one Payment
  module serves both purchases (FE-M02, FE Trace 2).
- The Premium result page belongs to **Membership** (note 1 on the Payment sheet), because it reads
  `GET /subscriptions/me`, not an order.

---

## 2. Components

### 2.1 Payment module

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **PaymentPage** | Checkout page: order summary, price-hold time, "Pay with Stripe"; booking or Premium mode | `/payment`, `/premium/checkout` |
| UI | **OrderSummary** | Provider, room, dates, rooms, guests, total (booking) · plan, price, validity (Premium) | PaymentPage, PaymentResultPage |
| UI | **PaymentResultPage** | Picks the state panel from `usePaymentStatus` | `/payment/result` |
| UI | **PaymentStatePanel** | One of the 5 states (§4); buttons per state | PaymentResultPage, PremiumResultPage |
| Hook | **usePaymentCheckout** | Reads the booking draft (Shared state) or the Premium plan; keeps the Idempotency-Key; calls the service; sends the browser to `checkoutUrl` | PaymentPage, both result pages (retry buttons) |
| Hook | **usePaymentStatus** | Reads `orderId` and `cancelled` from the URL; polls on the schedule (§3.3); clears the draft on SUCCEEDED | PaymentResultPage |
| Service | **paymentCheckoutService** | `POST /payments` or `POST /subscriptions` with the Idempotency-Key; then the redirect | usePaymentCheckout |
| Service | **paymentStatusService** | `GET /orders/{orderId}` | usePaymentStatus |

### 2.2 Membership module

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **PremiumPage** | Plans (Standard / Premium), the banner for each state (§5.1), "Buy Premium" | `/premium` |
| UI | **PlanCard** | One plan with its features and "Current plan" mark | PremiumPage |
| UI | **PremiumResultPage** | Picks the state panel; on success shows "Premium activated · active until [date]" | `/premium/result` |
| Hook | **useMembership** | `GET /subscriptions/me`; **writes membership status to Shared state** (the only writer) | PremiumPage, PremiumResultPage, layout |
| Hook | **usePremiumStatus** | Polls `GET /subscriptions/me` while `lastPurchase.purchaseStatus` is `PENDING_PAYMENT` (same schedule as §3.3) | PremiumResultPage |
| Service | **membershipService** | `GET /subscriptions/me` | useMembership, usePremiumStatus |

### 2.3 Common UI used

`Button`, `Label` (exist). New: **`Spinner`** for the "Confirming your payment…" state, and **`Alert`** (red outline)
for errors. Both go in `src/shared/ui/` (FE-M01), because both result pages use them.

### 2.4 Shared state

| Store | Read by | Written by |
|---|---|---|
| `bookingDraft` | usePaymentCheckout | Booking writes; **usePaymentStatus clears it on SUCCEEDED** only (FP5) |
| `membership` | Security config (`RequirePremium`), Event, Profile | **useMembership** only |

The Idempotency-Key is **not** Shared state. It is private to the Payment module and kept in sessionStorage under
`payment.attempt.<orderId>` (or `payment.attempt.premium`), because "Back to payment" must resend the same key after
the browser has been to Stripe and back (a full page load).

---

## 3. Booking payment

### 3.1 Payment checkout — `/payment` (wireframe §07 frame 1)

1. **usePaymentCheckout** reads the booking draft (`orderId`, totals, `expiresAt`).
   - No draft (e.g. a new tab): show "Your booking has expired. Please choose the room again." and **Back to room**.
2. The page shows **OrderSummary** and "Price held until [hh:mm] (15 minutes)" from `expiresAt`.
3. **Pay with Stripe** → `paymentCheckoutService.pay(orderId, key)`:

```
POST /payments
Idempotency-Key: <uuid, new for this attempt>
{ "orderId": "…" }
→ 201 { orderId, paymentStatus: "PENDING", amount, checkoutUrl, checkoutExpiresAt }
```

4. The service sends the browser to `checkoutUrl` (`window.location.assign`). The card is entered only on Stripe's
   page.

| Error | Shown as |
|---|---|
| `409 ORDER_EXPIRED` | "This price hold has expired. Please choose the room again." + **Back to room** |
| `409 ALREADY_PAID` | Go to the result page for this order (it shows the success state) |
| `409 PAYMENT_IN_PROGRESS` | Resend with the stored key (opens the same Stripe page) |
| `404 ORDER_NOT_FOUND` | "We couldn't find this booking." + **Back to search** |
| `NETWORK_ERROR` / 5xx | "Can't reach the payment service. Try again." (same key) |

### 3.2 Payment result — `/payment/result?orderId=…` (wireframe §07 frame 2)

Stripe sends the browser here after paying, or with `&cancelled=true` when the customer leaves Stripe's page.
**The return itself is never proof of payment**; only `paymentStatus` from the backend is.

```
GET /orders/{orderId}
→ 200 { orderId, providerName, roomName, checkIn, checkOut, quantity, total, status,
        paymentStatus: "NOT_STARTED|PENDING|SUCCEEDED|FAILED", failureReason, expiresAt, … }
→ 404 ORDER_NOT_FOUND (no such order, or another customer's)
```

### 3.3 Polling schedule (`usePaymentStatus`, contract 7b)

- Every **2 s** for the first 30 s, then every **5 s**, for at most **2 minutes**.
- Stops as soon as `paymentStatus` is `SUCCEEDED` or `FAILED`.
- **Pauses while the tab is hidden** (`visibilitychange`), and asks **once** when the tab is shown again.
- With `cancelled=true` it does not ask at all.
- After 2 minutes it stops and shows state 5 with **Check again** (which asks once and restarts the schedule).

### 3.4 Retry buttons (`usePaymentCheckout`)

| Button | State | Key | Result |
|---|---|---|---|
| **Back to payment** | 4 Cancelled | **same** key | The same open Stripe page |
| **Try again** | 3 Failed | **new** key | A new attempt. For a booking, shown only while `expiresAt` is in the future (decision 3, §7) |
| **Back to room** | 4 Cancelled | — | Room page; the draft stays until it expires |
| **Cancel booking** | 4 Cancelled | — | Clears the draft and goes to the room page (see open question 1) |

---

## 4. The five result states (both result pages)

| # | State | When | Shows | Buttons |
|---|---|---|---|---|
| 1 | Processing | `PENDING` / `PENDING_PAYMENT`, < 2 min | Spinner, "Confirming your payment… This can take a few seconds." | — |
| 2 | Success | `SUCCEEDED` / `PAID` | Booking: "Payment received. Booking request sent to the hotel. You'll get a notification when the hotel confirms." + summary · Premium: "Premium activated · active until [date]" | **View my bookings** · **Go to events** |
| 3 | Failed | `FAILED` | Red alert "Payment failed: [failureReason]" (the exact cause, CP-MONEY-M01). Booking past `expiresAt`: also "Your price hold has expired." | **Try again** · booking past `expiresAt`: **Back to room** instead |
| 4 | Cancelled on Stripe | `cancelled=true` | "Payment cancelled. You left the payment page. Nothing was charged." + summary | **Back to payment**, **Back to room**, **Cancel booking** (booking) · **Try again**, **Back to payment** (Premium) |
| 5 | Still processing | still pending after 2 min | "We're still confirming your payment." | **Check again** |

On state 2 for a booking, **usePaymentStatus clears the booking draft**. On state 2 for Premium,
**useMembership** writes the new status to Shared state, so Premium-only pages open at once.

---

## 5. Premium

### 5.1 Membership plans — `/premium` (wireframe §10 frames 1, 3, 5)

`useMembership` → `GET /subscriptions/me`, then picks the banner:

| Response | Banner | Button |
|---|---|---|
| `STANDARD`, `activeTo: null` | — (Standard is "Current plan") | **Buy Premium** |
| `PREMIUM` | "Your Premium is active until [activeTo]" + **Active** label | — |
| `STANDARD`, `activeTo` in the past | Premium card: "Expired on [activeTo]" | **Buy Premium again** |
| Arrived from `RequirePremium` (e.g. opened `/events`) | "Premium is required to view regional events" + **Locked** label | **Buy Premium** |

### 5.2 Premium checkout — `/premium/checkout` (wireframe §10 frame 2)

PaymentPage in Premium mode: plan "Premium membership", "USD 100 / year", "valid 12 months", total USD 100.

```
POST /subscriptions
Idempotency-Key: <uuid>
(no body — the price is fixed)
→ 201 { subscriptionId, purchaseStatus: "PENDING_PAYMENT", checkoutUrl, checkoutExpiresAt }
→ 409 PAYMENT_IN_PROGRESS (another purchase still waiting — resend its key)
```

### 5.3 Premium result — `/premium/result` (wireframe §10 frame 4)

```
GET /subscriptions/me
→ 200 { membershipTier, activeFrom, activeTo, pricePaid, paymentRef,
        lastPurchase: { subscriptionId, purchaseStatus: "PENDING_PAYMENT|PAID|FAILED", failureReason } }
```

`usePremiumStatus` polls while `lastPurchase.purchaseStatus` is `PENDING_PAYMENT`, on the schedule in §3.3, and shows
the five states in §4.

---

## 6. Mock responses (MSW)

Turn on with `VITE_USE_MOCKS=true`. "Stripe" is skipped: `checkoutUrl` points straight back to our result page, so
the whole flow can be clicked through. Mock state is kept in sessionStorage, so it survives that page load.

**Payment** — pick the state with the order id in the booking draft or the URL:

| `orderId` | `POST /payments` | `GET /orders/{orderId}` | Result state |
|---|---|---|---|
| `mock-order-success` (or any id) | 201 | `PENDING` × 2, then `SUCCEEDED` | 1 → 2 |
| `mock-order-failed` | 201 | `FAILED`, `card_declined: insufficient_funds` | 3 |
| `mock-order-slow` | 201 | always `PENDING` | 1 → 5 |
| `mock-order-expired` | 409 `ORDER_EXPIRED` | — | checkout error |
| `mock-order-paid` | 409 `ALREADY_PAID` | — | checkout error |
| `mock-order-missing` | 404 `ORDER_NOT_FOUND` | 404 `ORDER_NOT_FOUND` | not found |

Same key again → the same `checkoutUrl`; a new key while open → 409 `PAYMENT_IN_PROGRESS`; no key → 400.

**Premium:** starts `STANDARD`. After `POST /subscriptions`, `GET /subscriptions/me` returns `PENDING_PAYMENT` twice,
then `PREMIUM` for one year (USD 100). Same key → same purchase; a new key while pending → 409; no key → 400.

Tests: `payment.test.js`, `membership.test.js` check the mocks against the contract.

---

## 7. Decisions and open questions

| # | Topic | Status |
|---|---|---|
| 1 | "Cancel booking" on the Cancelled state | **Open**, asked Ngọc Tài, waiting for an answer |
| 2 | Signed out after Stripe | **Accepted for now**, final fix in #40 |
| 3 | "Try again" for an expired booking | **Decided** |

1. **"Cancel booking" on the Cancelled state (wireframe §07, state 4). Open.** The contract has no call to cancel a
   DRAFT order (`POST /orders/{orderId}/cancel` is for a booking PP has accepted). Proposal: the button clears the
   draft and returns to the room page; the DRAFT order expires by itself at `expiresAt`. Asked Ngọc Tài; this
   section is updated when he answers.
2. **Signed out after Stripe. Accepted for now.** Tokens are in memory only, so the result page asks the customer to
   sign in again; the guard then brings them back to `/payment/result?orderId=…`, and the page reads the order as
   usual. Nothing is lost: the draft is in sessionStorage and the payment result is on the backend (agreed on
   PR #47). Card #40 decides where the refresh token is kept; only `authStore` and `refreshSession()` change then.
3. **"Try again" for an expired booking. Decided.** A booking becomes FAILED only when the Stripe page expires,
   which is when the quote expires, so a new attempt would get `409 ORDER_EXPIRED`.
   - On the Failed state, the page compares the order's `expiresAt` with the current time. If it has passed, it
     shows "Your price hold has expired." and **Back to room** instead of **Try again**.
   - If **Try again** still gets `409 ORDER_EXPIRED` (e.g. the device clock is wrong), the page shows the same
     message and **Back to room**.
   - Premium is not affected: its price is fixed and has no quote to expire, so **Try again** always shows.
