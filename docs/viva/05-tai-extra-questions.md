# Extra questions: Ngọc Tài's own follow-ups

**For:** Ngọc Tài, to reread before the M1 interview (Wed 9 Dec 2026) · **Written:** 7 Dec 2026

These came up while studying. Each has a short "say this" answer, then the detail. Sources are the [data dictionary](../diagram/ERD%20docs/CP-data-dictionary.md) and the [BE component diagrams](../diagram/BE%20docs/BE-component-diagrams.md).

---

## 1. Why does `sso_identity` need `provider_subject`?

**Say this:** "We identify a Google user by Google's permanent `sub` ID, not by email, because an email can change or be given to someone else. Matching on email could merge two people or lock someone out."

- `provider_subject` stores Google's `sub` claim: a permanent ID for one Google account, never reused.
- **Why not the email:**
  - **It can change.** A person can change the address on their Google account. Matching on email would lose their CP account or create a second one.
  - **It can be reused.** A company or school can delete a user and give the same address to someone new, who would then get into the old person's bookings.
  - **Google says so.** Its sign-in guide says to use `sub`, not email, as the user ID.
- **Sign-in flow:**
  1. CP checks the signature on Google's token.
  2. CP looks up (`provider = 'GOOGLE'`, `provider_subject = sub`).
  3. If found, that row's `account_id` is the user. If not, it's a first sign-up: ask for phone, country and birthday, then create the account and the link.
- **The other columns:**
  - `provider` is in the unique key together with `provider_subject`, because a `sub` is only unique within one provider.
  - `account_id` is unique, so one account has at most one Google link.
  - `email_at_link` is only a record; it is never used to find the user.

---

## 2. Is the customer notified when an event's version changes?

**Say this:** "No separate change notice in M1. A version change reschedules or stops the reminder that hasn't gone out yet, so nobody is reminded about a wrong date or a cancelled event. The event page always shows the current details."

| Admin does | Reminder not sent yet | Reminder already sent |
|---|---|---|
| Moves the start date | `notify_at` is worked out again, and `scheduled_event_version` is updated | Nothing happens (`notified_at` is set) |
| Edits other fields | Version goes up; the reminder shows the current details (`notification.event_version`) | Nothing happens |
| Cancels | No reminder: at the due time the scheduler checks the event is still PUBLISHED (decision E3) | Nothing happens; the customer isn't told |

- **Gap:** someone who already got the reminder isn't told when the event is moved or cancelled.
- **M2 idea:** when an admin's edit changes the dates or cancels the event, send an EVENT notification to everyone who favourited it. The dedupe key (favourite + version) already stops duplicates. Check the SRS event requirements first.

---

## 3. What is `booking_mirror` for?

**Say this:** "The booking belongs to the Provider Portal. The mirror is our copy of its status, updated from PP's messages, applied only once each and only if newer. It lets us show My bookings, link reviews and payouts, and keep working without asking PP every time."

- **No shared database (D2):** CP can't read `pp_booking`, so it stores the result of PP's messages.
- **"My bookings" works without PP:** the page uses the mirror's status (PENDING_APPROVAL / CONFIRMED / CANCELLED), even when PP or Kafka is down.
- **Other tables point at it:** reviews (`booking_ref`) and return payouts.
- **It keeps CP's side and PP's side apart:**
  - `booking_order` is what the customer asked for and paid; it is frozen once paid.
  - The mirror is what the hotel did. So "paid but rejected" and "confirmed, then cancelled by the receptionist" are both clear.
- **When it's created:** only after PP accepts the booking and gives a `booking_ref`, which is the mirror's primary key. A rejected booking has no mirror row.
- **How it stays correct:**
  - Each message from PP is recorded once in `inbox_message`.
  - A message is applied only if its version is newer than `partner_version`.
  - The database checks the statuses: CONFIRMED needs `confirmed_at`; CANCELLED needs `cancelled_at` and `cancelled_by`.
  - `original_payment_ref` is kept after a cancellation, so the money stays traceable.
- **Cost:** it can lag behind PP for a moment; the version check keeps it from going wrong.

---

## 4. Can `booking_mirror` be the booking history log?

**Say this:** "Not the mirror. It holds the current state from PP. The history is spread over the payment attempts, booking commands, PP's messages and notifications, which keep one row per event. For a status timeline we'd add a small append-only table."

- **It holds only the current state:** one row per booking, overwritten by each newer message. After PENDING → CONFIRMED → CANCELLED, it says only CANCELLED, plus timestamps.
- **It doesn't have every booking:** rejected and unpaid orders have no mirror row. The full list of a customer's bookings is `booking_order`.
- **Where the history is today:**

| What happened | Table |
|---|---|
| The order and its final state | `booking_order` |
| Every payment attempt, including failed ones with the cause | `payment_attempt` |
| Every request sent to PP (create, cancel) and its result | `booking_command` |
| Every message PP sent | `inbox_message` |
| Every notice shown to the customer, with its wording | `notification` (`content_snapshot`) |
| Money sent back | `return_payout` |

---

## 5. If we add a booking history log, where does it go?

**Say this:** "An append-only `booking_history` table in the core PostgreSQL database, owned by Booking & payment. Each row is written in the same transaction as the change it records."

- **Why the core database:** the log can't drift from the booking. Redis expires keys, Kafka only keeps messages for a set time, and the shards hold reviews only.
- **Columns (sketch):**

| Column | Holds |
|---|---|
| `history_id` | uuid, primary key |
| `order_id` | FK → `booking_order`, so rejected and unpaid orders also get a history |
| `booking_ref` | PP's reference, empty until PP accepts |
| `event_type` | ORDER_CREATED, PAYMENT_FAILED, PAYMENT_SUCCEEDED, SENT_TO_PP, ACCEPTED, REJECTED, CONFIRMED, CANCEL_REQUESTED, CANCELLED, PAYOUT_PENDING / SUCCEEDED / FAILED |
| `from_status` / `to_status` | status before and after |
| `actor` | CUSTOMER, RECEPTIONIST, SYSTEM, STRIPE |
| `source_id` | the payment attempt, booking command or PP outcome ID; unique with `order_id` + `event_type`, so a resend can't log twice |
| `partner_version` | PP's version, when the change came from PP |
| `detail` | jsonb: failure code, amount, reason |
| `occurred_at` / `recorded_at` | when it happened, and when we saved it |

- **Written by:** the payment webhook handler, the code that creates booking commands, and the Outcome service. It logs only changes that were applied; an ignored old message stays only in `inbox_message`.
- **Impact:**
  - 22 → 23 core tables (31 CP tables in all); no change on PP's side.
  - If customers should see the history, one internal endpoint, e.g. `GET /bookings/{orderId}/history`.
- **Timing:** not in the M1 docs, which say 22 core tables. An M2 card (Sprint 3) at the earliest.

---

## 6. Is `booking_mirror` ever deleted?

**Say this:** "No. Booking records are kept on purpose, because reviews, payouts and the version check depend on them. A retention policy, for example anonymising old bookings after a set period, would come later; it's not in our M1 scope."

- The dictionary has no delete rule. A cancelled booking keeps its row with `CANCELLED`, `cancelled_at` and `cancelled_by`.
- **Why it must stay:**
  - **Reviews:** `review.booking_ref` and `review_locator` point at it, archived reviews included.
  - **Payouts:** `return_payout` links to it, and the payout can arrive days later.
  - **"My bookings":** the Past group lists cancelled bookings and past stays.
  - **Late messages:** the version check needs `partner_version`. Without the row, a late message could look like a new booking.
- **The same pattern elsewhere:** events are cancelled, not deleted; deleted reviews go to `review_archive`; orders, payments and commands have no delete rule. Only short-lived things go away: Redis keys, the Google sign-in ticket, and an unfavourited `event_favorite`.
- **Gap:** there is no rule for how long data is kept, and no account-deletion rule.

---

## 7. What is the Idempotency-Key?

**Say this:** "One random ID per payment attempt. The backend stores it with a unique constraint and also passes it to Stripe, so a double-click or retry returns the same checkout page instead of charging twice. 'Back to payment' reuses the key; 'Try again' after a failure uses a new one."

- **Sent with:** `POST /payments` (booking) and `POST /subscriptions` (Premium), as a required header. The frontend creates it (`paymentCheckoutService`, FE decision FP4).
- **Stored in:** `payment_attempt.idempotency_key` (booking); `premium_subscription.purchase_key` (Premium), with the attempt's key derived from it. Both are unique.
- **The same key again** (double-click, retry, reload) returns the same attempt and the same Stripe page; nothing new is created (BE decision B5).
- **Passed to Stripe** when the checkout session is created, so Stripe refuses a duplicate too. It's also in the session's metadata and comes back in the webhook.

| Situation | Key | Result |
|---|---|---|
| "Back to payment" (left the Stripe page) | same | the same unpaid page reopens |
| "Try again" after FAILED | new | a new `payment_attempt` row |
| New key while a page is still open for the order | new | `409 PAYMENT_IN_PROGRESS`: one open page per order |

- **Why:** a slow network plus a second click could open two pages and charge twice. Checking by order only can't tell a real new attempt from an accidental repeat.

---

## 8. Where does the frontend keep the key during the Stripe redirect?

**Say this (Edward and Nhật Anh must give the same answer):** "The key is saved with the booking draft in sessionStorage before we redirect to Stripe, because that survives leaving the site in the same tab. 'Back to payment' reads it and sends it again; 'Try again' replaces it; success clears it. If the tab was closed, the order's page just expires. In M2 we'd let the backend return the open page instead."

- **The problem:** Stripe's checkout is another website, so the browser leaves our app. React unloads, and everything in memory (Zustand, hook state, the key) is gone. When the customer comes back, the app starts from scratch.
- **If the key is lost:** a new key while the first page is open gets `409 PAYMENT_IN_PROGRESS`. The customer can't pay until the page closes at the order's `expiresAt`, up to 15 minutes. Nothing is charged twice, but the customer is stuck.

| Option | Survives the redirect? | Problem |
|---|---|---|
| Memory (Zustand) | No | wiped when the app unloads |
| **sessionStorage** | **Yes** (same tab) | lost if the tab closes or the customer returns in another tab |
| localStorage | Yes | shared by all tabs; stays until removed |
| In the URL | Yes | ends up in history and logs |

