# Customer Portal — Frontend Component Diagrams: design and trade-offs

**Team 12 · Milestone 2 (ARCH-D03 – D06; FE-L01 – L05, FE-M01 – M03)** · Last updated: 2027-01-02
**Sheets:** [`FE-Booking.drawio`](../FE-Booking.drawio) · [`FE-Payment.drawio`](../FE-Payment.drawio) · **First drawn by:** Edward (Payment), Nhật Anh (Booking); updated from the code for Milestone 2. The Milestone 1 version is in [m1_diagram](../../m1_diagram/FE%20docs/FE-component-diagrams.md).
**Related:** [frontend walkthrough](CP-frontend-walkthrough.md) (read first: the story) · [frontend container write-up](CP-frontend-container.md) · [backend component diagrams](../BE%20docs/BE-component-diagrams.md) · [API contract — internal](../../../api-contract/Team12_API_Contract_Internal.md)

This page explains **why** the two frontend component diagrams look the way they do: what each component is for, the choices made, and what they cost. It uses the same pattern as the backend page:
- **Choice:** what was done.
- **Why:** the reason, with the requirement ID where there is one.
- **Trade-off:** what it costs.

---

## Contents

- [1. Why Booking and Payment](#1-why-booking-and-payment)
- [2. Rules both diagrams follow](#2-rules-both-diagrams-follow)
- [3. Booking module](#3-booking-module)
- [4. Payment module](#4-payment-module)
- [5. How the two modules work together](#5-how-the-two-modules-work-together)
- [6. How the diagrams meet the requirements](#6-how-the-diagrams-meet-the-requirements)
- [7. Questions the lecturer may ask](#7-questions-the-lecturer-may-ask)
- [8. Changes since Milestone 1](#8-changes-since-milestone-1)

---

## 1. Why Booking and Payment

ARCH-D03: *"for modularized components, select two related business-domain components or one business domain and one reusable component."* Our frontend is Medium (modularized components), so we picked **two related business-domain modules**: Booking and Payment.

**Why these two:**
- **They are related.** Booking creates the draft order, and Payment pays for it. They hand over through the **booking draft** in Shared state.
- **They match the backend.** Both talk to the backend's *Booking & payment* module, which is backend component diagram 1, so the lecturer can follow one purchase through all four sheets: FE Booking → FE Payment → BE Booking & payment → PP.
- **They show everything the frontend does:**
  - the layered structure;
  - Shared state in both directions (write, read, clear);
  - Common UI;
  - an external system (Stripe) reached by a redirect;
  - a second use (buying Premium) of the same module.

**Not chosen:**
- **Auth:** interesting (Google), but on its own.
- **Search:** simple read-only calls.
- **Notification:** mostly socket handling.

---

## 2. Rules both diagrams follow

- **Bands UI / HOOK / SERVICE** inside the module boundary (`modules/booking`, `modules/payment/`): UI renders, hooks coordinate, services call the API (FE-L01 – L04, FE-M03).
- **Shared parts sit outside the module**, in `src/shared`: Shared state (Zustand), URL configs, the HTTP library, and Common UI (FE-L05, FE-S02, FE-S03, FE-M01).
- **Pages compose the module.** The pale-blue *Pages* box [Related component group] shows where the module is used. Pages also put modules together: a module never imports another module.
- **Other containers are abstract (ARCH-D04):** the Customer Portal backend [Container: Spring Boot 4.2 / Java 25] "REST API", and Stripe [External payment sandbox] "Hosted checkout page".
- **Every box:** Name / [kind: technology] / what it does. Every line has a purpose label. Lines that leave the frontend name the protocol: "REST, HTTPS / JSON with token" and "Browser goes to Stripe (checkoutUrl)" (ARCH-D05).
- **Tags:** both modules are on `dev`. The tag on a service shows the state of the **backend endpoint** it calls: all of them are on `dev` too (2 January 2027).
- **One title and key per sheet,** with the same names as the container and backend sheets (ARCH-D06).

---

## 3. Booking module

### 3.1 Purpose

Everything a customer does with bookings before and after paying:
- choose dates, rooms and guests, and get PP's price;
- see "my bookings" in three groups;
- open one booking's details;
- ask to cancel.

### 3.2 Components

The sheet groups the components **by page**. The thick pink dashed boxes are component groups, and the thick blue dashed boxes are sub-groups.

| Group | Band | Component [technology] | Does | Endpoint |
|---|---|---|---|---|
| **Booking Request** (room detail page) | UI | **BookingPanel** [React (JSX), Tailwind CSS] | Dates, rooms, guests, price, pay button; with `Stepper` and `PriceSummary`. Asks the customer to sign in first when there is no session ("Read session" ← Shared state) | — |
| | Hook | **useBookingForm** [React hooks] | Form values, input rules, number of nights | — |
| | Hook | **useBookingQuote** [React hooks] | Gets the price, saves the booking draft ("Write booking draft" → Shared state) | — |
| | Hook | **useCountdown** [React hooks] | Time left on the price, until `expiresAt` | — |
| | Service | **bookingQuoteService** [JavaScript] | Price and draft order | `POST /orders`: PP's quote + a DRAFT order (`orderId`, subtotal / discount / total in USD cents, `expiresAt`) · on `dev` |
| **My Bookings · Booking Table** (my bookings page) | UI | **BookingTable** | Three groups: pending and active, not reviewed, past | — |
| | Hook | **useMyBookings** | Loads the groups; loads again when a booking notice arrives ("Read booking notices" ← Shared state) | — |
| | Service | **myBookingsService** | List my bookings | `GET /bookings/me` · on `dev` |
| **My Bookings · Booking Card** | UI | **BookingCard** | One booking: status, payout and actions | — |
| | UI | **BookingDetail** | Window with the full booking ("Opens" from BookingCard) | — |
| | Hook | **useCancelBooking** | Sends the cancel request; keeps the error | — |
| | Hook | **useBookingDetails** | Loads one booking's details; loads again when a notice about this booking arrives ("Read booking notices" ← Shared state) | — |
| | Service | **bookingCancelService** | Ask to cancel | `POST /orders/{orderId}/cancel` (202 REQUESTED) · on `dev` |
| | Service | **bookingDetailService** | One booking | `GET /orders/{orderId}` · on `dev` |

All UI components use the **Common UI and helpers** box (Button, Label, ErrorBox, dates and money).

All four services → **HTTP library** "Uses transport" (the dots show lines merging), and they read their paths from **URL configs**. HTTP library → backend "REST, HTTPS / JSON with token".

### 3.3 Design decisions

**FB1 — Components grouped by page**
- **Choice:** the module is split into *Booking Request* (on the room detail page) and *My Bookings*. My Bookings is split again into *Booking Table* and *Booking Card*.
- **Why:**
  - each page's components sit together;
  - the reader sees which hook and service serve which screen.
- **Trade-off:** the sheet has more boundaries to read, so the key explains the thick dashed boxes.

**FB2 — Three small hooks for the booking form**
- **Choice:**
  - `useBookingForm` keeps the form: values, rules (e.g. rooms ≤ guests) and the number of nights;
  - `useBookingQuote` calls the backend and saves the draft;
  - `useCountdown` shows how long PP still holds the price.
- **Why:** form logic can be tested and reused without a network call, and the quote logic doesn't care how the form looks.
- **Trade-off:** BookingPanel uses three hooks, shown with a merge dot.

**FB3 — The booking draft lives in Shared state**
- **Choice:** after `POST /orders`, `useBookingQuote` writes the draft (`orderId`, totals, `expiresAt`) to Shared state, where Payment reads it.
- **Why:**
  - Booking and Payment are separate modules on separate pages;
  - Shared state is the hand-off without coupling the two modules' code (FE-L05).
- **Trade-off:**
  - the draft is global state that must be cleared (Payment clears it on success);
  - it must survive the trip to Stripe, so it is kept in `sessionStorage`, only for this tab;
  - it holds a copy of the stay only for display. The order itself is safe on the backend.

**FB4 — The server sorts the bookings into groups**
- **Choice:** `useMyBookings` shows the three groups that `GET /bookings/me` returns. It doesn't work them out itself.
- **Why:**
  - the rules ("stay has started", "has a review") need PP's status, the property's time zone and review data, which the backend has;
  - the frontend can't get them wrong.
- **Trade-off:** changing how the groups work is a backend change.

**FB5 — "My bookings" loads again when a booking notice arrives**
- **Choice:** `useMyBookings` reads booking notices from Shared state and reloads the list when one arrives.
- **Why:**
  - the receptionist's decision comes later, as a live notification (CP-MONEY-S01 / M02);
  - the list updates without polling.
- **Trade-off:** the list depends on the Notification module filling Shared state, and on the socket being connected.

**FB6 — The detail window loads fresh data**
- **Choice:** BookingDetail → `useBookingDetails` → `GET /orders/{orderId}`, instead of reusing the row from the list.
- **Why:** it shows the latest status, the payment status and the exact failure cause, which the list doesn't carry. The same endpoint also serves the payment result page.
- **While it is open:** a notice about this booking loads it again, so the window never shows an old status.
- **Trade-off:** one more request each time the window opens.

**FB7 — Cancel keeps its error**
- **Choice:** `useCancelBooking` sends `POST /orders/{orderId}/cancel` and keeps the error.
- **Why:**
  - the backend refuses a cancel after the first stay day in the property's time zone, and the card must show why;
  - an accepted cancel is only REQUESTED (202), and the final result comes later as an outcome notification.
- **Trade-off:** the card shows "cancellation requested" until the notification arrives.

### 3.4 Lines as drawn

| From → to | Label |
|---|---|
| Pages → BookingPanel · Pages → BookingTable | Composes |
| BookingPanel → useBookingForm / useBookingQuote / useCountdown | Uses |
| BookingPanel → Shared state | Read session |
| BookingPanel → Common UI and helpers | Uses UI and formats (all UI components) |
| useBookingQuote → bookingQuoteService | Call API services |
| useBookingQuote → Shared state | Write booking draft |
| BookingTable → BookingCard | Renders |
| BookingTable → useMyBookings | Uses |
| useMyBookings → myBookingsService | Call API services |
| useMyBookings / useBookingDetails → Shared state | Read booking notices |
| BookingCard → BookingDetail | Opens |
| BookingCard → useCancelBooking · BookingDetail → useBookingDetails | Uses |
| useCancelBooking → bookingCancelService · useBookingDetails → bookingDetailService | Call API services |
| services → URL configs | Read API paths |
| services → HTTP library | Uses transport |
| HTTP library → Customer Portal backend | REST, HTTPS / JSON with token |

---

## 4. Payment module

### 4.1 Purpose

Pay for something, either a booking or the Premium plan, on Stripe's hosted checkout page, then show the result of a booking payment: paid, processing, or failed with the cause. All amounts are in USD.

### 4.2 Components

| Band | Component [technology] | Does | Endpoint / target |
|---|---|---|---|
| UI | **PaymentCheckout** [React (JSX), Tailwind CSS] | What you pay and the pay button; one checkout for a booking and for Premium. With `OrderSummary` and `CheckoutError` | — |
| UI | **PaymentResult** [React (JSX), Tailwind CSS] | Paid, processing, or failed with the cause; "Try again" starts a new payment | — |
| Hook | **usePaymentCheckout** [React hooks] | Starts the payment, sends the browser to Stripe, explains each error. Without an `orderId` it buys Premium | — |
| Hook | **usePaymentStatus** [React hooks] | Reads `orderId` from the URL and asks for the order until it is settled (only once after `cancelled=true`); clears the draft when it is paid | — |
| Service | **paymentCheckoutService** [JavaScript] | Asks for the checkout session, then sends the browser to Stripe | `POST /payments` (booking) · `POST /subscriptions` (Premium), with an Idempotency-Key · on `dev` |
| Service | **paymentAttempt** [Browser sessionStorage] | Keeps the Idempotency-Key of each payment | — |
| Service | **paymentStatusService** [JavaScript] | Gets the order with its payment status | `GET /orders/{orderId}` · on `dev` |
| Outside | **Pages** | `PaymentPage` and `PremiumCheckoutPage` show PaymentCheckout; `PaymentResultPage` shows PaymentResult. The Premium page reads the plan from Membership and passes it on | — |
| Outside | **Membership module** [Feature module] | The Premium plan (USD 100 a year) and the Premium result page | `GET /subscriptions/me` |

The **Notes** on the sheet:
1. The Premium result page belongs to Membership.
2. The booking goes to the Provider Portal only after a successful payment.
3. When a payment fails, the page shows the exact cause, and "Try again" starts a new payment for the same order.
4. All amounts are in USD.
5. PaymentCheckout, PaymentResult and usePaymentStatus also read the draft from Shared state for the summary, and "Cancel booking" on the result page clears it. This is a note and not a line, to keep the sheet readable.

### 4.3 Design decisions

**FP1 — Hosted checkout: the frontend never sees a card**
- **Choice:** paymentCheckoutService asks the backend for a checkout session, gets back `checkoutUrl`, and sends the browser to Stripe. On the sheet, the backend ↔ Stripe lines "Creates checkout session" and "Sends payment webhook" are dashed.
- **Why:**
  - card details never touch our code;
  - Stripe handles 3-D Secure and lets the customer try another card;
  - there's no card form to build or secure.
- **Trade-off:** the customer leaves our app, and the result isn't known when they come back (FP3).

**FP2 — One Payment module for both bookings and Premium**
- **Choice:** Membership doesn't build its own checkout. The Premium checkout page reads the plan from Membership and gives it to **PaymentCheckout**. Without an `orderId`, `usePaymentCheckout` buys Premium.
- **Why:**
  - one checkout flow and one result logic;
  - this matches the backend, where Premium also pays through Booking & payment.
- **Trade-off:** `usePaymentCheckout` has two cases (an order or Premium), and the Premium result page lives in Membership (note 1), because it reads `GET /subscriptions/me` instead of an order. The id of the purchase is handed over in Shared state (`premiumPurchase`), so the result page shows only this purchase.

**FP3 — The result page asks the backend; it doesn't trust the redirect**
- **Choice:** PaymentResult → `usePaymentStatus` reads `orderId` from `/payment/result?orderId=…` and asks `GET /orders/{orderId}` until `paymentStatus` is final:
  - every 2 s for 30 s, then every 5 s, for at most 2 min;
  - then it stops and shows "Check again";
  - it pauses while the tab is hidden;
  - with `cancelled=true` it asks only once, because nobody is paying; "Check again" asks again.
- **Why:** only Stripe's signed webhook settles a payment, on the backend. A return link can be faked or arrive before the webhook.
- **Trade-off:** the customer sees "processing" for a few seconds, and polling adds requests (capped by the schedule).

**FP4 — The Idempotency-Key decides retry or new payment**
- **Choice:**
  - "Back to payment" (after `cancelled=true`) resends with the **same** key, which opens the same Stripe page;
  - "Try again" after FAILED uses a **new** key;
  - when the answer was lost (the network failed), "Try again" sends the **same** key.
- **How:** `paymentAttempt` saves the key in `sessionStorage` **before** the call, so a lost answer can be asked for again.
- **Why:** a double click or retry never charges twice. A new key while a page is still open gets `409 PAYMENT_IN_PROGRESS`; the hook then goes on with the old key. When the backend refuses a request before anything started (a 4xx, or 503 `AUTH_DEPENDENCY_UNAVAILABLE`), the new key is dropped and the old one counts again.
- **Trade-off:** the key must be kept as long as the payment can be tried again, and forgotten when it is paid or the account changes.

**FP5 — The draft is cleared on success, and kept on failure**
- **Choice:** `usePaymentStatus` clears the booking draft from Shared state when the payment SUCCEEDS (note 3). It is also cleared when the customer presses "Cancel booking" after leaving Stripe's page, and when the account changes.
- **Why:** after a failure, the draft is still there, so "Try again" works without a new quote, while the quote is still valid.
- **Trade-off:**
  - if the quote's `expiresAt` passes, "Try again" no longer works (the backend closes the Stripe page at that time). The page says "This price hold has expired" and links back to the room.

**FP6 — The service does the redirect**
- **Choice:** the redirect to Stripe is drawn from paymentCheckoutService.
- **Why:** "create the session and go there" is one step of talking to the payment system, so the UI and the hook never handle a URL from outside.
- **Trade-off:** a redirect is navigation, not an API call. Some teams put it in the hook. Either is defensible; the sheet keeps it with the service.

### 4.4 Lines as drawn

| From → to | Label | Style |
|---|---|---|
| Pages → PaymentCheckout · Pages → PaymentResult | Composes | solid |
| Pages → Membership module | Reads the plan | solid |
| PaymentCheckout → usePaymentCheckout · PaymentResult → usePaymentStatus | Uses | solid |
| PaymentResult → usePaymentCheckout | Try again | solid |
| usePaymentCheckout → paymentCheckoutService · usePaymentStatus → paymentStatusService | Calls API service | solid |
| usePaymentCheckout → paymentAttempt | Saves key | solid |
| usePaymentStatus → paymentAttempt | Forgets key | solid |
| usePaymentCheckout → Shared state | Reads the draft, saves the Premium purchase | solid |
| usePaymentStatus → Shared state | Clears the draft when paid | dashed |
| PaymentResult → Common UI and helpers | Uses UI and polling | dashed |
| paymentCheckoutService → URL configs | Reads API paths | dashed |
| paymentCheckoutService / paymentStatusService → HTTP library | Uses transport | solid |
| paymentCheckoutService → Stripe | Browser goes to Stripe (checkoutUrl) | solid |
| Stripe → Pages | Returns the browser to the result page | solid |
| HTTP library → Customer Portal backend | REST, HTTPS / JSON with token | solid |
| Customer Portal backend → Stripe | Creates checkout session | dashed |
| Stripe → Customer Portal backend | Sends payment webhook | dashed |

The key: solid arrows are the main calls and the browser redirects. Dashed arrows are supporting calls (the UI kit, configuration, clearing the draft) and the backend ↔ Stripe calls.

---

## 5. How the two modules work together

1. **Booking (room detail page):**
   - useBookingQuote → bookingQuoteService → `POST /orders`;
   - the backend gets PP's quote and returns a DRAFT order;
   - useBookingQuote **writes the draft** to Shared state.
2. **Payment (checkout page):**
   - usePaymentCheckout **reads the draft**;
   - paymentCheckoutService → `POST /payments` → `checkoutUrl` → redirect to Stripe.
3. **Stripe → backend:** the webhook settles the payment. Only then does the backend send `booking.create` to PP (note 2).
4. **Payment (result page):**
   - usePaymentStatus → `GET /orders/{orderId}`;
   - on success it **clears the draft**;
   - on failure it shows the exact cause and keeps the draft (note 3).
5. **Booking (my bookings):**
   - the booking appears in *Pending*;
   - when PP confirms, a live notice arrives, useMyBookings reloads, and the status changes.

---

## 6. How the diagrams meet the requirements

| Requirement | Where it shows |
|---|---|
| ARCH-D03: two related business-domain components (modularized) | Booking and Payment, linked by the booking draft (§1, §5) |
| ARCH-D04: other containers abstract | Backend "REST API" and Stripe "Hosted checkout page" have no internals |
| ARCH-D05: responsibilities, technology, protocols | Every box is name / [kind: technology] / job; "REST, HTTPS / JSON with token", "Browser goes to Stripe" |
| ARCH-D06: consistent | Names match the FE Container and the backend sheets; each sheet has a title and key |
| FE-L01 – L04: UI, hook and service layers | The UI / HOOK / SERVICE bands; no UI box calls a service or the HTTP library |
| FE-L05: global state in its own layer | Shared state (Zustand) in `src/shared`; each store is read through its own hook |
| FE-S02: config outside the layers | URL configs "API paths and routes" |
| FE-S03: one REST helper used by every service | HTTP library (Axios); every service → "Uses transport" |
| FE-M01: configurable common UI | "Common UI and helpers" on both sheets, used by all UI components |
| FE-M02 / M03: package per component, layers kept inside | Each module folder (`modules/booking`, `modules/payment/`) keeps its UI, hook and service files separate |

---

## 7. Questions the lecturer may ask

**Why do Booking and Payment count as "related" components?**
Booking creates the draft order and Payment pays for it. They share the booking draft in Shared state, and both are served by the same backend module (§1, §5).

**Where is the backend called on these sheets?**
Only from service boxes, through the HTTP library. UI boxes only use hooks.

**How does Payment know what to charge?**
It doesn't decide. The draft holds the `orderId`, and the backend charges the order's total as quoted by PP. The amount shown is for display only.

**What if the customer closes the tab on Stripe's page?**
Stripe still sends the webhook if the payment completed. When the customer comes back, `GET /orders/{orderId}` shows the real status. If they never paid, the page expires, and the order stays unpaid until the quote expires.

**Why does "my bookings" change on its own?**
`useMyBookings` loads again when a booking notice arrives in Shared state (FB5).

**Why is the Premium result page in Membership and not in Payment?**
It reads the membership (`GET /subscriptions/me`), not an order, and it is part of the Premium screens (note 1, FP2).

**Why a new Idempotency-Key for "Try again" but the same one for "Back to payment"?**
- **Same key:** reopens the same unpaid Stripe page.
- **New key:** starts a new attempt after a failure.

This means a retry never charges twice (FP4).

---

## 8. Changes since Milestone 1

- **Booking:** new `useCountdown`, the Common UI box and the "Read session" line; the services show the real endpoints.
- **Payment:** `PaymentPage` → `PaymentCheckout` (the page itself is now part of *Pages*); new `paymentAttempt`; the pages read the plan from Membership (before, Membership called the hook); new lines "Try again" and "Returns the browser to the result page".
- **Booking, January:** `useBookingDetails` also reads the booking notices from Shared state.
- **Both:** Tailwind CSS on the UI components, prices in USD, and a tag for the state of each backend endpoint.
