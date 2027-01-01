# Payment and Premium pages — components and API calls (#43)

**Card:** #43 · **Owner:** Edward · **Reviewer:** Nhật Anh
**Sources:** FE Payment component diagram (`docs/diagram/m1_diagram/FE docs/FE-component-diagrams.md` §4), API contract
(External 7b; Internal 5a, 7j), wireframes §07 Payments and §10 Premium membership (`docs/ui-ux/sections/`).
**Mocks:** `frontend/src/mocks/handlers/payment.js`, `frontend/src/mocks/handlers/membership.js`.

This is the plan the pages are built from in Sprint 3. Each page lists its components by layer, the API calls it
makes, what it reads or writes in Shared state, and the states the wireframe shows.

---

## 1. Pages at a glance

Every URL has one thin page in `src/pages/` that composes module components (frontend README, PR #47).
A module exports components, never pages, and never imports another module (FE-M02).

| Page (`src/pages/`) | Route | Composes | Wireframe | API calls |
|---|---|---|---|---|
| **PaymentPage** | `/payment` | `PaymentCheckout` (Payment), booking mode | §07 frame 1 | `POST /payments` |
| **PaymentResultPage** | `/payment/result?orderId=…[&cancelled=true]` | `PaymentResult` (Payment) | §07 frame 2 | `GET /orders/{orderId}`, `POST /payments` (retry) |
| **PremiumPage** | `/premium` | `MembershipPlans` (Membership) | §10 frames 1, 3, 5 | `GET /subscriptions/me` |
| **PremiumCheckoutPage** *(new)* | `/premium/checkout[?resume=true]` | `PaymentCheckout` (Payment), Premium mode, with `PREMIUM_PLAN` from Membership as a prop | §10 frame 2 | `POST /subscriptions` |
| **PremiumResultPage** | `/premium/result[?cancelled=true]` | `PremiumResult` (Membership) | §10 frame 4 | `GET /subscriptions/me` |

- The two result routes are fixed by the contract: Stripe sends the browser back to them.
- `/premium/checkout` is a frontend-only route. Its page puts the same **PaymentCheckout** in Premium mode and passes it
  the plan, so one Payment module serves both purchases (FE Trace 2) without Payment importing Membership.
- The Premium result belongs to **Membership** (note 1 on the Payment sheet), because it reads
  `GET /subscriptions/me`, not an order. Its retry buttons only **link** to `/premium/checkout` (§5.3), so
  Membership never calls the Payment module.
- **Name on the diagram:** the FE Payment component diagram calls the checkout UI "PaymentPage". In code that
  component is `PaymentCheckout`, and `PaymentPage` is the route page that shows it. To align when the diagram is
  next updated (ARCH-D06).

---

## 2. Components

### 2.1 Payment module (exports `PaymentCheckout`, `PaymentResult`)

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **PaymentCheckout** | Checkout: order summary, price-hold time, "Pay with Stripe". Props: `mode` (`booking` / `premium`), `plan` (Premium mode) | PaymentPage, PremiumCheckoutPage |
| UI | **OrderSummary** | Provider, room, dates, rooms, guests, total (booking) · plan, price, validity (Premium) | PaymentCheckout, PaymentResult |
| UI | **PaymentResult** | Picks the result state (§4) from `usePaymentStatus` and shows it in `ResultStatePanel` | PaymentResultPage |
| Hook | **usePaymentCheckout** | Reads the booking draft (Shared state) or uses the `plan` prop; keeps the Idempotency-Key; calls the service; sends the browser to `checkoutUrl` | PaymentCheckout, PaymentResult (booking retry buttons) |
| Hook | **usePaymentStatus** | Reads `orderId` and `cancelled` from the URL; polls on the schedule (§3.3); clears the draft on SUCCEEDED | PaymentResult |
| Service | **paymentCheckoutService** | `POST /payments` or `POST /subscriptions` with the Idempotency-Key; then the redirect | usePaymentCheckout |
| Service | **paymentStatusService** | `GET /orders/{orderId}` | usePaymentStatus |

### 2.2 Membership module (exports `MembershipPlans`, `PremiumResult`, `MembershipCard`, `MembershipBadge`, `PREMIUM_PLAN`)

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **MembershipPlans** | Plans (Standard / Premium), the banner for each state (§5.1); "Buy Premium" links to `/premium/checkout` | PremiumPage |
| UI | **PlanCard** | One plan with its features and "Current plan" mark | MembershipPlans |
| UI | **PremiumResult** | Picks the result state (§4) from `usePremiumStatus`; on success "Premium activated · active until [date]"; retry buttons link to `/premium/checkout` | PremiumResultPage |
| Hook | **useMembership** | `GET /subscriptions/me`; **writes membership status to Shared state** (the only writer) | MembershipPlans, PremiumResult, MembershipCard and MembershipBadge (#44) |
| Hook | **usePremiumStatus** | Polls `GET /subscriptions/me` while `lastPurchase.purchaseStatus` is `PENDING_PAYMENT` (same schedule as §3.3) | PremiumResult |
| Service | **membershipService** | `GET /subscriptions/me` | useMembership, usePremiumStatus |
| Constant | **PREMIUM_PLAN** | `{ name, price: { amount: 10000, currency: "USD" }, validityMonths: 12 }` | PremiumCheckoutPage passes it to PaymentCheckout |

### 2.3 Common UI used

`Button`, `Label` (exist). New, in `src/shared/ui/` (FE-M01), because **both** result pages use them and the Payment
and Membership modules may not import each other:
- **`ResultStatePanel`**: one of the 5 result states (§4); the title, message, summary and buttons come as props.
- **`Spinner`** for "Confirming your payment…", and **`ErrorBox`** (red outline) for errors: the shared error box from #61, not a second one (naming audit, 15 Dec).
- The polling schedule (§3.3) is the same for both, so it is one small shared hook, **`usePolling`**, in
  `src/shared/hooks/`: `usePaymentStatus` and `usePremiumStatus` each pass it their own fetch.

### 2.4 Shared state

| Store | Read by | Written by |
|---|---|---|
| `bookingDraftStore` | usePaymentCheckout | Booking writes (`useBookingQuote`, #45); **usePaymentStatus clears it on SUCCEEDED** only (FP5) |
| `membershipStore` | Event (the upgrade message on `/events`), `MembershipCard` on the profile page, the header badge | **useMembership** only |
| `premiumPurchaseStore` | **usePremiumStatus** on `/premium/result`: shows a result only for the purchase this tab started; another one gives the `unknown` state ("We can't show the result of this purchase here", contract 5a) | **usePaymentCheckout** only, on `201` from `POST /subscriptions` |

The draft written by #45 holds `orderId`, `subtotal`, `discount`, `total`, `expiresAt`, a copy of the stay for
**OrderSummary** (`providerName`, `roomName`, `checkIn`, `checkOut`, `nights`, `quantity`, `adults`, `children`) and
**`roomLink`**, the room page's path and query. **Back to room** opens `roomLink` as it is, because the room page
needs the city and dates in its link (asked on PR #61).

**No `RequirePremium` guard.** A Standard customer who opens `/events` sees the upgrade message on that page, as in
wireframe §09 (#64, question 8). No route needs the guard, so it was removed.
The backend checks Premium on every call.

The Idempotency-Key is **not** Shared state. It is private to the Payment module and kept in sessionStorage under
`payment.attempt.<orderId>` (or `payment.attempt.premium`), because "Back to payment" must resend the same key after
the browser has been to Stripe and back (a full page load).

`premiumPurchaseStore` and the `payment.attempt.*` keys are in sessionStorage too, so both empty themselves on sign
in, sign out and account switch (`resetOnSessionChange`, #44 §2.3): the next customer on the tab never sees them.

---

## 3. Booking payment

### 3.1 Payment checkout — `/payment` (wireframe §07 frame 1)

1. **usePaymentCheckout** reads the booking draft (`orderId`, totals, `expiresAt`, `roomLink`; §2.4).
   - No draft (e.g. a new tab): show "Your booking has expired. Please choose the room again." and **Back to search**
     (without a draft there is no room link).
2. The page shows **OrderSummary** and "Price held until [hh:mm] (15 minutes)" from `expiresAt`.
3. **Pay with Stripe** → `paymentCheckoutService.pay(orderId, key)`:

```
POST /payments
Idempotency-Key: <uuid, new for this attempt>
{ "orderId": "…" }
→ 201 { orderId, paymentStatus: "PENDING", amount, checkoutUrl, checkoutExpiresAt }
```

4. The service sends the browser to `checkoutUrl` (`browserNavigation.leaveTo`, which calls `window.location.assign`).
   The card is entered only on Stripe's page. The hook first checks the address: only `https:` (or our own site, which
   the mocks use) is opened. Anything else (`http:`, `javascript:`) shows "The payment page address isn't secure, so we
   didn't open it. Try again later." and the button works again (PR #109 review).

| Error | Shown as |
|---|---|
| `409 ORDER_EXPIRED` | "This price hold has expired. Please choose the room again." + **Back to room** |
| `409 ALREADY_PAID` | Go to the result page for this order (it shows the success state) |
| `409 PAYMENT_IN_PROGRESS` | Resend with the stored key (opens the same Stripe page) |
| `404 ORDER_NOT_FOUND` | "We couldn't find this booking." + **Back to search** |
| `502 PAYMENT_GATEWAY_UNAVAILABLE` | "The payment service is not responding. Try again." **Try again** resends with the **same** key (#33 §4.4) |
| `503 AUTH_DEPENDENCY_UNAVAILABLE` (the sign-in service was busy, e.g. while the expired token was renewed) | "Can't reach the payment service. Try again." Nothing was started with the new key, so the key of the open payment is put back: **Try again** opens its Stripe page (Nhật Anh, #86, 29 Dec). Premium the same |
| `NETWORK_ERROR` / other 5xx | "Can't reach the payment service. Try again." (same key) |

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
- Stops as soon as `paymentStatus` is `SUCCEEDED` or `FAILED`, or on a 4xx that will not change (e.g. 404).
- Keeps asking after a server or network error, and after `408` or `429`, which pass. After a `429` it waits at least
  the `Retry-After` seconds (PR #109 review).
- **Pauses while the tab is hidden** (`visibilitychange`), and asks **once** when the tab is shown again.
- With `cancelled=true` it asks **once** (no schedule): the customer left Stripe's page, so nothing is on its way. While it
  waits the page says "Checking your payment…". `SUCCEEDED`, `FAILED`, `NOT_STARTED` and `404` show their usual
  states; only `PENDING` shows state 4. **Check again** on state 4 asks once more. The Premium result does the same with
  `GET /subscriptions/me`.
- After 2 minutes it stops and shows state 5 with **Check again** (which asks once and restarts the schedule).

### 3.4 Retry buttons (`usePaymentCheckout`)

| Button | State | Key | Result |
|---|---|---|---|
| **Back to payment** | 4 Left Stripe's page, booking only while the price hold lasts (`expiresAt` in the future) | **same** key | The same open Stripe page. Once the hold is over the button is left out: Stripe's page has closed too (`409 ORDER_EXPIRED`), contract 7b "The quote ran out" |
| **Check again** | 4 Left Stripe's page | — | Asks the backend once more; a payment that has arrived shows as state 2 |
| **Try again** | 3 Failed | **new** key | A new attempt. For a booking, shown only while `expiresAt` is in the future (decision 3, §7) |
| **Back to room** | 4 Left Stripe's page | — | Opens `bookingDraft.roomLink`; the draft stays until it expires |
| **Cancel booking** | 4 Left Stripe's page | — | Clears the draft and opens the room page (`roomLink`, read before clearing); no backend call (decision 1, §7) |

---

## 4. The five result states (both result pages, shown with the shared `ResultStatePanel`)

| # | State | When | Shows | Buttons |
|---|---|---|---|---|
| 1 | Processing | `PENDING` / `PENDING_PAYMENT`, < 2 min | Spinner, "Confirming your payment… This can take a few seconds." | — |
| 2 | Success | `SUCCEEDED` / `PAID` | Booking: "Payment received. Booking request sent to the hotel. You'll get a notification when the hotel confirms." + summary · Premium: "Premium activated · active until [date]" | **View my bookings** · **Go to events** |
| 3 | Failed | `FAILED` | Red alert "Payment failed" with the reason in plain words, and the exact `failureReason` in small text (CP-MONEY-M01). A card reported lost, stolen or used for fraud only shows `card_declined`, as Stripe asks. Booking past `expiresAt`: also "Your price hold has expired." | **Try again** · booking past `expiresAt`: **Back to room** instead |
| 4 | Left Stripe's page | `cancelled=true` and the backend still answers `PENDING` / `PENDING_PAYMENT` (until it answers: "Checking your payment…") | "You left the payment page. We haven't received a payment for this booking yet." (Premium: "…for your Premium yet.") + summary. It never says "Nothing was charged": the payment may be one Stripe has not reported yet. Booking with the price hold over: "… Your price hold has expired." | **Back to payment** (only while the hold lasts), **Check again**, **Back to room**, **Cancel booking** (booking) · **Back to payment** (Premium: links to `/premium/checkout`, §5.3), **Check again** |
| 5 | Still processing | still pending after 2 min | "We're still confirming your payment." | **Check again** |

**`NOT_STARTED`** (a booking's result link was opened before paying): the page does not poll. It shows "This booking has not been paid yet." and **Go to payment**, which opens `/payment`.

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

The "Premium is required to view regional events" message is shown on `/events` itself (#46, `UpgradePrompt`), with
a link here; this page has no extra banner for it (§2.4).

### 5.2 Premium checkout — `/premium/checkout` (wireframe §10 frame 2)

**PremiumCheckoutPage** shows `PaymentCheckout` in Premium mode, with `PREMIUM_PLAN` from Membership as a prop:
plan "Premium membership", "$100 / year", "valid 12 months", total $100. The label comes from the price in US cents
(`{ amount: 10000, currency: 'USD' }`), so the two always agree.

```
POST /subscriptions
Idempotency-Key: <uuid>
(no body — the price is fixed)
→ 201 { subscriptionId, purchaseStatus: "PENDING_PAYMENT", checkoutUrl, checkoutExpiresAt }
→ 409 PAYMENT_IN_PROGRESS (another purchase can still be paid)
→ 502 PAYMENT_GATEWAY_UNAVAILABLE (Stripe not reachable)
```

| Error | Shown as |
|---|---|
| `409 PAYMENT_IN_PROGRESS`, key stored (`payment.attempt.premium`) | Resend with that key: it opens the same Stripe page |
| `409 PAYMENT_IN_PROGRESS`, no stored key (e.g. the tab was closed) | "A Premium purchase is already in progress. Try again in a few minutes." The old purchase stops blocking once it can no longer be paid: its Stripe page has expired, or, without a page, after 35 minutes (#33 §4.5, #34 §4.2) |
| `502 PAYMENT_GATEWAY_UNAVAILABLE` | "The payment service is not responding. Try again." **Try again** resends with the **same** key (#33 §4.4) |
| `NETWORK_ERROR` / other 5xx | "Can't reach the payment service. Try again." (same key) |

### 5.3 Premium result — `/premium/result` (wireframe §10 frame 4)

```
GET /subscriptions/me
→ 200 { membershipTier, activeFrom, activeTo, pricePaid, paymentRef,
        lastPurchase: { subscriptionId, purchaseStatus: "PENDING_PAYMENT|PAID|FAILED", failureReason } }
```

`usePremiumStatus` polls while `lastPurchase.purchaseStatus` is `PENDING_PAYMENT`, on the schedule in §3.3, and shows
the five states in §4.

**Retry buttons link to the checkout page** instead of calling the Payment module, so Membership never imports
Payment (FE-M02). The Payment module keeps the Premium Idempotency-Key (`payment.attempt.premium`, §2.4):

| Button | Link | What PaymentCheckout does |
|---|---|---|
| **Back to payment** (state 4) | `/premium/checkout?resume=true` | Resends `POST /subscriptions` with the **same** key → the same open Stripe page |
| **Try again** (state 3) | `/premium/checkout` | Shows the checkout; **Pay with Stripe** uses a **new** key |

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
| `mock-order-paid` | 409 `ALREADY_PAID` | `SUCCEEDED` | checkout error → 2 |
| `mock-order-missing` | 404 `ORDER_NOT_FOUND` | 404 `ORDER_NOT_FOUND` | not found |

Same key again → the same `checkoutUrl`; a new key while open → 409 `PAYMENT_IN_PROGRESS`; no key → 400.

**Premium:** starts `STANDARD`. After `POST /subscriptions`, `GET /subscriptions/me` returns `PENDING_PAYMENT` twice,
then `PREMIUM` for one year ($100). Same key → same purchase; a new key while pending → 409; no key → 400.

Buying Premium sends no id, so the case is chosen with `premiumCase` at the top of `membership.js`
(in a test: `setMockPremiumCase()`):

| `premiumCase` | `GET /subscriptions/me` | Shows |
|---|---|---|
| `success` (default) | `PENDING_PAYMENT` × 2, then `PREMIUM` | 1 → 2 |
| `failed` | `PENDING_PAYMENT` × 2, then `FAILED`, `card_declined: insufficient_funds` | 1 → 3 |
| `slow` | always `PENDING_PAYMENT` | 1 → 5 |
| `expired` | `STANDARD` with `activeTo` in the past; after buying again, as `success` | "Expired on [activeTo]" (§5.1) |

Tests: `payment.test.js`, `membership.test.js` check the mocks against the contract.

### 6.1 On the real backend (#133)

The pages call the same paths on the real backend (#79); nothing in the frontend changes between the mocks and the
backend. To click the whole flow through in the Docker stack without a Stripe key, start the backend with the `dev`
profile: it loads the test accounts (`liv.parker@example.com` / `Str0ng!pass`) and its pretend Stripe sends the
browser straight back to the result page and reports the payment 3 seconds later (`backend/README.md`, "Try a payment").

Save this file outside the repo, for example as `compose.dev.yml`, and use its full path. In `infra/`:
`docker compose -f docker-compose.yml -f <full path>/compose.dev.yml up -d --build --wait`

```yaml
services:
  backend:
    environment:
      SPRING_PROFILES_ACTIVE: dev
      # CP_PAYMENT_STUB_OUTCOME: FAILED   # to see a declined card
```

Checked on `dev` (27 Dec), Harborview Single/Twin:

| Case | Calls | Result page |
|---|---|---|
| Paid | `POST /orders` 201 → `POST /payments` 201 → `GET /orders/{orderId}` `PENDING`, then `SUCCEEDED` | 1 → 2 "Payment received" |
| Declined (`CP_PAYMENT_STUB_OUTCOME=FAILED`) | the same, then `FAILED` `card_declined: insufficient_funds` | 1 → 3 "Payment failed", Try again |
| Page expired (made in the database: reason `checkout_expired`, price hold in the past) | `FAILED` `checkout_expired` | 3 "The payment page has expired. Your price hold has expired.", Back to room |
| Back from Stripe with `cancelled=true` (#183) | `GET /orders/{orderId}` once: `PENDING` | 4 "You left the payment page", Back to payment, Check again |
| The same after more than 15 minutes on Stripe's page (#183) | `PENDING` with `expiresAt` in the past | 4 with "Your price hold has expired.", no Back to payment |
| The same after the page expired (28 Dec, Stripe test mode) | `GET /orders/{orderId}` once: `FAILED` `checkout_expired` | 3 "The payment page has expired." |

The normal stack, without `dev`, has no test accounts and sends payments to the real Stripe (keys in `infra/.env`). For test accounts
together with the real Stripe, use the [full setup](../../setup/full-stack.md).

---

## 7. Decisions (were the open questions)

| # | Topic | Status |
|---|---|---|
| 1 | "Cancel booking" on state 4 (left Stripe's page) | **Decided** (Ngọc Tài, 15 Dec) |
| 2 | Signed out after Stripe | **Decided** by #40 (PR #49, merged) |
| 3 | "Try again" for an expired booking | **Decided** |

1. **"Cancel booking" on state 4, left Stripe's page (wireframe §07). Decided.** The contract has no call to cancel a
   DRAFT order (`POST /orders/{orderId}/cancel` is for a booking PP has accepted), and none is needed: state 4 shows only
   while the backend has no payment for the order (`PENDING`), and PP has no booking yet. The button clears the draft and returns to the room page; the DRAFT order
   expires by itself at `expiresAt`.
2. **Signed out after Stripe. Decided by #40.** The refresh token is kept in an HttpOnly cookie (PR #49), so the
   session survives the full page load on the way back from Stripe: on start the app refreshes once from the cookie,
   then the result page reads the order as usual. Only the HTTP library and `authStore` change for this (Sprint 3,
   after the contract sync); the pages here do not.
3. **"Try again" for an expired booking. Decided.** A booking becomes FAILED only when the Stripe page expires,
   which is when the quote expires, so a new attempt would get `409 ORDER_EXPIRED`.
   - On the Failed state, the page compares the order's `expiresAt` with the current time. If it has passed, it
     shows "Your price hold has expired." and **Back to room** instead of **Try again**.
   - If **Try again** still gets `409 ORDER_EXPIRED` (e.g. the device clock is wrong), the page shows the same
     message and **Back to room**.
   - Premium is not affected: its price is fixed and has no quote to expire, so **Try again** always shows.