- **Why sessionStorage:** the report already keeps the booking draft there for the same reason. The key belongs to the same payment, one tab is one payment, and it clears itself when the tab closes.

| Moment | Stored key |
|---|---|
| Pay clicked | create it and save it with the draft **before** redirecting |
| Back with `cancelled=true` → "Back to payment" | read it and send it again |
| FAILED → "Try again" | replace it with a new key |
| SUCCEEDED | clear the draft and the key (FP5) |
| Order expired | clear both; a new quote is needed |

- **Premium:** there's no draft, so keep the key in a small "Premium purchase" entry in sessionStorage, with the same rules.
- **Not covered:** a closed tab, or returning in a new tab. M2 backup: on that 409 the backend returns the open page's `checkoutUrl` (it has `checkout_session_id`). That changes rule B5 and the contract, so it's M2.
- **Is it a security risk?** No: the key is not a password. It only names an attempt on this signed-in customer's order.
- **Related open point:** where the frontend keeps the tokens is also open in M1 (FE container write-up, open question 2).

---

## 9. How many stores does the system use?

**Say this:** "Six stores in three technologies: a core PostgreSQL database and two PostgreSQL review shards, two separate Redis instances (one for auth, required to be dedicated, and one for the rating cache), and MinIO for avatars. Kafka only carries messages, and Stripe keeps the card data, so neither is our storage."

| # | Store | Technology | Holds |
|---|---|---|---|
| 1 | Core database | PostgreSQL | the 22 core tables |
| 2 | Review shard 0 | PostgreSQL | 8 review tables |
| 3 | Review shard 1 | PostgreSQL | the same 8 tables, for the other hotels |
| 4 | Auth Redis | Redis | revoked token IDs, failed-login counters, the lock, Google sign-in state and tickets |
| 5 | Cache Redis | Redis | rating statistics, 60 s, versioned keys |
| 6 | MinIO | object storage (S3 API) | resized avatars; `customer` keeps only the object key |

- The report says "five stores" because its table puts the two shards in one row (p6–7). M2 runs all six in Docker.
- **Not our storage:** Kafka (carries messages, keeps them only for a set time); Stripe (card details; we keep only its references); Team 11's databases (we keep only IDs and copies such as `city` and `booking_mirror`).
- **Frontend:** the Zustand store (memory, lost on reload) and sessionStorage (the booking draft, kept through the Stripe redirect; the report lists the XSS risk). Where the tokens are kept is still open.

---

## 10. What is Redis?

**Say this:** "Redis is an in-memory key-value store with automatic expiry. We use it only for short-lived data checked on many requests: revoked tokens, the login lock and Google sign-in tickets in a dedicated Auth Redis, and rating statistics in a separate Cache Redis. Everything permanent stays in PostgreSQL."

| | PostgreSQL | Redis |
|---|---|---|
| Data lives | on disk | in memory |
| Speed | fast | much faster (under a millisecond) |
| Shape | tables, keys, SQL | key → value |
| Keeps data | permanently | keys can expire; may be lost on a restart |
| Good for | real records | counters, short-lived data, caches |

- **Rule:** what we must never lose goes in PostgreSQL; what is temporary or easy to rebuild goes in Redis.
- **Why not PostgreSQL for these?** It would be slower and would need clean-up jobs for expired rows. Losing Redis data does no real harm: a counter starts again, a cache entry is worked out again, and a logged-out token expires within 15 minutes anyway.
- **Why two Redis instances:** the requirement (CP-LOGIN-M04) asks for a dedicated store for revoked tokens, and clearing the cache can then never wipe security data.

---

## 11. How do Auth Redis and Cache Redis work? (examples)

The key names, the 60 s window, the 900 s token and the 60 s cache are from our docs. **The lock length is not in our docs;** 15 minutes below is only an example.

**Lockout (Auth Redis).** Account `a7f3`, wrong password:
```
INCR   login-fail:a7f3          → 1
EXPIRE login-fail:a7f3 60 NX    → 60 s window, set on the first failure
INCR   login-fail:a7f3          → 2 … 5
SET    login-lock:a7f3 1 EX 900 → locked (example length)
EXISTS login-lock:a7f3          → 1 → 423 "account locked", password not checked
```
- A correct login before 5 deletes the counter. Email and phone attempts count together (the counter is per account).
- `INCR` is atomic, so two attempts at once can't both read 4 and write 5. The expiry is the time window, so there's no clean-up job.

**Logout (Auth Redis).** The token lasts 900 s; `jti` = `t-91c2`, with 600 s left:
```
SET    revoked:t-91c2 1 EX 600  → kept only until the token would expire
EXISTS revoked:t-91c2           → 1 → 401 on every later request
```
- Refresh tokens are revoked in PostgreSQL (`refresh_token.revoked_at`), because they are permanent records.

**Google sign-in ticket (Auth Redis):**
```
SET    sso-ticket:k8d2 "{accountId: a7f3}" EX 600   → 10 minutes
GETDEL sso-ticket:k8d2                              → returned and deleted in one step
```
- A second use gets `nil`. `sso-state:{state}` works the same way for the step before Google.

**Rating statistics (Cache Redis, "cache-aside").** Hotel `p-55`, `statistics_version` = 12:
```
GET rating:p-55:12                       → nil (miss) → read the shard, work out the statistics
SET rating:p-55:12 '{"overall":4.3,…}' EX 60
GET rating:p-55:12                       → hit for the next 60 s, no database query
```
- A new review makes the version 13, so the next request uses `rating:p-55:13` (a miss) and works the statistics out again. The old key just expires.
- **Why versioned keys, not deleting the old key:** the review is saved on the shard, and Redis is a separate store, so saving and deleting can't be one transaction. A failed delete would show old numbers. With the version in the key, nothing has to be deleted.

| | Auth Redis | Cache Redis |
|---|---|---|
| Keys | `login-fail`, `login-lock`, `revoked`, `sso-state`, `sso-ticket` | `rating:{provider}:{version}` |
| Commands | `INCR`, `SET … EX`, `EXISTS`, `GETDEL` | `GET`, `SET … EX 60` |
| If wiped | counters reset; a logged-out token could work until it expires (≤ 15 min) | statistics worked out again; slower, still correct |

---

## 12. What is in a review, and how do the review shards work?

**Say this:** "A review is overall stars, a comment, three category scores and up to two preset phrases per category, and the database forces the phrases to match the stars. Reviews are sharded by hotel: SHA-256 of `provider_id` into 128 buckets, mapped to two shards. So a hotel's rating reads one shard, and `review_locator` in core tells us which shards hold a customer's reviews."

**What the customer gives:**

| Field | Rule | Table |
|---|---|---|
| Overall stars | 1–5, chosen on its own, not an average | `review.overall_stars` |
| Comment | optional, ≤ 1,000 words | `review.comment` |
| Service, Friendliness, Room scores | 1–5 each, all three required | `review_score` (exactly 3 rows) |
| Feedback phrases | 0–2 per category, from the preset phrases | `review_feedback` |

- **The 18 phrases** (`feedback_option`) = 3 categories × 3 star groups (LOW 1–2★, MID 3★, HIGH 4–5★) × 2. Example: `ROOM_HIGH_1` "Room was clean and comfortable".
- **Phrases must match the stars:** `review_feedback`'s composite foreign key includes `star_group`, so the database refuses a LOW phrase on a 5★ score even if the frontend has a bug.
- **Other `review` fields:**
  - `provider_id` (the shard key) and `review_id`;
  - `customer_id` and `booking_ref`, stored as IDs only, because those tables are in core;
  - `eligibility_snapshot`: PP's answer, saved as proof;
  - `record_version`: a stale edit gets 409;
  - one review per booking: `UNIQUE (provider_id, booking_ref)`.

**The shards:**
- Two identical PostgreSQL databases. Each hotel's reviews all go to one of them. This is required for our Primary Resource (BE-M07).
- **Routing:** `bucket = SHA256(provider_id) mod 128`, then a versioned bucket map gives shard 0 or 1. Example: `p-55` → bucket 87 → shard 1.
- **Why `provider_id`:** the busiest question, "this hotel's rating", then reads one shard.
- **Why 128 buckets and a map:** a third shard later means moving some buckets, not re-hashing every review.

**The 8 tables on each shard:**

| Table | Job |
|---|---|
| `provider_review_state` | one row per hotel; `statistics_version` (+1 on every change, used in the cache key) |
| `rating_category`, `feedback_option` | the 3 categories and 18 phrases, copied onto each shard so the foreign keys work there |
| `review`, `review_score`, `review_feedback` | the active reviews |
| `review_archive` | a frozen full copy of each deleted review |
| `review_outbox` | messages to core, saved in the same transaction as the review |

**"My reviews" and `review_locator`:**
- A customer's reviews are split by hotel, so they may sit on both shards.
- `review_locator` in core lists `review_id`, `provider_id`, `shard_no`, `customer_id`, `booking_ref` and the state. "My reviews" reads it first and asks only the shards it names.
- A worker fills it from `review_outbox`, so it can lag a moment. It can be rebuilt, and the shard is right if the two disagree.

**Flow:**
1. **Write:** check eligibility with PP → find the shard → one transaction there: review + 3 scores + feedback + `statistics_version` +1 + outbox → the worker updates the locator.
2. **Edit:** check `record_version` → replace scores and feedback → version +1.
3. **Delete:** copy into `review_archive` → remove the active rows → version +1 → the locator becomes ARCHIVED.
4. **Statistics:** read one shard → averages, plus the % of reviews that ticked each phrase → cached 60 s. Archived reviews don't count.

**Weak points (say them first):**
- a very popular hotel can overload its shard;
- adding a shard means moving buckets;
- no backups or failover: if a shard is down, its hotels' reviews are unavailable;
- the locator can lag.

---

## 13. What are the outbox and the inbox?

**Say this:** "Saving to our database and sending to Kafka can't be one transaction, so a crash between them could lose a message. The outbox fixes that: we save the change and the message in one transaction, and a worker sends the message and retries until it gets through. That can send a message twice, so the receiver keeps an inbox: each message ID is recorded once in the same transaction as its change, and a repeat is ignored. Together, every message arrives and takes effect only once."

