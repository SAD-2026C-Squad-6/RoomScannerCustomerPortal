# Customer Portal — Frontend Component Diagrams: design and trade-offs

**Team 12 · Milestone 1 (ARCH-D03 – D06; FE-L01 – L05, FE-M01 – M03) · Board card #17** · Last updated: 2026-12-02
**Sheets in [`CP-diagram.drawio`](../CP-diagram.drawio):** "FE Booking Component" · "FE Payment Component" · **Drawn by:** Edward (Payment), Nhật Anh (Booking), each reviewing the other’s · **This write-up:** drafted 2 Dec from the sheets and the contract, for them to check.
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
  - a second caller (Membership) reusing the same module.

**Not chosen:**
- **Auth:** interesting (Google), but on its own.
- **Search:** simple read-only calls.
- **Notification:** mostly socket handling.

---

## 2. Rules both diagrams follow

- **Bands UI / HOOK / SERVICE** inside the module boundary (`modules/booking`, `modules/payment/`): UI renders, hooks coordinate, services call the API (FE-L01 – L04, FE-M03).
- **Shared parts sit outside the module**, in `src/shared`: Shared state (Zustand), URL configs, the HTTP library, and Common UI (FE-L05, FE-S02, FE-S03, FE-M01).
- **Pages compose the module.** The pale-blue *Pages* box [Related component group, React Router] shows where the module is used.
- **Other containers are abstract (ARCH-D04):** the Customer Portal backend [Container: Spring Boot / Java] "REST API", and Stripe [External payment sandbox] "Hosted checkout page".
- **Every box:** Name / [kind: technology] / what it does. Every line has a purpose label. Lines that leave the frontend name the protocol: "REST, HTTPS / JSON with token" and "HTTPS redirect to sandbox" (ARCH-D05).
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
| **Booking Request** (room detail page) | UI | **BookingPanel** [React (JSX), CSS] | Dates, rooms, guests, price, request button | — |
| | Hook | **useBookingForm** [React hooks] | Form values, input rules, number of nights | — |
| | Hook | **useBookingQuote** [React hooks] | Gets the price, saves the booking draft ("Write booking draft" → Shared state) | — |
| | Service | **bookingQuoteService** [JavaScript] | "Availability and price API" | `POST /orders`: PP's quote + a DRAFT order (`orderId`, subtotal / discount / total, `expiresAt`) |
| **My Bookings · Booking Table** (my bookings page) | UI | **BookingTable** | Pending, Not Reviewed, Past; status notice | — |
| | Hook | **useMyBookings** | Loads and groups bookings; refreshes on booking notifications ("Read booking notifications" ← Shared state) | — |
| | Service | **myBookingsService** | "List my bookings API" | `GET /bookings/me` |
| **My Bookings · Booking Card** | UI | **BookingCard** | One booking row: status and actions | — |
| | UI | **BookingDetail** | Modal with the full booking info ("Opens" from BookingCard) | — |
| | Hook | **useCancelBooking** | Sends the cancel request; keeps the error | — |
| | Hook | **useBookingDetails** | Loads one booking's details | — |
| | Service | **bookingCancelService** | "Cancellation request API" | `POST /orders/{orderId}/cancel` (202 REQUESTED) |
| | Service | **bookingDetailService** | "Get one booking details API" | `GET /orders/{orderId}` |

All four services → **HTTP library** "Uses transport" (the dots show lines merging), and they read their paths from **URL configs**. HTTP library → backend "REST, HTTPS / JSON with token".

### 3.3 Design decisions

**FB1 — Components grouped by page**
- **Choice:** the module is split into *Booking Request* (on the room detail page) and *My Bookings*. My Bookings is split again into *Booking Table* and *Booking Card*.
- **Why:**
  - each page's components sit together;
  - the reader sees which hook and service serve which screen.
- **Trade-off:** the sheet has more boundaries to read, so the key explains the thick dashed boxes.

**FB2 — Two hooks for the booking form**
- **Choice:**
  - `useBookingForm` keeps the form: values, rules (e.g. rooms ≤ guests) and the number of nights;
  - `useBookingQuote` calls the backend and saves the draft.
- **Why:** form logic can be tested and reused without a network call, and the quote logic doesn't care how the form looks.
- **Trade-off:** BookingPanel uses two hooks, shown with a merge dot.

**FB3 — The booking draft lives in Shared state**
- **Choice:** after `POST /orders`, `useBookingQuote` writes the draft (`orderId`, totals, `expiresAt`) to Shared state, where Payment reads it.
- **Why:**
  - Booking and Payment are separate modules on separate pages;
  - Shared state is the hand-off without coupling the two modules' code (FE-L05).
- **Trade-off:**
  - the draft is global state that must be cleared (Payment clears it on success);
  - what happens on a page reload must be decided;
  - the order itself is safe on the backend, and `GET /orders/{orderId}` can rebuild it.

