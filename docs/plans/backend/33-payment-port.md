# Premium pays through the Booking & payment API ("Pay subscription") — interface, DTOs and dev stub (#33)

**Card:** #33 ("`BookingPaymentApi.paySubscription` used by Premium"; first titled "payment port") · **Owner:** Ngọc Tài · **Reviewer:** Edward
**Sources:** BE component diagram "BE - Booking and Payment" (`docs/diagram/m1_diagram/BE docs/BE-component-diagrams.md` §3:
lines 4–16, decisions B3–B6, B10); Edward's Premium & events interface (`docs/plans/backend/34-premium-events-interface.md`,
PR #57: §4.3 `PremiumApi`, §4.4 what Premium needs); API contract Internal 5a (`POST /subscriptions`) and 7i (Stripe
webhook); data dictionary `payment_attempt`, `premium_subscription`; backend skeleton (#26, PR #63).

Premium never talks to Stripe. It asks the Booking & payment module for a checkout page through the module's one
external interface, the **Booking & payment API** ("Pay subscription", component diagram line 15), and Booking &
payment tells Premium the result later through `PremiumApi` ("Activate Premium", line 14; decision B10). This doc
fixes that call so Edward can build Premium now, against a stub, while the real Stripe side is built separately.

**Names follow the M1 diagram:** the card was first planned as a "payment port"; in code it is the module entry
`BookingPaymentApi` with the method `paySubscription`, so the code reads the same as the diagram. It is the module's
**only** door (BE-M03): Review's "Check eligibility" (line 17) is in the same interface:
`checkReviewEligibility`, added by #127.

---

## 1. Scope

| Part | Who | In this card |
|---|---|---|
| `BookingPaymentApi.paySubscription` + its two external DTOs | Ngọc Tài | ✅ |
| How the result goes back to Premium (which webhook event calls which `PremiumApi` method) | Ngọc Tài | ✅ the rules |
| The **dev stub** that "pays" automatically | Ngọc Tài | ✅ its behaviour; code with the Premium module (§8) |
| The real Stripe implementation (adapter, webhook controller, `payment_attempt`) | Ngọc Tài | ❌ later card (booking payments use the same parts) |
| `BookingPaymentApi`'s other method, review eligibility (line 17) | Ngọc Tài | ❌ (#127, `127-reviews-in-my-bookings-plan.md`) |
| `PremiumApi`, the purchase endpoint, `premium_subscription` | Edward | ❌ (#34) |

---

## 2. Where it sits (the M1 component diagram)

```
Premium module (Edward)                          Booking & payment module (Tài)
─────────────────────                            ─────────────────────────────────────────
POST /subscriptions
  → Premium service ── paySubscription ──▶ (15)  BookingPaymentApi  (module entry, external DTOs)
                    ◀── checkoutUrl ───────          → (16) Payment service "Pay Premium fee"
                                                     → (9) Stripe adapter → (10) Stripe "Checkout session"
                                                     → (11) Payment repository "Save attempts"

PremiumApi.activate      ◀── (14) ───  Payment service ◀ (8) Payment internal API ◀ (7) Stripe webhook controller
PremiumApi.recordFailure ◀── (14) ───                                               ◀ (4, 5) Stripe signed webhook
```

Numbers in brackets are the line numbers on the "BE - Booking and Payment" sheet.

- Premium depends on the **interface** only, never on the Payment service, the Stripe adapter or their internal DTOs
  (BE-M03 – M06).
- `BookingPaymentApi` is implemented inside the module by a thin class that passes "Pay subscription" straight to the
  Payment service (line 16, "Pay Premium fee"). The webhook takes the other route: webhook controller → Payment
  internal API → Payment service (lines 5, 7, 8).
- The two directions are separate calls, not one call waiting for the other: `paySubscription` returns as soon as the
  Stripe page exists; the money arrives minutes later through the webhook.

---

## 3. The interface and DTOs

Package `com.roomscanner.cp.bookingpayment` (skeleton layout, #26, which follows the M1 BE design): the interface and
its external DTOs live in **`bookingpayment/api/`**, the only package other modules may import. The service that
implements it stays in `service/`. Premium's side is `com.roomscanner.cp.premium.api.PremiumApi` (#34).

```java
// bookingpayment/api/BookingPaymentApi.java
// "Booking & payment API" — the module entry (BE-M03): the only interface other modules call. External DTOs only.
public interface BookingPaymentApi {

    /**
     * "Pay subscription" (diagram line 15): opens (or reopens) the Stripe checkout page for one Premium purchase.
     * Same purchaseKey again → the same page, never a second charge.
     * The result comes later through PremiumApi.activate / recordFailure, never as this return value.
     *
     * @throws ApiException 502 PAYMENT_GATEWAY_UNAVAILABLE when Stripe can't be reached; safe to retry with the same key
     */
    PremiumCheckout paySubscription(PaySubscriptionRequest request);

    /**
     * "Check eligibility" (line 17), added by #127: asks PP whether this customer may review this booking (contract 6c).
     * A yes must also fit our own confirmed booking. Review checks the rest and keeps the answer with the review.
     * Call it with no transaction open: it can take 5 s.
     *
     * @throws ApiException 404 NOT_FOUND for a booking PP doesn't know, 504 PARTNER_TIMEOUT, or another code when PP
     *         can't be asked or its answer is no use
     */
    ReviewEligibility checkReviewEligibility(UUID customerId, String bookingRef);
}

// bookingpayment/api/PaySubscriptionRequest.java — external DTO
public record PaySubscriptionRequest(
        UUID customerId,       // who pays (Stripe customer email/metadata)
        UUID subscriptionId,   // the PENDING_PAYMENT premium_subscription row Premium has just saved
        UUID purchaseKey       // the Idempotency-Key of POST /subscriptions
) {}

// bookingpayment/api/PremiumCheckout.java — external DTO
public record PremiumCheckout(
        String checkoutUrl,        // Stripe's hosted page: send the browser here
        Instant checkoutExpiresAt  // created + 30 minutes; unpaid by then → recordFailure
) {}
```

The fields are the ones Edward's #34 §4.4 asked for, renamed to the diagram's names (#34 is updated to match), with one addition: the `PAYMENT_GATEWAY_UNAVAILABLE` error (§4.4 below).

**There is no amount, currency or price in the request, on purpose.** The fee is fixed server-side at
**USD 100 (`10000` minor units)** inside Booking & payment (data dictionary rule on `payment_attempt`:
"copied server-side, never from the client").

---

## 4. Rules for `paySubscription`

### 4.1 What it does

1. Find the `payment_attempt` for this `subscriptionId`.
   - **None yet:** create one: `status = CREATED`, `amount_minor = 10000`, `currency = 'USD'`,
     `idempotency_key` derived from the purchase key (§4.2).
   - **Already has an open page** (`PENDING`, `checkout_expires_at` in the future): return that page. Nothing is sent
     to Stripe.
2. Ask Stripe for a checkout session (Stripe adapter), passing:
   - the idempotency key (§4.2), so a retry after a crash gets the same session from Stripe;
   - `metadata.purpose = PREMIUM` and `metadata.subscriptionId` (how the webhook finds Premium, B10);
   - `success_url = {frontend}/premium/result`, `cancel_url = {frontend}/premium/result?cancelled=true` (contract 5a);
   - an expiry: CP closes the page after 30 minutes and tells Stripe 34, because Stripe refuses less than 30 (B6).
3. Save `checkout_session_id` and `checkout_expires_at`, set `status = PENDING`, return the page.

### 4.2 Idempotency: the same key never charges twice

- The attempt's `idempotency_key` is **derived** from the purchase key, so a Premium key can never clash with a
  booking's `Idempotency-Key`:
  `UUID.nameUUIDFromBytes(("PREMIUM:" + purchaseKey).getBytes(UTF_8))`.
- The same `purchaseKey` again (a browser retry, a double click, "back to payment") gives the **same attempt** and
  the **same Stripe page**.
- Only **one open attempt per subscription** (the partial unique index on `payment_attempt.subscription_id`).
- Whether a *different* purchase may start (`409 PAYMENT_IN_PROGRESS`) is Premium's rule (#34 §4.2), checked
  before it calls `paySubscription`.

### 4.3 Transactions

**No transaction is open while `paySubscription` runs.** Each side commits its own row first, in its own short
transaction:

1. **Premium** saves the `PENDING_PAYMENT` `premium_subscription` row and **commits**.
2. Premium then calls `paySubscription` **outside any transaction**.
3. **Payment** commits the `CREATED` attempt (short transaction 1), calls Stripe with **no transaction open**, then
   saves `checkout_session_id`, `checkout_expires_at` and `PENDING` (short transaction 2).

Why:

- `payment_attempt.subscription_id` is a foreign key to `premium_subscription` (R21). If Premium's row were still
  uncommitted, Payment's insert would wait for it, while Premium waits for `paySubscription` in the same thread: the
  request would hang until the lock times out.
- A Stripe call (up to the adapter's timeout) never holds a database connection or locks.
- A Stripe failure never loses anything: Premium's row and the `CREATED` attempt are both already committed (§4.4).
- If Stripe answers but the app crashes before transaction 2, the next call with the same key asks Stripe again with
  the same idempotency key, and Stripe returns the same session.

**Enforced in code:** the real `paySubscription` is `@Transactional(propagation = Propagation.NEVER)`, so calling it
inside an open transaction fails at once (`IllegalTransactionStateException`) instead of hanging. Transactions 1 and 2
are separate `@Transactional` methods on another bean (or a `TransactionTemplate`), so Spring's proxy applies them.

### 4.4 When Stripe is down

- Stripe unreachable or answering 5xx (after the adapter's timeout): throw
  `ApiException(BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE", "The payment service is not responding. Please try again.")`.
- The attempt stays `CREATED` and Premium's row stays `PENDING_PAYMENT`. The frontend shows "try again", and the
  retry **with the same Idempotency-Key** continues from step 2. Because of Premium's 409 rule, a new key would be
  refused while the old purchase can still be paid, so the frontend must reuse the key (it already does for 5a retries).
  If the key is lost anyway, §4.5 keeps the customer from being stuck.
- Both rows really do stay: they were committed before the Stripe call (§4.3), so the 502 rolls nothing back.
- **New error code:** `502 PAYMENT_GATEWAY_UNAVAILABLE` on `POST /subscriptions` (and on `POST /payments`, 7b, for the
  same reason). It needs adding to the Internal contract (contract sync).

### 4.5 A purchase with no recorded Stripe page

**This rule is for Premium only.** A booking order has its own attempt, and several bookings can be paid at the same
time.

A 502 means **CP has no confirmed Stripe page** for the purchase. It does not prove that Stripe has none: the answer
may have been lost after Stripe created the session (§4.3). Either way CP may never hear `checkout.session.expired`
for it, and if the customer loses the Idempotency-Key (it lives in `sessionStorage`; closing the tab is enough), they
could be stuck behind `409 PAYMENT_IN_PROGRESS` for good. So a pending purchase only blocks while it can still be paid,
or while CP doesn't know yet whether it was paid.

CP keeps **two records** of the page, saved one after the other. They answer different questions, so one never replaces the other:

| Record | Saved when | Decides |
|---|---|---|
| **Payment's:** `payment_attempt.checkout_session_id` (the attempt goes from `CREATED` to `PENDING`) | Stripe has answered with the session | what the **same key** gets, and the sweep below |
| **Premium's:** `premium_subscription.checkout_opened_at` (`markCheckoutOpened`, #84) | Premium has the link from Payment, just before it goes to the browser | whether **another key** is blocked |

If CP stops between the two saves, Payment has the session and Premium has no time. The customer never got the link, so nothing can be
paid with it. The same key still gets that page, also after 3 minutes; another key waits for the 35 minutes.

- **Premium (#34 §4.2, Edward; built in #84):** a `PENDING_PAYMENT` row blocks a new purchase
  - **if `checkout_opened_at` is set:** until the payment result is known: paid (`activate`), or Stripe confirms the
    page expired unpaid (`checkout.session.expired` → `recordFailure`). A past `checkoutExpiresAt` alone proves
    nothing: the customer can pay at minute 29 and the webhook arrive at minute 36 (Minh's case, #70);
  - **if `checkout_opened_at` is not set:** for **35 minutes** from its creation.
- **Trying again with the same key** (built in #150):

  | The payment attempt | What happens |
  |---|---|
  | Payment has saved the session (the attempt is `PENDING`), at any time | Payment asks Stripe for that page again (`openAgain`). An open page is returned; otherwise the purchase gets the result Stripe reports. The 3 minutes don't apply. |
  | Payment has saved none (the attempt is still `CREATED`), up to **3 minutes** after the attempt was created (`OPEN_WITHIN`) | Payment asks Stripe with the same idempotency key and gets the same session if one was created. Premium records the link then. |
  | Payment has saved none, **later than that** | The purchase ends at once: `FAILED` (`checkout_not_opened`), without a page. The customer never got a link, so nothing was paid, and a new key can start another purchase immediately. |

- **Another key**, while a purchase without `checkout_opened_at` is still pending, gets the 409 until that purchase is 35 minutes old. Then
  the old row is marked `FAILED` (`checkout_not_opened`) and the new purchase starts.
- **"Unpaid" is never inferred from a timeout or a 502 alone.** A purchase **with** `checkout_opened_at` ends only when Stripe says
  so. One **without** can also end through the late retry above, another key after 35 minutes, or the sweep below.
- **Test for #79 part 2 (lost response):** Stripe creates the session but the answer is lost (CP returns 502); the
  retry with the same key within 3 minutes returns the same page and sets `checkout_opened_at`; no second session is created.
- **Why 35, not 30:** the Stripe session (if Stripe did create one before a crash, §4.3) is created a moment *after*
  the row and lives 30 minutes. 35 minutes is safely past that, so a row Premium gives up on can never still be paid.
- **Payment:** a sweep every 5 minutes marks attempts still `CREATED` (no `checkout_session_id`) more than 35 minutes
  old as `FAILED`, `failure_reason = checkout_not_opened`, and calls `PremiumApi.recordFailure` in the same
  transaction (idempotent if Premium already failed the row). Nothing stays `CREATED` for ever, and the payment and
  the membership agree even if the customer never comes back.

---

## 5. The way back: webhook → `PremiumApi`

Only Stripe's **signed** webhook settles a payment (B4); the browser coming back is never proof. The Payment service
applies each Stripe event id once, and for attempts with `metadata.purpose = PREMIUM`:

| Stripe event | `payment_attempt` | Calls on Premium (#34 §4.3) |
|---|---|---|
| `checkout.session.completed` with `payment_status = "paid"` | `SUCCEEDED`, `gateway_payment_ref` = the PaymentIntent id, `succeeded_at` | `PremiumApi.activate(new PremiumPaymentSucceeded(subscriptionId, paymentRef, paidAt))` |
| `payment_intent.payment_failed` | stays `PENDING`; `failure_reason` = Stripe's cause (`code: decline_code`) | **nothing**: the customer can try another card on the same page (contract 7i) |
| `checkout.session.expired` | `FAILED`, `failure_reason` = the last decline cause, or `checkout_expired` (contract 7i) | `PremiumApi.recordFailure(new PremiumPaymentFailed(subscriptionId, failureReason))` |

- The attempt update and the `PremiumApi` call happen in **one transaction**, so the payment and the membership can
  never disagree. If Premium throws, the transaction rolls back and the webhook answers 500, so Stripe sends it again.
- Both `PremiumApi` methods are idempotent (#34 §4.3), and the webhook also skips an event id it has already applied,
  so Stripe sending the same event twice is safe.
- `paymentRef` is what `GET /subscriptions/me` shows as `paymentRef`.

### 5.1 Avoiding a startup loop between the two modules

Premium's service needs `BookingPaymentApi` (line 15), and Booking & payment's Payment service needs
`PremiumApi` (line 14). With constructor injection on both sides, Spring can't build either first, and the app
refuses to start ("circular reference").

**Rule:** the **Payment side** takes `PremiumApi` lazily:

```java
public PaymentResults(..., ObjectProvider<PremiumApi> premiumApi) { this.premiumApi = premiumApi; }
// at webhook time:
premiumApi.getObject().activate(new PremiumPaymentSucceeded(...));
```

Premium keeps a normal constructor parameter `BookingPaymentApi bookingPaymentApi` (imported from
`bookingpayment.api`). The dev stub (§6) also takes
`PremiumApi` lazily.

---

## 6. The dev stub

> **Replaced in #79 part 2.** The stub and the fallback below are gone. `dev` now has a pretend Stripe that works for
> bookings too and saves real `payment_attempt` rows. The settings are the same. See
> [79-pr2-stripe-plan.md](79-pr2-stripe-plan.md) §2 (D3).

So Edward can build and demo the whole Premium flow before Stripe is wired, and before anyone needs a Stripe
account or `stripe listen`:

```java
// bookingpayment/service/DevBookingPaymentApiStub.java
@Service
@Conditional(DevPaymentStubCondition.class)   // only `dev` alone, and cp.payment.stub not false
class DevBookingPaymentApiStub implements BookingPaymentApi { ... }
```

| What it does | Detail |
|---|---|
| Returns at once | `checkoutUrl = {cp.frontend-url}/premium/result`, `checkoutExpiresAt = now + 30 min`. The browser skips Stripe and lands straight on the result page. |
| "Pays" a moment later | After **3 seconds** (Spring `TaskScheduler`), calls `PremiumApi.activate(new PremiumPaymentSucceeded(subscriptionId, "dev_pay_" + first 8 chars of purchaseKey, now))`. The result page's polling of `GET /subscriptions/me` then sees `PAID`, exactly as with Stripe. |
| Can also fail | `cp.payment.stub-outcome=FAILED` → calls `recordFailure(new PremiumPaymentFailed(subscriptionId, "card_declined: insufficient_funds"))` instead, to test the failure screen. Default `PAID`. |
| Same key, same answer | Remembers the purchase keys it has seen (in memory) and returns the same page without scheduling a second activation. `activate` is idempotent anyway. |
| Writes nothing | No `payment_attempt` rows: there was no payment. |

- `cp.frontend-url` defaults to `http://localhost:5173` (the Vite dev server).
- **The deployed build can never grant free Premium:** the stub only exists when `dev` is the **only** active profile
  (the same rule as the dev customer, #29, and the #73 stubs). `@Profile("dev")` is not enough, because it also matches
  `dev,prod` and a default profile of `dev` (found in the #72 review). To try real Stripe sandbox payments locally, set
  `cp.payment.stub=false` and run `stripe listen` (B4).
- **Every other case gets a fallback** until #79 lands: `UnavailableBookingPaymentApi` refuses every payment with
  `502 PAYMENT_GATEWAY_UNAVAILABLE` (§4.4). So the app still starts without `dev` (CI, Docker, #84's constructor
  parameter) and nothing is ever granted. #79 replaces both the stub and the fallback.
- The payment stub answers only payments. "Check eligibility" (#127) goes to PP, so without Kafka the partner stub answers
  it, from the bookings in our own database. The check runs with the `reviews` profile; without it the answer is
  `502 REVIEW_ELIGIBILITY_UNAVAILABLE`.

---

## 7. Tests the implementations must pass

| Test | Stub | Real |
|---|---|---|
| `paySubscription` twice with the same key → the same `checkoutUrl`, one Stripe session, one attempt row | ✅ | ✅ |
| The request carries no amount; the Stripe session is for exactly USD 100 | — | ✅ (fake Stripe adapter) |
| Stripe down → `502 PAYMENT_GATEWAY_UNAVAILABLE`; the retry with the same key succeeds | — | ✅ |
| After the 502, Premium's `PENDING_PAYMENT` row and the `CREATED` attempt are both still in the database | — | ✅ |
| Calling `paySubscription` inside an open transaction fails at once (`IllegalTransactionStateException`), never hangs | — | ✅ |
| An attempt still `CREATED` after 35 minutes → the sweep marks it `FAILED` (`checkout_not_opened`) and calls `recordFailure` once | — | ✅ |
| `checkout.session.completed` → `activate` once, even if the event arrives twice | ✅ (one activation) | ✅ |
| `checkout.session.expired` → `recordFailure` with the cause | ✅ (`stub-outcome=FAILED`) | ✅ |
| The app context starts with both modules present (no circular reference) | ✅ | ✅ |
| Without the `dev` profile, no stub bean exists | ✅ | — |

---

## 8. When the code lands

The interface, the two DTOs and the stub are small. They go into the backend as soon as the skeleton (#26, PR #63)
is on `dev`, in a short PR from Tài, so Edward's Premium module (Sprint 3) compiles against them from the start. The
stub calls `PremiumApi`, so that PR either comes together with Edward's first `PremiumApi` code, or adds the
`PremiumApi` interface and its two DTOs exactly as written in #34 §4.3 for Edward to implement.

---

## 9. For the reviewer (Edward)

- The names now follow the M1 diagram: `BookingPaymentApi.paySubscription(PaySubscriptionRequest)` instead of
  `PaymentPort.openPremiumCheckout(OpenPremiumCheckout)`; your #34 §4.4 is updated to match (PR #57). OK?
- Does the interface give Premium everything for `POST /subscriptions` (contract 5a), including the retry with the
  same Idempotency-Key?
- The new error `502 PAYMENT_GATEWAY_UNAVAILABLE` (§4.4): fine for the purchase page? It needs a "try again" state
  on the frontend (#43).
- The startup-loop rule (§5.1): Payment takes `PremiumApi` lazily, Premium takes `BookingPaymentApi` normally. OK?
- The stub: 3 seconds, `PAID` by default, `FAILED` by setting. Enough to build and demo Premium?

**Changed after Edward's review (15 Dec):**

- §4.3: Premium commits its `PENDING_PAYMENT` row first and calls `paySubscription` with no transaction open; Payment
  keeps its own short commits around the Stripe call (`Propagation.NEVER` enforces it). Fixes the lock wait on the
  `subscription_id` foreign key and makes §4.4 true.
- §4.5 (new): a pending purchase only blocks while it can still be paid (35-minute rule), and a 5-minute sweep fails
  attempts left `CREATED`. Edward updates the 409 rule in #34 §4.2 to match.
- §4.5 (22 Dec, Minh's #70 review): a purchase whose Stripe page was opened blocks until the payment result is known;
  the 35 minutes only apply to a purchase with no page (as built in #84).
- §4.5 (26 Dec, Minh's #70 review): the same key more than 3 minutes after a first try without a page ends the purchase at
  once; the 35 minutes are for another key (as built in #150).
- §4.5 (27 Dec, Minh's #116 review): Payment's session and Premium's `checkout_opened_at` are two records. The 3 minutes depend on
  the first, the block for another key on the second (as built in #150 and #84).

## 10. Follow-ups outside this card

- _(done)_ **Contract (Minh, contract sync):** add `502 PAYMENT_GATEWAY_UNAVAILABLE` to 5a (`POST /subscriptions`) and 7b
  (`POST /payments`).
- _(done)_ **Data dictionary (Tài):** `payment_attempt.idempotency_key` note: write the Premium derivation from §4.2.
- _(done)_ **Data dictionary (Tài):** `premium_subscription` has no `payment_ref` or `failure_reason` column (only
  `payment_attempt` has them), but Premium receives both in `activate` / `recordFailure` and `GET /subscriptions/me`
  shows `paymentRef` and `lastPurchase.failureReason`. Add the two nullable columns to `premium_subscription` (a copy
  taken from the payment side, as `booking_order` copies prices), so Premium never reads Payment's table.
- _(done)_ **Settings (Tài, with the code):** `cp.frontend-url`, `cp.payment.stub`, `cp.payment.stub-outcome` in
  `application.yml`.
