# Customer Portal — Backend Component Diagrams: design and trade-offs

**Team 12 · Milestone 2 (ARCH-D02, ARCH-D04 – D06; BE-M01 – M06)** · Last updated: 2027-01-02
**Sheets:** [`BE-Booking-Payment.drawio`](../BE-Booking-Payment.drawio) · [`BE-Events-Notifications.drawio`](../BE-Events-Notifications.drawio). Both follow the code on `dev` as it was on 2 Jan 2027: class names, interfaces and lines. Everything on them is built. The Milestone 1 version is in [m1_diagram](../../m1_diagram/BE%20docs/BE-component-diagrams.md).
**Related:** [backend walkthrough](CP-backend-walkthrough.md) (read first: the story) · [container write-up](CP-backend-container.md) · [data dictionary](../ERD%20docs/CP-data-dictionary.md) · [API contract — internal](../../../api-contract/Team12_API_Contract_Internal.md) · [external](../../../api-contract/Team12_API_Contract_External.md)

This page explains **why** the two component diagrams look the way they do:
- what each component is for;
- which design choices we made, and what we chose instead of;
- what each choice costs us.

The [backend walkthrough](CP-backend-walkthrough.md) tells the story step by step. Come here when someone asks "why?". What changed since Milestone 1 is in [§7](#7-change-history).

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

The **container diagram** ([`BE-Container.drawio`](../BE-Container.drawio)) shows every module as one box. A **component diagram** zooms into one module and shows its parts: controllers, interfaces, services, adapters and repositories. Everything outside the module stays a plain box with no internals (ARCH-D04).

ARCH-D02 asks for two modules *whose internal components talk to each other **and** to the partner subsystem **and** to an external system*:

| Module | Provider Portal | External system | Chosen |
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
- **Trade-off:** more classes, and more hops for a simple read. `GET /orders/{orderId}` goes Order controller → `BookingReadInternalApi` → Booking read service → Booking read repository, even though it only reads.

### 2.2 Interfaces drawn as their own boxes: internal vs external

- **Choice:** every module has green **interface** boxes, and the services implement them.
  - The **internal API** (e.g. `EventInternalApi`, `OrderInternalApi`) is used only by this module's controllers.
  - The **external API** (`BookingPaymentApi`; `EventApi` and `NotificationApi`) is the **only** door for other modules, and it uses external DTOs only (BE-M03 – M06). In the code it is the module's `api` package.
  - An ArchUnit test fails the build when a module uses another module's internal code.
- **Why:**
  - other modules depend on a small, stable contract, not on our services, so we can rework the Order service without touching Premium or Review;
  - the interface is easy to mock in tests;
  - drawing the interfaces makes the BE-M03/M04 rule visible on the sheet.
- **Instead of:** one service class that other modules call directly.
- **Trade-off:** more code (interfaces plus DTO mapping), and more boxes and lines on the sheet.

### 2.3 Kafka only through the Partner client; the module implements an interface, not a consumer

- **Choice:**
  - the module never talks to Kafka itself;
  - outgoing requests are handed to the **Partner client** ("Quote / cancel / eligibility", "booking.create after payment", "Send event.favorited");
  - for incoming messages, the Partner client consumes the message, checks it against the inbox, and calls the module through a Java interface with a clean DTO. Booking & payment implements `BookingReplies` and `BookingOutcomes` (the box *Partner message APIs*); Events & notifications is called through its own *Notification API*.
- **Why:**
  - correlation IDs, resends and duplicate checks (INT-U02/U03) live in **one** place;
  - the business modules stay free of Kafka code;
  - it matches the container diagram, where only the Partner client reaches the Message broker.
- **Instead of:** a `@KafkaListener` in each module.
- **Trade-off:** the Partner client is shared by every PP exchange, so a bug there affects all of them. It is also one more hop.
- **Two implementations:** `PartnerClient` is an interface. `CP_PARTNER_CLIENT=kafka` chooses the Kafka client; without it a stub with sample data answers. No module knows which one it is.

### 2.4 WebSocket only in Request handling

- **Choice:** the module never holds a socket. *Notification delivery* hands a saved notice to **Request handling** through the small interface `NotificationPusher`. Request handling owns `WS /ws/notifications` (`NotificationSocket`, profile `live-notifications`).
- **Why:**
  - one place handles socket sign-in and the customer's sessions: the browser proves its session within 5 seconds after the socket opens, and no token goes in the URL;
  - the module keeps no connection state;
  - it matches the container diagram.
- **Instead of:** a socket endpoint inside Events & notifications.
- **Trade-off:** a push is "best effort". A customer who is offline gets nothing pushed, and sees the notice when the frontend reloads `GET /notifications` (it does so on reconnect).

### 2.5 Repositories, one core database, and the outbox in the same transaction

- **Choice:**
  - each module reads and writes only its own tables through its repositories;
  - a message that must go out is saved **in the same transaction** as the business change: to PP in `kafka_request`, an email or a push in `core_outbox`;
  - the Partner client and Background jobs deliver it afterwards.
- **Why:** the change and the "send this" are saved together, so a crash can't lose the message. No table outside the data dictionary is needed.
- **Instead of:** sending to Kafka or SMTP straight after the database commit.
- **Trade-off:**
  - delivery comes a moment later (a timer looks for messages to PP every second, and for due notices every 5 seconds);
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
- **Stack:** Spring Boot 4.2 / Java 25 everywhere.
- **Tags:** green = on `dev` and running; amber "Fake PP" = our own fake Provider Portal answers until Team 11's system joins at the joint test (#139).

### 2.8 Left out on purpose

These are in the code but not drawn, so that the sheets stay readable:
- **Small helpers inside a box:** for example `RoomNames`, `ReviewedBookings` and `BookingGroups`. The hover text of the box names the important ones.
- **Stand-ins for development:** the stub Partner client, and the pretend Stripe (`DevGateway`).
- **Notification service → Premium module:** the inbox shows event notices only to a Premium customer, so it asks `PremiumApi.isActivePremium` too. The sheet draws the same question once, from the Event service.
- **Activation emails:** Account can put them in the queue of Events & notifications (`ActivationQueueApi`), which hands them back to Account to be sent (`ActivationMailApi`). The container sheet shows this as "Customer email / activation email".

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
| Payment · Presentation | **Stripe webhook controller** [Spring @RestController] | `POST /webhooks/stripe` (7i): checks the `Stripe-Signature` first (otherwise 400); applies each Stripe event once, by its event id (`inbox_message`) | The caller is Stripe, not a customer: no JWE, a different check (the signature), and different retry behaviour. Keeping it separate keeps the two kinds of security apart |
| Payment · Business | **Payment internal APIs** [Java interfaces · internal] | `PaymentInternalApi` opens a checkout; `StripeWebhookInternalApi` records what Stripe reports | The contract the controllers use (BE-M02) |
| Payment · Business | **Payment service** [Spring @Service] | Charges exactly the order total (or USD 100) once and keeps the exact cause of each failed payment. `PaymentResults` is the one class that settles a payment: for the webhook, for a page that is opened again, and for the clean-up jobs (B4). A paid order becomes SENT, its booking command is saved and `booking.create` goes to the Partner client, in one transaction; for Premium it reports the result | All payment rules in one place |
| Payment · Business | **Stripe adapter** [Stripe Java SDK] | `StripeGateway`, behind the interface `PaymentGateway`: the only class that calls Stripe. Creates the session (idempotency key + metadata `purpose`, `cpOrderId` / `subscriptionId`), reads its result, and closes it when its time is up | Keeps the vendor in one class: changing the gateway changes one class, and tests can fake Stripe |
| Payment · Data access | **Payment repository** [Spring `JdbcClient`] | `PaymentAttemptRepository`: `payment_attempt` | Only the Payment service writes payments |
| Booking · Presentation | **Order and Booking controllers** [Spring @RestController] | `OrderController`: `POST /orders` (7g) quote + DRAFT order · `GET /orders/{orderId}` (7j) · `POST /orders/{orderId}/cancel` (7h). `BookingController`: `GET /bookings/me` (7f). The customer comes from the token and the membership from Premium, **never from the request** | The customer's booking screens; return response DTOs only (BE-M05) |
| Booking · Presentation | **Partner message APIs** [Java interfaces · implemented here] | `BookingReplies`: PP's answers to `booking.create` and `booking.cancel`. `BookingOutcomes`: each new `booking.outcome.record` and `payout.status.record`. The Partner client calls them, the Outcome service implements them | The "receiving element" for PP's messages (ARCH-D02), without Kafka code (§2.3) |
| Booking · Business | **Booking internal APIs** [Java interfaces · internal] | `OrderInternalApi` (quote and order), `CancelInternalApi` (cancellation) and `BookingReadInternalApi` (My Bookings, one order) | The contracts the controllers use (BE-M02) |
| Booking · Business | **Order service** [Spring @Service] | Three classes. `OrderService` gets the tier from Premium, asks PP for the quote (with the `providerId` from search) and keeps the DRAFT order until `expiresAt`. `CancelService` sends `booking.cancel`, only before the first stay day in the **property's** time zone. `ReviewEligibilityService` asks PP whether a booking may be reviewed (B12) | Everything the customer asks PP about an order |
| Booking · Business | **Booking read service** [Spring @Service] | My Bookings in three groups (pending and active, not reviewed, past), and one order with its payment status and failure cause | Reading has its own service, so the order rules stay small |
| Booking · Business | **Outcome service** [Spring @Service] | Two classes. `BookingAnswers` saves PP's answer to a booking or a cancellation. `OutcomeService` applies each PP outcome once, and only if its version is newer: the order status, the booking mirror and CP's copy of the return payout. Then the customer is told through Events & notifications | Separates "what PP says happened" from "what the customer asked for" |
| Booking · Data access | **Booking repositories** [Spring Data JPA · Spring JDBC] | `BookingOrderRepository` writes `booking_order`; `BookingCommandRepository` writes `booking_command` and `booking_mirror`, `ReturnPayoutRepository` writes `return_payout`. `BookingReadRepository` reads them with one SQL query, `ReviewBookingRepository` checks a stay for a review | Only this module's services touch these tables |
| Module entry | **Booking & payment API** (`BookingPaymentApi`) [Java interface · external] | For other modules: Premium pays the USD 100 fee; Review checks whether a booking may be reviewed. External DTOs only | The only door into this module (BE-M03/M04) |
| Shared support | **Background jobs** | Every 5 minutes: a payment that never got its Stripe page after 35 minutes becomes FAILED (`checkout_not_opened`), and Premium is told once. Every minute: a page whose time is up is closed at Stripe, and if Stripe says it was paid, the payment is recorded | A crash between "save the attempt" and "open the page" must not leave a payment open for ever, and a lost webhook must not lose a payment |

**Build status (2 Jan 2027):** everything in this part is on `dev` and runs with our fake Provider Portal. The joint test with Team 11's system is #139.

### 3.3 Design decisions

**B1 — Booking and payment in one module, in two groups**
- **Choice:** one *Booking & payment* module (v1 had two).
- **Why:**
  - a payment only exists for an order or the Premium fee;
  - both live in the same data group (§9);
  - one transaction can settle the payment **and** save `booking.create`;
  - the module reaches both PP and Stripe, which ARCH-D02 needs.
- **Instead of:** separate Booking and Payment modules talking through interfaces.
- **Trade-off:** it's the largest module, with 14 components. Premium has to pay through this module's external API, which can look indirect at first.

**B2 — Pay first, then book**
- **Choice:** `booking.create` goes to PP only after the payment has succeeded, and it carries the payment reference. Only `PaymentResults` sends it, in the transaction that records the successful payment, and the database allows one CREATE command per order.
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

**B4 — Only Stripe itself can settle a payment**
- **Choice:** the normal way is a webhook event with a valid signature: `checkout.session.completed` or `checkout.session.expired` (`payment_intent.payment_failed` only keeps the cause). If the webhook is lost, we ask Stripe ourselves, in two places:
  - the customer opens the payment page again: we read the session first;
  - the page's time is up: the every-minute job closes the session, and Stripe's answer says if it was paid.

  Both ways end in the same class, `PaymentResults`, which settles a payment only once. The browser coming back is never taken as proof.
- **Why:**
  - a return link can be faked, or never happen (the tab is closed);
  - the webhook is signed with our secret;
  - money that was taken is never lost, even if no webhook arrives;
  - booking and Premium use the same rule.
- **Instead of:** trusting the success redirect.
- **Trade-off:**
  - the result page shows "processing" for a moment;
  - the webhook must be idempotent (each event id is applied once);
  - in local development Stripe can't reach `localhost`, so `stripe listen` must forward it.
- **A declined card changes nothing yet:** the customer can try another card on the same page. The attempt becomes FAILED, with the exact cause, when the page expires. For a lost, stolen or fraud card we show only `card_declined`, as Stripe advises.

**B5 — Idempotency-Key, and one open checkout page per order**
- **Choice:** the frontend sends an `Idempotency-Key` with `POST /payments`. The same key returns the same Stripe page, and the key is passed on to Stripe.
- **Why:** a double-click or a network retry can never charge twice.
- **Instead of:** checking for duplicates by order only.
- **Trade-off:** the frontend has to manage keys:
  - "Back to payment" reuses the key;
  - "Try again" after FAILED uses a new key;
  - a new key while a page is still open gets `409 PAYMENT_IN_PROGRESS`.

**B6 — Close the checkout page when the quote expires**
- **Choice:** a booking's session is closed when the order's `expiresAt` has passed, by the job that runs every minute.
- **Why:** PP's quote is valid for 15 minutes, but Stripe's shortest session life is 30 minutes. Without this, a customer could pay a price PP no longer honours. A Premium page simply stays open for 30 minutes.
- **Also:** an attempt that never got its page (a crash, or Stripe was down) is closed by the 5-minute clean-up after 35 minutes.
- **Trade-off:** one more Stripe call for every abandoned order, and one more scheduled job.

**B7 — Saved requests, correlation and resend for PP commands**
- **Choice:**
  - `booking.quote.create` and `booking.eligibility.get` wait for the correlated reply, because the customer is waiting;
  - `booking.create` and `booking.cancel` are saved in **`kafka_request`**, in the same transaction as the order change, and sent from there;
  - the Partner client resends unanswered requests with the **same** `correlationId`: after 5 seconds without an answer, then after 1, 3 and 9 seconds, and for a booking or a cancellation then every 60 seconds for up to an hour;
  - PP treats a repeat as the same booking. A command becomes `UNKNOWN` only when that hour is over, or when we can't use PP's answer.
- **Why:** once Stripe has taken the money, the booking must not be lost after a crash and must not be created twice (INT-U02/U03).
- **Instead of:** fire-and-forget Kafka sends.
- **Trade-off:** the booking is confirmed later, not at once. The customer sees `PENDING_APPROVAL` first and the receptionist's decision later. There are also two tables for one booking: `booking_command` says what we asked PP and how it ended (the business record), `kafka_request` holds the message and its resends (the technical record).

**B8 — PP outcomes are applied once, and only if newer**
- **Choice:**
  - the Partner client drops a repeated `outcomeId` (the inbox);
  - the Outcome service applies an outcome only when its version is higher than the stored `partner_version`.
- **Why:** Kafka can deliver a message twice or out of order. A late "PENDING_APPROVAL" must never undo "CONFIRMED".
- **One exception:** a refused cancellation has no newer version, because the booking did not change. The customer is still told.
- **Instead of:** applying every message as it comes.
- **Trade-off:** we store a version per booking, and PP must send increasing versions, as agreed with Team 11.

**B9 — A return payout, not a refund**
- **Choice:**
  - money goes back as a **return payout** from the provider, decided and sent by PP;
  - CP keeps a copy (`return_payout`) and tells the customer;
  - CP never refunds through Stripe itself.
- **Why:** it's the agreed model. The provider holds the money after the booking, so the provider pays it back.
- **Trade-off:** CP depends on PP to report the payout status, and the customer sees PENDING until PP does.

**B10 — Premium pays through this module, and is activated by Stripe's result**
- **Choice:**
  - Premium calls the *Booking & payment API* ("Pay subscription");
  - when Stripe confirms a Premium payment, the Payment service calls `PremiumApi.activate` ("Activate Premium"); when the page expires unpaid, it calls `recordFailure` with the cause;
  - the payment attempt and the Premium change are saved in one transaction.
- **Why:**
  - Stripe is handled in one place, with one adapter and one webhook endpoint;
  - Premium never calls Stripe;
  - Premium is activated only after a confirmed success.
- **Instead of:** Premium having its own Stripe code.
- **Trade-off:** Booking & payment and Premium call each other: the tier for a quote and "Activate Premium" one way, "Pay subscription" the other. These are separate calls through external APIs, not a loop between services. In Spring, the Payment service takes `PremiumApi` lazily (`ObjectProvider`), because each module needs the other at start-up.

**B11 — One read service, one query (changed in December)**
- **Choice:** `GET /orders/{orderId}` and `GET /bookings/me` go to the *Booking read service*. One SQL query reads the order together with its latest payment attempt, the PP booking and the return payout.
- **Why:**
  - a list of bookings needs one query, not one more per booking;
  - all these tables belong to this module, so no other module's data is read;
  - the order rules and the read screens change for different reasons.
- **Instead of:** asking the Payment internal APIs for the payment status (the Milestone 1 line "Payment status", now removed).
- **Trade-off:** the read query knows the payment table's columns, so a change there touches two repositories.

**B12 — Eligibility and own-review status are two separate questions**
- **Choice:**
  - Review asks Booking & payment "may this booking be reviewed?", which goes to PP as `booking.eligibility.get`;
  - the Booking read service asks Review "which bookings already have a review?" (`BookingReviewReadApi`), for `reviewId` in `GET /bookings/me`. Review answers from the review shards.
- **Why:** each module answers about its own data.
- **Trade-off:** the two modules depend on each other, at the interface level only. The code must keep these as independent queries, so that neither call triggers the other.
- **In the code:** the check is `BookingPaymentApi.checkReviewEligibility` → `ReviewEligibilityService`, drawn inside the *Order service* box. A yes from PP is also compared with our own booking. If Review can't answer, My Bookings gives 503 `REVIEW_READ_UNAVAILABLE` instead of a wrong list.

### 3.4 Lines as drawn

| # | From → to | Label on the sheet |
|---|---|---|
| 1 | Customer Portal frontend → Request handling | REST / JSON · HTTPS · JWE access token |
| 2 | Request handling → Order and Booking controllers | Booking requests |
| 3 | Request handling → Payment controller | Payment requests |
| 4 | Stripe → Request handling | Signed webhook · HTTPS |
| 5 | Request handling → Stripe webhook controller | Webhook events |
| 6 | Payment controller → Payment internal APIs | Pay order |
| 7 | Stripe webhook controller → Payment internal APIs | Record result |
| 8 | Payment internal APIs → Payment service | Payment operations |
| 9 | Payment service → Stripe adapter | Open / close checkout |
| 10 | Stripe adapter → Stripe | Checkout session · HTTPS / REST |
| 11 | Payment service → Payment repository | Save attempts |
| 12 | Payment repository → Core database | Payments · SQL / JDBC |
| 13 | Payment service → Partner client | booking.create after payment |
| 14 | Payment service → Premium module | Activate Premium · External API |
| 15 | Premium module → Booking & payment API | Pay subscription · External DTO |
| 16 | Booking & payment API → Payment service | Pay Premium fee |
| 17 | Review module → Booking & payment API | Check eligibility · External DTO |
| 18 | Booking & payment API → Order service | Eligibility |
| 19 | Order and Booking controllers → Booking internal APIs | Quote / order / cancel / list |
| 20 | Booking internal APIs → Booking read service | Read bookings |
| 21 | Partner message APIs → Outcome service | Answers, outcomes |
| 22 | Booking internal APIs → Order service | Order operations |
| 23 | Payment service → Booking repositories | Order sent, booking command |
| 24 | Order service → Booking repositories | Save orders |
| 25 | Outcome service → Booking repositories | Save outcomes |
| 26 | Booking repositories → Core database | Orders · SQL / JDBC |
| 27 | Order service → Premium module | Membership tier · External API |
| 28 | Booking read service → Review module | Own-review status · External API |
| 29 | Order service → Partner client | Quote / cancel / eligibility |
| 30 | Partner client → Message broker / Message broker → Partner client | Publish · Kafka / Consume · Kafka |
| 31 | Message broker → Provider Portal / Provider Portal → Message broker | Booking requests · Kafka / Replies, outcomes · Kafka |
| 32 | Partner client → Partner message APIs | Answers, outcomes, payouts |
| 33 | Outcome service → Events & notifications module | Notify outcome · External API |
| 34 | Booking read service → Booking repositories | Read |
| 35 | Background jobs → Payment service | Close / recover |
| 36 | Order service → Search module | City list · SearchApi (only when PP's quote has no names) |

The **Kafka messages** note on the sheet lists the operations and topics:
- `booking.quote.create`, `booking.create`, `booking.cancel` and `booking.eligibility.get` go on `pp.requests`, with replies on `pp.responses`;
- `booking.outcome.record` comes on `booking.outcome` and `payout.status.record` on `payout.status`; CP acknowledges each on `cp.responses`.

### 3.5 Flows to trace on the sheet

1. **Pay, book, confirmed:**
   - lines 1 → 2 → 19 → 22: `POST /orders`;
   - line 27 → 29 → 31: tier, then `booking.quote.create`;
   - lines 3 → 6 → 8 → 9 → 10: `POST /payments`, Stripe's page;
   - lines 4 → 5 → 7 → 8: signed webhook, SUCCEEDED (if it is lost: line 35 → 9 → 10);
   - lines 23 and 13 → 30 → 31: the order is SENT, and `booking.create` goes out;
   - PP accepts, and later confirms: lines 31 → 30 → 32 → 21 → 25;
   - line 33: notify.

   The result page reads `GET /orders/{orderId}` (lines 2 → 19 → 20 → 34).
2. **Card declined:** Stripe's page shows the decline, and the customer can try another card. If the page expires unpaid, the webhook (lines 4 → 5 → 7) makes the attempt FAILED with the exact cause. No booking is sent, and `GET /orders/{orderId}` shows the cause.
3. **Rooms gone after payment:** PP rejects with `INSUFFICIENT_AVAILABILITY` (lines 31 → 30 → 32); a wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the quote expired (`QUOTE_EXPIRED`) goes the same way. The order is rejected, PP reports a return payout, and the customer is notified (line 33).
4. **Customer cancels:** `POST /orders/{orderId}/cancel` → `CancelService` (in the Order service box) checks the window in the property's time zone → `booking.cancel` (with `bookingRef`, `cpOrderId` and `customerId`), saved in `kafka_request` → PP's reply, which carries the cancellation and the payout status. Only if the payout changes later, a `payout.status.record` follows. If PP refuses (`CANCELLATION_CLOSED`), the cancel command becomes REJECTED and the booking keeps its status.
5. **Premium payment:** Premium → "Pay subscription" (lines 15 → 16 → 9 → 10) → Stripe's page → signed webhook (lines 4 → 5 → 7 → 8) → Payment service → "Activate Premium" (line 14).

---

## 4. Events & notifications

### 4.1 Purpose

- **Events:** Premium-only regional events, created by admins, which Premium customers can favourite.
- **The reminder:** two months before the event, CP asks PP for the top 2 providers in that city and shows them in a live notification (CP-EVENT-M02/M03, U01 – U03).
- **Notices:** every other customer notice too, for booking outcomes and for Premium starting and ending: the in-app inbox, the live push, and email where the policy says so.

### 4.2 Components

| Group · band | Component [technology] | Does | Why it exists |
|---|---|---|---|
| Events · Presentation | **Admin event controller** [Spring @RestController] | `GET /admin/events` (every event not ended, cancelled too), `POST /admin/events`, `PUT /admin/events/{eventId}`; admin only; a stale version → 409 `VERSION_CONFLICT`; a new start date gives unsent favourites a new reminder time, and a cancelled event stops its reminders | Admin screens are kept apart from customer screens (different role check) |
| Events · Presentation | **Event controller** [Spring @RestController] | `GET /events`, `GET /events/favorites`, `POST /events/{eventId}/favorite`, `DELETE /events/{eventId}/favorite`; active Premium only | The customer's event screens |
| Notifications · Presentation | **Notification controller** [Spring @RestController] | `GET /notifications` (cursor, unread filter), `POST /notifications/{notificationId}/read`; own notices only | The inbox; the frontend reloads it after a reconnect |
| Interfaces | **Event internal API** · **Notification internal API** [Java interface · internal] | Browse, favourite and manage events · read the inbox and mark read | Contracts for this module's own controllers |
| Interfaces | **Event API** (`EventApi`) [Java interface · external] | `claimDueFavorites`, `markNotified`, `findNotifiable` | The notification part asks the event part through a small interface; it never reads the event tables |
| Module entry | **Notification API** (`NotificationApi`) [Java interface · external] | `notifyBookingOutcome`, `notifyCancellationRefused`, `notifyEventSuggestion`, `notifyPremiumActivated`, `notifyPremiumExpired`, `deliverPending` | The only door for other modules, for the delivery timer **and** for PP's suggestions: the Partner client calls `notifyEventSuggestion` with each `event.notification`. It is the receiving element (ARCH-D02), without Kafka code (§2.3). An empty list is a normal answer |
| Events · Business | **Event service** [Spring @Service] | Events and favourites; implements both event interfaces. Asks Premium (active?) and Search (time zone). Works out `notify_at`, and works it out again when the date changes. Answers "may this favourite still be notified?" | Event rules in one place |
| Events · Business | **Reminder scheduler** [Spring @Component] | Reads due favourites through `EventApi`, sends `event.favorited` through the interface `EventFavoritedSender` (the Partner client implements it), then marks the favourite as notified. Without Kafka there is no sender, and the reminders wait | The sending side of CP-EVENT-U03 |
| Notifications · Business | **Notification service** [Spring @Service] | Checks, removes duplicates (one key per channel) and saves the notice, up to 2 suggestion snapshots and the outbox row **in the caller's transaction**; event notices are in-app only. Reads the membership from `PremiumApi` | One place that decides "who gets told what, and how" |
| Notifications · Business | **Notification delivery** [Spring @Component] | Takes due outbox rows one by one, each in its own short transaction: pushes in-app notices, sends the booking-confirmed and Premium-ended emails. Retries after 1, 5, 15 and 60 seconds; the fifth failure marks the notice FAILED | Sending is slow and can fail, so it is separate from saving |
| Notifications · Business | **Push eligibility** [Spring @Service] | Asks once more, right before a push, if an event notice may still be shown | Premium can end, or the favourite can be removed, between saving and pushing |
| Data access | **Event repositories** [Spring JDBC · JdbcClient] | `RegionalEventRepository`, `EventFavoriteRepository`: `regional_event`, `event_favorite`; find and claim due favourites | Only the Event service uses them |
| Data access | **Notification repository** [Spring JDBC · JdbcClient] | `notification`, `notification_suggestion`, and the outbox rows for the notices | Only the notification services use it |

**Build status (2 Jan 2027):** everything in this part is on `dev` and runs with our fake Provider Portal: events and favourites, the inbox with delivery and Mailtrap, the live socket, the reminder and PP's suggestions. The joint test with Team 11's system is #139.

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
  - when a customer favourites an event, the Event service stores `notify_at` = 00:00 city time on (start date − 2 calendar months − 1 day), or "now" if that moment has already passed;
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

**E3 — Everything is checked again at the due time, and again before the push**
- **Choice:** `EventApi` gives only favourites that may still be notified:
  - the customer is still Premium;
  - the favourite still exists;
  - the event is still PUBLISHED and hasn't ended;
  - the version still matches.

  *Push eligibility* asks the same question again right before a live push.
- **Why:** up to months pass between favouriting and the reminder, and PP's answer takes time too.
- **A failure is not "no":** if the question itself fails, an error is thrown and the notice is tried again. It is never read as an empty answer, so nothing is dropped by mistake.
- **Trade-off:** extra reads at send time. A customer whose Premium has lapsed misses the reminder, which is intended.

**E4 — Timers start the work, the module does it**
- **Choice:** Background jobs hold no rules. Every 5 seconds a timer calls `NotificationApi.deliverPending`; the Reminder scheduler runs every 10 seconds. The due rows are in our own tables.
- **Why:** it's the same rule as on the container diagram: shared support only starts work through the module. The module schedules work by saving rows, so nothing is lost when the app restarts.
- **Trade-off:** the external API also carries job methods, not only business methods.

**E5 — A dedicated consumer for `cp.events`**
- **Choice:** `event.notification` arrives on CP's own events topic `cp.events`, read by a separate consumer in the Partner client (`EventMessages`, CP-EVENT-U02).
- **Two different confirmations:** when the **broker** has stored `event.favorited`, the favourite is marked as notified. **PP's answer** comes later and is matched by `correlationId` to our saved request.
- **One notice each:** the favourite and the event version are the key, so a repeated or late answer gives no second notice. A suggestion we can't use is skipped: the notice has 0 to 2 suggestions.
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

**E7 — Event reminders are in-app only; emails only for booking confirmed and Premium ended**
- **Choice:** there are two kinds of email, and event suggestions are IN_APP only. The address is asked from Account (`AccountApi.emailOf`) at the moment of sending; it is never stored in this module and never logged.
- **Why:** this is the email policy in the internal contract §9. The SRS asks for a real-time in-app notification for events.
- **Trade-off:** a customer who isn't using the app sees the suggestion only the next time they open it.

**E8 — Suggestions are saved as snapshots**
- **Choice:** `notification_suggestion` keeps the hotel's name, logo, rating, the room's name and type, and the nightly price (USD cents) as PP sent them.
- **Why:**
  - the inbox shows what the customer was actually told;
  - showing it needs no call to PP.
- **Trade-off:** the price can be out of date later. That is fine for a snapshot, because the real price is always fixed by the quote.

### 4.4 Lines as drawn

| # | From → to | Label on the sheet |
|---|---|---|
| 1 | Customer Portal frontend → Request handling | REST / JSON · HTTPS · JWE access token |
| 2 – 4 | Request handling → Admin event controller / Event controller / Notification controller | Admin requests · Event and favourite requests · Inbox requests |
| 5 – 6 | Admin event controller / Event controller → Event internal API | Manage events · Browse / favourite |
| 7 | Event internal API → Event service | Event operations |
| 8 | Event service → Search module | City time zone · SearchApi |
| 9 | Event service → Premium module | Active Premium? · PremiumApi |
| 10 | Event API → Event service | Implemented by Event service |
| 11 | Reminder scheduler → Event API | Due favourites, mark as sent |
| 12 | Reminder scheduler → Partner client | Send event.favorited |
| 13 – 16 | Partner client ↔ Message broker ↔ Provider Portal | Publish · Kafka · event.favorited · Kafka · event.notification · Kafka · Consume · Kafka |
| 17 | Partner client → Notification API | event.notification · up to 2 suggestions |
| 18 | Partner client → Event API | Event name, place |
| 19 | Notification controller → Notification internal API | Read / mark read |
| 20 | Notification internal API → Notification service | Inbox / notice operations |
| 21 | Notification API → Notification service | Save notice / send due |
| 22 | Notification service → Event API | Event still valid? |
| 23 | Notification service → Notification delivery | Send due notices |
| 24 – 25 | Notification delivery → Push eligibility → Event API | May push? · Ask again before push |
| 26 – 27 | Notification delivery → Request handling → Customer Portal frontend | Push notice · NotificationPusher · Live notices · WSS |
| 28 | Notification delivery → Account module | Customer email · AccountApi |
| 29 – 30 | Notification delivery → Email & file clients → Mailtrap | Booking / Premium email · Send email · SMTP / TLS |
| 31 – 32 | Premium module / Booking & payment module → Notification API | Premium notices · Booking outcomes (External DTO) |
| 33 – 34 | Background jobs → Notification API / Reminder scheduler | Send due notices every 5 s · Run reminders |
| 35 – 38 | Services → repositories | Save events, favourites · Save notice + outbox row · Due rows, attempts · Read notice |
| 39 – 40 | Repositories → Core database | Event data · SQL / JDBC · Notices + outbox · SQL / JDBC |

### 4.5 Flows to trace on the sheet

1. **Favourite → reminder → suggestion:**
   - a Premium customer favourites the 12 Apr festival (lines 1 → 3 → 6 → 7 → 9 → 8), and the Event service saves `notify_at` = 11 Feb 00:00 city time (line 35);
   - at that time, Background jobs start the Reminder scheduler (line 34), which takes the due favourites that are still valid (lines 11 → 10) and sends `event.favorited` (lines 12 → 18 → 13 → 14);
   - PP's top 2 come back on `cp.events` (lines 15 → 16 → 17 → 21);
   - the notice is checked and saved (line 22), then pushed live (lines 33 → 23 → 24 → 25 → 26 → 27).
2. **Admin moves the date:** `PUT /admin/events/{eventId}` (lines 2 → 5 → 7) → unsent favourites get a new `notify_at` (lines 8 and 35).
3. **Booking confirmed:** Booking & payment → Notification API (lines 32 → 21) → inbox, live push (lines 24 – 27) and an email to Mailtrap (lines 28 – 30).
4. **Customer was offline:** the push is lost. When the socket reconnects, the frontend reloads `GET /notifications` (lines 1 → 4 → 19 → 20), so nothing is missed.

---

## 5. How the diagrams meet the requirements

| Requirement | Where it shows |
|---|---|
| ARCH-D02: components talk to each other, to the partner and to an external system | Booking & payment: Partner client ↔ PP, Stripe adapter ↔ Stripe. Events & notifications: Partner client ↔ PP, Email & file clients → Mailtrap |
| ARCH-D02: "relevant paths and receiving elements" | Partner message APIs and the Notification API receive PP's messages; the Stripe webhook controller receives Stripe's |
| ARCH-D04: other containers are abstract | Request handling, the Partner client, the other modules, the data stores, PP, Kafka, Stripe and Mailtrap have no internals |
| ARCH-D05: responsibilities, technology, protocols | Every box has [technology] and one line saying what it does. Lines leaving the application name REST / HTTPS, Kafka, WebSocket (WSS), SMTP / TLS, SQL (JDBC) |
| ARCH-D06: consistent with the container | Same names, colours, key and stack; Kafka only through the Partner client; WebSocket only through Request handling |
| BE-M02: Controller → Service → Repository | The Presentation / Business / Data access bands; no controller reaches a repository |
| BE-M03 / M04: modules talk only through external interfaces | `BookingPaymentApi`, `EventApi` and `NotificationApi` are the only entry points; a line to another module names the interface or says "External API" / "External DTO". ArchUnit checks it |
| BE-M05 / M06: DTOs | The notes on both sheets: controllers return response DTOs; other modules get external DTOs only |
| INT-U02 / U03: correlation and resend | The Partner client's text and the Kafka messages note; B7 above |
| CP-EVENT-U02 / U03: dedicated consumer, reminder timing | E5; the reminder timing note on the sheet |

---

## 6. Questions the lecturer may ask

**Why is the Stripe webhook controller separate from the Payment controller?**
Its caller is Stripe, not a customer. It has no JWE; it's checked by the Stripe signature instead, and Stripe retries on its own schedule. Keeping it separate keeps the two kinds of security apart (B4).

**The server crashes right after Stripe takes the money. Is the booking lost?**
No:
- the webhook marks the payment SUCCEEDED and saves `booking.create` in `kafka_request`, in one transaction;
- if the crash comes before that, Stripe retries the webhook, and our own job asks Stripe when the page's time is up (B4);
- if it comes after, the saved message is sent when the app is back (B7).

**PP sends the same outcome twice, or an old one arrives late. What happens?**
- The Partner client drops a repeated `outcomeId` (the inbox).
- The Outcome service ignores any version that isn't newer than the stored one (B8).

**The customer double-clicks "Pay". Are they charged twice?**
No. Both requests carry the same Idempotency-Key, so they get the same Stripe page. Stripe gets the same key too (B5).

**Why is there no Kafka consumer in the module?**
Correlation, resends and duplicate checks are kept in the Partner client, the only Kafka adapter. It calls the module through an interface with a clean, checked DTO, so the module has no Kafka code (§2.3).

**Why doesn't Events & notifications push the WebSocket message itself?**
Request handling owns `/ws/notifications` and the customer's socket sessions. The module only hands over saved notices. If the customer is offline, the inbox is the way to recover them (§2.4, E6).

**How do you get 11 February from a festival on 12 April?**
Take the start date, subtract 2 calendar months (12 Feb), then 1 day: 11 Feb, at 00:00 in the event city's time zone.
- If that moment has already passed when the customer favourites the event, the reminder goes "now".
- At month ends, Java clamps the date: 30 Apr → 28 Feb → 27 Feb (E2).

**What if the admin moves the event after people favourited it?**
The new version makes the stored times stale, so unsent favourites get a new `notify_at`. If the event is cancelled, no reminder is sent (E2, E3).

**Why does the Premium payment go through Booking & payment?**
There is one Stripe adapter and one webhook for both kinds of payment, and Premium never calls Stripe. Premium is activated only when Stripe confirms the payment (B10).

**How can a customer not see someone else's order with `GET /orders/{orderId}`?**
The customer comes from the access token, not from the request. Another customer's order gives 404.

**Why two internal interfaces in one module?**
One set per group (Payment, Booking), so each group's controllers see only what they need. The single external interface is the module's one door for everyone else.

**What do the dashed arrows mean?**
Persistence: a repository → Core database. Solid arrows are calls or messages, and they point from the caller.

---

## 7. Change history

- **2 Jan 2027 (final check against the code, #207):** everything is on `dev`, so all tags are green; only the Provider Portal is still our fake one.
  - *Booking & payment:* "Booking outcome handler" → Partner message APIs, two interfaces this module implements. After a payment the Payment service itself saves the command and hands `booking.create` to the Partner client; the line to the Booking internal APIs is gone. New line to the Search module. The clean-up jobs also recover a payment whose webhook was lost (B4).
  - *Events & notifications:* the "Event suggestion handler" box is gone, because the Partner client calls the Notification API directly. New line Partner client → Event API.
  - Messages to PP are saved in `kafka_request`; `core_outbox` holds notices and emails only.
- **25 Dec (Milestone 2):** both sheets were redrawn from the code, one draw.io file per diagram, with build-status tags.
  - *Booking & payment:* "Booking controller" → Order and Booking controllers; "Booking service" → Order service; "Order repository" → Booking repositories; new Booking read service (B11) and Background jobs clean-up (B6). The line "Payment status" is gone.
  - *Events & notifications:* "Push sender" → Notification delivery; "Email composer" → Push eligibility, because the delivery sends the emails itself; new Event API and Account module. The Event service works out the reminder time, not the Reminder scheduler. The repositories use Spring JDBC.
  - Prices are in USD.
- **1 – 2 Dec (Milestone 1):** both sheets were drawn and this page was written. See the [Milestone 1 version](../../m1_diagram/BE%20docs/BE-component-diagrams.md#7-change-history).
