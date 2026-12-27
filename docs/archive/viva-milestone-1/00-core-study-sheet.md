# Viva core sheet: what every member must be able to answer

**Team 12 · Customer Portal · Milestone 1 interview, Wed 9 Dec 2026**

**How the interview works:**
- The lecturer opens the **submitted report** and the diagrams, and asks about the data model, the features, the architecture and the justifications we wrote.
- He asks each person about the tasks their name is on in the contribution sheet, as worker **or** reviewer. Your own sheet in this folder covers those tasks: [Ngọc Tài](01-ngoc-tai.md) · [Kiếm Minh](02-kiem-minh.md) · [Edward](03-edward.md) · [Nhật Anh](04-nhat-anh.md).
- This sheet is the part **everyone** must know.

**How to answer:**
- Point at the figure, give the choice in one sentence, then the reason, then the cost: **"we chose X, because Y; the cost is Z."**
- Every answer below says where it is in the report, so you can point at it while he has it open.
- Our report numbers the figures **1 to 13**. Its table of figures was not refreshed after the last caption fix, so it lists the component diagrams as 11–14. Go by the caption under the picture.

---

## 1. The 60-second story (be able to say this without notes)

> RoomScanner is a hotel booking platform. Our squad has two teams: we (Team 12) build the **Customer Portal**, where customers search, book, pay, review and get Premium. Team 11 builds the **Provider Portal**, where providers manage rooms, prices and bookings.
>
> Our **frontend** is one React (Vite) app, split into 12 feature modules. Inside each module, UI only renders, hooks hold the logic, and services make the API calls through one HTTP library. Shared data lives in one Zustand store. That's the **Medium** frontend.
>
> Our **backend** is one Spring Boot app, a **modular monolith** with six modules: Account, Premium, Search, Booking & payment, Review, Events & notifications. Each module has its own controller, service and repository, and modules only talk through interfaces. That's the **Medium** backend.
>
> Everything between us and Team 11 goes over **Kafka**, through one Partner client. That's our **Ultimo** integration. Data lives in a core PostgreSQL database, plus **two review shards** split by `provider_id` (reviews are our Primary Resource), two Redis instances (auth and rating cache) and MinIO for avatars.
>
> The key rule: **quote, then pay, then book.** The customer pays on Stripe's page, only Stripe's signed webhook proves the payment, and only then do we send the booking to the Provider Portal.

---

## 2. Scope and levels (report §1, p4–5)

| Question | Answer |
|---|---|
| What levels did you pick? | Frontend **Medium** (modularized components). Backend **Medium** (modular monolith), with **Ultimo Kafka** integration. |
| Which Ultimo features? | Google SSO, the 2-month event timing, and rating queries that read only the right shard. Bonus designs: the event reminder (CP-EVENT-U03) and full-text room search (CP-SEARCH-M01, which the Provider Portal runs). |
| What did you leave out, and why? | Headless components (FE-U01/U02), account sharding, escrow, circuit breakers, and the cross-ecosystem PMS. Each is beyond our chosen levels or the PP's side. These skips are recorded in the milestone tracker [4]. |
| What are the 7 CP features? | Registration · login & session · profile · search & room details · Premium & regional events · reviews & rating statistics · booking, payment & outcomes. |

---

## 3. Data model (Figure 1, report §2 and §6.3)

**Where data lives** (five stores, report p6–7):

| Store | Holds | Why separate |
|---|---|---|
| Core PostgreSQL (22 tables) | accounts, customers, Premium, events, notifications, orders, payments, outbox/inbox | one transaction can change an order **and** queue its message, so a crash can't lose the message |
| 2 review shards (PostgreSQL, 8 tables each) | reviews, scores, feedback, archive, statistics version, review outbox | reviews are our Primary Resource and **must** be sharded (BE-M07) |
| Auth Redis | revoked tokens, failed-login counters, lockout, Google sign-in ticket (10 min) | a dedicated store for revocation is required (CP-LOGIN-M04); the keys expire by themselves |
| Cache Redis | rating statistics, 60 s, key includes the statistics version | a new or edited review changes the version, so the old result is never reused |
| MinIO | resized avatar images | the customer table keeps only the object key |

