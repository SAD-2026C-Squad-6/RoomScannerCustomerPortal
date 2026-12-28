> **Superseded on 2 Dec 2026** by [BE-component-diagrams.md](../diagram/m1_diagram/BE%20docs/BE-component-diagrams.md), which now explains the design (purpose, choices, trade-offs). This file is kept as the drawing plan used on 30 Nov – 1 Dec.

# Customer Portal — Backend Component Diagrams (plan)

**Team 12 · Milestone 1 (ARCH-D02, ARCH-D04 – D06) · Board card #16** · Last updated: 2026-12-01
**Status:** both drawn in [`CP-diagram.drawio`](../diagram/m1_diagram/CP-diagram.drawio). Diagram 1 (Booking & payment) is on sheet "BE - Booking and Payment" (drawn 1 Dec, waiting for review); Diagram 2 (Events & notifications) is on sheet "BE-Noti & Event" (reviewed and fixed 1 Dec). **Due:** Tue 1 Dec 2026.
**Related:** [container diagram write-up](../diagram/m1_diagram/BE%20docs/CP-backend-container.md) (sheet "BE Container v2" in [`CP-diagram.drawio`](../diagram/m1_diagram/CP-diagram.drawio)) · [API contract — internal](../api-contract/Team12_API_Contract_Internal.md) · [API contract — external](../api-contract/Team12_API_Contract_External.md) · [data dictionary](../diagram/m1_diagram/ERD%20docs/CP-data-dictionary.md)

This page plans the two backend component diagrams: which module each one zooms into, who draws it, which components go inside, which boxes sit around it, and which lines to draw. Draw from this page; if something here turns out wrong while drawing, fix it here too.

---

## Contents