**The problem.** After Liv pays, CP must (1) save "booking command created" in PostgreSQL and (2) send "please book this room" to PP over Kafka. Kafka is a separate system, so these two steps can't be in one transaction.

| Order | Crash in between | Result |
|---|---|---|
| Save, then send | after saving | our database says "sent", but PP never got it. Liv paid and no room is booked |
| Send, then save | after sending | PP books the room, but we have no record of asking |

**Outbox: write the letter down first, post it later.**
1. **One transaction** saves both the business change (`booking_command` CREATE, QUEUED) and a **`core_outbox`** row with the message and a `message_id`. Both or neither, so there's no gap.
2. **A background worker** sends rows not yet delivered to Kafka, then sets `delivered_at`.
3. **If sending fails,** the row stays. The worker increases `attempt_count`, sets a later `available_at`, saves `last_error` and tries again.

```
BEGIN;
  INSERT booking_command (CREATE, QUEUED) ...
  INSERT core_outbox (message_id = m-777, "booking.create", payload) ...
COMMIT;                                   ← both or neither

worker:  SELECT ... FROM core_outbox WHERE delivered_at IS NULL AND available_at <= now()
         send m-777 to Kafka  →  UPDATE core_outbox SET delivered_at = now()
```

- **The catch:** if the worker sends and then crashes before writing `delivered_at`, it sends again after the restart. The outbox gives "at least once", not "exactly once", so the receiver needs an inbox.
- **What `core_outbox` sends:** booking and cancel commands to PP, confirmation emails, live notifications.
- **`review_outbox`** does the same job on each review shard: it tells core to update `review_locator`, because a shard and core can't share a transaction either.

**Inbox: tick off each letter already handled.** PP also resends, so the same message (e.g. "BK-1 is confirmed") can arrive twice. Without a check, Liv would get two notices and two emails. When a PP message arrives, in **one transaction**:
1. insert its ID (the `outcomeId` or `messageId`) into **`inbox_message`**, which is unique;
2. apply the change (mirror CONFIRMED, notification, email job into the outbox);
3. commit.

```
message arrives: outcomeId = o-42, "BK-1 CONFIRMED"

BEGIN;
  INSERT inbox_message (id = o-42) ...       ← first time: OK
  UPDATE booking_mirror SET CONFIRMED ...
  INSERT notification ...
COMMIT;

same message again:
  INSERT inbox_message (id = o-42)   → already there → answer "duplicate", change nothing
```

- A crash halfway rolls everything back, ID included, so PP's resend is processed properly.
- The same ID with **different** content is put aside (quarantined), not applied.

**How it fits together:**

```
   CP                                          PP
[change + core_outbox]  ── worker sends ──►  [PP's inbox: ignores repeats of our message_id]
[inbox_message + change] ◄── PP sends ────   [PP's outbox]
```

- Our `message_id` goes to PP as `messageId`, so PP ignores a repeat of our command in the same way.
- **`kafka_request`** is the third table. It tracks requests that wait for a reply (search, quote): the `correlationId`, the reply topic and when to resend. The outbox makes sure a message leaves; `kafka_request` makes sure we get an answer.
- **The version check is different from the inbox.** The inbox stops the **same** message being applied twice. `partner_version` on `booking_mirror` stops an **older, different** message overwriting a newer one. We need both.

---

## 14. Why is a dedicated Redis required for revocation? And how long is the lockout?

**Say this:** "A JWE is stateless: once issued, it stays valid until it expires, so logout can't just delete it. CP-LOGIN-M03 and M04 require us to revoke it and check revocation in a dedicated Redis. We store the token ID until its expiry and check it on every request, which takes under a millisecond and needs no clean-up. It's separate from the rating cache, because a cache may drop keys, and a dropped revocation would let a logged-out token work again."

**The requirement** ([SRS v1.2](../milestone%20requirement/CustomerPortalSRS_v1.2.md), Medium login):
- **CP-LOGIN-M03:** revoke the JWE on logout or expiry; reject revoked or expired tokens.
- **CP-LOGIN-M04:** use a **dedicated Redis instance** to store and check JWE revocation during token validation.
- **Evidence the marker wants:** logout and expiry stop token reuse "through Redis-backed checks". We chose a Medium backend, so this is required.

