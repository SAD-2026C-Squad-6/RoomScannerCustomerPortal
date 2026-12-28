# Customer Portal — Backend Component Diagrams: design and trade-offs

**Team 12 · Milestone 1 (ARCH-D02, ARCH-D04 – D06; BE-M01 – M06) · Board card #16** · Last updated: 2026-12-02
**Sheets in [`CP-diagram.drawio`](../CP-diagram.drawio):** "BE - Booking and Payment" (Ngọc Tài) · "BE-Noti & Event" (Kiếm Minh). Both are drawn. Events & notifications was reviewed and fixed on 1 Dec; Booking & payment is waiting for Kiếm Minh's review.
**Related:** [backend walkthrough](CP-backend-walkthrough.md) (read first: the story) · [container write-up](CP-backend-container.md) · [data dictionary](../ERD%20docs/CP-data-dictionary.md) · [API contract — internal](../../../api-contract/Team12_API_Contract_Internal.md) · [external](../../../api-contract/Team12_API_Contract_External.md) · [old drawing plan](../../../archive/BE-component-diagrams-plan.md)

This page explains **why** the two component diagrams look the way they do:
- what each component is for;
- which design choices we made, and what we chose instead of;
- what each choice costs us.

The [backend walkthrough](CP-backend-walkthrough.md) tells the story step by step. Come here when someone asks "why?".

Each decision below uses the same four parts:
- **Choice:** what we did.
- **Why:** the reason, with the requirement ID where there is one.
- **Instead of:** the option we turned down.
- **Trade-off:** what it costs us.

---

## Contents