- [1. Which modules, and why](#1-which-modules-and-why)
- [2. Who draws what](#2-who-draws-what)
- [3. Rules for both diagrams](#3-rules-for-both-diagrams)
- [4. Diagram 1 — Booking & payment (Ngọc Tài)](#4-diagram-1--booking--payment-ngọc-tài)
- [5. Diagram 2 — Events & notifications (Kiếm Minh)](#5-diagram-2--events--notifications-kiếm-minh)
- [6. Reviewer checklist](#6-reviewer-checklist)
- [7. Timeline](#7-timeline)

---

## 1. Which modules, and why

**ARCH-D02:** two backend component diagrams, each for one module *whose internal components communicate with each other **and** interact with the partner subsystem **and** an external system*.

| Module (container v2) | Provider Portal | External system | Chosen |
|---|---|---|---|
| **Booking & payment** | ✓ quote, create, cancel, outcomes (Kafka) | ✓ Stripe | **Diagram 1** |
| **Events & notifications** | ✓ `event.favorited` / `event.notification` (Kafka) | ✓ Mailtrap (booking and Premium emails) | **Diagram 2** |
| Review | ✓ eligibility, rating statistics | ✗ Redis and the shards are our own stores | — |
| Account | ✗ | ✓ Google | — |
| Search | ✓ | ✗ | — |

Both chosen modules combine two related features. BE-M01 allows that ("a business feature or related feature group"); the reasons are in [CP-backend-container.md](../diagram/m1_diagram/BE%20docs/CP-backend-container.md) §2.2.

## 2. Who draws what

| | Ngọc Tài | Kiếm Minh |
|---|---|---|
| Draws | **Booking & payment** | **Events & notifications** |
| Reviews | Minh's diagram | Tài's diagram |
| Sheet in [`CP-diagram.drawio`](../diagram/m1_diagram/CP-diagram.drawio) | "BE - Booking and Payment" | "BE-Noti & Event" |

Reviewer ≠ doer (TW-M02). Both diagrams are sheets in the same drawio file, so only one person edits that file at a time: save and close draw.io before someone else opens it.

## 3. Rules for both diagrams

The two diagrams must look like a pair and match the container diagram (ARCH-D06).

**Title**
- "RoomScanner | Customer Portal backend — component diagram: Booking & payment"
- "RoomScanner | Customer Portal backend — component diagram: Events & notifications"

**Inside the module**
- The module is the outer dashed boundary, labelled with its name and **[Spring Boot module]**.
- Inside it, three dashed bands, top to bottom: **Presentation · Business · Data access** (BE-M02: presentation never calls a repository).
- Each component box: **Name** / [technology] / one line saying what it does. Same font sizes as container v2 (20 / 13 / 16 px).
- Interfaces get their own boxes:
  - the **external service interface** — the only box other modules may call (BE-M03 / BE-M04);
  - the **internal service interface** — called only by this module's controllers and handlers.
- One note line in the boundary header: "Controllers return response DTOs; other modules get external DTOs only" (BE-M05 / BE-M06).

**Around the module (ARCH-D04)**
- Everything outside is a plain box with **no internals**: other modules, Request handling, Partner client, Background jobs, Email & file clients, the data stores, the Provider Portal, Kafka and the external systems.
- Use **exactly the names from container v2** ("Request handling", "Partner client", "Core database", "Message broker", "Provider Portal", "Stripe", "Mailtrap" …) and the same colours: blue = application, purple = shared support, grey = external, cylinder = data store.

**Lines (ARCH-D05)**
- Arrow = direction of the call. Label = **purpose · protocol**.
- Calls inside the application are in-process method calls: label the purpose only, as on the container diagram.
- Lines that leave the application name the protocol: REST / JSON · HTTPS, Kafka, WebSocket (WSS), SMTP / TLS, SQL (JDBC).

**Two things that must match the container diagram**
- **Kafka only through the Partner client.** The module never talks to Kafka itself; it has a *handler* that the Partner client calls when a message for it arrives.
- **WebSocket stays in Request handling.** The module hands each new notice to Request handling, which pushes it to the browser.

**Stack:** Spring Boot / Java everywhere — no Node.js / JavaScript labels.

## 4. Diagram 1 — Booking & payment (Ngọc Tài)

### Components

| Band | Component [technology] | Does |
|---|---|---|
| Presentation | **Booking controller** [Spring @RestController] | `POST /orders` (quote + draft order), `GET /orders/{orderId}` (one order with its payment status), `POST /orders/{orderId}/cancel`, `GET /bookings/me` |
| | **Payment controller** [Spring @RestController] | `POST /payments` with the Idempotency-Key header; returns the address of Stripe's checkout page |
| | **Stripe webhook controller** [Spring @RestController] | `POST /webhooks/stripe` — checks the Stripe signature, records the final payment status |
| | **Booking outcome handler** [Spring @Component] | Called by the Partner client for `booking.outcome.record` from PP; each outcome is recorded once (inbox) |
| Business | **Booking & payment API** [Java interface — external] | For other modules: Premium → "Pay subscription"; Review → "Check eligibility" |
| | **Booking service** [Java interface — internal + @Service] | Quote → draft order → paid → sent → accepted; cancellation window in the property's time zone; booking groups |
| | **Payment service** [Java interface — internal + @Service] | Opens Stripe's checkout page for exactly the quote total (or USD 100 for Premium), never twice, keeps the exact failure cause; only the webhook settles a payment |
| | **Outcome service** [@Service] | Applies PP outcomes only when their version is newer; keeps CP's copy of the return payout |
| | **Stripe adapter** [Stripe Java SDK] | Creates the checkout session, and closes it when the order's quote expires |
| Data access | **Order repository** [Spring Data JPA] | `booking_order`, `booking_command`, `booking_mirror`, `return_payout` |
| | **Payment repository** [Spring Data JPA] | `payment_attempt` |

### Boxes around it (no internals)

Customer Portal frontend · Request handling · Premium module · Review module · Events & notifications module · Partner client · Core database · Message broker · Provider Portal · **Stripe**

### Lines

| # | From → to | Label |
|---|---|---|
| 1 | Customer Portal frontend → Request handling → Booking controller / Payment controller | REST / JSON · HTTPS (JWE access token) |
| 2 | Controllers → Booking service / Payment service | via the internal interface |
| 3 | Booking service → Premium module | Check entitlement (membership tier for the quote) |
| 4 | Booking service → Partner client → Message broker → **Provider Portal** | `booking.quote.create` · `booking.create` · `booking.cancel` · Kafka |
| 5 | Payment service → Stripe adapter → **Stripe** | Checkout session · HTTPS / REST |
| 6 | Stripe → Request handling → Stripe webhook controller | Signed webhook · HTTPS |
| 7 | Payment service → Booking service | Payment succeeded → send the booking order (pay first, then book) |
| 8 | Provider Portal → Message broker → Partner client → Booking outcome handler → Outcome service | `booking.outcome.record` · Kafka |
| 9 | Outcome service → Events & notifications module | Notify booking outcome |
| 10 | Premium module → Booking & payment API → Payment service | Pay subscription |
| 11 | Review module → Booking & payment API → Booking service → Partner client | Check eligibility → `booking.eligibility.get` · Kafka |
| 12 | Order repository / Payment repository → Core database | SQL (JDBC) |
| 13 | Payment service → Premium module | Activate Premium (when the Stripe webhook confirms a Premium payment) |
| 14 | Booking controller → Payment internal API | Payment status (`GET /orders/{orderId}` reads the order's latest payment attempt) |

Line 4 is drawn as one line. Mention in its hover text that `booking.create` and `booking.cancel` go out through the outbox, so nothing is lost after a crash, and that unanswered requests are resent with the same `correlationId`.

### As drawn (1 Dec) — differences from the plan above

- **Interfaces are their own green boxes,** as on Diagram 2: *Payment internal API*, *Booking internal API*, and the external *Booking & payment API* ("MODULE ENTRY"). The services implement them.
- **The module has two groups,** *Payment* (left, next to Stripe) and *Booking* (right, next to the Partner client), with *Presentation / Business / Data access* labels beside the rows.
- **Line 6 is drawn as two lines:** Stripe → Request handling "Signed webhook · HTTPS", then Request handling → Stripe webhook controller "Webhook events".
- **One extra line:** Booking service → Review module "Own-review status". `GET /bookings/me` (7f) returns each booking's `reviewId`, and the container already shows Booking & payment ↔ Review both ways.
- **Two crossings, drawn as line jumps:** Booking service → Partner client jumps Booking internal API → Outcome service; Booking service → Premium ("Check entitlement") jumps Review → Booking & payment API.
- **Line 13 was added after the first drawing:** when Stripe's signed webhook (7i) confirms a Premium payment, the Payment service tells Premium the result, so Premium activates only after a confirmed success. Premium and Review swapped places at the bottom (Premium now sits below the Payment group), so this line needs no crossing. The container's Booking & payment → Premium line now reads "Check entitlement / Activate Premium".
- **Frontend alignment (1 Dec, later):** to match the frontend diagrams, payments use Stripe's hosted checkout page. The Stripe box, the Stripe adapter, its two lines, the Payment controller and the note now say "checkout session", and the webhook is the only source of a payment result. The Booking controller also serves `GET /orders/{orderId}` (7j), so line 14 was added: Booking controller → Payment internal API "Payment status". It runs through the empty middle column and crosses no other line. Details in [FE-diagram-conflicts.md](FE-diagram-conflicts.md).

### Flows to trace on it

1. **Pay, book, confirmed:** `POST /orders` → quote from PP → `POST /payments` → Stripe's checkout page → signed webhook → `booking.create` → PP confirms → notification. The result page reads `GET /orders/{orderId}`.
2. **Card declined:** Stripe's page shows the decline, and the webhook keeps the exact cause; if the page closes unpaid, the payment is `FAILED` with that cause → no booking order is sent → `GET /orders/{orderId}` shows the cause.
3. **Rooms gone after payment:** PP rejects with `INSUFFICIENT_AVAILABILITY` → order rejected → return payout from the provider → notification.
4. **Customer cancels:** `POST /orders/{orderId}/cancel` → window check → `booking.cancel` → PP's outcome with the payout status.
5. **Premium payment:** `POST /subscriptions` → Premium → "Pay subscription" → Stripe's checkout page → the signed webhook (7i) → Payment service → Premium "Activate Premium".

## 5. Diagram 2 — Events & notifications (Kiếm Minh)

### Components

| Band | Component [technology] | Does |
|---|---|---|
| Presentation | **Admin event controller** [Spring @RestController] | `POST /admin/events`, `PUT /admin/events/{id}` — admin only, version check |
| | **Event controller** [Spring @RestController] | `GET /events`, `POST /events/{id}/favorite`, `DELETE /events/{id}/favorite` — Premium only |
| | **Notification controller** [Spring @RestController] | `GET /notifications`, `POST /notifications/{id}/read` |
| | **Event suggestion handler** [Spring @Component] | Called by the Partner client's dedicated `cp.events` consumer for `event.notification` (CP-EVENT-U02) |
| Business | **Notification API** [Java interface — external] | For other modules: Booking & payment → booking outcomes; Premium → expiry notices |
| | **Event service** [Java interface — internal + @Service] | Events, favourites, Premium check |
| | **Reminder scheduler** [@Service] | Works out `notify_at`: 00:00 city time on (start date − 2 months − 1 day), e.g. 12 Apr → 11 Feb; recomputes it when the event date moves; at the due time re-checks Premium, then sends `event.favorited` |
| | **Notification service** [Java interface — internal + @Service] | Creates the notification (with PP's two suggestions for events), marks it read |
| | **Push sender** [@Service] | Hands each new notice to Request handling's WebSocket |
| | **Email composer** [@Service] | Builds the booking-confirmed and Premium-expiry emails and hands them to Email & file clients |
| Data access | **Event repository** [Spring Data JPA] | `regional_event`, `event_favorite` |
| | **Notification repository** [Spring Data JPA] | `notification`, `notification_suggestion` |

### Boxes around it (no internals)

Customer Portal frontend · Request handling · Premium module · Booking & payment module · Search module · Background jobs · Partner client · Message broker · Provider Portal · Email & file clients · **Mailtrap** · Core database

### Lines

| # | From → to | Label |
|---|---|---|
| 1 | Customer Portal frontend → Request handling → the three controllers | REST / JSON · HTTPS (JWE access token) |
| 2 | Controllers → Event service / Notification service | via the internal interface |
| 3 | Event service → Premium module | Check Premium |
| 4 | Event service → Search module | City time zone (for `notify_at`) |
| 5 | Event service → Reminder scheduler | Schedule / reschedule the reminder |
| 6 | Background jobs → Notification API → Reminder scheduler | Due reminders (Background jobs call the module only through its external interface, as on the container diagram) |
| 7 | Reminder scheduler → Partner client → Message broker → **Provider Portal** | `event.favorited` · Kafka |
| 8 | Provider Portal → Message broker (`cp.events`) → Partner client → Event suggestion handler → Notification service | `event.notification` (top 2 providers) · Kafka |
| 9 | Booking & payment module / Premium module → Notification API → Notification service | Notify customer |
| 10 | Notification service → Push sender → Request handling → Customer Portal frontend | Live notifications · WebSocket (WSS) |
| 11 | Notification service → Email composer → Email & file clients → **Mailtrap** | Send email · SMTP / TLS |
| 12 | Event repository / Notification repository → Core database | SQL (JDBC) |

### Flows to trace on it

1. **Favourite → reminder → suggestion:** Premium customer favourites the 12 Apr festival → `notify_at` = 11 Feb 00:00 city time → `event.favorited` → PP's top 2 → live notification.
2. **Admin moves the date:** `PUT /admin/events/{id}` → unsent favourites get a new `notify_at`.
3. **Booking confirmed:** Booking & payment → Notification API → inbox + live push + email to Mailtrap.

## 6. Reviewer checklist

Tick these on the other person's diagram before approving #16:

- [ ] One module only; its components talk to each other, **and** to the Provider Portal, **and** to an external system (ARCH-D02).
- [ ] Every box outside the module has no internals (ARCH-D04).
- [ ] Every box shows its technology; every line shows its purpose, and its protocol when it leaves the application (ARCH-D05).
- [ ] Names, colours and boxes match container v2 (ARCH-D06); Spring Boot everywhere.
- [ ] Presentation → Business → Data access only; other modules call only the external interface (BE-M02 – M04).
- [ ] Kafka only through the Partner client; WebSocket only through Request handling.
- [ ] Endpoints and Kafka operations match the API contract.
- [ ] The flows in §4 / §5 can be followed box by box.

## 7. Timeline

| When | What |
|---|---|
| Mon 30 Nov | Plan agreed; booking endpoints and the Stripe webhook added to the API contract (Internal §7g – 7i) |
| Tue 1 Dec | Both diagrams drafted; cross-review in the evening |
| Wed 2 Dec | Fixes from the review; shown at the internal meeting |
| Thu 3 Dec | Exported images go into the design report (#18) and the feature traces (#19) |
