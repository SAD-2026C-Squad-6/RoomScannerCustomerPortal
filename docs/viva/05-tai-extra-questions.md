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