**FB4 — The server sorts the bookings into groups**
- **Choice:** `useMyBookings` shows the three groups that `GET /bookings/me` returns. It doesn't work them out itself.
- **Why:**
  - the rules ("stay has started", "has a review") need PP's status, the property's time zone and review data, which the backend has;
  - the frontend can't get them wrong.
- **Trade-off:** changing how the groups work is a backend change.

**FB5 — "My bookings" refreshes when a booking notification arrives**
- **Choice:** `useMyBookings` reads booking notifications from Shared state and reloads the list when one arrives.
- **Why:**
  - the receptionist's decision comes later, as a live notification (CP-MONEY-S01 / M02);
  - the list updates without polling.
- **Trade-off:** the list depends on the Notification module filling Shared state, and on the socket being connected.

**FB6 — The detail modal loads fresh data**
- **Choice:** BookingDetail → `useBookingDetails` → `GET /orders/{orderId}`, instead of reusing the row from the list.
- **Why:** it shows the latest status, the payment status and the exact failure cause, which the list doesn't carry. The same endpoint also serves the payment result page.
- **Trade-off:** one more request each time the modal opens.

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
| BookingPanel → useBookingForm / useBookingQuote | Uses |
| useBookingQuote → bookingQuoteService | Call API services |
| useBookingQuote → Shared state | Write booking draft |
| BookingTable → BookingCard | Renders |
| BookingTable → useMyBookings | Uses |
| useMyBookings → myBookingsService | Call API services |
| useMyBookings → Shared state | Read booking notifications |
| BookingCard → BookingDetail | Opens |
| BookingCard → useCancelBooking · BookingDetail → useBookingDetails | Uses |
| useCancelBooking → bookingCancelService · useBookingDetails → bookingDetailService | Call API services |
| services → URL configs | Read API paths |
| services → HTTP library | Uses transport |
| HTTP library → Customer Portal backend | REST, HTTPS / JSON with token |

---

## 4. Payment module

### 4.1 Purpose

Pay for something, either a booking draft or the Premium plan, on Stripe's hosted checkout page, then show the result: success, processing or failure.

### 4.2 Components

| Band | Component [technology] | Does | Endpoint / target |
|---|---|---|---|
| UI | **PaymentPage** [React (JSX), CSS] | Checkout summary and pay button | — |
| UI | **PaymentResult** [React (JSX), CSS] | Success, processing, failure; uses Common UI ("Uses Button, Label") | — |
| Hook | **usePaymentCheckout** [React hooks] | Reads the booking draft (from Shared state) or the Premium plan (from Membership) | — |
| Hook | **usePaymentStatus** [React hooks] | Reads `orderId` from the URL; the PROCESSING state; clears the draft on success | — |
| Service | **paymentCheckoutService** [JavaScript] | "Creates checkout session"; then sends the browser to Stripe ("HTTPS redirect to sandbox") | `POST /payments` (booking) · `POST /subscriptions` (Premium), with an Idempotency-Key |
| Service | **paymentStatusService** [JavaScript] | "Gets payment order status" | `GET /orders/{orderId}` |
| Outside | **Membership module** [Feature module] | Premium plan; enters through usePaymentCheckout ("Premium checkout") | — |

The **Notes** on the sheet:
1. The Premium result page belongs to Membership.
2. The booking order is sent to the Provider Portal only after a successful payment.
3. On failure, show the exact error and keep the draft so "Try again" works.

### 4.3 Design decisions

**FP1 — Hosted checkout: the frontend never sees a card**
- **Choice:** paymentCheckoutService asks the backend for a checkout session, gets back `checkoutUrl`, and sends the browser to Stripe. On the sheet, the backend ↔ Stripe lines "Creates checkout session" and "Sends payment webhook" are dashed.
- **Why:**
  - card details never touch our code;
  - Stripe handles 3-D Secure and lets the customer try another card;
  - there's no card form to build or secure.
- **Trade-off:** the customer leaves our app, and the result isn't known when they come back (FP3).

**FP2 — One Payment module for both bookings and Premium**
- **Choice:** Membership doesn't build its own checkout. It calls `usePaymentCheckout` with the Premium plan ("Premium checkout").
- **Why:**
  - one checkout flow and one result logic;
  - this matches the backend, where Premium also pays through Booking & payment.
- **Trade-off:** `usePaymentCheckout` has two inputs (a booking draft or a Premium plan), and the Premium result page lives in Membership (note 1), because it reads `GET /subscriptions/me` instead of an order.