**Why it makes sense:**
- **The token can't be deleted.** The server doesn't store the JWE. It decrypts it and checks the expiry date. After logout the token is still in the browser (or an attacker's hands) and would keep working for up to 900 s.
- **So we keep a list of logged-out tokens:** at logout `SET revoked:{jti} 1 EX <time left>`; on every request `EXISTS revoked:{jti}` → 401 if found.
- **Redis fits:**
  - it's checked on every request, so it must be very fast (in memory);
  - each key expires when the token would have, so there's no clean-up job;
  - PostgreSQL would add a query to every request and need a delete job.
- **Why dedicated, not shared with the cache:**
  - a cache may drop keys when short of memory, or be flushed, and a dropped revocation makes a logged-out token valid again;
  - the Auth Redis can be set to never drop keys and to save to disk;
  - a busy cache can't slow down sign-in checks.

**The 900 seconds is the access token, not the lock.** `expiresIn: 900` in the contract is how long an access token is valid (15 minutes). The only lockout numbers in our docs are "5 failures in 60 s" (the contract, the BE container and the BE walkthrough).

### ⚠ Gap to fix in the docs later

**CP-LOGIN-M02** also says: *"document the lockout duration and recovery policy."* Our docs and the report state **neither**:
- **duration:** how long `login-lock:{account_id}` lasts;
- **recovery:** how a locked customer gets back in (wait for it to unlock, reset the password, or both).

**Before Wednesday:** agree one answer as a team, e.g. "locked for 15 minutes, then it unlocks by itself; a successful password reset also unlocks it and clears the counter".

**Later (M2), once agreed, update:**
- the data dictionary, "Not in tables" note in §4 (the `login-lock` TTL);
- the internal contract and endpoints file, the `423` line (add the duration, and `Retry-After` if we send it);
- the BE container and BE walkthrough, the lockout lines;
- question 11 in this file (replace the "example" 900 s lock).

---

## 15. How is money stored? (and how do dollars and cents work)

**Say this:** "Every amount is a whole number in the currency's smallest unit, plus a currency code, so there are no rounding errors and it matches Stripe. One dollar is 100 cents, so A$189.50 is stored as 18950: multiply by 100 to store, divide by 100 to show. The `currency` table gives each code its decimal places, AUD 2, VND 0, USD 2, and every money column is a foreign key to it. The database checks total = subtotal − discount, the payment amount is copied from the order on the server, never from the browser, and any rounding is done once by PP in the quote. Rooms are charged in the property's currency, Premium in USD, and no exchange rates are stored."

**Dollars and cents.** 1 dollar = 100 cents (like 1 metre = 100 cm). AUD and USD always have **2 digits after the dot**, counting cents 00–99. (The đồng once had 1 đồng = 100 xu; xu are no longer used, so VND has no decimals.)

| Written | Means | Stored (cents) |
|---|---|---|
| A$1.00 | 1 dollar | 100 |
| A$0.50 | half a dollar | 50 |
| A$0.05 | 5 cents | 5 |
| A$189.50 | 189 dollars + 50 cents | 18950 |
| A$189.05 | 189 dollars + 5 cents | 18905 |
| US$100.00 | Premium | 10000 |
| 1,800,000 ₫ | VND, no smaller unit | 1800000 |

- **Store:** × 100 (move the dot 2 places right). **Show:** ÷ 100; the last 2 digits are the cents (18905 → A$189.05; 7 → A$0.07).
- **Watch out:** "189.5" means 189.**50**, not 189.05.
- **Why not decimals:** `0.10 + 0.20 = 0.30000000000000004` with a float; `10 + 20 = 30` in cents is always exact. Stripe also uses whole minor units (`amount_total`), and JSON has no exact decimal type.

**The `currency` table:**

| `code` | `minor_unit_exponent` | |
|---|---|---|
| AUD | 2 | move the dot 2 places |
| VND | 0 | no dot |
| USD | 2 | move the dot 2 places |

- Shown amount = stored ÷ 10^exponent.
- Every money column is a foreign key to it (`premium_subscription`, `notification_suggestion`, `booking_order`, `payment_attempt`, `return_payout`), so a typo like `'AUS'` is refused. These lines aren't drawn on the ERD, to keep it readable.

**Money through one booking:**

| Step | Columns | Rule |
|---|---|---|
| PP quotes | PP's quote | PP rounds: AUD to the cent, VND to the nearest 1,000 ₫; Premium discount applied |
| Order | `booking_order`: `subtotal_minor`, `discount_minor`, `total_minor`, `currency` | `total = subtotal − discount`, `total > 0` |
| Payment | `payment_attempt.amount_minor`, `currency` | equals the order's total and currency, copied by the server, never from the browser |
| Webhook | Stripe's `amount_total` vs the stored amount | different → `AMOUNT_MISMATCH`, booking rejected, money returned |
| Money back | `return_payout.amount_minor` | `> 0`; one active payout per payment |
| Premium | `premium_subscription.amount_minor` | exactly `10000` `USD` |
| Event suggestions | `notification_suggestion.nightly_amount_minor` | the hotel's price in the reminder |

**Rounding example (15% discount):**
- 18950 × 0.15 = 2842.5 cents, which isn't a real amount, so PP rounds it to 2843 in the quote.
- CP then stores whole numbers only: `subtotal 18950 − discount 2843 = total 16107` (A$161.07), and the database checks it.

**In code (M2):** `BigDecimal.valueOf(18950, 2)` → 189.50; `new BigDecimal("189.50").movePointRight(2).longValueExact()` → 18950. The `2` comes from the currency table (0 for VND). Never use `double` for money.

**Weak points:**
- no conversion, so we can't show "about US$120" next to a VND price;
- totals across currencies would need exchange rates we don't keep.

---

## 16. What do the line symbols on the ERD mean?

**Say this:** "We use crow's foot notation. The mark nearest a table is the maximum, a bar for one and a crow's foot for many; the outer mark is the minimum, a circle for zero and a bar for one. You read the symbol at the far end. For example, each customer places zero or many booking orders, and each order belongs to exactly one customer. Solid lines are real foreign keys in the same database; dashed lines are logical references to a shard or to the Provider Portal, kept consistent by our services."

**The line's style:**

| Line | Meaning | Example |
|---|---|---|
| **Solid** ──── | a real **foreign key**; same database, so PostgreSQL refuses a bad link | `customer` ──── `booking_order` |
| **Dashed** - - - | a **logical reference**; only the ID is stored, because the other table is on a review shard or in the Provider Portal; our code keeps it correct | `customer` - - - `review` |

**The symbols at the ends.** Each end has two marks: the one **nearer the table** is the **maximum** (bar = one, crow's foot = many); the one **further away** is the **minimum** (circle = zero, bar = one).

| Symbol | Looks like | Means |
|---|---|---|
| Exactly one | two bars ‖ | min 1, max 1 |
| Zero or one | circle + bar  o\| | optional, at most one |
| One or many | bar + crow's foot  \|< | at least one |
| Zero or many | circle + crow's foot  o< | any number, including none |

The most common line on our Shared ERD is **‖ ──── o<**: one parent, any number of children.

**Reading a line: look at the symbol at the far end.**

```
customer  ‖────────────o<  booking_order
```

- "Each customer places **zero or many** booking orders" (the o< at the order end).
- "Each booking order belongs to **exactly one** customer" (the ‖ at the customer end).
- The name on the line reads from the "one" end to the "many" end: *customer **places** booking_order*.

**Examples from our ERD:**

| Line | Read as | Why |
|---|---|---|
| `customer` ‖ ── o< `booking_order` | one customer, 0 or many orders | the usual parent → children |
| `booking_order` ‖ ── o\| `booking_mirror` | one order, 0 or 1 mirror | the mirror exists only after PP accepts |
| `account` ‖ ── o\| `customer` | one account, 0 or 1 customer | admins have no customer row |
| `review` ‖ ── \|< `review_score` | one review, at least one score | really exactly 3; a database check enforces it |
| `regional_event` o\| ── o< `notification` | a notification has 0 or 1 event | `event_id` can be empty: a notice is about an event **or** a booking **or** a subscription |
| `customer` ‖ - - o< `review` (dashed) | one customer, 0 or many reviews | the review is on a shard, so not a real FK |

**Rule of thumb:**
- a **circle** on the parent's end usually means the FK column can be empty (nullable);
- **‖** there means it's required (NOT NULL);
- a **bar** (not a crow's foot) on the child's end usually means a unique key, e.g. one mirror per order.

---

## 17. Do we have a hotel and room list before the quote? And a city list?

**Say this:** "The customer browses first. She picks a city from our stored copy of PP's city list, and search returns PP's hotels with room summaries for her criteria. Opening a hotel shows all its rooms from PP and its ratings from our own review shards. We don't store hotels or rooms, because PP owns the catalogue and it changes constantly. Only when she picks a room and clicks Book does CP ask PP for a quote for that exact room, dates and guests. PP rechecks availability, applies the Premium discount and holds the price for 15 minutes. That's when our first row, the DRAFT `booking_order`, is written."

**What we hold beforehand:**

| Data | Held before the search? | Where |
|---|---|---|
| **Cities** | **yes**, a stored copy | our `city` table |
| **Hotels and rooms** | **no**, fetched from PP on each search | PP's database only; CP shows them, doesn't save them |

**The city list:**
- PP owns it, because providers add branches in new cities. CP fetches it (`GET /cities` → PP at Medium; `catalogue.cities.list` at Ultimo) and keeps a copy in `city`: ID, name, country, time zone (decision B1).
- The frontend's city dropdown reads that copy through our own `GET /cities`, without waiting for PP.
- **Why copy cities but not hotels:**
  - events and search need the same city IDs (`VN-HCM`, `AU-SYD`…);
  - the 2-month reminder needs the city's time zone;
  - the admin picks a city when creating an event;
  - cities rarely change, but prices and availability change all the time.

**From search to quote:**

| # | Liv does | Request | Answered by | CP saves |
|---|---|---|---|---|
| 1 | picks a city (from our list), dates, guests, filters → search | `GET /search` (cityId, term, room type, provider type, services, dates, guests, cursor) | **PP** | nothing (Ultimo: a `kafka_request` row, `catalogue.search`) |
| 2 | sees the list of hotels with a few rooms each (type, rooms left, price per night); scrolls for more | same call with `cursor` | PP | nothing |
| 3 | opens a hotel → all its rooms (name, photos, amenities, rooms free for her dates, price, Premium discount) | `GET /providers/{providerId}/rooms` (+ dates, guests) | PP (Ultimo: `catalogue.provider.get`) | nothing |
| 3b | sees the hotel's ratings and comments | `GET /providers/{providerId}/rating-stats` | **CP**: review shard + Cache Redis | nothing (read only) |
| 4 | picks a room, quantity, adults/children → Book | `POST /orders` | CP → PP `booking.quote.create` | **first write:** `booking_order` DRAFT |
| 5 | sees the final price, pays within 15 minutes | → payment | | `payment_attempt` … |

**The quote (step 4):**
1. CP sends exactly what Liv picked: `providerId` (PP needs it to find its booking shard), room, dates, quantity, guests.
2. PP **rechecks availability** for every night, because the search result may be minutes old.
3. PP **works out the price**: nights × price × rooms, minus the Premium discount if she's Premium, then rounded.
4. PP saves `pp_quote` with a `quote_id`, valid 15 minutes.
5. CP saves `booking_order` DRAFT: the `quote_id`, subtotal, discount, total and a `room_snapshot` (hotel and room name and photos at order time, so "My bookings" stays correct if PP changes the listing).

**Why the quote is separate from the search price:**
- the search price is for display and can be out of date; the quote is PP's promise for that room, those dates and this membership;
- the customer pays the quote, never a price from the browser;
- an expired quote means a new one (`QUOTE_EXPIRED`).

### ⚠ Gap to fix in the docs later

**When is the city copy refreshed?** Our docs say CP fetches PP's city list and keeps a copy, but not **when** it is refreshed: only at start-up, on a timer, or when PP adds a city. A new city on PP wouldn't appear in our dropdown until the next refresh.

- **Before Wednesday, agree one answer,** e.g. "We load PP's city list at start-up and refresh it on a schedule, for example daily. Cities change rarely, so a short delay is fine."
- **Later (M2), update:** the BE walkthrough (reference data, cities), the data dictionary (`city`), and the external contract (`GET /cities` → PP).

---

## 18. What is Kafka, and what does the Partner client do?

**Say this:** "Kafka is a message broker. Portals put messages into named topics and read them from others, so neither has to be up at the same moment. Our Ultimo level requires all CP↔PP traffic over Kafka. Each portal has a request topic and a reply topic, plus channels for booking outcomes, payouts and events. Replies are matched by `correlationId`, and unanswered requests are resent at 1, 3 and 9 seconds. The Partner client is the only part of our backend that touches Kafka. It wraps messages, tracks them in `kafka_request`, resends them, drops repeats using the inbox, and hands clean DTOs to the module handlers, so the modules contain no Kafka code."

**Kafka in brief:**
- **Topic:** a named mailbox (e.g. `pp.requests`); messages are added in order.
- **Producer** puts messages in; **consumer** reads them.
- Kafka **keeps messages for a while** after they're read, so a consumer that was down can catch up.

| | REST | Kafka |
|---|---|---|
| How | CP calls PP's URL and waits | CP drops a message in a topic; PP picks it up |
| PP down | the call fails at once | the message waits in the topic |
| Reply | same connection | a separate message on a reply topic, matched by `correlationId` |
| Coupling | must know PP's address; PP must be up | only the broker and topic names |

- **Why Kafka:** our integration level is Ultimo (INT-U01). At Ultimo the CP↔PP exchanges go over Kafka instead of REST (report §6.1, "Kafka only").
- **Kafka's two quirks drive the design:** a message can arrive **twice**, and messages can arrive **late or out of order**.

**Our topics (agreed with Team 11, 3 Dec):**

| Topic | Direction | Carries |
|---|---|---|
| `pp.requests` | CP → PP | `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `pp.responses` | PP → CP | PP's replies |
| `booking.outcome` | PP → CP | booking status changes |
| `payout.status` | PP → CP | return-payout updates |
| `cp.requests` | PP → CP | `rating.stats.get` |
| `cp.responses` | CP → PP | our replies + acknowledgements of outcome and payout messages |
| `cp.events` | PP → CP | `event.notification` (the 2 hotel suggestions; **we create this topic**) |

One request topic and one reply topic per portal; the `operation` field says what is asked.

**The envelope (every message):**
```jsonc
{
  "schemaVersion": "1.0",
  "messageId": "m-777",          // unique → used to spot repeats
  "correlationId": "c-123",      // the reply carries the same value
  "operation": "booking.quote.create",
  "source": "sea:cp", "target": "sea:pp",
  "sentAt": "2026-12-09T03:00:00Z",
  "data": { ... }
}
// a reply adds "ok": true/false and "error": {...}
```
- **Matching (INT-U02):** we keep `c-123` in `kafka_request`; the reply with `c-123` answers it.
- **Resending (INT-U03):** no reply after 1 s, 3 s and 9 s → resend with the same `messageId` and `correlationId`; then alert, keep it and retry later. The receiver sends the same reply again for a repeat.

**The Partner client** (purple shared support on Figure 6; the only Kafka component, BE §2.3):
- **Sending:** a module asks ("Queue booking requests") → wrap in the envelope → record in `kafka_request` → send to `pp.requests` → resend at 1/3/9 s.
- **Receiving:**
  1. read `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events`;
  2. a reply → match `correlationId` → `kafka_request` REPLIED → hand the answer to whoever is waiting;
  3. a new PP message → check `inbox_message`; a repeat is acknowledged as "duplicate" and dropped;
  4. check it and turn it into a DTO;
  5. hand it to the module's handler (*Booking outcome handler*, *Event suggestion handler*).
- It also adds and checks the `X-Service-Auth` header (question 20).

**Two ways of sending (BE decision B7):**

| Kind | Operations | How |
|---|---|---|
| Wait for the reply (the customer is waiting) | search, provider rooms, quote, eligibility | send now, wait for the matched reply |
| Must never be lost (money involved) | `booking.create`, `booking.cancel` | `core_outbox` in the same transaction; a worker sends and resends; a timeout makes it `UNKNOWN`, retried with the same `cp_order_id` |

- **Why one Partner client:** correlation, resends and duplicate checks are written once; modules are easy to test with a DTO and no Kafka (M2: a fake-PP responder); it matches the container diagram.
- **Trade-off:** a bug there affects every PP exchange, and it's one more hop.

**One quote, end to end:**
```
Book → Booking service → Partner client: kafka_request (c-123) → pp.requests → PP makes the quote
     ← pp.responses { correlationId: c-123, ok: true, data: quote }
     → match c-123 → REPLIED → Booking service → booking_order DRAFT → Liv sees the price
```
**The other direction:**
```
PP → booking.outcome { outcomeId o-42, BK-1 CONFIRMED, version 2 }
   → Partner client: inbox (o-42 new?) → DTO → Booking outcome handler
   → version 2 > 1 → booking_mirror CONFIRMED → notification → ack on cp.responses
```

---

## 19. Why resend, if Kafka keeps our request and PP can read it any time?

**Say this:** "Kafka keeps a message only once it has arrived, and only until the receiver has read it. A request can still be lost before it reaches Kafka, or after PP reads it but before it finishes or replies. From our side all of those look like 'no reply', so we resend at 1, 3 and 9 seconds with the same `messageId` and `correlationId`. PP recognises a repeat and just sends the same reply again, so resending is always safe. It's also required by INT-U03."

```
CP ──(1)──► Kafka ──(2)──► PP does the work ──(3)──► reply to Kafka ──(4)──► CP
```

| Step | What goes wrong | Kafka's copy helps? |
|---|---|---|
| (1) CP → Kafka | network drop, broker briefly down, CP crashes mid-send: it never reached Kafka | No, nothing is stored |
| (2) PP reads it | PP marks it read ("commits the offset"), then crashes or fails before finishing | No, Kafka thinks PP is done |
| (3) PP's reply | the reply fails to send | No, it never got in |
| (4) Reply → CP | CP restarted while waiting, or the reply came after we stopped waiting | stored, but nobody is listening |

- **Silence doesn't say which step failed,** so the one safe fix for all of them is to resend the same request.
- **No double work:** same `messageId` → if PP never got it, it does the work now; if it already did, it sends the same reply again.
- **Also:**
  - INT-U03 requires it;
  - Kafka deletes old messages after a set time;
  - the customer is waiting, so we can't wait an unknown time;
  - an `ok: false` reply with a temporary error can also be resent.
- **A comparison:** a letter in the post box is stored, but you might drop it on the way, the clerk might lose it after opening it, or the reply might get lost. With no answer, you send a copy marked "same letter, ref 777", and they just repeat their answer.

---

## 20. How do CP and PP verify each other on Kafka?

**Say this:** "Every partner message carries a shared squad secret in an `X-Service-Auth` Kafka header, as agreed with Team 11 for INT-M03. The Partner client checks it on every message before anything else, and rejects a missing or wrong one as UNAUTHORIZED. It's separate from the customer's JWE: PP's messages carry no user token, only IDs, which we trust because the service check passed. A shared secret can't tell CP and PP apart or stop tampering, so the next step would be per-message HMAC signatures, or Kafka ACLs over TLS."

- **INT-M03** (Common Requirements §7.2): authenticate partner-integration APIs; allow only the trusted partner and reject untrusted systems.
- **Agreed with Team 11** ("Trust between systems"): every partner call carries the shared squad secret in `X-Service-Auth`; both sides reject calls without it. On Kafka it's a **message header** (agreed 3 Dec); on the REST fallback an HTTP header. Wrong or missing → `UNAUTHORIZED` (401 on REST).
- **Sending:** the Partner client adds the header to every message.
- **Receiving:** header check first → reject, log and alert if bad (for a request, reply `ok: false`, UNAUTHORIZED) → then the inbox → DTO → handler. It's in one place, so no module can forget it.
- **The secret** is kept in config or an env var, never in Git, and shared with Team 11 privately.

| Who is checked | How |
|---|---|
| The customer | JWE in `Authorization: Bearer …` |
| The other portal | shared secret in `X-Service-Auth` |
| Stripe | `Stripe-Signature`, checked with our webhook signing secret |

- PP's messages name the customer only as `customerId` in `data`, trusted because the service check passed.

**Weak points:**
- one secret for both directions, so it can't prove **which** portal sent a message (`source` is only claimed);
- it doesn't protect the content (no signature over the body, unlike Stripe's HMAC);
- a leak lets anyone pretend to be either portal until both teams change it;
- it's readable on the network without TLS.

**Better later:** a separate secret per direction; an HMAC signature of each message with a timestamp; Kafka SASL + ACLs (only PP can write `booking.outcome`, only CP can write `pp.requests`) over TLS.

### ⚠ Gap to fix in the docs later

Our docs say every partner **call** / **request** carries the header. They don't say explicitly that **replies and PP's outcome, payout and event messages** must carry it and be checked. Otherwise anyone able to write to `booking.outcome` could fake a "CONFIRMED".
- **Our answer:** the Partner client checks it on **every** message it reads.
- **Later (M2):** confirm with Team 11 and write it into the external contract and the agreement.

---

## 21. Where is `review_locator`?

**Say this:** "`review_locator` is in the core database. It's the one review table outside the shards: a small index of which shard holds each review, with real foreign keys to the customer and the booking in core and dashed references to the review on its shard. 'My reviews' reads it first, so it asks only the shards that hold that customer's reviews."

- It's in the **core PostgreSQL database**, one of the 22 core tables. It's teal on the ERD like the other review tables, but it isn't on a shard.

| Line | To | Style | Why |
|---|---|---|---|
| R27 | `customer` | solid | same database (core) |
| R28 | `booking_mirror` | solid | same database (core) |
| R36 | `review` | dashed | on a shard |
| R37 | `review_archive` | dashed | on a shard |

- **Why core:**
  - "my reviews" starts from the customer, who is in core;
  - reviews are sharded by hotel, so one customer's reviews can be on both shards;
  - "My bookings" checks it for "reviewed yet?", and `booking_mirror` is in core.
- **Columns:** `review_id`, `provider_id`, `shard_no`, `customer_id`, `booking_ref`, `record_state` (ACTIVE / ARCHIVED), `record_version`, `updated_at`.
- **Filled** from the shard's `review_outbox` by a worker; it can lag a moment, can be rebuilt, and the shard is right if they disagree.

---

## 22. Does Stripe use a webhook or a return to the backend?

**Say this:** "Both happen. Stripe redirects the customer's browser back to our frontend result page, but that's only navigation: anyone could open that URL, so it proves nothing. The proof is Stripe's signed webhook, sent server to server to our backend. We verify the signature and apply each event once, and only then is the payment SUCCEEDED and the order PAID. The result page polls our backend until it sees that status."

```
                    ┌── (A) browser return ──► our FRONTEND result page   (no proof)
Liv pays on Stripe ─┤
                    └── (B) webhook ─────────► our BACKEND POST /webhooks/stripe   (signed proof)
```

- **(A) Browser return → frontend:** success → the result page with the `orderId`; Back → the same page with `cancelled=true` ("Back to payment" / "Cancel booking"). It never marks anything paid (BE decision B4).
- **(B) Webhook → backend:**
  - Stripe's server calls `POST /webhooks/stripe` with `Stripe-Signature`; a bad signature → `400`, nothing changes;
  - each Stripe event ID is applied once;
  - success → `payment_attempt` SUCCEEDED (`gateway_payment_ref`) → order PAID → `booking.create` via the outbox (Premium: subscription PAID);
  - failure or expiry → FAILED with the reason;
  - it arrives even if Liv closes the tab, and Stripe retries it until we answer.
- **Polling:** the result page calls `GET /orders/{orderId}` (Premium: `GET /subscriptions/me`) every 2 s for 30 s, then every 5 s, up to 2 minutes; then "Still processing" with "Check again".

---

## 23. Do we have a Stripe card on the board?

**No card just for Stripe.** It only comes up indirectly:
- #33 [Design] Interface + DTOs: payment port used by Premium (Tài);
- #43 [Design] Components + API calls: payment and Premium pages (Edward).

**Not covered by any card (needed before anyone can test a payment in M2):**
- a Stripe test (sandbox) account, with test keys shared privately; the Team 11 agreement says one shared test account for the provider side too;
- the webhook signing secret, for checking `Stripe-Signature`;
- receiving webhooks on a laptop: Stripe can't call `localhost`, so use the Stripe CLI (`stripe listen --forward-to localhost:8080/webhooks/stripe`) or a tunnel;
- keys in config or env vars, never in Git, plus a `.env.example` with their names;
- Stripe's test cards for success, decline and so on.

**Possible card (not created):** "[Integration] Stripe sandbox setup: test account, keys, webhook secret, local webhook forwarding", for Tài, in Sprint 2 or early Sprint 3.

**Related:** #40 "Security plan: JWE tokens and login lockout" (Minh) is the natural place to settle the lockout duration and recovery gap from question 14.

---

## 24. The backend quality attributes: the justification for each (report §6.4 Backend)

**Say this:** "Each advantage comes from a design choice, and each limitation is the cost of a choice we made on purpose. The monolith is simple but scales and fails as one unit. Shards spread the load but double the migrations. Kafka is reliable but adds waiting time."

**Why these points?** Minh wrote 2 advantages and 2 limitations per attribute; I chose one of each. **My rule:** keep the point with the most concrete example tied to a diagram or decision.

| Attribute | Advantage (why it holds) | Limitation (why it costs us) | Fix / reduce it |
|---|---|---|---|
| **Maintainability** | **Module ownership:** a module's rules and data access stay inside; others call only its service interface. Change Review's percentage logic → Booking and the Partner client don't change. | **Shared contracts / one schema, one release:** Events reads the city time zone from Search. Change it from `Asia/Ho_Chi_Minh` to "+07:00" and Events must change too, or reminders go out at the wrong time. | Contract tests between modules; never change an interface's meaning without a new version. |
| **Extensibility** | **One Notification API:** inbox + push + email already handled. A "payout failed" notice = a new message type; email needs only one new template. | **Every schema change must reach both review shards.** A new feedback option that migrates on shard 0 but fails on shard 1 → shard 1 can't use it. Each new shard adds more work. | One migration tool (Flyway/Liquibase) run on every shard; a startup check that all shard schema versions match. |
| **Resilience** | **Outbox:** the order change and the message are saved in **one transaction**. Crash after PAID but before Kafka → Background jobs send the outbox row after restart; the booking is still created. | **One process:** a memory leak in Notification crashes Search, Booking and Review too. Core DB and Auth Redis have no automatic failover. | 2+ copies behind a load balancer with health checks and auto-restart; DB replicas. Microservices would fix it fully but are outside Medium scope. |
| **Scalability** | **Sharding** by `provider_id` (BE-M07; `SHA256 mod 128` → bucket map → shard). A rating request reads one shard only; the other keeps serving. 128 buckets let us move load to a new shard later. | **Scales as one unit:** a festival search spike means copying the whole backend, including Review, Events and Premium, which don't need it. | Accepted: the price of a simple modular monolith. |
| **Security** | **DTOs** choose exactly which fields leave (no customer emails/ids on the provider page). **Hashed** activation and refresh tokens: a copied `refresh_token` table is useless. | **Revocation depends on Auth Redis** (`revoked:{jti}`). If it's down: (1) accept tokens unchecked → a signed-out token works until it expires, **at most 900 s**; or (2) reject → everyone is locked out. | Redis replication (Sentinel); decide in advance which option we take. The short 900 s token limits option 1's damage. |
| **Performance** | **Versioned cache:** `rating:{provider_id}:{statistics_version}`, 60 s. A popular hotel is calculated once a minute. A new review raises the version → a new key, so nothing needs deleting. | **Kafka round trips:** search and quotes wait on `pp.requests` → `pp.responses`. A slow PP means a slow customer, even when CP is idle. | Resends at 1 s / 3 s / 9 s, then a timeout error; search results in parts (cursor) keep replies small. |

**Likely follow-ups:**
- *"The maintainability heading says database dependencies, but the example is an interface."* → Both are shared. One schema and one release mean a change must be checked in every module that uses it; the city interface is the concrete case.
- *"Can the outbox send twice?"* → Yes, **at least once**. PP de-duplicates by `cpOrderId` / `messageId`, so the effect happens once ("effectively once").
- *"How do you know `statistics_version` before reading Redis?"* → One small read of the version from the shard, then the Redis lookup (cache-aside).

---

## 25. Why does `kafka_request` have both `operation` and `topic`?

**Say this:** "Topic is the address, operation is the content. We use one topic pair per portal, so many operations share `pp.requests`. `operation` tells PP which handler to run and tells us where the reply belongs. Storing the topics lets the retry worker resend each row to the right place."

- **`topic`** = which Kafka channel it went on (`pp.requests`); **`reply_topic`** = where we expect the answer (`pp.responses`).
- **`operation`** = what we asked: `catalogue.search`, `booking.quote.create`, `booking.create`, `event.favorited` …
- **Why both:** we agreed with Team 11 on **one topic pair per portal** (data dictionary D13). Every request shares `pp.requests`, so the topic alone can't say what a row is. The dictionary notes `operation` was **added because of** this choice; with one topic per operation, the topic name alone would have been enough.

| request_id | topic | reply_topic | operation |
|---|---|---|---|
| a1… | pp.requests | pp.responses | catalogue.search |
| b2… | pp.requests | pp.responses | booking.quote.create |
| c3… | pp.requests | pp.responses | booking.create |

- **`operation` is used for:** PP picks the right handler from the envelope; CP gives the reply to the right module (results to Search, a quote to Booking); debugging ("all failed `booking.create`").
- **`topic` / `reply_topic` are used for:** the **retry worker** resends PENDING rows to the channel stored on the row, nothing hard-coded; a new or renamed channel needs no table change.
- **If asked "isn't `topic` always the same?"** → Today, yes. We still store it so the retry worker has no hard-coded channel and the table survives a channel change.

---

## 26. The workflows of the 2 backend component diagrams, box to box

**How to read either diagram:** every flow goes **down** the same path:
```
controller (Presentation) → internal API → service (Business) → repository (Data access) → Core database
```
Anything from **outside** the module (another module, Background jobs) enters through the **external API**: *Booking & payment API* or *Notification API*. Kafka always goes through the **Partner client**; the live push always goes through **Request handling**.

### Diagram 1: Booking & payment (Figure 12, mine)

**Purpose:** turn PP's quote into a paid order and then a booking, effectively once: no double charge, no lost booking, no outcome applied twice.

**Step 1: Get a quote** (`POST /orders`)
```
Frontend → Request handling → Booking controller → Booking internal API → Booking service
Booking service → Premium module          ("what tier is this customer?")
Booking service → Partner client → Message broker → Provider Portal   (booking.quote.create, CP waits)
Provider Portal → Message broker → Partner client → Booking service   (the quote comes back)
Booking service → Order repository → Core database                     (order saved as DRAFT, 15 min)
```
The customer comes from the token, never from the request.

**Step 2: Start the payment** (`POST /payments` + Idempotency-Key)
```
Frontend → Request handling → Payment controller → Payment internal API → Payment service
Payment service → Stripe adapter → Stripe               (create checkout session)
Payment service → Payment repository → Core database    (payment_attempt = PENDING)
```
The browser goes to Stripe's page, and the customer pays there. Card details never reach us.

**Step 3: Stripe confirms**
```
Stripe → Request handling → Stripe webhook controller → Payment internal API → Payment service
Payment service → Payment repository → Core database    (attempt = SUCCEEDED)
```
The signature is checked first (bad → 400). Only the webhook counts as proof, never the browser coming back.

**Step 4: Send the booking to PP**
```
Payment service → Booking internal API → Booking service
Booking service → Order repository → Core database      (order PAID + booking.create in the outbox, one transaction)
Booking service → Partner client → Message broker → Provider Portal   (booking.create, resent with the same IDs)
```
The customer sees PENDING_APPROVAL; the receptionist decides later.

**Step 5: PP's answer comes back**
```
Provider Portal → Message broker → Partner client → Booking outcome handler
Booking outcome handler → Booking internal API → Outcome service
Outcome service → Order repository → Core database      (CONFIRMED, booking_mirror updated)
Outcome service → Events & notifications module         ("tell the customer" → Diagram 2)
```
The Partner client drops a repeated `outcomeId`; the Outcome service applies it only if its version is newer than `partner_version`.

**Result page** (`GET /orders/{orderId}`, polled)
```
Frontend → Request handling → Booking controller → Booking internal API   (the order)
                                     Booking controller → Payment internal API   (the payment status)
```

**Other flows**
- **Card declined:** `Stripe → Request handling → Stripe webhook controller → Payment internal API → Payment service`. The attempt becomes FAILED with the reason; nothing is sent to PP. "Try again" uses a new key.
- **Room gone after payment:** `Provider Portal → Message broker → Partner client → Booking outcome handler → Outcome service`. `INSUFFICIENT_AVAILABILITY` (or `AMOUNT_MISMATCH` / `QUOTE_EXPIRED`) → order REJECTED, PP sends a return payout, the customer is notified.
- **Customer cancels:** `Frontend → Request handling → Booking controller → Booking internal API → Booking service → Partner client → Message broker → Provider Portal` (`booking.cancel` through the outbox). First checks it's before the first stay day in the **property's** time zone. `CANCELLATION_CLOSED` → the cancel is REJECTED and the booking is unchanged.
- **Quote expires:** the Stripe adapter closes the checkout session at `expiresAt` (Stripe's shortest session is 30 min, the quote only 15).
- **Review asks "can this booking be reviewed?":** `Review module → Booking & payment API → Booking service → Partner client → Provider Portal` (`booking.eligibility.get`).
- **Premium payment:** see question 27.

**Say this in one breath:** "Quote over Kafka, pay on Stripe's page, only the signed webhook counts, then paid plus `booking.create` in one transaction through the outbox, and PP's outcome applied once and only if newer, then notify."

### Diagram 2: Events & notifications (Figure 13, Minh's)

**Purpose:** Premium customers favourite regional events; **two months before**, CP asks PP for the top 2 providers in that city and pushes them live. It also owns **every other customer notice** (inbox, live push, email).

**Step 1: The customer favourites an event** (`POST /events/{eventId}/favorite`)
```
Frontend → Request handling → Event controller → Event internal API → Event service
Event service → Premium module         ("is this customer active Premium?")
Event service → Search module          ("what's this city's time zone?")
Event service → Reminder scheduler     (work out notify_at)
Event service → Event repository → Core database   (event_favorite saved with notify_at + scheduled_event_version)
```
`notify_at` = **00:00 city time on (start − 2 months − 1 day)**, or "now" if already past. 12 April → **11 Feb**; 30 April → 28 Feb → **27 Feb** (Java clamps month ends).

**Step 2: The reminder falls due**
```
Background jobs → Notification API → Reminder scheduler        ("dispatch due reminders")
Reminder scheduler → Event internal API                        (re-check: Premium? still a favourite? published, not ended? same version?)
Reminder scheduler → Partner client → Message broker → Provider Portal   (event.favorited)
```

**Step 3: PP sends the top 2 hotels**
```
Provider Portal → Message broker → Partner client → Event suggestion handler     (event.notification on cp.events, its own consumer)
Event suggestion handler → Notification internal API → Notification service
Notification service → Event internal API                      (validate + record delivery)
```

**Step 4: Save first, then push**
```
Notification service → Notification repository → Core database   (notice + up to 2 suggestion snapshots + delivery work, one transaction)
Notification service → Push sender → Request handling → Frontend  (live push over WebSocket, after the commit)
```
Event reminders are **in-app only**, no email.

**Other flows**
- **Admin moves the date:** `Frontend → Request handling → Admin event controller → Event internal API → Event service → Reminder scheduler`. Unsent favourites get a new `notify_at`; a cancelled event stops its reminders; a stale version → 409.
- **Booking confirmed (from Diagram 1):**
  ```
  Booking & payment module → Notification API → Notification service
  Notification service → Notification repository → Core database                       (save)
  Notification service → Push sender → Request handling → Frontend                      (live push)
  Notification service → Email composer → Email & file clients → Mailtrap               (email)
  ```
- **Premium expiring:** `Premium module → Notification API → Notification service` → inbox, push and email. Booking-confirmed and Premium-expiry are the **only two** emails.
- **Customer was offline:** `Frontend → Request handling → Notification controller → Notification internal API → Notification service`. The push was lost but the notice was saved; on reconnect the frontend reloads `GET /notifications`.

**Say this in one breath:** "On favourite, store `notify_at` at midnight city time, 2 months minus 1 day before. When due, Background jobs come in through the Notification API, the scheduler re-checks everything and sends `event.favorited`, PP's top 2 come back on `cp.events`, and we save the notice first and push after the commit."

### Where the two diagrams meet
**Outcome service → Events & notifications module** on Diagram 1 is the same call as **Booking & payment module → Notification API** on Diagram 2. To follow a booking all the way to the customer's screen, cross sheets there.

---

## 27. Does the Premium payment save to the repository? (as payment attempts)

**Say this:** "Yes, in two places. The Payment repository saves the charge in `payment_attempt` with `subscription_id` instead of `order_id`: same table and rules as a booking payment. Premium saves the membership period in `premium_subscription` through its own repository, which isn't drawn because Premium is an outside box on this sheet. The webhook makes the attempt SUCCEEDED, then the Payment service tells Premium to mark it PAID."

**The full flow, box to box:**
```
Frontend → Request handling → Premium module                          (POST /subscriptions + Idempotency-Key)
Premium module → its own repository → Core database                   (premium_subscription = PENDING_PAYMENT)
Premium module → Booking & payment API → Payment service
Payment service → Payment repository → Core database                  (payment_attempt = PENDING, subscription_id set)
Payment service → Stripe adapter → Stripe                             (checkout session, metadata purpose = PREMIUM)

Stripe → Request handling → Stripe webhook controller → Payment internal API → Payment service
Payment service → Payment repository → Core database                  (payment_attempt = SUCCEEDED)
Payment service → Premium module                                      ("Activate Premium")
Premium module → its own repository → Core database                   (premium_subscription = PAID, starts_at / ends_at = +1 year)
```

**Two tables:**

| Table | Who writes it | What it holds |
|---|---|---|
| `payment_attempt` | **Payment repository** (on Diagram 1) | the charge: USD 100 (`amount_minor = 10000`), Stripe session id, `idempotency_key`, status, failure reason |
| `premium_subscription` | **Premium's own repository** (not drawn, ARCH-D04) | the membership period: `purchase_key`, PENDING_PAYMENT → PAID, `starts_at`, `ends_at` |

**Booking vs Premium rows in `payment_attempt`:**

| payment_id | order_id | subscription_id | amount_minor | currency | status | checkout_expires_at |
|---|---|---|---|---|---|---|
| p1… | **o7…** | — | 3 450 000 | VND | SUCCEEDED | the order's `expiresAt` (15 min) |
| p2… | — | **s3…** | 10000 | USD | SUCCEEDED | created + 30 min |

- Exactly one of `order_id` / `subscription_id` is filled: rule `num_nonnulls(order_id, subscription_id) = 1` (R20 for orders, R21 for subscriptions).
- **Why "attempt":** one purchase can have several tries. A declined try stays FAILED with its reason; "Try again" makes a new row with a new key; only one attempt can be open or SUCCEEDED at a time. So one `premium_subscription` → many `payment_attempt` (R21).
- **Why one table:** one Stripe adapter, one webhook, one set of rules. The webhook finds the attempt by `checkout_session_id`, marks it SUCCEEDED, then the filled column decides: `order_id` → Booking ("paid → book"); `subscription_id` → Premium ("Activate Premium").

**How Premium differs from a booking payment:**
- **No Kafka, no outbox:** nothing goes to PP.
- **The Stripe page stays open 30 min** (a booking's closes early at the quote's `expiresAt`).
- **Two keys:** `purchase_key` comes from the frontend's Idempotency-Key; the payment's `idempotency_key` is derived from it, so a retry returns the same purchase and the same Stripe page.
- **Membership isn't a stored flag:** Premium while a PAID row covers today (`starts_at ≤ now < ends_at`).

---

## 28. How does the refund money come back in the BE component diagram?

**Say this:** "We don't refund through Stripe. The provider pays the money back as a return payout, decided and sent by PP. CP only receives `payout.status.record` on the `payout.status` topic, through the Partner client and the Booking outcome handler. The Outcome service saves it in `return_payout`, applied once and only if newer, then notifies the customer. The customer sees PENDING until PP reports SUCCEEDED or FAILED."

**CP doesn't move the money; the provider does, through PP** (decision **B9**, "a return payout, not a refund"). On the diagram CP only receives **status updates** and records them. That's why there's no "refund" box: the money moves outside CP.

**When it happens:**
1. **The customer cancels** before the first stay day.
2. **PP rejects after payment:** `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH` or `QUOTE_EXPIRED`. No booking was created, so `booking_ref` is empty on the payout row.

**Case 1: the customer cancels (box to box)**
```
Frontend → Request handling → Booking controller → Booking internal API → Booking service
Booking service → Order repository → Core database            (cancel command + outbox, one transaction)
Booking service → Partner client → Message broker → Provider Portal   (booking.cancel)
Provider Portal → Message broker → Partner client → Booking service   (reply: CANCELLED + returnPayout = PENDING)
```
The Booking service first checks it's before the first stay day in the property's time zone.

**Then, outside CP:** the provider pays the customer back. CP takes no part in it.

**Status updates come back (both cases)**
```
Provider Portal → Message broker → Partner client → Booking outcome handler      (payout.status.record on payout.status)
Booking outcome handler → Booking internal API → Outcome service
Outcome service → Order repository → Core database                              (return_payout: PENDING → SUCCEEDED / FAILED)
Outcome service → Events & notifications module                                  ("tell the customer")
```
CP acknowledges each message on `cp.responses`.

**What CP saves: `return_payout`**

| Column | Meaning |
|---|---|
| `payment_id` | links to the **original charge** in `payment_attempt` |
| `booking_ref` | the cancelled booking; empty if PP rejected after payment |
| `payout_ref` | the provider's payout reference; empty until the money is sent |
| `amount_minor`, `currency` | how much comes back |
| `status` | PENDING → SUCCEEDED or FAILED |
| `failure_reason` | the reason, if FAILED |
| `partner_version` | the PP outcome version that set this status |

Rules: rows are written **only from PP's messages** (CP never starts a payout); SUCCEEDED needs a `payout_ref`; only one PENDING or SUCCEEDED payout per payment.

**The same safety rules as booking outcomes (B8):**
- **A repeat is dropped:** the Partner client checks each `outcomeId` against the inbox.
- **An old message is ignored:** applied only if `version` > `partner_version`, so a late "PENDING" can't overwrite "SUCCEEDED".
- **Two separate messages:** one change at PP can send both `booking.outcome.record` (booking CANCELLED) and `payout.status.record` (the money), each with its own `outcomeId`.

**Trade-off (B9):** CP **depends on PP** to report the payout; until it does, the customer sees **PENDING**. We accept it because it's the agreed model: the provider holds the money after the booking, so the provider pays it back.

---

## 29. What did we agree with the PP team? (the kinds of values, formats and rules)

**Say this:** "We agreed the shared value lists: provider types, room types, the 4 services, the city IDs, the currencies, the booking and payout statuses, the 18 feedback codes and the error codes. We also agreed the formats: camelCase, UPPER_SNAKE enums, money in minor units, UTC dates. And we agreed who owns what: PP owns prices, cities and booking IDs, and CP owns ratings and the event timing."

All in `docs/api-contract/PP-Agreement/CP-PP-Agreement.md`; the item number is in brackets.

**Values both sides must spell exactly the same:**

| Kind of thing | Values | Item |
|---|---|---|
| **Provider type** | `Resort`, `Hotel`, `Motel/Hostel`, `Homestay` | E1 |
| **Room type** | `BUNK`, `SINGLE_TWIN`, `DOUBLE` | E1 |
| **Services (amenities)** | `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` (PP's 4 codes) | R10 |
| **Countries** | `AU`, `VN` | E3 |
| **City IDs** | `{country}-{code}`: `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL` … PP owns the list | G9 |
| **Currencies** | `AUD`, `VND` for rooms; `USD` only for Premium | G4 |
| **Membership tier** | `STANDARD`, `PREMIUM` | E7 |
| **Booking status** | `PENDING_APPROVAL`, `CONFIRMED`, `CANCELLED`, `REJECTED` | G10 |
| **Return payout status** | `PENDING`, `SUCCEEDED`, `FAILED` | G10 |
| **Who cancelled** | `CUSTOMER`, `RECEPTIONIST` | E9 |
| **Discount type** | `PERCENT`, `FIXED` | E5 |
| **Review eligibility reason** | `STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED`, `NOT_OWNER`, or null | E6 |
| **Rating scope** | `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM` | E10 |
| **Feedback codes** | 18 codes, `SERVICE_LOW_1` … `ROOM_HIGH_2`: 3 categories × LOW/MID/HIGH × 2 | R12 |
| **Error codes** | `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH`, `QUOTE_EXPIRED`, `CANCELLATION_CLOSED` (409); `NOT_FOUND` (404); `INVALID_REQUEST` (400); `UNAUTHORIZED` (401) | G8 |
| **System names** | `sea:cp`, `sea:pp` (source / target in the Kafka envelope) | K2 |
| **Kafka topics** | `pp.requests`, `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.responses`, `cp.events` | K1 |

**Formats (how values are written):**
- **Field names:** `camelCase`. **Enum values and error codes:** `UPPER_SNAKE` (G2).
- **IDs:** plain strings, no prefix. Our IDs and PP's `providerId` are lower-case UUIDs; `quoteId` and `bookingRef` are PP's text (≤ 64 chars), sent back unchanged (G3).
- **Money:** `{ amount: whole minor units, currency }` (G4). PP rounds half-up: AUD/USD to the cent, VND to the nearest 1,000 ₫ (G5).
- **Dates:** ISO-8601 in UTC; stay dates `YYYY-MM-DD`; time zones as IANA names such as `Asia/Ho_Chi_Minh` (G6).
- **Error body:** `{ code, message, details[] }` (G8).

**Rules (who does what):**
- **Who creates which ID (G3):** PP creates `providerId`, `branchId`, `roomId`, `quoteId`, `bookingRef`, `payoutRef`; CP creates `customerId`, `cpOrderId`, `reviewId`, `eventId`; `paymentRef` comes from Stripe.
- **Pricing:** PP calculates the price including the Premium discount; CP never does. A quote lasts **15 minutes** (R2).
- **Order of steps:** pay first, then book; the receptionist approves without charging again (R1).
- **Money back:** a return payout from the provider, not a refund; one shared Stripe test account for both directions (G1).
- **Cancelling:** only before the first stay day, in the property's time zone (R7).
- **Ratings:** CP calculates; PP only displays (E10).
- **Events:** CP decides when to send the reminder; PP sends the top 2 straight away and runs no scheduler (R8). Top 2 = highest `overallRating`, a tie goes to more reviews (R9).
- **Kafka reliability:** resend after 1 s / 3 s / 9 s with the same IDs (K3); a repeated `cpOrderId` is the same booking (R5); each outcome has a unique `outcomeId` and an increasing `version` (R4).
- **Trust:** every call carries `X-Service-Auth` (G7).

---

## 30. What's the review flow in the ERD?

**Say this:** "PP confirms the booking is eligible. We pick the shard from `provider_id`, then in one shard transaction we write the review, its 3 scores, up to 2 feedback options per score, and an outbox row, and bump `statistics_version`. The outbox updates `review_locator` in core, so 'my reviews' knows which shard to read. Ratings are cached in Redis under the version, so a new review means a new key. Deleting moves the review to `review_archive`, and the locator becomes ARCHIVED."

Reviews use tables in **two places**:
- **Core database:** `booking_mirror` (the booking being reviewed) and `review_locator` (which shard holds each review).
- **Each review shard (0 and 1):** the 8 review tables, same schema on both.

**Step 0: Seed data (on each shard):** `rating_category` = 3 rows (SERVICE, FRIENDLINESS, ROOM); `feedback_option` = 18 rows (3 categories × LOW 1–2★ / MID 3★ / HIGH 4–5★ × 2 slots), e.g. `SERVICE_HIGH_1` = "The food is delicious".

**Step 1: Can this booking be reviewed?**
```
booking_mirror (core)  →  ask PP: booking.eligibility.get
```
Confirmed booking and the stay has started; PP decides. The answer is saved later in `review.eligibility_snapshot`.

**Step 2: Which shard?**
```
provider_id → sha256(provider_id) mod 128 → bucket (0–127) → bucket map → shard 0 or shard 1
```
`provider_id` is the shard key, so all of one hotel's reviews, scores, feedback, archive and statistics stay on one shard.

**Step 3: Write the review, one transaction on that shard**
```
provider_review_state   (the provider's row: create if missing, lock it, statistics_version + 1)
   └─ review            (1 row: overall_stars 1–5, comment, booking_ref)        R29
        └─ review_score (exactly 3 rows: SERVICE, FRIENDLINESS, ROOM, stars 1–5)  R31
             └─ review_feedback (0–2 ticked options per score)                   R34
review_outbox           ("REVIEW_CREATED", in the same transaction)
```
Database rules:
- **One active review per booking:** `UNIQUE (provider_id, booking_ref)` (R38).
- **Exactly 3 scores:** deferred trigger.
- **Max 2 feedback options per score:** `slot` can only be 1 or 2.
- **Feedback must match the stars:** `review_score.star_group` is generated from the stars, and the composite FK includes `star_group`. Room 5★ → HIGH → only `ROOM_HIGH_1` / `ROOM_HIGH_2`; a LOW option fails in the database (R34).

**Step 4: Tell core where the review is**
```
review_outbox (shard) → relay → review_locator (core)
```
The locator gets `review_id`, `customer_id`, `booking_ref`, `provider_id`, `shard_no`, `record_state = ACTIVE` (R27, R28). Applied only if `record_version` is newer; rebuildable from the shards (shard data wins).

**Step 5: Reading**
- **"My reviews":** `review_locator (core, by customer_id) → only the shards listed → review + review_score + review_feedback`. No searching every shard.
- **Rating statistics** (hotel page or PP's `rating.stats.get`):
  ```
  provider_review_state.statistics_version → Redis rating:{provider_id}:{version}
     hit  → return the cached result
     miss → calculate from review + review_score + review_feedback → save in Redis for 60 s
  ```
  Averages and counts (overall + per category, 1–5 histogram); feedback % = reviews that ticked it ÷ reviews with that category × 100 (reviews ticking nothing still count).

**Step 6: Edit:** `review.record_version` for optimistic edits (a stale version is refused); `statistics_version` + 1.

**Step 7: Delete:** see question 31.

**The whole flow in one picture**
```
CORE                                  SHARD (chosen by provider_id)
booking_mirror ──(eligible?)──► provider_review_state
                                   └ review ─ review_score ─ review_feedback
                                          (rating_category, feedback_option = seed)
review_locator ◄──(outbox)──── review_outbox
                                   review_archive (on delete)
Cache Redis ◄── statistics_version
```

**Possible follow-up: "Where is the bucket map stored?"** The dictionary only says it's "versioned"; no table is drawn on the ERD. Say honestly it's a small versioned mapping and M2 decides where it lives (config or a small core table).

---

## 31. On delete, does the review leave the review table and go into `review_archive`?

**Say this:** "Yes. In one shard transaction, the review, its 3 scores and its feedback are copied into `review_archive` as one JSON snapshot, then deleted from the active tables. `statistics_version` goes up so the ratings refresh, and an outbox message marks the locator ARCHIVED in core."

**All three kinds of rows leave, and become one archive row:**

| Before (active) | After the delete |
|---|---|
| `review`: 1 row | deleted |
| `review_score`: 3 rows | deleted |
| `review_feedback`: 0–6 rows | deleted |
| `review_archive` | **1 new row**: review + scores + feedback as one JSON `review_snapshot`, plus `review_id`, `customer_id`, `booking_ref`, `archived_at` |
| `provider_review_state.statistics_version` | +1, so the cached ratings are replaced |
| `review_outbox` | "REVIEW_ARCHIVED" → core sets `review_locator.record_state = ARCHIVED` |

- **Same shard:** the archive has `provider_id` too (R30).
- **Same `review_id`, never reused,** so the locator can still point to the archived copy (R37).
- **Left out of the ratings:** statistics use only the active tables, so averages and percentages change straight away.
- **One row instead of 3 tables:** it's a frozen copy nobody edits or queries by field; a snapshot is simpler and can't break active rules like "exactly 3 scores".
- **A new review for that booking is possible:** `UNIQUE (provider_id, booking_ref)` covers only the active `review` table, and R37 mentions a review being "deleted or replaced".

---

## 32. What are `aggregate_type`, `aggregate_key` and `aggregate_version`?

**Say this:** "The aggregate columns say which object the message is about: type is the kind, key is which one, version is which change. Together with `event_type` they're unique, so the same change can't be queued twice, and the receiver uses the version to apply only newer changes."

An **aggregate** is the business object the message is about (a review, a booking order).

| Column | Question it answers | Example (deleting a review) |
|---|---|---|
| `aggregate_type` | **What kind of thing?** | `REVIEW` |
| `aggregate_key` | **Which one?** (its id) | `r-55` (the `review_id`) |
| `aggregate_version` | **Which change of it?** | `3` |
| `event_type` | **What happened?** | `REVIEW_ARCHIVED` |

Read together: "**review r-55, at version 3, was archived.**"

**Why all four:**
1. **No duplicate messages:** the four are **unique together** (UQ1), so queuing the same change twice (e.g. after a retry) is refused by the database.
2. **Only newer changes are applied:** core compares `aggregate_version` with `review_locator.record_version`. If "created" (v1) arrives after "archived" (v3), it's ignored, so an old message can't bring a deleted review back.
3. **Routing:** the relay uses `aggregate_type` + `event_type` to decide who handles it (a review message updates `review_locator`; a booking message goes to the Partner client).

| aggregate_type | aggregate_key | aggregate_version | event_type |
|---|---|---|---|
| REVIEW | r-55 | 1 | REVIEW_CREATED |
| REVIEW | r-55 | 2 | REVIEW_UPDATED |
| REVIEW | r-55 | 3 | REVIEW_ARCHIVED |

**Same idea elsewhere:** `core_outbox` and `kafka_request` use it too, e.g. `aggregate_type = BOOKING_ORDER`, `aggregate_key` = the order id.

---

## 33. What's the `payload` in those tables?

**Say this:** "The payload is the message body as JSON: the data the receiver needs. The aggregate columns describe the message, and the payload is the content. We store it so a resend sends exactly the same thing, and in the inbox we keep a hash of it to catch the same id arriving with different content."

Think **envelope and letter**: the aggregate columns are written on the envelope so the system can sort and de-duplicate without opening it; the `payload` (`jsonb`) is the letter.

**1. `review_outbox` (shard → core):** what core needs to update `review_locator`, e.g. REVIEW_ARCHIVED:
```json
{ "reviewId": "r-55", "providerId": "p-12", "shardNo": 1,
  "customerId": "c-08", "bookingRef": "bkg_0007",
  "recordState": "ARCHIVED", "recordVersion": 3 }
```
The dictionary doesn't list these fields exactly; they're the locator's columns, because that's what the message updates.

**2. `core_outbox` (core → Kafka, email or push):** the message to send. For `booking.create`, the fields agreed with Team 11 (E8):
```json
{ "cpOrderId": "89105267-…", "quoteId": "q-31", "customerId": "c-08",
  "membershipTier": "PREMIUM", "roomId": "rm-4", "quantity": 1,
  "adults": 2, "children": 0, "checkIn": "2027-04-12", "checkOut": "2027-04-14",
  "payment": { "paymentRef": "pay_01HQd90X", "amount": 3450000, "paidAt": "…" } }
```
`payment` is always there, because the booking is sent only after payment succeeded.

**3. `kafka_request` (a request CP sent to PP):** the request body as sent (e.g. the search criteria). The **retry worker resends this same payload** with the same `request_id`.

**4. `inbox_message` (incoming from PP):** the message PP sent, plus **`payload_hash`** (a fingerprint):
- same id + same hash → a normal repeat, acknowledged as `duplicate`;
- same id + **different** hash → the same id used for different content → **QUARANTINED** for someone to check.

**Why save the payload instead of rebuilding it:** it's what was true at that moment (a resend carries exactly what was meant, even if the order changed later); resending is simple; and you can see exactly what was sent or received when debugging.
