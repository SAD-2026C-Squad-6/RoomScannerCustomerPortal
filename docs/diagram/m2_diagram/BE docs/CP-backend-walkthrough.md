# Customer Portal: backend walkthrough

**Owner:** Huỳnh Ngọc Tài · **Last updated:** 2027-01-02 (Milestone 2) · **Companion to:** [`BE-Container.drawio`](../BE-Container.drawio), [`BE-Booking-Payment.drawio`](../BE-Booking-Payment.drawio), [`BE-Events-Notifications.drawio`](../BE-Events-Notifications.drawio) · [traces](../Traces/) · [container write-up](CP-backend-container.md) · [component diagrams](BE-component-diagrams.md)
**Same story, other views:** [data walkthrough](../ERD%20docs/CP-walkthrough.md) (the tables) · [frontend walkthrough](../FE%20docs/CP-frontend-walkthrough.md) (the screens). The section numbers match: §6 is booking in all three.

## The system in one picture

The Customer Portal backend is **one Spring Boot 4.2 application** (Java 25, a modular monolith) in a Docker container. Here is what it contains and what it talks to:
- **Request handling** first, then **Security**: every request passes through these.
- **Six business modules:** Account, Premium, Events & notifications, Search, Booking & payment, Review.
- **Shared support:**
  - the **Partner client**, the only part that talks to Kafka;
  - **Background jobs**, which run scheduled work and retries;
  - **Email & file clients**, which talk to Mailtrap and RustFS (S3-compatible storage).
- **Data stores:** the **core database** (PostgreSQL 17), **two review shards**, **Auth Redis** and **Cache Redis**.
- **Outside:** the **Provider Portal**, reached over Kafka, and three external systems: **Google**, **Stripe** and **Mailtrap**.

This file follows one customer, Liv, from sign-up to review, and names **every box each step passes through**. Open the container sheet next to it. Where a step happens inside Booking & payment or Events & notifications, it names their components too.

How to read it:
- **Bold** = a box on a sheet. `code` = an endpoint, Kafka operation, table or Redis key.
- "→" = calls or sends to. Steps inside the application are in-process method calls. The protocol is named when a step leaves the application.
- Every request from the frontend starts the same way: **Frontend → Request handling → Security** (checks the JWE access token, that the session is still valid, and the role) **→ the module**. This is written "**RH → Sec →**" below.
- **What is built (2 Jan 2027):** every step in this story is on `dev`. Our own fake Provider Portal answers over Kafka, or a stub without Kafka. Two things are still open: the joint test with Team 11's system (#139), and the browser check of a real Google sign-in (#128).

---

## 0. Reference data (before anyone signs up)

- **Countries, currencies, rating categories and feedback options** are loaded at setup (Flyway migrations and seed data). Rating categories and feedback options are copied onto both **review shards**, so a review never needs the core database to check them.
- **Cities:**
  1. PP owns the list. Our migrations load its 20 cities into `city`, with each city's time zone, so there is a list from the first start.
  2. Each time the backend starts, the **Search module** asks PP for the current list: **Search → Partner client → Message broker → Provider Portal**, `catalogue.cities.list` · Kafka. New cities, names and time zones go into `city`; nothing is deleted.
  3. `GET /cities` (**RH → Search**) serves this copy. Events, search and the reminder time all use the same city IDs.

---

## 1. Sign up and log in

**Liv registers with email and password:** `POST /auth/register` → **RH → Sec** (a public endpoint: no token, but a CSRF token and a request limit per source) **→ Account module**.
1. **Account → Core database:** in one transaction it writes `account` (PENDING_ACTIVATION), `customer` and `activation_token` (only a hash of the link).
2. **Account → Email & file clients → Mailtrap:** the activation email · SMTP / TLS. With `CP_NOTIFICATIONS_ACTIVATION_ENABLED=true` it first waits in the queue of **Events & notifications**, so a failed try is repeated.

**She clicks the link:** `GET /auth/activate` → **Account** consumes the token, and the account becomes ACTIVE.