**Likely questions:**

- **"What do the solid and dashed lines mean?"**
  - **Solid** is a real foreign key: same database, so PostgreSQL enforces it.
  - **Dashed** is a *logical reference*: the other table is on a shard or in the Provider Portal, so we store only the ID and our services keep it consistent. Examples: `review_locator` → the review on its shard; `booking_order` stores PP's `room_id` and `quote_id` as plain text.
- **"Do you share a database with the Provider Portal?"**
  - No. Each team owns its data, and we only exchange it through the API contract and Kafka.
  - The 8 PP boxes on the ERD are Team 11's real tables, drawn so every cross-portal line points at a real table.
  - We copy only what we need, for example the city list.
- **"Why is there no `is_premium` flag?"**
  - Membership is **derived**: a customer is Premium when a paid `premium_subscription` period covers today. There's nothing to expire or forget to update.
- **"How do you store money?"**
  - As integer minor units plus a currency: no floating-point errors.
  - Rooms are charged in the property's currency (AUD or VND); Premium is USD 100. No exchange rates are stored.
- **"What's a return payout? Why not a refund?"**
  - The customer pays the provider (no escrow), so after a cancellation the **provider sends the money back** as a separate payout.
  - `return_payout` records the provider's reply.
- **"Show me where feature X is in the model."** Use the feature table on report p8. Examples:
  - booking → `booking_order`, `payment_attempt`, `booking_command`, `booking_mirror`, `return_payout`;
  - reviews → `review_locator` (core) plus the shard tables.
- **"Why the 18 feedback codes and composite keys?"**
  - The 18 preset options are seeded on each shard.
  - The composite key stops a "low-star" option being attached to a high-star score.

**Sharding** (report §2.2, p8):
- **Shard key:** `provider_id`, because ratings are always asked for **one provider**, so a rating query reads **one** shard.
- **Routing:** `bucket = SHA256(provider_id) mod 128`, then a versioned bucket map says which shard holds that bucket. With the map, shards can be added later by moving buckets, not by re-hashing everything.
- **"My reviews":** a customer's reviews are spread over shards, so `review_locator` in the core database says which shards to ask. It's updated by a worker from the shard's outbox, so it **can lag a moment**. That's the accepted cost.
- **Weak points (say them before he does):**
  - a very popular provider can still overload one shard;
  - adding shards means moving data and updating the map;
  - sharding gives no replication or failover.

### 3a. The data walkthrough on one page: when does each table get a row?

This follows one customer from sign-up to review, as the [data walkthrough](../../diagram/m1_diagram/ERD%20docs/CP-walkthrough.md) does. If he points at a table on Figure 1 and asks "when is this written?", find it here. **Bold** = a row is written; plain = only read.

