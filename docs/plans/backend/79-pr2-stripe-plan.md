# Stripe payments (#79 PR 2): design and plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Card:** #79, part 2 · **Owner:** Ngọc Tài · **Reviewers:** Kiếm Minh (backend), Edward (frontend use) · **Due:** Mon 28 Dec
**Status:** D1 – D5 approved by Tài on 25 Dec 2026; built and tried on Stripe's real test page the same day.

**Goal:** a customer pays for a booking or for Premium on Stripe's test page, and the backend records the result.

**Architecture:** one payment service handles both bookings and Premium. It talks to a small `PaymentGateway` interface: Stripe behind it when a key is set, a pretend Stripe in `dev`. Results come in through Stripe's signed webhook; a job each minute closes overdue pages and picks up results the webhook missed.

**Tech stack:** Spring Boot 4.2, Java 25, `com.stripe:stripe-java:35.0.0`, `JdbcTemplate`, PostgreSQL (Testcontainers), JUnit 5.

**Spec:** [33-payment-port.md](33-payment-port.md) §3 – §5 and §7 (Premium); contract External 7b (`POST /payments`), Internal 7i (webhook) and 5a (Premium), in their contract lock 2 version (PR #116).

---

## 1. What the customer sees

1. They press **Pay**. The backend opens a Stripe page and the browser goes there. Card details are typed only at Stripe.
2. They pay, and Stripe sends the browser back to our result page.
3. Separately, Stripe tells our backend "paid" in a signed message (the webhook). Only then is the payment successful.
4. A booking is now paid and waiting to be sent to Team 11. A Premium purchase starts the membership.

**Not in this PR:** sending the booking to Team 11 (part 3, on card #117). This PR saves the order as `PAID` with a
waiting "please book" command, and the customer sees `AWAITING_PP`. The frontend pages switch over in #133.

## 2. Decisions to check (Tài)

| # | Decision | Why |
|---|---|---|
| **D1** | **We close the booking page ourselves when the quote ends.** | A quote lasts 15 minutes, but Stripe keeps a page open for at least 30. A job each minute closes pages whose time is up, so one can stay open up to about a minute too long. A payment in that minute is still recorded, and Team 11 decides on it (contract 7b, step 5). |
| **D2** | **If the webhook never comes, the same job asks Stripe directly.** | Stripe retries a test-mode message only three times over a few hours, and `stripe listen` may be off. Without this, a paid order could stay "pending" for ever. The answer comes from Stripe's own server, never from the browser. Contract 7i says the webhook is the *only* source, so it needs one added sentence. |
| **D3** | **The pretend Stripe now works for bookings too, not only Premium.** | Nobody else needs a Stripe key: in `dev`, "paying" succeeds after 3 seconds, and the real saving code runs. It replaces today's Premium-only stub. |
| **D4** | **The backend refuses to start with a live key.** | Only `sk_test_…` and `rk_test_…` are accepted, so real money can never move. |
| **D5** | **Each Stripe message is remembered in `inbox_message`.** | The table is already designed in the data dictionary, and part 3 needs it for Team 11's messages. This PR creates it. Only the fields we read are stored, not the customer's details. |

**Approaches considered**

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | One service for both kinds of payment, with a gateway interface | One set of rules to test. The pretend Stripe and the real one can't drift apart |
| B | Keep the Premium stub and add a separate booking payment | Less change now, but two versions of the retry and webhook rules |
| C | Call Stripe with plain HTTP, no library | No new dependency, but we would write the signature check ourselves |

## 3. Rules

**`POST /payments`** (header `Idempotency-Key`, body `{ orderId }`), checked in this order:

| Situation | Answer |
|---|---|
| Key missing or not a UUID | 400 `VALIDATION_FAILED` |
| Order unknown, malformed id, or someone else's | 404 `ORDER_NOT_FOUND` |
| Key already used for another order, or for Premium | 400 `VALIDATION_FAILED`, field `Idempotency-Key`, issue `already_used` |
| Order already has a successful payment | 409 `ALREADY_PAID` |
| Same key, and that attempt failed | 201 with `paymentStatus: "FAILED"` and no page (as Premium does; the frontend then opens the result page) |
| Quote deadline passed | 409 `ORDER_EXPIRED` |
| The order is not priced in USD (all prices are since 24 Dec) | 409 `ORDER_EXPIRED` too: the customer needs a new price either way |
| Another key's attempt is still open | 409 `PAYMENT_IN_PROGRESS` |
| Same key, page still open | 201, the same page |
| Otherwise | 201, a new page; the amount is the order's total |
| Stripe doesn't answer or refuses | 502 `PAYMENT_GATEWAY_UNAVAILABLE`; the attempt stays `CREATED`, and the same key may retry |

**Times**

| | Booking | Premium |
|---|---|---|
| `checkoutExpiresAt` (we close the page) | the quote's `expiresAt` | created + 30 min |
| Stripe's own `expires_at` | created + 34 min | created + 34 min |
| No page after | 3 min: a retry fails the attempt (`checkout_not_opened`) | same |
| Sweep of attempts still `CREATED` | 35 min | 35 min |

- `expires_at` is counted from the attempt's `created_at`, never from "now". Stripe refuses a repeated key whose fields
  changed. It must also be at least 30 minutes ahead, which is why a retry has 3 minutes.
- A `CREATED` attempt never gave the customer a link, because the page id is saved before we answer. So failing it is safe.
  The row is locked and checked again first, in case a slow request opened its page in that moment.

**Results** (webhook or the job, both through one `settle` method that locks the attempt row):

| Stripe says | Attempt | Booking | Premium |
|---|---|---|---|
| Completed and `paid` | `SUCCEEDED`, PaymentIntent id, time of the charge | order `DRAFT` → `PAID`, one `CREATE` command `QUEUED` | `PremiumApi.activate` |
| Card declined | stays `PENDING`, keeps the cause | – | – |
| Page expired | `FAILED`, last cause or `checkout_expired` | – | `PremiumApi.recordFailure` |

- All changes for one result are one transaction. If anything fails, nothing is saved, we answer 500 and Stripe sends it again.
- The page shows only our price and currency. Stripe's own conversion is switched off: it offered a visitor in Vietnam
  ₫2,691,853 instead of $100.
- `SUCCEEDED` never changes again. A `FAILED` attempt can still become `SUCCEEDED`: if Stripe has the money, we record it.
- The paid amount and currency must equal the attempt's. If not: error in the log, 500, nothing saved.
- **One time paid** (Minh's review, 25 Dec): the time of the charge, always read from Stripe's page. The webhook's message
  only has the time it was written, so for a paid page the webhook asks Stripe first, before any transaction is open.
  Team 11 compares this time with the quote's deadline, so it must not depend on whether the webhook or the job comes
  first. If Stripe doesn't answer: 500, nothing saved, and Stripe sends the message again.
- **A payment settles only its own order or purchase** (same review). Premium checks that the attempt it finds by key
  belongs to this purchase, else 400 `already_used`. A message found by its key (a declined card, or a page whose id was
  never saved) must also name the same purpose and the same order or purchase, else it is ignored and logged as an error.
- Cause = `code: decline_code`. Lost, stolen and fraud declines show only `card_declined` (decided 21 Dec).
- A message without our metadata (for example from `stripe trigger`) is answered 200 and ignored.
- **Labels we put on every payment** (contract 7i, 26 Dec): `system` = `cp`, `purpose`, `cpOrderId` or `subscriptionId`, and
  `idempotencyKey`; a booking also has `customerId` and `quoteId`. Both teams use one Stripe account, so a message with
  another `system` (Team 11's `pp`) is answered 200 and ignored, before anything is looked up. A page opened before
  26 Dec has no `system` label: its messages still count when they name the page id we saved, but not by the key alone.

## 4. Global constraints

- Branch `feature/79-tai-stripe-payments`, on top of #114. The PR opens into `dev` with "Part of #79" and merges after #114.
- **No commits or pushes until Tài says so.** Each task ends with "tests pass". No Claude attribution anywhere.
- Keys only in `infra/.env` (`STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`); never in code, tests, logs or this file.
- Controllers call an `XxxInternalApi`; other modules are used only through their `api` package; `PremiumApi` through `ObjectProvider`.
- No transaction is open during a call to Stripe (`Propagation.NEVER` on the entry methods).
- Automated tests never call the real Stripe. New tests that write rows clean up or roll back (`SeedDataTest` counts them).
- `LEARN:` comments are for Tài's own copy in `docs/learning/` and are removed before the commit.

## 5. Review focus

1. **Paid at minute 29, webhook at minute 36:** the payment counts, and no second payment is possible (Minh, #70 review). → Task 4
2. **Two clicks on Pay at the same moment:** one attempt, one page. → Task 3
3. **"Expired" arrives after "paid", or a decline arrives after "paid":** the payment stays `SUCCEEDED`. → Task 4
4. **The customer pays while the job is closing the page:** Stripe refuses to close it; we read the result again and record the payment. → Task 5
5. **The time paid is Stripe's, not ours:** a result picked up late must keep the real time, or Team 11 would refuse a booking that was paid in time. → Task 5

## 6. Tasks

All paths are under `backend/src/main/java/com/roomscanner/cp/bookingpayment/` unless given in full; tests mirror them.

### Task 1: Tables and queries

**Files:** create `backend/src/main/resources/db/migration/core/V202612251200__shared_inbox_message.sql`, `repository/PaymentAttempt.java`, `repository/PaymentAttemptRepository.java`; test `repository/PaymentAttemptRepositoryTest.java`.

**Interfaces, produced:**
- `record PaymentAttempt(UUID paymentId, UUID orderId, UUID subscriptionId, String checkoutSessionId, Instant checkoutExpiresAt, UUID idempotencyKey, Money amount, String status, String failureReason, Instant createdAt)`
- `PaymentAttemptRepository` (`JdbcClient`): `insertForOrder(orderId, key, Money, now)`, `insertForPremium(subscriptionId, key, now)`, `findByKey(key)`, `findLatestForOrder(orderId)`, `lockById(paymentId)`, `lockBySession(sessionId)`, `markOpened(paymentId, sessionId, expiresAt)` → `boolean`, `markSucceeded(paymentId, ref, paidAt)`, `markFailed(paymentId, reason)`, `keepCause(paymentId, reason)`, `findOverdue(now, limit)`, `findNeverOpened(before, limit)`
- `lockOrder(orderId, customerId)`, `markOrderPaid(orderId)`, `queueCreateCommand(orderId)`; `recordEvent(eventId, payloadHash, payloadJson, now)` → `false` when already there

- [x] Write the tests: each method against PostgreSQL; `markOpened` returns `false` on an attempt that is no longer `CREATED`; a second open attempt for one order throws `DuplicateKeyException`; `recordEvent` twice → `true`, then `false`.
- [x] Run `-Dtest=PaymentAttemptRepositoryTest`: fails, the classes don't exist.
- [x] Write the migration exactly as the data dictionary's `inbox_message` (primary key `source_system, source_event_id`; checks on `source_system`, `status`, and processed ⇔ `processed_at`), then the repository.
- [x] Run it again, with `BookingPaymentMigrationTest` and `SeedDataTest`: pass.

### Task 2: The gateway: Stripe, the pretend one, and "not available"

**Files:** create `service/PaymentGateway.java`, `service/StripeGateway.java`, `service/DevGateway.java`, `service/UnavailableGateway.java`, `service/PaymentSettings.java`; modify `backend/pom.xml`, `application.yml`, `infra/docker-compose.yml`, `infra/.env.example`; tests `service/StripeGatewayTest.java`, `service/PaymentGatewaySelectionTest.java`.

**Interfaces, produced:**
```java
interface PaymentGateway {
    Page open(PageRequest request);            // throws GatewayUnavailable
    PageState read(String sessionId);
    PageState close(String sessionId);         // already finished → its present state, no error
    record PageRequest(UUID idempotencyKey, Money amount, String title, String successUrl, String cancelUrl,
                       Instant expiresAt, Map<String, String> metadata) {}
    record Page(String sessionId, String url) {}
    record PageState(Status status, String url, String paymentRef, Money paid, Instant paidAt) {}
    enum Status { OPEN, PAID, EXPIRED }
}
```

- [x] Write `StripeGatewayTest` against a local `HttpServer` (`setApiBase`): the request has the `Idempotency-Key`, `mode=payment`, cards only, amount and lower-case currency, `expires_at`, and the metadata on **both** the session and its PaymentIntent; 5xx, a timeout and a 4xx → `GatewayUnavailable`; `close` on a paid session returns `PAID`; `paidAt` is the charge's time (`expand=payment_intent.latest_charge`).
- [x] Write `PaymentGatewaySelectionTest`: only `dev` with the stub on → `DevGateway`; otherwise a test key → `StripeGateway`; no key → `UnavailableGateway`; `sk_live_x` → the app doesn't start, and the message doesn't contain the key.
- [x] Run both: fail.
- [x] Implement. `StripeClient`: connect 3 s, read 10 s, 1 retry. `DevGateway`: page = the success URL, paid after 3 s, or declined and expired with `cp.payment.stub-outcome=FAILED`; it reports through `PaymentResults` (Task 4). A pretend page it doesn't know (after a restart) → `EXPIRED`. A page of the real Stripe → `GatewayUnavailable`: only Stripe knows whether it was paid.
- [x] Settings: `cp.stripe.secret-key: ${STRIPE_SECRET_KEY:}`, `cp.stripe.webhook-secret: ${STRIPE_WEBHOOK_SECRET:}`; both passed to the backend in `docker-compose.yml`, both empty in `.env.example`.
- [x] Run both: pass.

### Task 3: `POST /payments` and the real `paySubscription`

**Files:** create `controller/PaymentController.java`, `dto/PayOrderRequest.java`, `dto/PaymentResponse.java`, `service/PaymentInternalApi.java`, `service/PaymentService.java`, `service/BookingPaymentService.java` (implements `BookingPaymentApi`); delete `DevBookingPaymentApiStub`, `UnavailableBookingPaymentApi` and the tests of those two; tests `service/PaymentServiceTest.java`, `controller/PaymentFlowTest.java`.

**Interfaces:** consumes Tasks 1 and 2. Produces `PaymentInternalApi.payOrder(UUID customerId, String orderId, UUID key)` → `PaymentResponse(orderId, paymentStatus, Money amount, checkoutUrl, checkoutExpiresAt)`.

- [x] Write the tests: every row of the `POST /payments` table in §3; two threads with the same key → one row and the same page; with two different keys → one 201 and one 409; the tests marked "Real" in #33 §7 (USD 100 exactly, 502 keeps both rows, a call inside an open transaction fails at once); a retry after 3 minutes without a page → `FAILED`, `checkout_not_opened`.
- [x] Run them: fail.
- [x] Implement: short transaction (lock the order, check, insert `CREATED`) → call the gateway → short transaction (`markOpened`). Premium key: `UUID.nameUUIDFromBytes(("PREMIUM:" + purchaseKey).getBytes(UTF_8))`. Success and cancel URLs as in contract 7b and 5a.
- [x] Run them, with the existing Premium tests and `PaymentApiSelectionTest` (moved to the new gateway names): pass.

### Task 4: Results and the webhook

**Files:** create `controller/StripeWebhookController.java`, `service/StripeWebhookInternalApi.java`, `service/StripeWebhookService.java`, `service/PaymentResults.java`; modify `backend/src/main/java/com/roomscanner/cp/shared/security/BrowserSecurity.java` (permit `POST /webhooks/stripe`; the filter and CSRF already let it through); tests `service/PaymentResultsTest.java`, `controller/StripeWebhookFlowTest.java`.

**Interfaces, produced:** `PaymentResults.paid(paymentId, ref, Money paid, paidAt)`, `.expired(paymentId)`, `.declined(paymentId, code, declineCode)`; each `@Transactional`.

- [x] Write the tests, with bodies signed by `Webhook.Signature.generateSignatureHeader`: no, wrong or 6-minute-old signature → 400 and nothing changes; no webhook secret set → 400; paid booking → order `PAID` and exactly one `QUEUED` command; the same event twice, and two at once → applied once; Review focus 1 and 3; a decline then a success on the same page; a decline then expiry keeps the cause; `lost_card` → `card_declined`; wrong amount → 500 and nothing saved; Premium paid and expired; `PremiumApi` throws → 500, and the repeat succeeds; no metadata → 200.
- [x] Run them: fail.
- [x] Implement. Verify the signature on the raw bytes, then read our few fields with Jackson (Stripe's own event classes come back empty when the account's API version differs). Find the attempt by session id, else by `metadata.idempotencyKey` when the rest of the metadata matches too (§3).
- [x] Run them, with `BrowserSecurity`'s tests: pass.

### Task 5: The two jobs

**Files:** create `service/PaymentSweeps.java`; modify `application.yml` (`spring.task.scheduling.pool.size: 4`, because the notification and Kafka timers would otherwise wait for a slow Stripe call); test `service/PaymentSweepsTest.java`.

- [x] Write the tests: an overdue open page → closed, `FAILED`; overdue but paid (webhook lost) → `SUCCEEDED` with Stripe's time; paid while closing (Review focus 4); Stripe down → unchanged, tried again next time; one failing row doesn't stop the others; `CREATED` for 36 minutes → `FAILED` and `recordFailure` once; for 34 minutes → untouched.
- [x] Run them: fail.
- [x] Implement `closeOverdue()` every minute and `failNeverOpened()` every 5 minutes, at most 50 rows each, no transaction open during a Stripe call.
- [x] Run them: pass.

### Task 6: Small leftovers, docs and the real check

**Files:** `service/OrderService.java`, `repository/BookingReadRepository.java`, `backend/README.md`, `docs/plans/backend/33-payment-port.md` §6 and §8.

- [x] From the PR #114 follow-ups, tests first: `expiresAt` cut to microseconds before saving; the latest payment and payout get the id as tiebreaker in `ORDER BY`.
- [x] README, "Try a payment": the commands below and the test cards. (The two contract notes, the D2 sentence and the 201 answer with `FAILED`, go into lock 2, PR #116.)
- [x] Full backend suite: pass. Then again with #110, #111 and #142 merged in, in a throwaway copy.
- [x] Real Stripe, test mode: one booking paid, one declined then paid, one left to expire, one Premium purchase, one paid with `stripe listen` off (D2). All five passed on 25 Dec. For the expired and the last one, the end of the quote was moved in the database instead of waiting 15 minutes.

## 7. Trying it with real Stripe

Once: `winget install Stripe.StripeCli`, open a new terminal, then `stripe login`.

```powershell
# Terminal 1: forwards Stripe's messages to your PC. Copy the whsec_... it prints into infra/.env as STRIPE_WEBHOOK_SECRET
stripe listen --forward-to localhost:8080/webhooks/stripe

# Terminal 2: the backend, with the seed data and the real Stripe page
cd C:\Users\juras\Documents\Code\RSCP-worktrees\RSCP-79-stripe\backend
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot"
$env:CP_PAYMENT_STUB = "false"
$env:STRIPE_SECRET_KEY = "<from infra/.env>"
$env:STRIPE_WEBHOOK_SECRET = "<from infra/.env>"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

| Test card | Result |
|---|---|
| `4242 4242 4242 4242` | paid |
| `4000 0000 0000 9995` | declined, insufficient funds |

Any future date and any 3-digit CVC. Test mode only: no real money moves.