- [1. What these diagrams show, and why these two modules](#1-what-these-diagrams-show-and-why-these-two-modules)
- [2. Decisions shared by both diagrams](#2-decisions-shared-by-both-diagrams)
- [3. Booking & payment](#3-booking--payment)
- [4. Events & notifications](#4-events--notifications)
- [5. How the diagrams meet the requirements](#5-how-the-diagrams-meet-the-requirements)
- [6. Questions the lecturer may ask](#6-questions-the-lecturer-may-ask)
- [7. Change history](#7-change-history)

---

## 1. What these diagrams show, and why these two modules

The **container diagram** ("BE Container v2") shows every module as one box. A **component diagram** zooms into one module and shows its parts: controllers, interfaces, services, adapters and repositories. Everything outside the module stays a plain box with no internals (ARCH-D04).

ARCH-D02 asks for two modules *whose internal components talk to each other **and** to the partner subsystem **and** to an external system*:

| Module (container v2) | Provider Portal | External system | Chosen |
|---|---|---|---|
| **Booking & payment** | ✓ quote, create, cancel, eligibility, outcomes (Kafka) | ✓ Stripe | **Diagram 1** |
| **Events & notifications** | ✓ `event.favorited` / `event.notification` (Kafka) | ✓ Mailtrap (booking and Premium emails) | **Diagram 2** |
| Review | ✓ eligibility, rating statistics | ✗ (Redis and the shards are our own stores) | — |
| Account | ✗ | ✓ Google | — |
| Search | ✓ | ✗ | — |

**Why these two are also worth showing.** They hold the hardest parts of the backend:
- **Booking & payment:** money and "exactly once" (no double charge, no lost booking, no outcome applied twice).
- **Events & notifications:** time zones (the 2-month reminder) and real-time push.

Both are "related feature groups" (BE-M01). The container write-up gives the reasons in [§2.2](CP-backend-container.md#22-the-modules-bounded-contexts).

---

## 2. Decisions shared by both diagrams

### 2.1 Three layers, read top to bottom

- **Choice:** each module is split into **Presentation · Business · Data access**. Controllers call interfaces, services call repositories, and only repositories touch the database (BE-M02).
- **Why:**
  - each layer has one job: HTTP and DTOs, rules, SQL;
  - a rule such as "only cancel before the first stay day" lives in one service, not in a controller;
  - each layer can be tested on its own.
- **Instead of:** controllers that call repositories directly for simple reads.
- **Trade-off:** more classes, and more hops for a simple read. `GET /orders/{orderId}` goes Booking controller → Payment internal API → Payment service → Payment repository, even though it only reads.

### 2.2 Interfaces drawn as their own boxes: internal vs external

- **Choice:** every module has green **interface** boxes, and the services implement them.
  - The **internal API** (e.g. *Booking internal API*, *Payment internal API*) is used only by this module's controllers, handlers and services.
  - The **external API** (the "MODULE ENTRY": *Booking & payment API*, *Notification API*) is the **only** door for other modules, and it accepts external DTOs only (BE-M03 – M06).
- **Why:**
  - other modules depend on a small, stable contract, not on our services, so we can rework the Booking service without touching Premium or Review;
  - the interface is easy to mock in tests;
  - drawing the interfaces makes the BE-M03/M04 rule visible on the sheet.
- **Instead of:** one service class that other modules call directly.
- **Trade-off:** more code (interfaces plus DTO mapping), and more boxes and lines on the sheet.

### 2.3 Kafka only through the Partner client; the module has a *handler*, not a consumer

- **Choice:**
  - the module never talks to Kafka itself;
  - outgoing requests are handed to the **Partner client** ("Queue booking requests", "Queue event.favorited");
  - for incoming messages, the Partner client consumes the message, checks it against the inbox, and hands a clean DTO to the module's handler (*Booking outcome handler*, *Event suggestion handler*).
- **Why:**
  - correlation IDs, resends and duplicate checks (INT-U02/U03) live in **one** place;
  - the business modules stay free of Kafka code;
  - it matches the container diagram, where only the Partner client reaches the Message broker.
- **Instead of:** a `@KafkaListener` in each module.
- **Trade-off:** the Partner client is shared by every PP exchange, so a bug there affects all of them. It is also one more hop.

### 2.4 WebSocket only in Request handling

- **Choice:** the module never holds a socket. The *Push sender* hands a committed notice to **Request handling**, which owns `WS /ws/notifications`.
- **Why:**
  - one place handles socket sign-in and the customer's sessions;
  - the module keeps no connection state;
  - it matches the container diagram.
- **Instead of:** a socket endpoint inside Events & notifications.
- **Trade-off:** a push is "best effort". A customer who is offline gets nothing pushed, and sees the notice when the frontend reloads `GET /notifications` (it does so on reconnect).

### 2.5 Repositories, one core database, and the outbox in the same transaction

- **Choice:**
  - each module reads and writes only its own tables through its repositories;
  - a message that must go out (to PP, by email, by push) is written to `core_outbox` **in the same transaction** as the business change;
  - Background jobs deliver it later.
- **Why:** the change and the "send this" are saved together, so a crash can't lose the message. No table outside the data dictionary is needed.
- **Instead of:** sending to Kafka or SMTP straight after the database commit.
- **Trade-off:**
  - delivery comes a moment later (the relay runs on a schedule);
  - receivers can see a message twice, which is why there's an inbox and `messageId` checks on both sides.

### 2.6 Groups inside a module are responsibilities, not deployments

- **Choice:** Booking & payment is drawn as two groups, *Payment* (next to Stripe) and *Booking* (next to the Partner client). Events & notifications is drawn as *Events & favourites* and *Notifications*.
- **Why:**
  - the sheet is easier to read;
  - the groups match the data dictionary groups (§7 / §8 / §9);
  - each line stays short.
- **Trade-off:** a reader might think the groups are separate services, so both sheets say "Groups are responsibilities inside one module; they are not separate deployments".

### 2.7 Same names, colours and stack as the container (ARCH-D06)

The boxes around the module use the container's names: "Request handling", "Partner client", "Message broker", "Core database", "Provider Portal", "Stripe", "Mailtrap" and so on. The key is the same on both sheets:
- **Colours:** bright blue = this module; green = Java interfaces; pale blue = other CP modules; purple = shared support; grey = frontend, partner, Kafka and external systems.
- **Arrows:** solid = calls or messages; dashed = persistence. An arrow points from the caller.
- **Stack:** Spring Boot / Java everywhere.

---

## 3. Booking & payment

### 3.1 Purpose

Turn a Provider Portal quote into a paid order and then a booking, **exactly once**. It also:
- takes the USD 100 Premium fee;
- handles cancellations;
- applies every outcome PP sends back.

It talks to the Provider Portal over Kafka and to Stripe over HTTPS.

### 3.2 Components

| Group · band | Component [technology] | Does | Why it exists |
|---|---|---|---|
| Payment · Presentation | **Payment controller** [Spring @RestController] | `POST /payments` (7b): opens a Stripe checkout page for a DRAFT order's exact total; the `Idempotency-Key` header is required; returns PENDING + `checkoutUrl` | One entry point for starting a payment; validates the request DTO |
| Payment · Presentation | **Stripe webhook controller** [Spring @RestController] | `POST /webhooks/stripe` (7i): checks the `Stripe-Signature` first (otherwise 400); applies each Stripe event once, by its event id | The caller is Stripe, not a customer: no JWE, a different check (the signature), and different retry behaviour. Keeping it separate keeps the two kinds of security apart |
| Payment · Business | **Payment internal API** [Java interface · internal] | Open a checkout, record a webhook result, read an order's latest payment (7j) | The contract the controllers use (BE-M02) |
| Payment · Business | **Payment service** [Spring @Service] | Charges exactly the order total (or USD 100) once, keeps the exact cause of each failed try, and lets only the webhook settle an attempt; then tells Booking to send the order, or tells Premium to activate | All payment rules in one place |
| Payment · Business | **Stripe adapter** [Stripe Java SDK] | The only class that calls Stripe: creates the session (idempotency key + metadata `purpose`, `orderId` / `subscriptionId`), and closes a booking's session at the order's `expiresAt` | Keeps the vendor in one class: changing the gateway changes one class, and tests can fake Stripe |
| Payment · Data access | **Payment repository** [Spring Data JPA] | `payment_attempt` | Only the Payment service touches payments |
| Booking · Presentation | **Booking controller** [Spring @RestController] | `POST /orders` (7g) quote + DRAFT order · `GET /orders/{orderId}` (7j) · `POST /orders/{orderId}/cancel` (7h) · `GET /bookings/me` (7f). The customer comes from the token and the membership from Premium, **never from the request** | The customer's booking screens; returns response DTOs only (BE-M05) |
| Booking · Presentation | **Booking outcome handler** [Spring @Component] | Receives a correlated, de-duplicated `booking.outcome.record` or `payout.status.record` from the Partner client and calls the Booking internal API | The "receiving element" for PP's messages (ARCH-D02), without Kafka code (§2.3) |
| Booking · Business | **Booking internal API** [Java interface · internal] | Orders, cancellation, outcomes | The contract the controller, the handler and the Payment service use |
| Booking · Business | **Booking service** [Spring @Service] | Gets the tier from Premium, asks PP for the quote (with the `providerId` from search), keeps the DRAFT order until `expiresAt`, sends `booking.create` only after payment, and `booking.cancel` only before the first stay day in the **property's** time zone; create and cancel go through the outbox | The order's life: quote → draft → paid → sent → accepted |
| Booking · Business | **Outcome service** [Spring @Service] | Applies each PP outcome once, and only if its version is newer: the order status, the booking mirror and CP's copy of the return payout; then asks Events & notifications to tell the customer | Separates "what PP says happened" from "what the customer asked for" |
| Booking · Data access | **Order repository** [Spring Data JPA] | `booking_order`, `booking_command`, `booking_mirror`, `return_payout` (+ the outbox row in the same transaction) | Only this module's services touch these tables |
| Module entry | **Booking & payment API** [Java interface · external] | For other modules: Premium pays the USD 100 fee; Review checks whether a booking may be reviewed. External DTOs only | The only door into this module (BE-M03/M04) |

### 3.3 Design decisions

**B1 — Booking and payment in one module, in two groups**
- **Choice:** one *Booking & payment* module (v1 had two).
- **Why:**
  - a payment only exists for an order or the Premium fee;
  - both live in the same data group (§9);
  - one transaction can mark an order paid **and** queue `booking.create`;
  - the module reaches both PP and Stripe, which ARCH-D02 needs.
- **Instead of:** separate Booking and Payment modules talking through interfaces.
- **Trade-off:** it's the largest module, with 13 components. Premium has to pay through this module's external API, which can look indirect at first.

**B2 — Pay first, then book**
- **Choice:** `booking.create` goes to PP only after the payment has succeeded, and it carries the payment reference. The database refuses a `booking_command` unless the order has a successful payment.
- **Why:**
  - the SRS and the agreement with Team 11 say the booking order carries the payment reference (CP-MONEY-M01);
  - the provider never holds a room for an unpaid order.
- **Instead of:** reserving the room first and paying afterwards.
- **Trade-off:** the room can be gone by the time the payment succeeds. PP then rejects the booking (`INSUFFICIENT_AVAILABILITY`; a wrong amount or an expired quote is rejected the same way, with `AMOUNT_MISMATCH` or `QUOTE_EXPIRED`), and the provider returns the money as a return payout, so the customer waits for it. The 15-minute quote keeps that window short.

**B3 — Stripe's hosted checkout page, not our own card form**
- **Choice:** `POST /payments` creates a Stripe checkout session and returns its address. The browser pays on Stripe's page and comes back to our result page.
- **Why:**
  - card details never touch our frontend or backend, which keeps us out of most card-security rules;
  - Stripe handles 3-D Secure, and lets the customer try another card;
  - the frontend pair designed it this way (FE Payment sheet).
- **Instead of:** a card widget whose token is sent to `POST /payments`, which answers SUCCEEDED or FAILED at once. That was the contract before 1 Dec.
- **Trade-off:**
  - the browser leaves our site;
  - the result isn't known at once, so the result page has to ask again;
  - we must close the session ourselves when the quote expires (B6).

**B4 — Only Stripe's signed webhook settles a payment**
- **Choice:** a payment becomes SUCCEEDED or FAILED only from a verified webhook event: `checkout.session.completed`, `payment_intent.payment_failed` or `checkout.session.expired`. The browser coming back is never taken as proof.
- **Why:**
  - a return link can be faked, or never happen (the tab is closed);
  - the webhook is signed with our secret;
  - booking and Premium use the same rule.
- **Instead of:** trusting the success redirect.
- **Trade-off:**
  - the result page shows "processing" for a moment;
  - the webhook must be idempotent (each event id is applied once);
  - in local development Stripe can't reach `localhost`, so `stripe listen` must forward it.

**B5 — Idempotency-Key, and one open checkout page per order**
- **Choice:** the frontend sends an `Idempotency-Key` with `POST /payments`. The same key returns the same Stripe page, and the key is passed on to Stripe.
- **Why:** a double-click or a network retry can never charge twice.
- **Instead of:** checking for duplicates by order only.
- **Trade-off:** the frontend has to manage keys:
  - "Back to payment" reuses the key;
  - "Try again" after FAILED uses a new key;
  - a new key while a page is still open gets `409 PAYMENT_IN_PROGRESS`.

**B6 — Close the checkout page when the quote expires**
- **Choice:** the Stripe adapter closes a booking's session at the order's `expiresAt`.
- **Why:** PP's quote is valid for 15 minutes, but Stripe's shortest session life is 30 minutes. Without this, a customer could pay a price PP no longer honours. A Premium page simply stays open for 30 minutes.
- **Trade-off:** one more Stripe call for every abandoned order, and one more scheduled job.

**B7 — Outbox, correlation and resend for PP commands**
- **Choice:**
  - `booking.quote.create` and `booking.eligibility.get` wait for the correlated reply, because the customer is waiting;
  - `booking.create` and `booking.cancel` go through the **outbox**;
  - the Partner client resends unanswered requests with the **same** `correlationId`;
  - a timed-out command becomes `UNKNOWN` and is retried with the same `cp_order_id`, and PP treats a repeat as the same booking.
- **Why:** once Stripe has taken the money, the booking must not be lost after a crash and must not be created twice (INT-U02/U03).
- **Instead of:** fire-and-forget Kafka sends.
- **Trade-off:** the booking is confirmed later, not at once. The customer sees `PENDING_APPROVAL` first and the receptionist's decision later. There are also more tables and states (`booking_command`, `kafka_request`, `core_outbox`).

**B8 — PP outcomes are applied once, and only if newer**
- **Choice:**
  - the Partner client drops a repeated `outcomeId` (the inbox);
  - the Outcome service applies an outcome only when its version is higher than the stored `partner_version`.
- **Why:** Kafka can deliver a message twice or out of order. A late "PENDING_APPROVAL" must never undo "CONFIRMED".
- **Instead of:** applying every message as it comes.
- **Trade-off:** we store a version per booking, and PP must send increasing versions, as agreed with Team 11.

**B9 — A return payout, not a refund**
- **Choice:**
  - money goes back as a **return payout** from the provider, decided and sent by PP;
  - CP keeps a copy (`return_payout`) and tells the customer;
  - CP never refunds through Stripe itself.
- **Why:** it's the agreed model. The provider holds the money after the booking, so the provider pays it back.
- **Trade-off:** CP depends on PP to report the payout status, and the customer sees PENDING until PP does.

**B10 — Premium pays through this module, and is activated by the webhook**
- **Choice:**
  - Premium calls the *Booking & payment API* ("Pay subscription");
  - when the webhook confirms a payment with `metadata.purpose = PREMIUM`, the Payment service tells Premium ("Activate Premium").
- **Why:**
  - Stripe is handled in one place, with one adapter and one webhook endpoint;
  - Premium never calls Stripe;
  - Premium is activated only after a confirmed success.
- **Instead of:** Premium having its own Stripe code.
- **Trade-off:** Booking & payment and Premium call each other: the tier for a quote and "Activate Premium" one way, "Pay subscription" the other. These are separate calls through external APIs, not a loop between services.

**B11 — `GET /orders/{orderId}` reads the payment through the Payment internal API**
- **Choice:** the Booking controller calls the Payment internal API for the latest attempt ("Payment status"). This is line 20 below.
- **Why:**
  - the payment status and the exact failure cause live with `payment_attempt`, in the Payment group;
  - the controller still goes through an interface, not a repository (BE-M02).
- **Trade-off:** the Booking controller depends on both internal APIs, and the sheet has one more line.

**B12 — Eligibility and own-review status are two separate questions**
- **Choice:**
  - Review asks Booking & payment "may this booking be reviewed?", which goes to PP as `booking.eligibility.get`;
  - Booking asks Review "which bookings already have a review?", for `reviewId` in `GET /bookings/me`.
- **Why:** each module answers about its own data.
- **Trade-off:** the two modules depend on each other, at the interface level only. The code must keep these as independent queries, so that neither call triggers the other.

### 3.4 Lines as drawn

| # | From → to | Label on the sheet |
|---|---|---|
| 1 | Customer Portal frontend → Request handling | REST / JSON · HTTPS · JWE access token |
| 2 | Request handling → Booking controller | Booking requests |
| 3 | Request handling → Payment controller | Payment requests |
| 4 | Stripe → Request handling | Signed webhook · HTTPS |
| 5 | Request handling → Stripe webhook controller | Webhook events |
| 6 | Payment controller → Payment internal API | Pay order |
| 7 | Stripe webhook controller → Payment internal API | Record result |
| 8 | Payment internal API → Payment service | Payment operations |
| 9 | Payment service → Stripe adapter | Open / close checkout |
| 10 | Stripe adapter → Stripe | Checkout session · HTTPS / REST |
| 11 | Payment service → Payment repository | Save attempts |
| 12 | Payment repository → Core database | Payments · SQL / JDBC |
| 13 | Payment service → Booking internal API | Order to pay · paid → book |
| 14 | Payment service → Premium module | Activate Premium · External API |
| 15 | Premium module → Booking & payment API | Pay subscription · External DTO |
| 16 | Booking & payment API → Payment service | Pay Premium fee |
| 17 | Review module → Booking & payment API | Check eligibility · External DTO |
| 18 | Booking & payment API → Booking service | Eligibility |
| 19 | Booking controller → Booking internal API | Quote / order / cancel / list |
| 20 | Booking controller → Payment internal API | Payment status |
| 21 | Booking outcome handler → Booking internal API | Record outcome |
| 22 | Booking internal API → Booking service | Order operations |
| 23 | Booking internal API → Outcome service | Apply outcome |
| 24 | Booking service → Order repository | Save orders |
| 25 | Outcome service → Order repository | Save outcomes |
| 26 | Order repository → Core database | Orders · SQL / JDBC |
| 27 | Booking service → Premium module | Check entitlement · External API |
| 28 | Booking service → Review module | Own-review status · External API |
| 29 | Booking service → Partner client | Queue booking requests |
| 30 | Partner client → Message broker / Message broker → Partner client | Publish · Kafka / Consume · Kafka |
| 31 | Message broker → Provider Portal / Provider Portal → Message broker | Booking requests · Kafka / Replies, outcomes · Kafka |
| 32 | Partner client → Booking outcome handler | booking.outcome.record, payout.status.record |
| 33 | Outcome service → Events & notifications module | Notify outcome · External API |

The **Kafka channels** note on the sheet lists the operations and topics:
- `booking.quote.create`, `booking.create`, `booking.cancel` and `booking.eligibility.get` go on `pp.requests`, with replies on `pp.responses`;
- `booking.outcome.record` comes on `booking.outcome` and `payout.status.record` on `payout.status`; CP acknowledges each on `cp.responses`.

### 3.5 Flows to trace on the sheet

1. **Pay, book, confirmed:**
   - lines 1 → 2 → 19 → 22: `POST /orders`;
   - line 27 → 29 → 31: tier, then `booking.quote.create`;
   - lines 3 → 6 → 8 → 9 → 10: `POST /payments`, Stripe's page;
   - lines 4 → 5 → 7 → 8: signed webhook, SUCCEEDED;
   - line 13 → 29 → 31: `booking.create` through the outbox;
   - PP confirms: lines 31 → 30 → 32 → 21 → 23 → 25;
   - line 33: notify.

   The result page reads `GET /orders/{orderId}` (lines 2 → 19 / 20).
2. **Card declined:** Stripe's page shows the decline, and the webhook records the exact cause (lines 4 → 5 → 7). If the page closes unpaid, the attempt is FAILED with that cause. No booking is sent, and `GET /orders/{orderId}` shows the cause.
3. **Rooms gone after payment:** PP rejects with `INSUFFICIENT_AVAILABILITY` (lines 31 → 30 → 32); a wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the quote expired (`QUOTE_EXPIRED`) goes the same way. The order is rejected, PP reports a return payout, and the customer is notified (line 33).
4. **Customer cancels:** `POST /orders/{orderId}/cancel` → the Booking service checks the window in the property's time zone → `booking.cancel` (with `bookingRef`, `cpOrderId` and `customerId`) through the outbox → PP's outcome with the payout status. If PP refuses (`CANCELLATION_CLOSED`), the cancel command becomes REJECTED and the booking keeps its status.
5. **Premium payment:** Premium → "Pay subscription" (lines 15 → 16 → 9 → 10) → Stripe's page → signed webhook (lines 4 → 5 → 7) → Payment service → "Activate Premium" (line 14).

---

## 4. Events & notifications

### 4.1 Purpose

- **Events:** Premium-only regional events, created by admins, which Premium customers can favourite.
- **The reminder:** two months before the event, CP asks PP for the top 2 providers in that city and shows them in a live notification (CP-EVENT-M02/M03, U01 – U03).
- **Notices:** every other customer notice too, for booking outcomes and Premium expiry: the in-app inbox, the live push, and email where the policy says so.

### 4.2 Components

| Group · band | Component [technology] | Does | Why it exists |
|---|---|---|---|
| Events · Presentation | **Admin event controller** [Spring @RestController] | `POST /admin/events`, `PUT /admin/events/{eventId}`; admin only; a stale version → 409; a new start date reschedules unsent favourites, and a cancelled event stops its reminders | Admin screens are kept apart from customer screens (different role check) |
| Events · Presentation | **Event controller** [Spring @RestController] | `GET /events`, `POST /events/{eventId}/favorite`, `DELETE /events/{eventId}/favorite`; active Premium only | The customer's event screens |
| Notifications · Presentation | **Notification controller** [Spring @RestController] | `GET /notifications` (cursor, unread filter), `POST /notifications/{notificationId}/read`; own notices only | The inbox; the frontend reloads it after a reconnect |
| Notifications · Presentation | **Event suggestion handler** [Spring @Component] | Receives a correlated `event.notification` from the Partner client's dedicated consumer, maps it to an internal DTO, and calls the Notification internal API | The receiving element for PP's suggestions, without Kafka code (§2.3) |
| Business | **Event internal API** · **Notification internal API** [Java interface · internal] | Event operations and delivery checks · inbox and suggestion operations | Contracts for this module's own callers |
| Module entry | **Notification API** [Java interface · external] | Customer notices from Booking & payment and Premium (external DTOs); also the entry point for Background jobs' due-reminder and retry runs | The only door for other modules **and** for shared support |
| Events · Business | **Event service** [Spring @Service] | Events and favourites. Calls only the external APIs of Premium and Search. Checks before delivery: active Premium, the current favourite, a PUBLISHED event that hasn't ended, and a matching `scheduled_event_version` | Event rules in one place |
| Events · Business | **Reminder scheduler** [Spring @Service] | Computes `notify_at`; recomputes it when `starts_at` changes; at the due time re-checks everything and queues `event.favorited` through the Partner client | The time logic of CP-EVENT-U03 |
| Notifications · Business | **Notification service** [Spring @Service] | Validates, de-duplicates (one key per channel) and saves the notice, up to 2 suggestion snapshots and the delivery work **in one transaction**; event notices are IN_APP only; push and email happen after the commit and can be retried | One place that decides "who gets told what, and how" |
| Notifications · Business | **Push sender** [Spring @Service] | Hands a committed IN_APP notice to Request handling | Keeps sockets out of the module (§2.4) |
| Notifications · Business | **Email composer** [Spring @Service] | Builds only the booking-confirmed and Premium-expiry emails; transport goes through Email & file clients | No SMTP code in the module, and no event-reminder email |
| Data access | **Event repository** [Spring Data JPA] | `regional_event`, `event_favorite`; finds and claims due favourites | |
| Data access | **Notification repository** [Spring Data JPA] | `notification`, `notification_suggestion`; queues delivery work in `core_outbox` in the same transaction | |

### 4.3 Design decisions

**E1 — Events and notifications in one module**
- **Choice:** one *Events & notifications* module that owns every customer notice.
- **Why:**
  - the SRS defines the real-time notification under the Event feature (CP-EVENT-M03/U02);
  - one inbox serves every kind of notice;
  - the module reaches both PP and Mailtrap, which ARCH-D02 needs.
- **Instead of:** a separate Notification module.
- **Trade-off:** Booking & payment and Premium depend on this module for their notices. The name says "& notifications" so that this is clear.

**E2 — `notify_at` is stored on the favourite, worked out in the city's time zone**
- **Choice:**
  - when a customer favourites an event, the Reminder scheduler stores `notify_at` = 00:00 city time on (start date − 2 calendar months − 1 day), or "now" if that moment has already passed;
  - the city's time zone comes from the **Search** module, which keeps CP's copy of PP's city list;
  - `scheduled_event_version` records which event version the time was worked out from.
- **Why:**
  - the scheduler only has to look up due rows, and this survives restarts;
  - the reminder fires at midnight *in the event's city*, not in server time;
  - for example, 12 April → 11 February, as in the SRS.
- **Instead of:** working the time out again on every scan, or one timer per event in memory.
- **Trade-off:**
  - the time must be worked out again when an admin moves the date (the version shows that a stored time is stale);
  - the module depends on Search for the time zone;
  - the month-end rule (Java's `minusMonths` clamps) must be explained, e.g. 30 April → 28 Feb → **27 Feb**.

**E3 — Everything is checked again at the due time**
- **Choice:** before sending `event.favorited`, the scheduler checks again that:
  - the customer is still Premium;
  - the favourite still exists;
  - the event is still PUBLISHED and hasn't ended;
  - the version still matches.
- **Why:** up to two months pass between favouriting and the reminder.
- **Trade-off:** extra reads at send time. A customer whose Premium has lapsed misses the reminder, which is intended.

**E4 — Background jobs come in through the Notification API**
- **Choice:** Background jobs call the module's **external** API ("Due / retry jobs"), never a service directly.
- **Why:** it's the same rule as on the container diagram: shared support only calls modules through their external interfaces. The module schedules work by saving rows.
- **Trade-off:** the external API also carries job methods, not only business methods.

**E5 — A dedicated consumer for `cp.events`**
- **Choice:** `event.notification` arrives on CP's own events topic `cp.events`, read by a separate consumer in the Partner client (CP-EVENT-U02).
- **Why:**
  - suggestions are publications, not replies to a waiting request;
  - a slow stream of replies on another topic can't hold them up;
  - the Provider Portal SRS expects the event topic to be created by CP (PP-EVENT-U01), and the contract says so.
- **Trade-off:** one more consumer to run and monitor.

**E6 — Save first, deliver after the commit**
- **Choice:** the notice, its suggestions and its delivery work are saved in one transaction. The push and the email happen only after the commit, through the outbox, with retries. A key per channel stops double notices.
- **Why:** if the push or the email fails, the notice is still in the inbox and the delivery is retried.
- **Instead of:** pushing straight from the business call.
- **Trade-off:** delivery comes a moment after the change. A push to an offline customer is lost; the inbox is the way to recover it.

**E7 — Event reminders are in-app only; emails only for booking confirmed and Premium expiry**
- **Choice:** the Email composer builds two kinds of email, and event suggestions are IN_APP only.
- **Why:** this is the email policy in the internal contract §9. The SRS asks for a real-time in-app notification for events.
- **Trade-off:** a customer who isn't using the app sees the suggestion only the next time they open it.

**E8 — Suggestions are saved as snapshots**
- **Choice:** `notification_suggestion` keeps the hotel's name, logo, rating and nightly price as PP sent them.
- **Why:**
  - the inbox shows what the customer was actually told;
  - showing it needs no call to PP.
- **Trade-off:** the price can be out of date later. That is fine for a snapshot, because the real price is always fixed by the quote.

### 4.4 Lines as drawn

| # | From → to | Label on the sheet |
|---|---|---|
| 1 | Customer Portal frontend → Request handling | REST / JSON · HTTPS · JWE access token |
| 2 – 4 | Request handling → Admin event controller / Event controller / Notification controller | Admin requests · Event / favourite requests · Inbox requests |
| 5 – 6 | Admin event controller / Event controller → Event internal API | Manage events · List / favourite |
| 7 | Event internal API → Event service | Event operations |
| 8 | Event service → Search module | City time zone · External API |
| 9 | Event service → Premium module | Check entitlement · External API |
| 10 | Event service → Reminder scheduler | Schedule / reschedule |
| 11 | Reminder scheduler → Event internal API | Recheck eligibility |
| 12 | Reminder scheduler → Partner client | Queue event.favorited |
| 13 – 16 | Partner client ↔ Message broker ↔ Provider Portal | Publish · Kafka · event.favorited · Kafka · event.notification · Kafka · Consume · Kafka |
| 17 | Partner client → Event suggestion handler | event.notification · Top 2 providers |
| 18 | Event suggestion handler → Notification internal API | Accept suggestions |
| 19 | Notification controller → Notification internal API | Read / mark read |
| 20 | Notification internal API → Notification service | Inbox / notice operations |
| 21 | Notification service → Event internal API | Validate / record delivery |
| 22 – 24 | Notification service → Push sender → Request handling → Customer Portal frontend | Committed in-app notice · Hand off live notice · Live notices · WSS |
| 25 – 27 | Notification service → Email composer → Email & file clients → Mailtrap | Booking / Premium email · Composed email · Send email · SMTP / TLS |
| 28 – 30 | Premium module / Booking & payment module / Background jobs → Notification API | Expiry notices · External DTO · Booking outcomes · External DTO · Due / retry jobs |
| 31 – 32 | Notification API → Notification service / Reminder scheduler | Notify / retry · Dispatch due reminders |
| 33 – 35 | Services → repositories | Save events / favourites · Read / update timing · Persist notice + delivery atomically |
| 36 – 37 | Repositories → Core database | Event data · SQL / JDBC · Notices + delivery · SQL / JDBC |

### 4.5 Flows to trace on the sheet

1. **Favourite → reminder → suggestion:**
   - a Premium customer favourites the 12 Apr festival (lines 1 → 3 → 6 → 7 → 9 → 8 → 10);
   - `notify_at` becomes 11 Feb 00:00 city time;
   - at that time, Background jobs → Notification API → Reminder scheduler (lines 30 → 32), which re-checks (line 11) and queues `event.favorited` (lines 12 → 13 → 14);
   - PP's top 2 come back on `cp.events` (lines 15 → 16 → 17 → 18 → 20 → 21);
   - the notice is saved, then pushed live (lines 22 → 23 → 24).
2. **Admin moves the date:** `PUT /admin/events/{eventId}` (lines 2 → 5 → 7 → 10) → unsent favourites get a new `notify_at`.
3. **Booking confirmed:** Booking & payment → Notification API (lines 29 → 31) → inbox, live push (22 – 24) and email to Mailtrap (25 – 27).
4. **Customer was offline:** the push is lost. When the socket reconnects, the frontend reloads `GET /notifications` (lines 1 → 4 → 19 → 20), so nothing is missed.

---

## 5. How the diagrams meet the requirements

| Requirement | Where it shows |
|---|---|
| ARCH-D02: components talk to each other, to the partner and to an external system | Booking & payment: Partner client ↔ PP, Stripe adapter ↔ Stripe. Events & notifications: Partner client ↔ PP, Email & file clients → Mailtrap |
| ARCH-D02: "relevant paths and receiving elements" | Booking outcome handler and Event suggestion handler receive PP's messages; the Stripe webhook controller receives Stripe's |
| ARCH-D04: other containers are abstract | Request handling, the Partner client, the other modules, the data stores, PP, Kafka, Stripe and Mailtrap have no internals |
| ARCH-D05: responsibilities, technology, protocols | Every box has [technology] and one line saying what it does. Lines leaving the application name REST / HTTPS, Kafka, WebSocket (WSS), SMTP / TLS, SQL (JDBC) |
| ARCH-D06: consistent with the container | Same names, colours, key and stack; Kafka only through the Partner client; WebSocket only through Request handling |
| BE-M02: Controller → Service → Repository | The Presentation / Business / Data access bands; no controller reaches a repository |
| BE-M03 / M04: modules talk only through external interfaces | *Booking & payment API* and *Notification API* are the only entry points; every call to another module is labelled "External API" or "External DTO" |
| BE-M05 / M06: DTOs | The notes on both sheets: controllers return response DTOs; other modules get external DTOs only |
| INT-U02 / U03: correlation and resend | The Partner client's text and the Kafka channels note; B7 and E3 above |
| CP-EVENT-U02 / U03: dedicated consumer, reminder timing | E5; the reminder timing note on the sheet |

---

## 6. Questions the lecturer may ask

**Why is the Stripe webhook controller separate from the Payment controller?**
Its caller is Stripe, not a customer. It has no JWE; it's checked by the Stripe signature instead, and Stripe retries on its own schedule. Keeping it separate keeps the two kinds of security apart (B4).

**The server crashes right after Stripe takes the money. Is the booking lost?**
No:
- the webhook marks the payment SUCCEEDED and queues `booking.create` in the outbox in one transaction;
- if the crash comes before that, Stripe retries the webhook;
- if it comes after, the outbox relay sends it when the app is back (B7).

**PP sends the same outcome twice, or an old one arrives late. What happens?**
- The Partner client drops a repeated `outcomeId` (the inbox).
- The Outcome service ignores any version that isn't newer than the stored one (B8).

**The customer double-clicks "Pay". Are they charged twice?**
No. Both requests carry the same Idempotency-Key, so they get the same Stripe page. Stripe gets the same key too (B5).

**Why isn't the Booking outcome handler a Kafka consumer?**
Correlation, resends and duplicate checks are kept in the Partner client, the only Kafka adapter. The handler gets a clean, checked DTO, so the module has no Kafka code (§2.3).

**Why doesn't Events & notifications push the WebSocket message itself?**
Request handling owns `/ws/notifications` and the customer's socket sessions. The module only hands over committed notices. If the customer is offline, the inbox is the way to recover them (§2.4, E6).

**How do you get 11 February from a festival on 12 April?**
Take the start date, subtract 2 calendar months (12 Feb), then 1 day: 11 Feb, at 00:00 in the event city's time zone.
- If that moment has already passed when the customer favourites the event, the reminder goes "now".
- At month ends, Java clamps the date: 30 Apr → 28 Feb → 27 Feb (E2).

**What if the admin moves the event after people favourited it?**
The new version makes the stored times stale, so unsent favourites get a new `notify_at`. If the event is cancelled, no reminder is sent (E2, E3).

**Why does the Premium payment go through Booking & payment?**
There is one Stripe adapter and one webhook for both kinds of payment, and Premium never calls Stripe. Premium is activated only when the webhook confirms the payment (B10).

**How can a customer not see someone else's order with `GET /orders/{orderId}`?**
The customer comes from the access token, not from the request. Another customer's order gives 404.

**Why two internal interfaces in one module?**
One per group (Payment, Booking), so each group's controllers see only what they need. The single external interface is the module's one door for everyone else.

**What do the dashed arrows mean?**
Persistence: a repository → Core database. Solid arrows are calls or messages, and they point from the caller.

---

## 7. Change history

- **30 Nov:** drawing plan agreed. The booking endpoints and the Stripe webhook were added to the contract (Internal §7g – 7i).
- **1 Dec:** both sheets drawn:
  - Events & notifications reviewed and fixed;
  - the "Activate Premium" line added (Payment service → Premium);
  - aligned with the frontend: Stripe hosted checkout, `GET /orders/{orderId}` (7j) and the "Payment status" line;
  - details in [FE-diagram-conflicts.md](../../../archive/FE-diagram-conflicts.md).
- **2 Dec:** this page was rewritten from a drawing plan into a design explanation. The plan, with who draws what, the timeline and the reviewer checklist, is kept in [archive/BE-component-diagrams-plan.md](../../../archive/BE-component-diagrams-plan.md).