| Step | What happens | Tables |
|---|---|---|
| 0. Setup | Reference data, loaded before anyone signs up | **country**; **city** (our copy of PP's city list, e.g. `VN-HCM`); **currency** (AUD 2 decimals, VND 0, USD 2); on each shard **rating_category** (3) and **feedback_option** (18 phrases) |
| 1. Sign up and log in | Register, activate, Google sign-in, log in, refresh, log out | Register writes **account** + **customer** + **activation_token** in one transaction; activation sets `consumed_at` and the account to ACTIVE. Google adds **sso_identity**, linked by Google's ID for the person, not the email. Login writes **refresh_token**; each refresh replaces the row (`replaced_by_id` points to the new one), and reusing an old one revokes the whole chain. Failed-login counts, the lock, the Google sign-in ticket and revoked token IDs live in **Auth Redis**, not in tables. Admins have an account but no customer row. |
| 2. Profile | Edit details, upload avatar | **customer** (the avatar's object key; the image itself is in MinIO); account for the phone number |
| 3. Search | CP passes the search to PP | Nothing of ours except **kafka_request** (sent as `correlationId`, operation `catalogue.search`). It becomes REPLIED when PP answers; a worker resends it if not. |
| 4. Premium | Pay USD 100 on Stripe | **premium_subscription** (PENDING_PAYMENT, the Idempotency-Key saved as `purchase_key`) + **payment_attempt** (with `checkout_session_id` and `checkout_expires_at`, so a retry gets the same page). The webhook sets SUCCEEDED and PAID, with `starts_at` and `ends_at` one year later. Renewing adds a new row. |
| 5. Events | Admin creates; customer favourites; the reminder | **regional_event** (an edit bumps `version`; cancelling sets CANCELLED and never deletes). **event_favorite** with `notify_at` and the event version it was worked out from. At `notify_at`: still Premium? → **kafka_request** (`event.favorited`) → PP's reply lands in **inbox_message** → **notification** (EVENT) + 2 **notification_suggestion** rows → the favourite gets `notified_at`. Unfavouriting deletes the favourite; the notification keeps its `favorite_instance_id`. |
| 6. Booking | Quote → order → pay → book → approval | **booking_order** DRAFT (PP's `quote_id`, unique; the DB checks total = subtotal − discount; `room_snapshot`) → **payment_attempt** PENDING → webhook: SUCCEEDED, order PAID → **booking_command** CREATE (the DB refuses it unless paid) + **core_outbox** in the same transaction (+ **kafka_request**) → PP reserves: **booking_mirror** PENDING_APPROVAL, order ACCEPTED → the approval arrives via **inbox_message**: the mirror becomes CONFIRMED (only if the version is newer), **notification** (BOOKING), **core_outbox** email job. |
| 6, edge case | Rooms gone after payment | booking_command and order REJECTED (`INSUFFICIENT_AVAILABILITY`; also `AMOUNT_MISMATCH`, `QUOTE_EXPIRED`); no booking_mirror; **return_payout** with **no** `booking_ref` + **notification** |
| 7. Cancel and money back | Customer or receptionist cancels | **booking_command** CANCEL (one open cancel per order) via core_outbox. Refused once the first stay day has started (`CANCELLATION_CLOSED`). The mirror becomes CANCELLED with `cancelled_by` CUSTOMER or RECEPTIONIST. **return_payout** PENDING → SUCCEEDED or FAILED (version-checked; one active payout per payment). A **notification** for each change. |
| 8. My bookings | Nothing is written | Reads booking_order, booking_mirror, return_payout and review_locator to work out the three groups every time |
| 9. Review | Written on the hotel's shard | **provider_review_state** (on the first review; holds `statistics_version`) + **review** (PP's eligibility answer saved; one active review per booking) + 3 **review_score** + 0–2 **review_feedback** per score + **review_outbox**; a worker then writes **review_locator** in core. Edit: a stale `record_version` gets 409. Delete: **review_archive** copy, active rows removed, the locator becomes ARCHIVED. |
| 10. Ratings on PP | Nothing is written | Reads review, review_score, review_feedback + feedback_option on one shard; the result is cached in **Cache Redis** under `rating:{provider_id}:{statistics_version}` |
| 11. Inbox | List, mark read, live push | **notification** belongs to exactly one of event, booking or subscription (the DB checks it); `dedupe_key` stops a double notice; mark read sets `read_at`; emails go via **core_outbox** |
| 12. Plumbing | Keeps messages safe | **core_outbox** and **review_outbox** (save "do this next" with the change), **inbox_message** (each PP message once), **kafka_request** (correlation and resends) |

**Count check:** the 22 core tables are all in steps 0–12 above. With the 8 tables on each shard that makes **30 CP tables**, plus the **8 PP boxes** (Team 11's tables, which we only reference).

### 3b. The 14 design decisions in the data dictionary (D1–D14)

| | Decision | Why |
|---|---|---|
| D1 | Spring Boot + PostgreSQL. Supabase (hosted Postgres) while developing; PostgreSQL in Docker for the M2 deployment | M2 requires every database in Docker; Supabase is plain Postgres, so the schema is the same |
| D2 | No shared database with PP. PP's IDs (`provider_id`, `room_id`, `quote_id`, `booking_ref`) are plain text with no foreign key, stored and sent back unchanged | Each team owns its data and they only talk through the contract. PP's IDs carry PP's own booking shard, so we must not change them |
| D3 | Reviews are the sharded Primary Resource: 1 core + 2 review shards, routed by `provider_id` | Required; one provider's reviews and statistics sit on one shard, so a rating reads one shard |
| D4 | Email and phone are both unique | Login accepts either, so each must find exactly one account |
| D5 | Australia + Vietnam. Money = whole minor units + currency. Rooms charged in the property's currency; Premium = USD 100 | The SRS fixes the Premium price; no exchange rates stored, the card side converts |
| D6 | Quote → pay → book: the payment must succeed before a booking command | Required pay-first rule; PP calculates the discount |
| D7 | Money back = `return_payout`, a separate payout from the provider | Not a refund of the charge; cancellation status and payout status are separate |
| D8 | Membership is derived from PAID subscription periods, not a flag | No expiry job; the check is `starts_at <= now < ends_at` |
| D9 | Google sign-in + refresh tokens in tables; revocation, lockout and sign-in tickets in Redis | Locked Ultimo scope; a dedicated Redis for revocation is required |
| D10 | Durable messaging: `kafka_request`, `inbox_message`, `core_outbox` / `review_outbox` | Nothing is lost or applied twice after a crash or a resend |
| D11 | City IDs like `VN-HCM`; `city` copies PP's list; events have `ends_at` and `version` | Shared with PP's search and events; `ends_at` tells if an event is ongoing (reminder "now"); `version` lets favourites recalculate |
| D12 | 18 fixed feedback codes seeded on each shard | Composite keys stop a low-star phrase being attached to a high-star score |
| D13 | Messages follow Team 11's format: camelCase JSON, one Kafka topic pair per portal; database columns stay snake_case | Agreed with Team 11; the contract was renamed, the tables were not |
| D14 | The PP boxes on the ERD are Team 11's real tables | Every CP↔PP line points at a real table, including our IDs that PP stores (`cpOrderId`, `customerId`, `paymentRef`) |

If he asks about **Supabase** (D1): it was only for development. The M2 deployment runs PostgreSQL in Docker, and the schema is identical.

Deep dive: [data walkthrough](../../diagram/m1_diagram/ERD%20docs/CP-walkthrough.md) · [data dictionary](../../diagram/m1_diagram/ERD%20docs/CP-data-dictionary.md) (decisions D1–D14, relationships R01–R69)

---

## 4. Backend architecture (Figure 6, report §3.2 and §6.1)

- **"Why a modular monolith and not microservices?"**
  - Our level is Medium, which requires it (Common Requirements §5.2).
  - One team of four can build and deploy one app.
  - An order and its outbox message can share **one database transaction**.
  - Module calls are in-process, with no network cost.
  - **Cost:** it scales and fails as one unit. A JVM crash takes every module down, and scaling Search means copying every module.
- **"How do you keep modules separate inside one app?"**
  - Each module has its own controller → service → repository (BE-M02).
  - Other modules reach it **only** through its external service interface with external DTOs (BE-M03–M06).
  - Each module touches **only its own tables**.
- **"Why are Booking and Payment one module?"**
  - A payment only exists for a booking or the Premium fee, and they sit in one data group.
  - So **one transaction** can mark the order paid and queue the booking.
  - **Cost:** a bigger module that others depend on, so they enter only through one small interface.
- **"Why are Events and Notifications one module?"**
  - The SRS puts the live notification under the Event feature, and booking outcomes and Premium expiry need the **same inbox and delivery**.
  - So one module owns one inbox for every kind of notice.
- **"What's the Partner client?"**
  - The **only** place that talks to Kafka.
  - It adds the correlation ID, resends a request that gets no reply, and drops a message it already processed.
  - Business modules contain no Kafka code.
  - **Cost:** a bug there affects every exchange.
- **"What do Background jobs do?"** They are `@Scheduled` workers inside the app that:
  - send outbox rows;
  - resend unanswered requests;
  - close expired Stripe pages;
  - run due reminders.
- **"Which protocols appear?"**
  - REST (HTTPS + JSON, JWE token) from the frontend;
  - WebSocket for live notices;
  - Kafka to the Provider Portal;
  - HTTPS/REST and a signed webhook with Stripe;
  - OpenID Connect with Google;
  - SMTP/TLS to Mailtrap;
  - the S3 API to MinIO.

Deep dive: [BE container write-up](../../diagram/m1_diagram/BE%20docs/CP-backend-container.md) · [BE walkthrough](../../diagram/m1_diagram/BE%20docs/CP-backend-walkthrough.md) · [BE component decisions B1–B12, E1–E8](../../diagram/m1_diagram/BE%20docs/BE-component-diagrams.md)

---

## 5. Frontend architecture (Figure 2, report §3.1 and §6.2)

- **"What does Medium mean in your frontend?"**
  - Code is organised **by feature**: 12 module folders (Auth, Search, Provider, Room, Booking, Payment, Rating, Membership, Event, Profile, Notification, Admin), plus `src/shared/`.
  - A change to Booking stays in the Booking folder.
- **"Where does the frontend call the backend?"** Only in **services**, and only through **one HTTP library** (FE-L04).
  - The chain is UI → hook → service → HTTP library.
  - The library adds the token, refreshes it once on a 401, and turns every error into one shape.
  - **Cost:** more files, and a bug in the library breaks every call.
- **"Why Zustand? What's in global state?"**
  - Only shared data: the auth session, membership, notifications and the booking draft.
  - Lists (providers, rooms, bookings) stay local in hooks, so the store doesn't grow with the catalogue.
  - Zustand needs no providers or reducers (unlike Redux), and doesn't re-render every reader (unlike Context).
  - The rule is **one writer per data group**.
- **"Is your route guard the security?"**
  - **No.** The Security config only hides pages.
  - The backend checks the role and Premium on **every** call; the frontend just handles 401/403.
- **"How does the frontend talk to Stripe and Google?"**
  - It never calls them. It **redirects the browser** to their pages and reads the result from our backend.
  - Live notices come over one WebSocket.
  - If the socket was down, the Notification module reloads `GET /notifications` on reconnect, so nothing is lost.

Deep dive: [FE container write-up](../../diagram/m1_diagram/FE%20docs/CP-frontend-container.md) · [FE walkthrough](../../diagram/m1_diagram/FE%20docs/CP-frontend-walkthrough.md) · [FE component decisions FB1–FB7, FP1–FP6](../../diagram/m1_diagram/FE%20docs/FE-component-diagrams.md)

---

## 6. Integration with Team 11 (report §6.1 "Kafka only", agreement [2])

- **"Why Kafka and not REST?"**
  - Our integration level is Ultimo (INT-U01–U03).
  - Common Requirements §7 says to use Kafka **instead of** duplicating the same interaction over REST.
  - **Cost:** extra waiting time on search and quotes, because we wait for PP's reply through the broker.
- **"Which topics?"**
  - We ask PP on `pp.requests` and get answers on `pp.responses`.
  - PP sends booking outcomes on `booking.outcome` and payout updates on `payout.status`.
  - PP asks us on `cp.requests`, and we answer on `cp.responses`.
  - Event suggestions come on `cp.events`, which CP creates.
- **"What's in every message?"**
  - The envelope: `schemaVersion`, `messageId`, `correlationId`, `operation`, `source`/`target`, `sentAt`, `data`.
  - Responses add `ok` and `error`.
- **"How do you stop lost or duplicate messages?"**
  - **Lost:** the message is saved in the **outbox** in the same transaction as the change, and Background jobs send it. With no reply, we resend after 1 s, 3 s and 9 s with the **same** `messageId` and `correlationId`.
  - **Duplicate:** the receiver keeps an **inbox** of processed message ids and sends the same reply again instead of redoing the work.
  - **Old news:** booking outcomes carry a `version`, and we apply one only if it's newer.
- **"What operations are there?"**
  - Search and catalogue: `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`.
  - Booking: `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`.
  - Events: `event.favorited` → `event.notification`.
  - PP asks us for `rating.stats.get`.
  - PP tells us `booking.outcome.record` and `payout.status.record`.
- **"Who calculates prices and ratings?"**
  - **PP** calculates prices, including the Premium discount; a quote is valid **15 minutes**.
  - **We** calculate rating statistics, and PP only displays them.

Deep dive: [CP-PP agreement](../../api-contract/PP-Agreement/CP-PP-Agreement.md) · [external contract](../../api-contract/Team12_API_Contract_External.md)

---

## 7. Booking and payment (FE Trace 1, BE Trace 1, Figures 10 and 12, report §5.1)

**The order:** quote → draft order (15-minute expiry) → pay on Stripe → signed webhook → `booking.create` → the receptionist decides → outcome back to us → we notify the customer.

- **"Why pay first, then book?"** So a provider never holds a room for an unpaid order.
  - **Cost:** the room can be gone by the time the payment succeeds. Then PP rejects with `INSUFFICIENT_AVAILABILITY`, and the provider sends the money back as a return payout. The 15-minute quote keeps that window short.
- **"Why Stripe's hosted page?"** Card numbers never touch our frontend or backend, which keeps us out of most card-security (PCI) rules.
  - **Cost:** the browser leaves our site, and the result isn't known at once.
- **"How do you know a payment really happened?"** **Only Stripe's signed webhook** settles it: the signature is checked first, and each Stripe event id is applied once.
  - We don't trust the browser coming back from Stripe, because a return link can be faked or never arrive.
  - So the result page polls `GET /orders/{orderId}`: every 2 s for 30 s, then every 5 s, up to 2 min, then a "Check again" button.
- **"How do you avoid charging twice?"**
  - `POST /payments` needs an **Idempotency-Key**, which we pass to Stripe, so a double click or a retry opens the same page.
  - "Back to payment" reuses the same key; "Try again" after a failure makes a new one.
- **"What if the quote expires while the Stripe page is open?"** Stripe's shortest page lasts 30 minutes but our quote lasts 15, so a Background job **closes the Stripe page** at `expiresAt`.
  - Stripe then sends `checkout.session.expired`, and the webhook (not the job) marks the attempt FAILED.
  - A card decline keeps the attempt PENDING, so the customer can try another card on the same page.
- **"What if the server crashes after payment?"** The paid order, the booking command and the outbox row are saved **in one transaction**.
  - After a restart, Background jobs send `booking.create` from the outbox.
  - If PP already got it, the repeated `cpOrderId` is the **same booking**, not a second one.
- **"Cancellation?"** Only before the first stay day, in the **property's time zone** (from the quote). We send `booking.cancel`, PP replies with the outcome and the payout status, and we only display them.

---

## 8. Events and notifications (FE Trace 2, BE Trace 2, Figure 13, report §5.2)

- **"How is 11 February worked out?"**
  - The rule is 00:00 in the **event city's time zone** on (start date − 2 calendar months − 1 day).
  - The event starts 12 April, so 12 April − 2 months = 12 February, minus 1 day = **11 February**, at midnight city time.
  - The city's time zone comes from Search's city list.
- **"What happens at that time?"**
  - Background jobs wake the Reminder scheduler, which **re-checks** Premium, the favourite and the event.
  - It sends `event.favorited` to PP, and PP replies straight away on `cp.events` with the **top 2 rated providers** in that city.
  - We save the notice and its suggestions in one transaction, then push it live over the WebSocket.
- **"What if the customer favourites late, or the admin moves the event?"**
  - A favourite made after the trigger time is handled **immediately**.
  - A new start date reschedules the unsent reminders, because we save `notify_at` together with the event version.
  - A cancelled event stops its reminders, and a stale admin edit gets 409.
- **"What if the customer is offline?"** The push is lost, but the notice is already saved in the **inbox**, and the frontend reloads `GET /notifications` on reconnect.
- **"Do event suggestions go by email?"** No, they are in-app only. Email (Mailtrap) is only for booking-confirmed and Premium-expiry notices.

---

## 9. Reviews and ratings (BE Trace 3, report §2.2)

- **"Who can review?"**
  - The customer of a **CONFIRMED** booking, from the first stay day (midnight, property time zone).
  - We ask PP with `booking.eligibility.get`. A cancelled booking can't be reviewed.
- **"Where is a review saved?"**
  - On the shard chosen by `provider_id`, together with a `review_outbox` row in the same shard transaction.
  - A worker then updates `review_locator` in the core database.
- **"How does PP get ratings?"**
  - It sends `rating.stats.get` over Kafka, and the Review module uses **cache-aside**: on a hit it answers from Cache Redis; on a miss it reads the provider's shard and caches the result for 60 s.
  - Our own provider page uses the same numbers through `GET /providers/{providerId}/rating-stats`.
- **"How is the cache kept correct?"**
  - The key is `rating:{provider_id}:{statistics_version}`, and every review change bumps the version, so an old entry is never used again.
  - **Cost:** to build the key we first read the current version from the shard (one small read). Frequent edits also make the cache miss more often.
- **"Deleted reviews?"** They are moved to `review_archive` and excluded from the statistics.

---

## 10. Security (report §6.1 "Security", §6.2)

- **"How does login work?"**
  - Email **or** phone, plus a password, gives a **JWE** access token (15 min) and a refresh token (7 days, rotated on each refresh).
  - Logout puts the token on the **revoked list in Auth Redis**.
  - **5 failed logins in 60 s** lock the account (423).
- **"Google sign-in?"**
  - The browser goes to Google, and Google returns a code to **our backend**, which swaps it and verifies the ID token. Google's tokens never reach the browser.
  - The browser gets a one-time ticket (10 min, in Auth Redis) and exchanges it for our own session.
- **"What protects the Stripe webhook and Kafka, since they aren't normal logins?"**
  - The webhook has Stripe's **signature** check.
  - Kafka messages carry the shared squad secret (`X-Service-Auth`) and use partner topic access.
- **"What data leaves your system?"**
  - Only what the **DTOs** allow, so database records are never sent out directly.
  - Activation and refresh tokens are stored **hashed**.

---

## 11. Quality attributes (report §6.4, p39–45)

Know **one advantage and one limitation** for each, for both sides. The examples are in the report.

| Attribute | Frontend advantage / limitation | Backend advantage / limitation |
|---|---|---|
| Maintainability | feature folders make code easy to find / the shared Zustand store links modules (a Membership change touches Security config, Event, Profile) | module ownership keeps changes inside one module / shared contracts (e.g. the city time zone) must be checked in every module that uses them |
| Extensibility | a new feature is a new module (e.g. wishlist) / `bookingDraft` copies the quote's shape, so a new quote field (a service fee) touches Booking **and** Payment | the one Notification API makes new notices cheap (e.g. "payout failed") / every schema change must reach **both** review shards |
| Resilience | one HTTP library handles errors the same way (e.g. 503) / the payment result depends on webhook timing (polling, then "Check again") | the outbox means committed work survives a crash / one app fails as a whole (a leak in Notification stops Booking) |
| Scalability | server lists stay out of the global store / no client-side cache, so revisits hit the backend again | sharding spreads review load / the app scales as one unit (scaling Search copies everything) |
| Security | Stripe's hosted page keeps card data away from us (PCI) / the draft in sessionStorage is open to XSS (no CSP specified) | DTOs and hashed tokens limit exposure / revocation depends on Auth Redis being up |
| Performance | search results load in parts (cursor) / the Stripe redirect adds page loads | the versioned cache saves recalculating ratings / Kafka round trips add waiting time to search and quotes |

---

## 12. The six feature traces (Figures 3–5 and 7–9)

Be able to walk **one frontend and one backend trace** box by box on the diagram.

| Figure | Trace | The point it proves |
|---|---|---|
| 3 | FE 1: search, book and pay | all three channels: REST through the HTTP library, the redirect to Stripe, the WebSocket push |
| 4 | FE 2: Premium, then favourite an event | one Payment module reused by two features; one writer per shared-state group; guards only hide pages |
| 5 | FE 3: Google sign-in | Google's tokens stay on the server; the ticket exchange; a shared token for HTTP and the socket |
| 7 | BE 1: booking a room | quote over Kafka → Stripe → webhook → `booking.create` → outcome → push + email |
| 8 | BE 2: event reminder | time zone from Search, the due job, `event.favorited` → top 2 on `cp.events` → push |
| 9 | BE 3: review, then PP reads ratings | eligibility from PP, write to the right shard, cache-aside for `rating.stats.get` |

---

## 13. Weak spots: know these before he finds them

Answer honestly: **"Yes, we noticed that. Here is the correct version, and it's fixed for Milestone 2."**

| He might notice | What to say |
|---|---|
| The report says **Team/Group 10** for the Provider Portal | Our mistake: they are **Team 11**. We emailed you and added a comment to the submission. The design isn't affected, and our repo is already corrected. |
| Report p6 says PP has **22** tables and "Shared ERD **v6**"; the ERD picture's page is labelled **v5** and shows 23 PP tables | The picture is the final model. The text count and label weren't updated after the last ERD change; we'll align them. |
| "R01–R69" vs the number of lines on the ERD | R01–R69 are the dictionary's relationship labels, not an exact count of drawn lines (some lines were added or split later). |
| The table of figures says 11–14 for the component diagrams | It wasn't refreshed after a caption fix; the captions (Figures 10–13) are right. |
| FE Trace 2 step 4: "its link opens the Provider module" | The agreed link opens **our Search page with the event's city selected** (`/search?cityId=…`). The report step is wrong. |
| "Exactly once" and "a crash cannot lose a booking" (§5.1, §6.1) | More precisely: delivery is **at least once** (outbox + resend), and the effect happens **once** because of idempotency (inbox de-duplication, the same `cpOrderId`, the Stripe event id, the Idempotency-Key, version checks). "Effectively once" is the honest term. |
| Payment confirmed after `expiresAt`? | Judge by **when the customer paid** (`paidAt`), not when the webhook arrived. Paid before `expiresAt` means PP honours the quote. Paid after `expiresAt` means PP answers `QUOTE_EXPIRED`: the order is **REJECTED**, `bookingRef` is null, and the money goes back as a return payout. |
| After the Stripe redirect the app reloads. How is the customer still signed in? | The access token is kept in memory and is lost on reload. The app uses the **refresh token** (`POST /auth/refresh`, token in the request body) to get a new session, and the order id comes back in the URL. Exactly where the refresh token is kept was left open in M1 (likely sessionStorage, or an HttpOnly cookie as the safer choice); we decide it in M2. |
| Where is the Idempotency-Key kept? | Our plan: `usePaymentCheckout` creates one per attempt and keeps it next to the booking draft (sessionStorage), so it survives the redirect and "Back to payment" can reuse it. M1 left the exact place open; we fix it in M2. On the backend it is stored with the attempt (e.g. `purchase_key` for Premium) and passed to Stripe. |
| BE Trace 3: the cache key needs `statistics_version` | Right: we read the version from the shard first (one small read), then look up Redis with that key. |

---

## 14. If you get stuck

- Say which figure or section it's in, and walk through the boxes; that already shows understanding.
- Use the pattern **choice → reason → cost**.
- "My teammate drew that part, but I reviewed it, and here's how it works…" is fine. "I don't know" is not.

**Read next:** your own sheet in this folder, then the [diagram reading guide](../../diagram/m1_diagram/README.md) and the three walkthroughs ([data](../../diagram/m1_diagram/ERD%20docs/CP-walkthrough.md), [backend](../../diagram/m1_diagram/BE%20docs/CP-backend-walkthrough.md), [frontend](../../diagram/m1_diagram/FE%20docs/CP-frontend-walkthrough.md)).
