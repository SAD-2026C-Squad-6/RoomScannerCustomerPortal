# Customer Portal: backend walkthrough

**Owner:** Huỳnh Ngọc Tài · **Last updated:** 2026-12-02 · **Companion to:** [`CP-diagram.drawio`](../CP-diagram.drawio) (sheets "BE Container v2", "BE - Booking and Payment", "BE-Noti & Event") · [container write-up](CP-backend-container.md) · [component diagrams](BE-component-diagrams.md)
**Same story, other views:** [data walkthrough](../ERD%20docs/CP-walkthrough.md) (the tables) · [frontend walkthrough](../FE%20docs/CP-frontend-walkthrough.md) (the screens). The section numbers match: §6 is booking in all three.

## The system in one picture

The Customer Portal backend is **one Spring Boot application** (a modular monolith) in a Docker container. Here is what it contains and what it talks to:
- **Request handling** first, then **Security**: every request passes through these.
- **Six business modules:** Account, Premium, Events & notifications, Search, Booking & payment, Review.
- **Shared support:**
  - the **Partner client**, the only part that talks to Kafka;
  - **Background jobs**, which run scheduled work and retries;
  - **Email & file clients**, which talk to Mailtrap and RustFS (S3-compatible storage).
- **Data stores:** the **core database** (PostgreSQL), **two review shards**, **Auth Redis** and **Cache Redis**.
- **Outside:** the **Provider Portal**, reached over Kafka, and three external systems: **Google**, **Stripe** and **Mailtrap**.

This file follows one customer, Liv, from sign-up to review, and names **every box each step passes through**. Open the "BE Container v2" sheet next to it. Where a step happens inside Booking & payment or Events & notifications, it names their components too.

How to read it:
- **Bold** = a box on a sheet. `code` = an endpoint, Kafka operation, table or Redis key.
- "→" = calls or sends to. Steps inside the application are in-process method calls. The protocol is named when a step leaves the application.
- Every request from the frontend starts the same way: **Frontend → Request handling → Security** (checks the JWE access token and the role) **→ the module**. This is written "**RH → Sec →**" below.

---

## 0. Reference data (before anyone signs up)

- **Countries, currencies, rating categories and feedback options** are loaded at setup. Rating categories and feedback options are copied onto both **review shards**, so a review never needs the core database to check them.
- **Cities:**
  1. The **Search module** asks PP for its city list: **Search → Partner client → Message broker → Provider Portal**, `catalogue.cities.list` · Kafka.
  2. Search keeps the copy in `city`, with each city's time zone.
  3. `GET /cities` (**RH → Search**) serves this copy. Events, search and the reminder time all use the same city IDs.

---

## 1. Sign up and log in

**Liv registers with email and password:** `POST /auth/register` → **RH → Sec** (a public endpoint, no token) **→ Account module**.
1. **Account → Core database:** in one transaction it writes `account` (PENDING_ACTIVATION), `customer` and `activation_token` (only a hash of the link).
2. **Account → Email & file clients → Mailtrap:** the activation email · SMTP / TLS.

**She clicks the link:** `GET /auth/activate` → **Account** consumes the token, and the account becomes ACTIVE.

**She logs in:** `POST /auth/login` → **RH → Security**.
1. **Security → Auth Redis:** is she locked out? (`login-fail:{account_id}`, `login-lock`: 5 failures in 60 s lock the account.)
2. **Security → Account** "Load account": status, role, `auth_version`. The password is checked.
3. **Account** issues a **JWE access token** (900 s) and a **refresh token**, stored as a hash in `refresh_token`, as in container workflow 3.1. The response goes back through **Request handling**.

**Every later request:** **Security** decrypts the JWE, checks `revoked:{jti}` in **Auth Redis**, and checks the role before the module sees the request.

**Refresh:** `POST /auth/refresh` → **Security** rotates the refresh token: a new row, and the old row's `replaced_by_id` points to it. If an old token is reused, the whole chain is revoked, with 401 `REFRESH_TOKEN_INVALID`.

**Logout:** `POST /auth/logout` → **Security** puts the token's `jti` in **Auth Redis** (`revoked:{jti}`) until it would have expired, and revokes that session's `refresh_token` rows.