**FP3 — The result page asks the backend; it doesn't trust the redirect**
- **Choice:** PaymentResult → `usePaymentStatus` reads `orderId` from `/payment/result?orderId=…` and asks `GET /orders/{orderId}` until `paymentStatus` is final:
  - every 2 s for 30 s, then every 5 s, for at most 2 min;
  - then it stops and shows "Check again";
  - it pauses while the tab is hidden;
  - with `cancelled=true` it doesn't ask at all.
- **Why:** only Stripe's signed webhook settles a payment, on the backend. A return link can be faked or arrive before the webhook.
- **Trade-off:** the customer sees "processing" for a few seconds, and polling adds requests (capped by the schedule).

**FP4 — The Idempotency-Key decides retry or new payment**
- **Choice:**
  - "Back to payment" (after `cancelled=true`) resends with the **same** key, which opens the same Stripe page;
  - "Try again" after FAILED uses a **new** key.
- **Why:** a double click or retry never charges twice. A new key while a page is still open gets `409 PAYMENT_IN_PROGRESS`.
- **Trade-off:** the hook must keep the key for as long as the page might be retried.

**FP5 — The draft is cleared only on success, and kept on failure**
- **Choice:** `usePaymentStatus` clears the booking draft from Shared state when the payment SUCCEEDS (note 3).
- **Why:** after a failure, the draft is still there, so "Try again" works without a new quote, while the quote is still valid.
- **Trade-off:**
  - if the quote's `expiresAt` passes, "Try again" no longer works, and the customer must book again (the backend closes the Stripe page at that time);
  - the page should say so.

**FP6 — The service does the redirect**
- **Choice:** the redirect to Stripe is drawn from paymentCheckoutService.
- **Why:** "create the session and go there" is one step of talking to the payment system, so the UI and the hook never handle a URL from outside.
- **Trade-off:** a redirect is navigation, not an API call. Some teams put it in the hook. Either is defensible; the sheet keeps it with the service.

### 4.4 Lines as drawn

| From → to | Label | Style |
|---|---|---|
| Pages → PaymentPage | Composes | solid |
| Membership module → usePaymentCheckout | Premium checkout | solid |
| PaymentPage → usePaymentCheckout · PaymentResult → usePaymentStatus | Uses | solid |
| usePaymentCheckout → paymentCheckoutService · usePaymentStatus → paymentStatusService | Calls API service | solid |
| usePaymentCheckout → Shared state | Reads booking draft | solid |
| usePaymentStatus → Shared state | Clears draft on success | dashed |
| PaymentResult → Reusable components | Uses Button, Label | dashed |
| paymentCheckoutService → URL configs | Reads API paths | dashed |
| paymentCheckoutService / paymentStatusService → HTTP library | Uses transport | solid |
| paymentCheckoutService → Stripe | HTTPS redirect to sandbox | solid |
| HTTP library → Customer Portal backend | REST, HTTPS / JSON with token | solid |
| Customer Portal backend → Stripe | Creates checkout session | dashed |
| Stripe → Customer Portal backend | Sends payment webhook | dashed |

The key: solid arrows are the main calls and the browser redirect. Dashed arrows are supporting calls (the UI kit, configuration, clearing the draft) and the backend ↔ Stripe calls.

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
   - when PP confirms, a live notification arrives, useMyBookings reloads, and the status changes.

---

## 6. How the diagrams meet the requirements

| Requirement | Where it shows |
|---|---|
| ARCH-D03: two related business-domain components (modularized) | Booking and Payment, linked by the booking draft (§1, §5) |
| ARCH-D04: other containers abstract | Backend "REST API" and Stripe "Hosted checkout page" have no internals |
| ARCH-D05: responsibilities, technology, protocols | Every box is name / [kind: technology] / job; "REST, HTTPS / JSON with token", "HTTPS redirect to sandbox" |
| ARCH-D06: consistent | Names match the FE Container and the backend sheets; each sheet has a title and key |
| FE-L01 – L04: UI, hook and service layers | The UI / HOOK / SERVICE bands; no UI box calls a service or the HTTP library |
| FE-L05: global state in its own layer | Shared state (Zustand) in `src/shared`, reached only by hooks |
| FE-S02: config outside the layers | URL configs "Base URL and endpoint paths" |
| FE-S03: one REST helper used by every service | HTTP library (Axios); every service → "Uses transport" |
| FE-M01: configurable common UI | Reusable components [Common UI] "Button, Label" used by PaymentResult |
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
`useMyBookings` reloads when a booking notification arrives through the socket and Shared state (FB5).

**Why is the Premium result page in Membership and not in Payment?**
It reads the membership (`GET /subscriptions/me`), not an order, and it is part of the Premium screens (note 1, FP2).

**Why a new Idempotency-Key for "Try again" but the same one for "Back to payment"?**
- **Same key:** reopens the same unpaid Stripe page.
- **New key:** starts a new attempt after a failure.

This means a retry never charges twice (FP4).
