# Viva sheet: Edward (Nguyen Vo Truong Toan)

**Read the [core sheet](00-core-study-sheet.md) first**, especially §5 (frontend), §7 (booking and payment) and §11 (quality attributes). This sheet covers only the rows with your name in the contribution sheet (column J). Your big ones are **the Payment component (Figure 10)**, **the wireframes** and **the frontend quality attributes**.

**Your rows at a glance:**

| Row | Task (card) | You were | Point at |
|---|---|---|---|
| J9 | FE component: Payment (#17) | worker | Figure 10, §4.1 |
| J8 | FE container, with Nhật Anh (#15) | worker | Figure 2, §3.1 |
| J13–J14 | All 11 wireframe sections; applying the review fixes (#20) | worker | reference [9] |
| J17 | Write the frontend quality-attribute points (#6) | worker | §6.4 Frontend |
| J10 | Review Nhật Anh's Booking component and his parts of the container (#17, #15) | reviewer | Figure 11, §4.2 |
| J6 | Review the booking and payment tables in the shared ERD (#3, #23) | reviewer | Figure 1 |
| J15 | Review API contract §7 Booking & payment against the FE components (#1) | reviewer | reference [8] |
| J18, J19 | Frontend report parts with Nhật Anh; traces (#18, #19) | worker | §3.1, §4, §6.2, Figures 3–5 |
| J22, J23, J29 | Charter review, DoD, peer review | reviewer | charter, board |

---

## 1. Your component diagram: Payment (J9, Figure 10, report §4.1)

**The boxes** (two screens, two hooks, two services):

| Band | Component | Does | Calls |
|---|---|---|---|
| UI | **PaymentPage** | checkout summary and the "Pay with Stripe" button | — |
| UI | **PaymentResult** | success / processing / failure; uses Button and Label from Common UI | — |
| Hook | **usePaymentCheckout** | gets its input from the booking draft (Shared state) **or** the Premium plan (from Membership), then starts checkout | — |
| Hook | **usePaymentStatus** | reads `orderId` from the URL, polls, clears the draft on success | — |
| Service | **paymentCheckoutService** | asks the backend for a checkout session, then **redirects the browser to Stripe** | `POST /payments` (booking) · `POST /subscriptions` (Premium), with an Idempotency-Key |
| Service | **paymentStatusService** | reads the order's status | `GET /orders/{orderId}` |

The three notes on the sheet:
1. The Premium result page belongs to Membership.
2. The booking is sent to PP only after a successful payment.
3. On failure, show the exact error and keep the draft so "Try again" works.

**The decisions, and the reason for each** (FP1–FP6 in the write-up):
- **FP1, Stripe's hosted page.** Card numbers never touch our code (less PCI scope). Stripe handles 3-D Secure and lets the customer try another card. *Cost:* the customer leaves our app, and the result isn't known when they come back.
- **FP2, one Payment module for bookings and Premium.** Membership hands its plan to `usePaymentCheckout` ("Premium checkout"), so there's one checkout flow, matching the backend, where Premium also pays through Booking & payment. *Cost:* the hook has two kinds of input.
- **FP3, the result page asks the backend; it never trusts the redirect.**
  - It polls `GET /orders/{orderId}` every 2 s for 30 s, then every 5 s, for at most 2 minutes, then shows "Check again".
  - It pauses while the tab is hidden, and with `cancelled=true` it doesn't poll at all.
  - A return link can be faked or arrive before Stripe's webhook.
- **FP4, the Idempotency-Key decides retry or new payment.**
  - "Back to payment" (after leaving Stripe) sends the **same** key, which opens the same Stripe page.
  - "Try again" after a failure sends a **new** key.
  - A new key while a page is still open gets `409 PAYMENT_IN_PROGRESS`.
- **FP5, the draft is cleared only on success.** After a failure, "Try again" works without a new quote, until `expiresAt`. After that, the customer must book again (the backend closes the Stripe page at that time).
- **FP6, the service does the redirect.** "Create the session and go there" is one step of talking to the payment system, so the UI and hook never handle an outside URL. Some teams put it in the hook; both are defensible.

**Questions he is most likely to ask you:**
- **"How does Payment know what to charge?"** It doesn't decide. The draft only holds the `orderId`, and the backend charges the order's total as quoted by PP. The amount on screen is for display only.
- **"Why is `orderId` in the URL and not in Shared state?"** The redirect back from Stripe **reloads the app**, so anything in memory is lost. Stripe returns to `/payment/result?orderId=…`.
- **"After the redirect, how is the customer still signed in?"** See the core sheet's weak spots: the access token is in memory and lost on reload, so the app gets a new session with the refresh token (`POST /auth/refresh`). Exactly where the refresh token is kept is decided in M2.
- **"Where is the Idempotency-Key kept?"** Our plan: `usePaymentCheckout` creates one per attempt and keeps it next to the booking draft in sessionStorage, so it survives the redirect. M1 left the exact place open. **Agree this answer with Nhật Anh before Wednesday.**
- **"Why is the Premium result page in Membership?"** It reads `GET /subscriptions/me` (the membership), not an order, and it is part of the Premium screens.
- **"The customer closes the tab on Stripe's page."** If they paid, Stripe still sends the webhook, and `GET /orders/{orderId}` shows the real status later (also in "My bookings"). If they didn't pay, the page expires and the order stays unpaid.
- **"Show me the dashed lines."** Dashed = supporting calls: Common UI, URL configs, "Clears draft on success", and backend ↔ Stripe (which happens outside the frontend). Solid = the main calls and the browser redirect.

Deep dive: [FE component write-up](../../diagram/m1_diagram/FE%20docs/FE-component-diagrams.md) §4, §5, §7

---

## 2. The frontend container (J8, Figure 2, report §3.1), with Nhật Anh

Know these five parts of the sheet:
1. **The app shell:** main file → Main component → Pages; Route config; Security config (route guards).
2. **12 feature modules** (Auth, Profile, Search, Provider, Room, Booking, Payment, Membership, Event, Notification, Rating, Admin). Each talks to one backend module. Three module-to-module lines: Search → Provider "Open provider", Provider → Room "Open room", Membership → Payment "Premium checkout".
3. **Shared parts in `src/shared/`:** Common UI, URL configs, the HTTP library (Axios), the Socket client, and Shared state (Zustand).
4. **Outside:** the backend (abstract), Google Identity, Stripe.
5. **The "who reads / writes Shared state" table.** The rule is one writer per data group: Auth writes the session, Membership the status, Notification the notices, Booking the draft, and Payment clears it.

**Likely questions:**
- **"Why are there reply arrows on this sheet but not on the backend ones?"** Three of them are **browser redirects** (Stripe → result page, Google → backend, backend → sign-in result page), which are new requests, not answers. The key says arrows show "calls, browser redirects and replies".
- **"The token refresh?"**
  1. On a 401, the HTTP library calls `POST /auth/refresh` **once**, even when several calls fail together.
  2. It saves the new pair in Shared state and retries them all.
  3. `REFRESH_TOKEN_INVALID` means the customer signs in again.
- **"What does red dashed mean?"** Modules that use Shared state. Blue dashed shapes are boundaries; dashed arrows are configuration and route guards.

Deep dive: [FE container write-up](../../diagram/m1_diagram/FE%20docs/CP-frontend-container.md)

---

## 3. The wireframes (J13–J14, card #20)

**What you made:** 11 sections, 37 screens: sign-up, login, search, profile, notifications, bookings, payments, reviews, events, Premium, admin. The PDF has one bookmark per section, plus a separate file for each section in `docs/ui-ux/sections/`.

**The fixes you applied** after three review rounds on 2 Dec (Nhật Anh, Kiếm Minh, Ngọc Tài):
- **Payment:** Stripe's hosted checkout, with a 15-minute "price held until" line, and a **result page with five states**:
  1. **Processing:** "Confirming your payment…" (checking every 2 s, then every 5 s);
  2. **Success:** "Payment received. Booking request sent to the hotel. You'll get a notification when the hotel confirms." (it says *request sent*, not *confirmed*, because the receptionist decides later);
  3. **Failed:** the exact error cause, with "Try again";
  4. **Cancelled on Stripe:** "You left the payment page. Nothing was charged.", with "Back to payment" and "Cancel booking";
  5. **Still processing after 2 minutes:** with "Check again".

  Premium has the same result frames.
- **Sign-in:** a Google button, plus a "Finish signing up with Google" page (phone, country, birthday).
- **Ratings:** no reviewer names, no feedback under Overall, newest reviews first.
- **Search:** a city dropdown and the 4 services agreed with Team 11 (free Wi-Fi, kitchen, washing machine, pets allowed).
- **Wording:** "return payout" instead of "refund"; Australian and Vietnamese sample data (A$ / ₫).
- **Events:** the admin **cancels** rather than deletes; cancelled events are hidden from customers.
- **Profile and reviews:** email, birthday and passport are read-only; up to two feedback options per star group.
- **New screens:** booking details, the price hold, the notifications list, and "cancellation refused".

**Likely questions:**
- **"How do the wireframes match the components?"** Each screen is a page composing modules. The checkout screen is PaymentPage, the result frames are PaymentResult's states, the room page holds BookingPanel, and "My bookings" is BookingTable with three groups.
- **"Why does the success screen not say confirmed?"** Pay first, then book: after payment the booking is only PENDING_APPROVAL until the provider's receptionist decides, and the customer gets a live notification then.

---

## 4. Frontend quality attributes (J17, report §6.4 Frontend)

You wrote **2 advantages and 2 limitations** for each of the 6 attributes. Nhật Anh chose one of each for the report. **Re-read your full draft before Wednesday**, in case he asks "what else did you consider?"

| Attribute | Advantage in the report (and its example) | Limitation in the report (and its example) |
|---|---|---|
| Maintainability | feature folders: checking Booking input means opening `src/modules/booking` → `useBookingForm` | one Zustand store links modules: changing Membership state touches Security config, Event and Profile |
| Extensibility | a new feature is a new module (a wishlist module, with nothing else changed) | `bookingDraft` copies the quote's shape: a new "service fee" touches Booking **and** Payment |
| Resilience | one HTTP library handles failures the same way (a 503 → "temporarily unavailable") | the result depends on webhook timing (PROCESSING, then "Check again" after 2 min) |
| Scalability | server lists stay out of the global store (thousands of providers aren't kept in memory) | no client-side cache: 10,000 users revisiting provider pages all hit the backend again |
| Security | Stripe's hosted page keeps card data away from us (less PCI scope) | the draft in sessionStorage is readable by an XSS script, and no Content Security Policy is specified |
| Performance | search results load in parts (cursor) | the Stripe redirect means leaving and reloading the app |

**Be ready for a follow-up on a limitation:** "So how would you fix it?"
- **No client-side cache:** add a query cache (e.g. a fetch library with stale-while-revalidate) in M2.
- **XSS:** add a Content Security Policy, and keep tokens out of storage.
- **Webhook timing:** the "Check again" button plus "My bookings" already recover it; a WebSocket push of the payment result could replace polling later.

---

## 5. Your reviews (J10, J6, J15)

- **Nhật Anh's Booking component (J10).** You checked BookingPanel, the form and quote hooks, the booking draft in Shared state, My bookings, cancel and details, against contract §7, and approved it. Be able to explain the **hand-off**: `useBookingQuote` writes the draft, then `usePaymentCheckout` reads it, and `usePaymentStatus` clears it on success. That is why the two modules count as "related" (ARCH-D03).
- **Booking and payment tables (J6).** Your feedback was that the lines around the booking tables are crowded. It was noted for the next version, and Team 11's re-layout (v6, Figure 1) ends every line on its key row. Know the four tables you reviewed:

  | Table | One line | Statuses |
  |---|---|---|
  | `booking_order` | our order, holding PP's quote: room, dates, guests, totals, `quote_expires_at`, the property's time zone | DRAFT → PAID → SENT → ACCEPTED / REJECTED (UNKNOWN on a timeout) |
  | `payment_attempt` | one Stripe try, for an order **or** Premium; it keeps the Idempotency-Key, the Stripe session id and the exact `failure_reason` | CREATED, PENDING, UNKNOWN, SUCCEEDED, FAILED |
  | `booking_mirror` | our copy of PP's booking (`booking_ref`, status, `partner_version`) | PENDING_APPROVAL, CONFIRMED, CANCELLED |
  | `return_payout` | the money the provider sends back. `booking_ref` is empty when PP rejected a paid order | PENDING, SUCCEEDED, FAILED |

  The links to PP:
  - **PP Quote → booking_order:** the quote fixes the charged price, and one quote is used by at most one order.
  - **PP Booking → booking_mirror:** our local copy of their booking.
  - Both are **dashed**: we store PP's id as text, with no database foreign key.
- **API contract §7 (J15).** You checked it against the FE Booking and Payment components. The endpoints your module uses, and their errors:
  - `POST /payments` (7b) needs an Idempotency-Key and returns `checkoutUrl`, `PENDING` and `checkoutExpiresAt`. Its errors:
    - `ORDER_NOT_FOUND` (404);
    - `ORDER_EXPIRED` (409: start again with `POST /orders`);
    - `ALREADY_PAID` (409);
    - `PAYMENT_IN_PROGRESS` (409: resend the old key).
  - `GET /orders/{orderId}` (7j) returns the payment status, the exact failure cause and the booking details. Both the result page and the details modal use it.
  - `POST /webhooks/stripe` (7i) is backend only, but you should know it's the only proof of payment.

---

## 6. Report, traces and teamwork (J18, J19, J22, J23)

- **You and Nhật Anh wrote the frontend parts:** §3.1 container, §4 components, §6.2 rationale.
- **Traces:** know **FE Trace 1 (search, book and pay)** and **FE Trace 2 (Premium, then favourite an event)** box by box; both go through your Payment module. One known error in FE Trace 2, step 4: the notice's link opens **our Search page with the event's city** (`/search?cityId=…`), not the Provider module.
- **Charter:** you reviewed it and checked your own rows.
- **Definition of Done:** six checks on every card (see the core sheet).

---

## 7. Self-test (answer out loud, no notes)

1. Point at every box on Figure 10 and say what it does.
2. "Back to payment" vs "Try again": which key does each use, and why?
3. Why does the result page poll instead of trusting Stripe's redirect? Give the exact timing.
4. Why is `orderId` read from the URL?
5. Name the five result states in your wireframe and when each appears.
6. Give one frontend quality attribute, with the point that went in and how you would fix the limitation.
7. What do `ORDER_EXPIRED` and `PAYMENT_IN_PROGRESS` mean, and what should the screen do for each?
8. Walk FE Trace 1 from the search page to the live "confirmed" notice.