**Or she uses Google:**
1. The browser opens `GET /auth/sso/google` → **RH → Security**, which keeps `sso-state:{state}` (with the PKCE verifier) in **Auth Redis** for 10 minutes and redirects to Google.
2. Google sends the browser back to `GET /auth/sso/google/callback` (**Request handling**).
3. **Account → Google Identity:** swap the code for Google's tokens and verify the ID token · HTTPS (OIDC). The client secret never leaves the backend.
4. **Security** keeps a one-time `sso-ticket:{ticket}` in **Auth Redis** for 10 minutes, and redirects the browser to the frontend's `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`.
5. The frontend sends `POST /auth/sso/session` (an existing account) or `POST /auth/sso/register` (a new one, with phone, country and birthday). **Account** writes `account` (`auth_method = SSO`, no password) and `sso_identity` (Google's `sub`), and returns the same session as a normal login.

**Why it's built this way:** [container §2.3](CP-backend-container.md#23-data-stores) (a dedicated Auth Redis) and [§3.1](CP-backend-container.md#31-sign-in-local-and-google).

---

## 2. Profile

- `GET /customers/me`, `PUT /customers/me` → **RH → Sec → Account → Core database** (`customer`, plus `account` for the phone number). The profile doesn't carry the membership tier: the frontend reads that from `GET /subscriptions/me` (Premium, §4), so Account never needs to ask Premium.
- **Avatar:** `POST /customers/me/avatar` → **Account** resizes the image → **Email & file clients → RustFS** "Read / write avatars · S3 API (HTTPS)". The object key goes into `customer.avatar_object_key`.

---

## 3. Search for somewhere to stay

CP has no room data of its own. It asks PP and passes the answer on.
1. `GET /search?cityId=…&keyword=…&checkIn=…&checkOut=…` → **RH → Sec → Search module**.
2. **Search → Partner client:** the Partner client writes a `kafka_request` row (`request_id` = `correlationId`) and publishes `catalogue.search` · **Message broker** (`pp.requests`) **→ Provider Portal**.
3. PP replies on `pp.responses`. The **Partner client** matches the reply by `correlationId`, marks the row REPLIED, and hands the data back to Search. Search returns it with a `nextCursor` for lazy loading.
4. **Opening a provider:** `GET /providers/{id}/rooms` → **Search → Partner client** → `catalogue.provider.get`. Each room carries its Premium discount (`premiumDiscount`), so there is no separate discount call.
   The same page also shows the provider's ratings: `GET /providers/{providerId}/rating-stats` → **RH → Sec → Review module** → **Cache Redis**, or on a miss that provider's **review shard**. This is our own data, with the same logic and response as §10, so there's no Kafka.
5. **If PP doesn't answer within 5 s:** Liv sees "partner unavailable" straight away, because she is waiting on the screen. (Bookings and event requests instead wait 5 s, then resend after 1, 3 and 9 s with the **same** `messageId` and `correlationId`.)

---

## 4. Becoming Premium

1. `POST /subscriptions` (Idempotency-Key) → **RH → Sec → Premium module** → `premium_subscription` PENDING_PAYMENT. The key is stored as `purchase_key`, so a double-click doesn't create two purchases.
2. **Premium → Booking & payment API** "Pay subscription" → **Payment service** → `payment_attempt` (PENDING) → **Stripe adapter → Stripe** "Checkout session · HTTPS / REST", with `metadata.purpose = PREMIUM`.
3. Premium returns `checkoutUrl`, and the browser pays on Stripe's page.
4. **Stripe → Request handling** "Signed webhook · HTTPS" → **Stripe webhook controller** (checks the signature) → **Payment internal API → Payment service**: the attempt is SUCCEEDED.
5. **Payment service → Premium module** "Activate Premium": `premium_subscription` PAID, with `starts_at` (now) and `ends_at` (one year later).
6. `/premium/result` reads `GET /subscriptions/me` → **Premium**.
7. **Near the end of the year:** **Background jobs → Premium** "Run due jobs" → **Premium → Notification API** "Expiry notices" → an in-app notice and an email (§11).

From now on, "Is Liv Premium?" is answered by **Premium** through its external API, for both Events ("Check entitlement") and Booking ("Check entitlement" for the quote).

---

## 5. Regional events (Premium only)

Inside **Events & notifications** (sheet "BE-Noti & Event").

**The admin creates the festival:**
- `POST /admin/events` → **RH → Sec** (ADMIN role) **→ Admin event controller → Event internal API → Event service → Event repository → Core database** (`regional_event`, `version = 1`).
- **Editing:** `PUT /admin/events/{eventId}` carries the version; a stale version gets 409. A new start date makes **Event service → Reminder scheduler** "Schedule / reschedule" recompute the unsent favourites.

**Liv favourites it:** `POST /events/{eventId}/favorite` → **RH → Sec → Event controller → Event internal API → Event service**.
1. **Event service → Premium module** "Check entitlement · External API": she is Premium.
2. **Event service → Search module** "City time zone · External API": `Asia/Ho_Chi_Minh` for Việt Trì.
3. **Event service → Reminder scheduler** "Schedule / reschedule": `notify_at` = 00:00 city time on (12 Apr − 2 months − 1 day) = **11 Feb**. It is saved in `event_favorite` with `scheduled_event_version`.

**On 11 Feb at 00:00 in Việt Trì:**
1. **Background jobs → Notification API** "Due / retry jobs" **→ Reminder scheduler** "Dispatch due reminders". It claims the favourite for 5 minutes (`event_favorite.claimed_until`), so no second scheduler sends it too.
   - Until the Background jobs part exists, the scheduler runs on its own timer, every 10 seconds (#136).
2. **Reminder scheduler → Event internal API** "Recheck eligibility": still Premium, still favourited, the event still PUBLISHED, and the version unchanged.
3. **Reminder scheduler → Partner client** "Queue event.favorited" **→ Message broker → Provider Portal**: `event.favorited` · Kafka. Once the broker has stored it, `event_favorite.notified_at` is set.
4. PP publishes `event.notification` (the top 2 hotels) on `cp.events`.
   - **Message broker → Partner client**: the dedicated consumer reads it, and the inbox records the `messageId` once.
   - **Partner client → Event suggestion handler → Notification internal API → Notification service**.
5. **Notification service → Event internal API** "Validate / record delivery", then **→ Notification repository**. In one transaction it saves:
   - `notification` (kind EVENT, IN_APP);
   - 2 × `notification_suggestion`;
   - and the delivery work in `core_outbox`.
6. After the commit: **Notification service → Push sender → Request handling → Frontend** "Live notices · WSS".

**Why it's built this way:** [component diagrams E2 – E6](BE-component-diagrams.md#43-design-decisions).

---

## 6. Booking and paying: pay first, then book

Inside **Booking & payment** (sheet "BE - Booking and Payment").

**1. Quote and draft order:** `POST /orders` → **RH → Sec → Booking controller → Booking internal API → Booking service**.
- **Booking service → Premium module** "Check entitlement": the membership tier comes from Premium, never from the request.
- **Booking service → Partner client** "Queue booking requests" → `booking.quote.create` (with the `providerId` from search) · Kafka → **Provider Portal**. The request **waits** for the correlated reply: the quote, the property's time zone, and an expiry 15 minutes away.
- **Booking service → Order repository → Core database:** `booking_order` DRAFT, with the totals and `room_snapshot`.
- The response is `orderId` + total + `expiresAt`.

**2. Open Stripe's page:** `POST /payments` (Idempotency-Key) → **RH → Sec → Payment controller → Payment internal API → Payment service**.
- **Payment service → Booking internal API** "Order to pay": reads the DRAFT order's exact total.
- **Payment service → Payment repository**: `payment_attempt` PENDING, with the key.
- **Payment service → Stripe adapter → Stripe** "Checkout session · HTTPS / REST". The same key gets the same page.
- The response is PENDING + `checkoutUrl`. At `expiresAt`, the **Stripe adapter** closes the page if it's still unpaid.

**3. The result comes only from the webhook:** **Stripe → Request handling** "Signed webhook · HTTPS" → **Stripe webhook controller**, which checks `Stripe-Signature` and applies each event id once.
- From there → **Payment internal API → Payment service**.
- **Card declined:** `payment_intent.payment_failed` keeps the exact cause in `failure_reason`, and Liv can try another card on the same page.
- **Success:** `checkout.session.completed` → `payment_attempt` SUCCEEDED, with `gateway_payment_ref` (the Stripe PaymentIntent id).

**4. Send the booking:** **Payment service → Booking internal API** "paid → book" **→ Booking service**. In one transaction it writes:
- `booking_order` PAID;
- `booking_command` CREATE / QUEUED (the database refuses this without a successful payment);
- the message in `core_outbox`.

Then **Background jobs → Partner client** "Relay messages" → `booking.create` (with `paymentRef`) · Kafka → **Provider Portal**. If the reply times out, the command becomes UNKNOWN and is retried with the same `cp_order_id`, which PP treats as the same booking.

**5. PP accepts:** the reply `PENDING_APPROVAL` + `booking_ref` → **Partner client → Booking service** → `booking_mirror` (`partner_version = 1`); the command and the order become ACCEPTED.

**6. The result page:** meanwhile, the frontend asks `GET /orders/{orderId}` → **Booking controller → Booking internal API** (the order) **+ Payment internal API** "Payment status" (the latest attempt and its cause).

**7. The receptionist approves:**
1. PP sends `booking.outcome.record` on `booking.outcome` → **Message broker → Partner client**, which drops a repeated `outcomeId` (`inbox_message`).
2. **Partner client → Booking outcome handler** "booking.outcome.record" **→ Booking internal API → Outcome service**.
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

**Liv cancels:** `POST /orders/{orderId}/cancel` → **RH → Sec → Booking controller → Booking internal API → Booking service**.
1. The cancellation window is checked: before the first stay day, in the **property's** time zone. Too late gets an error.
2. `booking_command` CANCEL (only one open cancel per order) and `core_outbox` are written in one transaction. The response is 202 REQUESTED.
3. **Background jobs → Partner client** → `booking.cancel` (`bookingRef`, `cpOrderId`, `customerId`) · Kafka → **Provider Portal**. If PP still refuses (`CANCELLATION_CLOSED`), the command becomes REJECTED and the booking stays as it was.

**PP's two messages** (`booking.outcome.record`, then `payout.status.record`) → **Partner client** (inbox) **→ Booking outcome handler → Outcome service**:
- `booking_mirror` CANCELLED (`cancelled_by = CUSTOMER`);
- `return_payout` PENDING;
- then a notice.

Later outcomes set the payout to SUCCEEDED (with `payout_ref`) or FAILED, again only if the version is newer.

**A receptionist cancels instead:** the same outcome path, with `cancelled_by = RECEPTIONIST`.

CP never refunds through Stripe. The provider sends the money back as a return payout, and CP keeps the copy and tells Liv.

---

## 8. "My bookings"

`GET /bookings/me` → **RH → Sec → Booking controller → Booking internal API → Booking service**:
- reads `booking_order`, `booking_mirror` and `return_payout` through the **Order repository**;
- **Booking service → Review module** "Own-review status": which bookings already have her review (`review_locator`);
- returns the three groups, already sorted: *Pending & Active*, *Not Reviewed*, *Past*.

Nothing is written.

---

## 9. Writing a review

`POST /reviews` → **RH → Sec → Review module**.
1. **Review → Booking & payment API** "Check eligibility" **→ Booking service → Partner client** → `booking.eligibility.get` · Kafka → **Provider Portal**. PP answers with the eligible flag, `eligibleFrom` and `timeZone`. Reviews are allowed from the first stay day.
2. **Review → Review shards** "Relevant shard · SQL (JDBC)": the shard is chosen by `provider_id`. In one shard transaction it writes:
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
2. **Review** reads the hotel's current `statistics_version`, then **→ Cache Redis** "Cache-aside" with the key `rating:{provider_id}:{statistics_version}`.
   - **Hit:** done.
   - **Miss:** **Review → Review shards**, reading **only that hotel's shard** (CP-RATING-U02). It computes the Overall and subcategory averages and the percentage per feedback phrase, and stores the result for 60 s.
3. **Review → Partner client** → the answer on `cp.responses`, with the same `correlationId` (CP-RATING-U01).

A new or edited review changes `statistics_version`, so the old cache entry is never read again.

**Our own provider page uses the same answer** (§3). The frontend calls `GET /providers/{providerId}/rating-stats` over REST with Liv's JWE: **RH → Sec → Review module**, then the same cache and shard. That makes one Review service with two doors in: Kafka (and a REST fallback with `X-Service-Auth`) for PP, and REST with the customer's token for us.

---

## 11. Notifications inbox

Inside **Events & notifications**.
- **Every notice comes through the Notification API:** from **Booking & payment** ("Booking outcomes"), **Premium** ("Expiry notices") and **Background jobs** (reminders, retries), plus the Event suggestion handler internally.
- **Notification service:** validates the notice, de-duplicates it (one key per channel), and saves the `notification` and its delivery work in one transaction.
- **After the commit:**
  - **Push sender → Request handling → Frontend** "Live notices · WSS";
  - for a confirmed booking or Premium expiry, also **Email composer → Email & file clients → Mailtrap** "Send email · SMTP / TLS".

  Event reminders are in-app only.
- **The inbox:** `GET /notifications` and `POST /notifications/{notificationId}/read` → **RH → Sec → Notification controller → Notification internal API → Notification service** (own notices only).
- **The socket:** the frontend opens `WS /ws/notifications` with its access token; **Request handling** owns it. After a reconnect, the frontend reloads `GET /notifications`, so a push that was lost while offline is still in the inbox.

---

## 12. The plumbing (shared support)

These boxes keep CP reliable when PP, Stripe or the mail server are slow or down.

| Box | What it does | Tables / keys | Used in |
|---|---|---|---|
| **Partner client** [Spring Kafka] | The only Kafka adapter: adds the `correlationId`, matches replies, ignores a repeated `messageId` / `outcomeId`, and runs the dedicated `cp.events` consumer | `kafka_request`, `inbox_message` | §0, §3, §5 – §7, §9, §10 |
| **Background jobs** [Spring @Scheduled workers] | Relays the outbox to Kafka and email; resends unanswered requests (5 s wait, then 1 s / 3 s / 9 s; then FAILED + alert); runs due reminders and Premium expiry; delivers `review_outbox` | `core_outbox`, `kafka_request`, `event_favorite.notify_at`, `review_outbox` | §4 – §7, §9, §11 |
| **Email & file clients** [Spring Mail · S3 SDK] | Sends emails to Mailtrap and stores avatars in RustFS | — | §1, §2, §11 |
| **Auth Redis** | Revoked tokens, login lockout, Google sign-in state and tickets | `revoked:{jti}`, `login-fail`, `login-lock`, `sso-state:{state}`, `sso-ticket:{ticket}` | §1 |
| **Cache Redis** | Rating statistics, 60 s, versioned keys | `rating:{provider_id}:{statistics_version}` | §10 |

**The rule behind all of it:** a module writes its change **and** its "send this" row in one transaction. The Partner client and Background jobs then deliver it, and every receiver ignores a repeat. Nothing is lost in a crash, and nothing is applied twice (INT-U02 / U03).

---

## Checklist: every box and where it appears

| Box | Sections |
|---|---|
| Request handling · Security | every section; Security in detail in §1 |
| Account module | §1, §2 |
| Premium module | §4, §5, §6 |
| Search module | §0, §3, §5 |
| Booking & payment: Booking controller · Payment controller · Stripe webhook controller · Booking outcome handler · Booking internal API · Payment internal API · Booking & payment API · Booking service · Payment service · Outcome service · Stripe adapter · Order repository · Payment repository | §4, §6, §7, §8, §9 |
| Events & notifications: Admin event controller · Event controller · Notification controller · Event suggestion handler · Event internal API · Notification internal API · Notification API · Event service · Reminder scheduler · Notification service · Push sender · Email composer · Event repository · Notification repository | §4, §5, §6, §11 |
| Review module | §8, §9, §10 |
| Partner client · Background jobs · Email & file clients | §0 – §12 (see §12) |
| Core database · Review shards · Auth Redis · Cache Redis · RustFS | §1 – §12 |
| Provider Portal · Message broker · Google Identity · Stripe · Mailtrap | §0, §1, §3 – §7, §9, §10 |

## Open points found while writing this

- **Resolved 2 Dec:** `GET /customers/me` used to return `membershipTier`, which would have needed an Account → Premium line that isn't drawn. The field was removed from the contract; the frontend reads the tier from `GET /subscriptions/me`.