**She logs in:** `POST /auth/login` → **RH → Sec** (CSRF token, request limit) **→ Account module**.
1. **Account → Auth Redis**, through Security's helper: is the login locked? 5 failures in 60 s (`login-fail:{account_id}`) lock it for 15 minutes (`login-lock:{account_id}`).
2. **Account → Core database:** the password is checked against `account`.
3. **Account** creates the session. The **JWE access token** (900 s) goes back in the answer. The **refresh token** goes into an HttpOnly cookie, which JavaScript cannot read; `refresh_token` keeps only its hash.

**Every later request:** **Security** decrypts the JWE, checks `revoked:{jti}` in **Auth Redis**, asks **Account** "Check session" (status, role, `auth_version`), and checks the role before the module sees the request.

**Refresh:** `POST /auth/refresh` with the cookie and the CSRF token → **Account** rotates the refresh token: a new row, and the old row's `replaced_by_id` points to it. If an old token is used again, the whole chain is revoked, with 401 `REFRESH_TOKEN_INVALID`.

**Logout:** `POST /auth/logout` → the token's `jti` goes into **Auth Redis** (`revoked:{jti}`) until it would have expired, and that session's `refresh_token` rows are revoked.

**Or she uses Google:**
1. The browser opens `GET /auth/sso/google` → **RH → Account**, which keeps `sso-state:{state}` (with the PKCE verifier) in **Auth Redis** for 10 minutes and redirects to Google.
2. Google sends the browser back to `GET /auth/sso/google/callback` (**Request handling**).
3. **Account → Google Identity:** swap the code for Google's tokens and verify the ID token · HTTPS (OIDC). The client secret never leaves the backend.
4. **Account** keeps a one-time `sso-ticket:{ticket}` in **Auth Redis** for 10 minutes, and redirects the browser to the frontend's `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`.
5. The frontend sends `POST /auth/sso/session` (an existing account) or `POST /auth/sso/register` (a new one, with phone, country and birthday). **Account** writes `account` (`auth_method = SSO`, no password) and `sso_identity` (Google's `sub`), and creates the same session as a normal login.

**Why it's built this way:** [container §2.3](CP-backend-container.md#23-data-stores) (a dedicated Auth Redis) and [§3.1](CP-backend-container.md#31-sign-in-local-and-google).

---

## 2. Profile

- `GET /customers/me`, `PUT /customers/me` → **RH → Sec → Account → Core database** (`customer`, plus `account` for the phone number). The passport number is stored encrypted. The profile doesn't carry the membership tier: the frontend reads that from `GET /subscriptions/me` (Premium, §4), so Account never needs to ask Premium.
- **Avatar:** `POST /customers/me/avatar` → **Account** resizes the image → **Email & file clients → RustFS** "Read / write avatars · S3 API". The object key goes into `customer.avatar_object_key`.

---

## 3. Search for somewhere to stay

CP has no room data of its own. It asks PP and passes the answer on.
1. `GET /search?cityId=…&keyword=…&checkIn=…&checkOut=…` → **RH → Sec → Search module**.
2. **Search → Partner client:** the Partner client writes a `kafka_request` row (`request_id` = `correlationId`) and publishes `catalogue.search` · **Message broker** (`pp.requests`) **→ Provider Portal**.
3. PP replies on `pp.responses`. The **Partner client** matches the reply by `correlationId`, marks the row REPLIED, and hands the data back to Search. Search returns it with a `nextCursor` for lazy loading.
4. **Opening a provider:** `GET /providers/{id}/rooms` → **Search → Partner client** → `catalogue.provider.get`. Each room carries its Premium discount (`premiumDiscount`), so there is no separate discount call. Prices are in USD cents, and amenities are the four agreed codes: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`.
   The same page also shows the provider's ratings: `GET /providers/{providerId}/rating-stats` → **RH → Sec → Review module** → **Cache Redis**, or on a miss that provider's **review shard**. This is our own data, with the same logic and response as §10, so there's no Kafka.
5. **If PP doesn't answer within 5 s:** Liv sees "partner unavailable" straight away, because she is waiting on the screen. (Bookings, cancellations and event requests instead wait 5 s, then resend after 1, 3 and 9 s with the **same** `messageId` and `correlationId`, and then every 60 s for up to an hour.)

---

## 4. Becoming Premium

1. `POST /subscriptions` (Idempotency-Key) → **RH → Sec → Premium module** → `premium_subscription` PENDING_PAYMENT. The key is stored as `purchase_key`, so a double-click doesn't create two purchases.
2. **Premium → Booking & payment API** "Pay subscription" → **Payment service** → `payment_attempt` (PENDING) → **Stripe adapter → Stripe** "Checkout session · HTTPS / REST", with `metadata.purpose = PREMIUM`.
3. Premium returns `checkoutUrl`, and the browser pays on Stripe's page.
4. **Stripe → Request handling** "Signed webhook · HTTPS" → **Stripe webhook controller** (checks the signature) → **Payment internal APIs → Payment service**: the attempt is SUCCEEDED.
5. **Payment service → Premium module** "Activate Premium" (`PremiumApi.activate`), in the same transaction: `premium_subscription` PAID, with `payment_ref`, `starts_at` (now) and `ends_at` (one year later). Premium also asks Events & notifications to tell Liv.
   - If the page expires unpaid, `PremiumApi.recordFailure` keeps the cause in `failure_reason`. A declined card alone changes nothing: she can try another card.
6. `/premium/result` reads `GET /subscriptions/me` → **Premium**.
7. **When the year ends:** **Background jobs → Premium** "Run due jobs" → **Premium → Notification API** "Premium notices" → an in-app notice and an email (§11). `expiry_notified_at` makes sure it is told once.

From now on, "Is Liv Premium?" is answered by **Premium** through its external API, for both Events ("Check Premium") and Booking ("Check entitlement" for the quote).

---

## 5. Regional events (Premium only)

Inside **Events & notifications** ([sheet](../BE-Events-Notifications.drawio)).

**The admin creates the festival:**
- `POST /admin/events` → **RH → Sec** (ADMIN role) **→ Admin event controller → Event internal API → Event service → Event repositories → Core database** (`regional_event`, `version = 1`).
- **Listing for the admin page:** `GET /admin/events` takes the same path and returns every event that hasn't ended, cancelled ones too, 20 a page.
- **Editing:** `PUT /admin/events/{eventId}` carries the version; a stale version gets 409. With a new start date, the **Event service** works out a new `notify_at` for the favourites that were not notified yet.

**Liv favourites it:** `POST /events/{eventId}/favorite` → **RH → Sec → Event controller → Event internal API → Event service**.
1. **Event service → Premium module** "Active Premium?": she is Premium.
2. **Event service → Search module** "City time zone": `Asia/Ho_Chi_Minh` for Việt Trì.
3. **Event service → Event repositories:** `notify_at` = 00:00 city time on (12 Apr − 2 months − 1 day) = **11 Feb**. It is saved in `event_favorite` with `scheduled_event_version`.

**On 11 Feb at 00:00 in Việt Trì:**
1. **Background jobs → Reminder scheduler** "Run reminders". It claims the favourite for 5 minutes (`event_favorite.claimed_until`), so no second scheduler sends it too.
2. **Reminder scheduler → Event API** "Due favourites": only favourites that may still be notified (still Premium, still favourited, the event still PUBLISHED and not over, the version unchanged).
3. **Reminder scheduler → Partner client** "Send event.favorited" **→ Message broker → Provider Portal**: `event.favorited` on `pp.requests` · Kafka. The **Partner client** reads the event's name and place from the **Event API** and saves the message in `kafka_request` first. Once the **broker** has stored it, `event_favorite.notified_at` is set. That isn't PP's answer yet: until PP answers, the same message is sent again for up to an hour.
4. PP publishes `event.notification` (the top 2 hotels) on `cp.events`.
   - **Message broker → Partner client**: the dedicated consumer reads it and finds our `kafka_request` row by `correlationId`.
   - **Partner client → Notification API → Notification service** "event.notification", in the same transaction that closes the request.
5. **Notification service → Event API** "Event still valid?", then **→ Notification repository**. In one transaction it saves:
   - `notification` (kind EVENT, IN_APP);
   - 0 to 2 × `notification_suggestion` (hotel, room, rating, nightly price); one we can't use is skipped;
   - the delivery work in `core_outbox`.

   The favourite and the event version are the key, so a repeated or late answer gives no second notice.
6. After the commit, the 5-second timer runs **Notification delivery**. It asks **Push eligibility** "May push?" once more, then **→ Request handling → Frontend** "Live notices · WSS".

**Why it's built this way:** [component diagrams E2 – E6](BE-component-diagrams.md#43-design-decisions).

---

## 6. Booking and paying: pay first, then book

Inside **Booking & payment** ([sheet](../BE-Booking-Payment.drawio)).

**1. Quote and draft order:** `POST /orders` → **RH → Sec → Order controller → Booking internal APIs → Order service**.
- **Order service → Premium module** "Membership tier": the membership tier comes from Premium, never from the request.
- **Order service → Partner client** "Quote / cancel / eligibility" → `booking.quote.create` (with the `providerId` from search) · Kafka → **Provider Portal**. The request **waits** for the correlated reply: the quote, the property's time zone, and an expiry 15 minutes away.
- **Order service → Search module** "City list": only when PP's quote has no names. The room is then looked up in the cities of the quote's time zone.
- **Order service → Booking repositories → Core database:** `booking_order` DRAFT, with the totals (USD cents) and `room_snapshot`.
- The response is `orderId` + total + `expiresAt`.

**2. Open Stripe's page:** `POST /payments` (Idempotency-Key) → **RH → Sec → Payment controller → Payment internal APIs → Payment service**.
- **Payment service → Payment repository**: locks the DRAFT order, reads its exact total, and saves `payment_attempt` with the key.
- **Payment service → Stripe adapter → Stripe** "Checkout session · HTTPS / REST". The same key gets the same page.
- The response is PENDING + `checkoutUrl`. **Background jobs** look every minute for pages whose time is up (`expiresAt`) and close them through the **Stripe adapter**, and every 5 minutes for attempts that never got a page (given up after 35 minutes).

**3. The result comes from Stripe, normally by webhook:** **Stripe → Request handling** "Signed webhook · HTTPS" → **Stripe webhook controller**, which checks `Stripe-Signature` and applies each event id once.
- From there → **Payment internal APIs → Payment service** (`PaymentResults`, the one place that settles a payment).
- **Card declined:** nothing is settled yet, and Liv can try another card on the same page. If the page expires unpaid, the attempt becomes FAILED with the exact cause in `failure_reason`. For a lost, stolen or fraud card we show only `card_declined`.
- **Success:** `checkout.session.completed` → `payment_attempt` SUCCEEDED, with `gateway_payment_ref` (the Stripe PaymentIntent id).
- **The webhook is lost:** we ask Stripe ourselves, when Liv opens the payment page again or when the every-minute job closes the page. If Stripe says it was paid, the payment is settled the same way. The browser coming back from Stripe is never proof.

**4. Send the booking:** in the same transaction as the payment result, the **Payment service** writes:
- **→ Booking repositories** "Order sent, booking command": `booking_order` SENT, and `booking_command` CREATE / SENT (the database allows one CREATE per order);
- **→ Partner client** "booking.create after payment": the message to PP in `kafka_request`.

`booking_command` is the business record (what we asked, and how it ended); `kafka_request` is the message with its resends.

Then the **Partner client** (its timer runs every second) sends `booking.create` (with `paymentRef`) · Kafka → **Provider Portal**. Without a reply it sends the same message again, for about an hour, and PP treats it as the same booking. Only after that, or when we can't use the answer, does the command become UNKNOWN.

**5. PP accepts:** the reply `PENDING_APPROVAL` + `booking_ref` → **Partner client → Partner message APIs → Outcome service** (`BookingReplies`, `BookingAnswers`) → `booking_mirror` (`partner_version = 1`); the command and the order become ACCEPTED.

**6. The result page:** meanwhile, the frontend asks `GET /orders/{orderId}` → **Order controller → Booking internal APIs → Booking read service**. One query reads the order with its latest payment attempt and the cause.

**7. The receptionist approves:**
1. PP sends `booking.outcome.record` on `booking.outcome` → **Message broker → Partner client**, which drops a repeated `outcomeId` (`inbox_message`).
2. **Partner client → Partner message APIs → Outcome service** "Answers, outcomes" (in the code `OutcomeMessages` → `BookingOutcomes` ← `OutcomeService`).
3. The Outcome service applies it only if the version is newer: `booking_mirror` CONFIRMED.
4. **Outcome service → Events & notifications module** "Notify outcome": a BOOKING notice, a live push and a confirmation email (§11).
5. CP answers on `cp.responses`.

**Edge case: rooms gone after payment.**
- PP rejects with `INSUFFICIENT_AVAILABILITY` (or `AMOUNT_MISMATCH` / `QUOTE_EXPIRED`); `booking_command` and `booking_order` become REJECTED.
- PP's `payout.status.record` reports a **return payout**, which the **Outcome service** copies into `return_payout`.
- The customer is notified.

**Why it's built this way:** [component diagrams B2 – B8](BE-component-diagrams.md#33-design-decisions).

---

## 7. Cancellation and getting the money back

**Liv cancels:** `POST /orders/{orderId}/cancel` → **RH → Sec → Order controller → Booking internal APIs → Order service** (`CancelService`).
1. The cancellation window is checked: before the first stay day, in the **property's** time zone. Too late gets an error.
2. `booking_command` CANCEL (only one open cancel per order) and the message in `kafka_request` are written in one transaction. The response is 202 REQUESTED.
3. **Partner client** → `booking.cancel` (`bookingRef`, `cpOrderId`, `customerId`) · Kafka → **Provider Portal**. If PP still refuses (`CANCELLATION_CLOSED`), the command becomes REJECTED, the booking stays as it was, and Liv gets a notice.

**PP's answer is one reply**, to `booking.cancel`. It carries the cancellation and the first news about the money: **Partner client** (inbox) **→ Partner message APIs → Outcome service** (`BookingReplies` → `BookingAnswers` → `OutcomeService`). In one transaction:
- `booking_mirror` becomes CANCELLED (`cancelled_by = CUSTOMER`), and the cancel command ACCEPTED;
- `return_payout` is saved with the status from the reply: usually PENDING, but it can already be SUCCEEDED or FAILED;
- then one notice, which also says what happens to the money.

**If the payout changes later,** PP sends `payout.status.record`: SUCCEEDED (with `payout_ref`) or FAILED (with the cause). A failed payout that PP tries again goes back to PENDING.

**A receptionist cancels instead:** there is no reply, but two separate messages: `booking.outcome.record` (`cancelled_by = RECEPTIONIST`) and `payout.status.record`. They use two topics, so either one can arrive first. CP keeps the last version of the booking and of the payout separately, and only applies a newer one.

CP never refunds through Stripe. The provider sends the money back as a return payout, and CP keeps the copy and tells Liv.

---

## 8. "My bookings"

`GET /bookings/me` → **RH → Sec → Booking controller → Booking internal APIs → Booking read service**:
- one SQL query in the **Booking repositories** reads `booking_order`, `booking_mirror`, `payment_attempt` and `return_payout`;
- **Booking read service → Review module** "Own-review status": which bookings already have her review, read on the **review shards**. If Review can't answer, the page gets 503 instead of a wrong list;
- returns the three groups, already sorted: *Pending & Active*, *Not Reviewed*, *Past*.

Nothing is written.

---

## 9. Writing a review

`POST /reviews` → **RH → Sec → Review module**.
1. **Review → Booking & payment API** "Check eligibility" **→ Order service** "Eligibility" (`ReviewEligibilityService`) **→ Partner client** → `booking.eligibility.get` · Kafka → **Provider Portal**. PP answers with the eligible flag, `eligibleFrom` and `timeZone`. Reviews are allowed from the first stay day.
2. **Review → Review shards** "Relevant shard · SQL (JDBC)": `provider_id` gives one of 128 buckets, and `review_bucket_map` in the core database says which shard holds it (`review_shard`). In one shard transaction it writes:
   - `provider_review_state` (on the hotel's first review; `statistics_version` goes up);
   - `review` (with PP's answer saved as `eligibility_snapshot`);
   - 3 × `review_score`;
   - `review_feedback`;
   - `review_outbox`.
3. **Background jobs** deliver the `review_outbox` message to the **core database** → `review_locator` (`review_id`, `provider_id`, `shard_no`, ACTIVE), so "my reviews" knows which shard to read.

**Editing:** `PUT /reviews/{id}` carries `record_version`. A stale version gets 409; otherwise the scores and feedback are replaced, and `statistics_version` goes up.

**Deleting:** `DELETE /reviews/{id}` → in one shard transaction: a frozen copy in `review_archive`, the active rows removed, `statistics_version` up, and `review_outbox` → `review_locator` ARCHIVED.

---

## 10. Ratings shown on PP

Here PP asks CP:
1. **Provider Portal → Message broker** → `rating.stats.get` on `cp.requests` **→ Partner client → Review module**.
   - If the same request comes again, the **Partner client** sends the reply saved in `inbox_message`; nothing is calculated.
2. **Review → Review shards:** the hotel's current `statistics_version`, then **→ Cache Redis** "Cache-aside" with the key `rating:{provider_id}:{statistics_version}`.
   - **Hit:** the statistics are done.
   - **Miss:** **Review → Review shards**, reading **only that hotel's shard** (CP-RATING-U02). It computes the Overall and subcategory averages and the percentage per feedback phrase, and stores the result for 60 s.
   - **Comments** are never cached: they are read on the shard each time.
3. **Review → Partner client** → the answer on `cp.responses`, with the same `correlationId` (CP-RATING-U01).

A new or edited review changes `statistics_version`, so the old cache entry is never read again.

**Our own provider page uses the same answer** (§3). The frontend calls `GET /providers/{providerId}/rating-stats` over REST with Liv's JWE: **RH → Sec → Review module**, then the same cache and shard. That makes one Review service with two doors in: Kafka for PP, and REST with the customer's token for us.

---

## 11. Notifications inbox

Inside **Events & notifications**.
- **Every notice comes through the Notification API:** from **Booking & payment** ("Booking outcomes"), **Premium** ("Premium notices") and the **Partner client** ("event.notification"). The notice is saved in the caller's transaction, so a rolled-back booking never leaves a notice.
- **Notification service:** checks the notice, removes duplicates (one key per channel), and saves the `notification` and its `core_outbox` row together.
- **After the commit**, every 5 seconds, **Background jobs → Notification API** "Send due notices" **→ Notification delivery**:
  - **→ Request handling → Frontend** "Live notices · WSS" (for an event notice, **Push eligibility** is asked first);
  - for a confirmed booking or an ended Premium, also **→ Account module** "Customer email", then **→ Email & file clients → Mailtrap** "Send email · SMTP / TLS".
  - A failed try is repeated after 1, 5, 15 and 60 seconds. After the fifth failure the delivery is FAILED, and the notice stays in the inbox.

  Event reminders are in-app only.
- **The inbox:** `GET /notifications` and `POST /notifications/{notificationId}/read` → **RH → Sec → Notification controller → Notification internal API → Notification service** (own notices only).
- **The socket:** the frontend opens `WS /ws/notifications` and proves its session within 5 seconds; no token goes in the URL. **Request handling** owns the socket. After a reconnect, the frontend reloads `GET /notifications`, so a push that was lost while offline is still in the inbox.

---

## 12. The plumbing (shared support)

These boxes keep CP reliable when PP, Stripe or the mail server are slow or down.

| Box | What it does | Tables / keys | Used in |
|---|---|---|---|
| **Partner client** [Spring Kafka] | The only Kafka adapter: adds the `correlationId`, matches replies, ignores a repeated `messageId` / `outcomeId`, answers PP's rating requests, and runs the dedicated `cp.events` consumer | `kafka_request`, `inbox_message` | §0, §3, §5 – §7, §9, §10 |
| **Background jobs** [Spring @Scheduled workers] | Timers only; the modules do the work. Sends due notices every 5 s; sends saved Kafka requests and repeats unanswered ones (5 s wait, then 1 s / 3 s / 9 s; a booking, a cancellation or an event request then every 60 s for up to an hour); runs due reminders every 10 s, Premium expiry every hour, the check of ended Stripe pages every minute and the payment clean-up every 5 minutes; delivers `review_outbox` every 15 s | `core_outbox`, `kafka_request`, `event_favorite.notify_at`, `review_outbox` | §4 – §7, §9, §11 |
| **Email & file clients** [Spring Mail · AWS S3 SDK] | Sends emails to Mailtrap and stores avatars in RustFS | — | §1, §2, §11 |
| **Auth Redis** | Ended tokens, login lockout, request limits per source, Google sign-in state and tickets | `revoked:{jti}`, `login-fail:{account_id}`, `login-lock:{account_id}`, `login-source:{source}` (also `register-`, `activate-`, `refresh-`), `sso-state:{state}`, `sso-ticket:{ticket}` | §1 |
| **Cache Redis** | Rating statistics, 60 s, versioned keys | `rating:{provider_id}:{statistics_version}` | §10 |

**The rule behind all of it:** a module writes its change **and** its "send this" row in one transaction. The Partner client and Background jobs then deliver it, and every receiver ignores a repeat. Nothing is lost in a crash, and nothing is applied twice (INT-U02 / U03).

---

## Checklist: every box and where it appears

| Box | Sections |
|---|---|
| Request handling · Security | every section; Security in detail in §1 |
| Account module | §1, §2, §11 |
| Premium module | §4, §5, §6 |
| Search module | §0, §3, §5, §6 |
| Booking & payment: Order and Booking controllers · Payment controller · Stripe webhook controller · Partner message APIs · Booking internal APIs · Payment internal APIs · Booking & payment API · Order service · Booking read service · Payment service · Outcome service · Stripe adapter · Booking repositories · Payment repository | §4, §6, §7, §8, §9 |
| Events & notifications: Admin event controller · Event controller · Notification controller · Event internal API · Notification internal API · Event API · Notification API · Event service · Reminder scheduler · Notification service · Notification delivery · Push eligibility · Event repositories · Notification repository | §4, §5, §6, §11 |
| Review module | §8, §9, §10 |
| Partner client · Background jobs · Email & file clients | §0 – §12 (see §12) |
| Core database · Review shards · Auth Redis · Cache Redis · RustFS | §1 – §12 |
| Provider Portal · Message broker · Google Identity · Stripe · Mailtrap | §0, §1, §3 – §7, §9, §10 |

## Changes since Milestone 1

- The components have the names from the code, and the new boxes are in the story: Booking read service, Notification delivery, Push eligibility, Event API.
- The refresh token is in an HttpOnly cookie, and every request checks the session with Account.
- All prices are in USD, and there are four amenity codes.
- On 2 Jan 2027 the story was checked against the code again (#207): the boxes "Booking outcome handler" and "Event suggestion handler" are gone, and a lost webhook is recovered (§6).
- The Milestone 1 version is in [m1_diagram](../../m1_diagram/BE%20docs/CP-backend-walkthrough.md).
