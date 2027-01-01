# Premium & events module — interface and DTOs (#34)

**Card:** #34 · **Owner:** Edward · **Reviewer:** Ngọc Tài
**Sources:** API contract Internal 5a (Premium) and 5b (events); BE container and component docs
(`docs/diagram/m1_diagram/BE docs/`: Premium module, Events & notifications §4, decisions B10, E2, E3); data dictionary §6
`premium_subscription`, §7 `regional_event` and `event_favorite`; sprint planning #2 (who builds what).

This is the shape of the two parts Edward builds, agreed before they are built, so the other modules can be built in
parallel against the same interfaces (sprint planning #2: "modules talk only through interfaces and DTOs, agreed in a
short PR"). Java is shown as signatures only; the code comes with the backend skeleton (#26).

---

## 1. Scope

| Part | Built by | In this card |
|---|---|---|
| **Premium module**: Premium status, buying the plan, activation after payment, the entitlement check other modules ask | Edward | ✅ all |
| **Events** (in the Events & notifications module): regional event list, favourite / unfavourite, the favourites list | Edward | ✅ all |
| Admin events: `POST /admin/events`, `PUT /admin/events/{eventId}` | Edward, built in #85 | DTOs only (they share the `Event` shape); open question 1 |
| Payment: Stripe checkout and webhook, the Booking & payment API (`BookingPaymentApi.paySubscription`) Premium calls | Ngọc Tài | what Premium **needs** from it (§4.4); the interface itself is #33 |
| The 2-month **Reminder scheduler** (M1 Events component, class `ReminderScheduler`: claim due favourites, send `event.favorited`) | Nhật Anh (#136); the Kafka sender is Edward's (#132) | what it **reads** (`notify_at`) and calls (§5.5) |
| Notifications (inbox, push, Premium expiry email) | Nhật Anh (#35) | what Premium **needs** from it (§4.5) |

---

## 2. Rules every part follows

1. **Layers (BE-M02):** Controller → internal API (interface) → Service → Repository. Only repositories touch the
   database, and each module reads and writes only its own tables.
2. **Between modules (BE-M03/M04):** a module calls another module only through that module's **external API**
   interface, with **external DTOs**. It never calls another module's service or repository.
3. **DTOs (BE-M05/M06):**
   - **Response/request DTOs** are what the controller sends and receives: the exact JSON of the contract.
   - **External DTOs** are what other modules see.
   - Entities never leave the repository layer and are never returned by a controller.
4. **The customer comes from the token**, never from the request body or URL (`@AuthenticationPrincipal`). In the
   dev profile, a fake signed-in user stands in when no token is sent.
5. **Errors** use the contract's `Error` shape `{ code, message, details[] }`, thrown as one `ApiException(status,
   code, message)` and turned into JSON by Request handling.
6. **Java style:** DTOs are `record`s; money is the shared `Money(long amount, String currency)` record (minor
   units, as in the contract); times are `Instant` (UTC), dates are `LocalDate`.

### 2.1 Packages

```
com.roomscanner.cp.premium
  ├─ api/          PremiumApi + its external DTOs           ← the only door for other modules
  ├─ controller/   SubscriptionController
  ├─ service/      PremiumInternalApi (what the controller uses), PremiumService (implements both APIs)
  ├─ repository/   PremiumSubscriptionRepository + entity
  └─ dto/          response DTOs
com.roomscanner.cp.eventnotification            ← shared with Nhật Anh's Notification… classes (#35)
  ├─ api/          EventApi + its external DTOs (for the Reminder scheduler and Notifications)
  ├─ controller/   EventController, AdminEventController
  ├─ service/      EventInternalApi (what the controllers use), EventService, NotifyAtCalculator
  ├─ repository/   RegionalEventRepository, EventFavoriteRepository + entities
  └─ dto/          request/response DTOs
```

These follow the package rule agreed for every module (team notes, "Backend package rule"; M1 BE component
diagrams §2.2): root `com.roomscanner.cp`, one package per M1 module, each with `api/`, `controller/`, `service/`,
`repository/` and `dto/`. Events lives in the `eventnotification` module (M1: Events & notifications), next to
Nhật Anh's notification classes. My classes start with `Event…` and hers with `Notification…`, so we never edit the
same files; in the shared `api/` folder each interface is its own file.

---

## 3. Endpoints

| Endpoint | Contract | Who may call | Part |
|---|---|---|---|
| `GET /subscriptions/me` | 5a | signed in | Premium |
| `POST /subscriptions` (Idempotency-Key) | 5a | signed in | Premium |
| `GET /events?cityId=&from=&cursor=` | 5b | active Premium | Events |
| `POST /events/{eventId}/favorite` | 5b | active Premium | Events |
| `DELETE /events/{eventId}/favorite` | 5b | signed in | Events |
| `GET /events/favorites` | **added 13 Dec** (open question 2); goes into the contract-sync | active Premium | Events |
| `GET /admin/events` (#134), `POST /admin/events`, `PUT /admin/events/{eventId}` | 5b | ADMIN | Events (builder: open question 1) |

---

## 4. Premium module

### 4.1 Response DTOs (the contract's JSON)

```java
// GET /subscriptions/me → 200
record SubscriptionStatusResponse(
    MembershipTier membershipTier,   // STANDARD | PREMIUM
    LocalDate activeFrom,            // last paid period start; null only when never Premium
    LocalDate activeTo,              // last paid period end, kept with STANDARD after expiry
    Money pricePaid,                 // { 10000, "USD" }; null when not Premium
    String paymentRef,               // null when not Premium
    LastPurchase lastPurchase        // the latest POST /subscriptions; null if none
) {}

record LastPurchase(UUID subscriptionId, PurchaseStatus purchaseStatus, String failureReason) {}

// POST /subscriptions → 201 (no request body; the Idempotency-Key header is required)
record PurchaseResponse(
    UUID subscriptionId,
    PurchaseStatus purchaseStatus,   // PENDING_PAYMENT; PAID or FAILED when this key's purchase has already finished
    String checkoutUrl,              // null for a finished purchase
    Instant checkoutExpiresAt        // 30 minutes; null for a finished purchase
) {}

enum MembershipTier { STANDARD, PREMIUM }
enum PurchaseStatus { PENDING_PAYMENT, PAID, FAILED }
```

`activeFrom` / `activeTo` are the dates of the **current** PAID period. A customer whose period has ended is
`STANDARD`, and the frontend shows "Expired on [activeTo]", so `activeTo` of the last period is still returned
(open question 4).

### 4.2 Internal API (used by the controller)

```java
interface PremiumInternalApi {
    SubscriptionStatusResponse statusOf(UUID customerId);
    PurchaseResponse startPurchase(UUID customerId, UUID idempotencyKey);
}
```

`startPurchase` rules (contract 5a, data dictionary §6):
1. Same `idempotencyKey` as an existing purchase → return **that** purchase (no new charge):
   - **still pending** → its checkout page. If Payment has saved no Stripe page and its attempt is more than 3 minutes old,
     the purchase ends at once as `FAILED` (`checkout_not_opened`), and a new key can start another one immediately (#33 §4.5);
   - **already finished** → `PAID` or `FAILED`, with `checkoutUrl` and `checkoutExpiresAt` both null: there is nothing to pay.
2. Another purchase is still `PENDING_PAYMENT` → `409 PAYMENT_IN_PROGRESS` (#33 §4.5):
   - **CP has recorded its checkout link** (`checkout_opened_at` is set): it blocks until the payment result is known (paid,
     or Stripe confirms the page expired unpaid). A past `checkoutExpiresAt` alone proves nothing, because the webhook
     can be late;
   - **CP has recorded no checkout link** (`checkout_opened_at` is empty): it blocks for **35 minutes** from its creation.
     A `502` alone doesn't tell the customer which of the two it is: CP may have recorded a page earlier. After that it
     is marked `FAILED` (`checkout_not_opened`) and the new purchase goes on to rule 3, so a customer who lost the
     Idempotency-Key (closed tab) is never stuck.
3. Otherwise save a `premium_subscription` row (`PENDING_PAYMENT`, `purchase_key` = the key, USD 100) and **commit
   it**, then ask Payment for a checkout page through `BookingPaymentApi.paySubscription` (§4.4) **with no
   transaction open** (#33 §4.3: the payment attempt's foreign key needs the committed row, and the Stripe call must
   not hold a database transaction). The amount is fixed server-side; nothing comes from the client.

### 4.3 External API: `PremiumApi` (what other modules call)

```java
interface PremiumApi {
    // "Check entitlement": Booking & payment (the tier for a quote) and Events (every Premium-only call,
    // and again at reminder time, decision E3).
    boolean isActivePremium(UUID customerId, Instant at);
    MembershipTier tierOf(UUID customerId);

    // "Activate Premium": called by Booking & payment when Stripe's webhook confirms a Premium payment (B10).
    void activate(PremiumPaymentSucceeded payment);

    // Called by Booking & payment when the checkout page expires unpaid → lastPurchase FAILED.
    void recordFailure(PremiumPaymentFailed payment);

    // The background job, every hour (#124; open question 3, decided 13 Dec): PAID periods with ends_at <= now,
    // expiry_notified_at null, and no later PAID period for the same customer (a renewal is not an expiry).
    List<ExpiredPeriod> claimExpiredPeriods(Instant now, int limit);
    void markExpiryNotified(UUID subscriptionId, Instant notifiedAt);
}

// External DTOs
record PremiumPaymentSucceeded(UUID subscriptionId, String paymentRef, Instant paidAt) {}
record PremiumPaymentFailed(UUID subscriptionId, String failureReason) {}
record ExpiredPeriod(UUID subscriptionId, UUID customerId, LocalDate activeTo) {}
```

- **Premium is never a stored flag.** A customer is Premium while a PAID row has `starts_at <= at < ends_at`
  (data dictionary §6), so expiry needs no job to flip a flag.
- `activate` is **idempotent**: Stripe may send the same webhook twice; a PAID row stays PAID.
- **Renewal:** a new period starts at the later of `paidAt` and the end of the current period, so buying again early
  does not lose days. It ends one year later.

### 4.4 What Premium needs from Booking & payment: "Pay subscription" (#33)

Card #33 (Ngọc Tài) defines it as the Booking & payment module's entry, named as on the M1 component diagram
("Booking & payment API", line 15 "Pay subscription"; `docs/plans/backend/33-payment-port.md`). What Premium needs from it:

```java
interface BookingPaymentApi {   // the Booking & payment module entry; Premium uses only this method
    PremiumCheckout paySubscription(PaySubscriptionRequest request);   // "Pay subscription"
}

record PaySubscriptionRequest(UUID customerId, UUID subscriptionId, UUID purchaseKey) {}   // amount fixed: USD 100
record PremiumCheckout(String checkoutUrl, Instant checkoutExpiresAt) {}
```

- The same `purchaseKey` again must return the same open page (the idempotency rule of 5a).
- The payment result comes back later through `PremiumApi.activate` / `recordFailure` (§4.3), never as the return
  value of `paySubscription`.
- **Dev stub (removed when Premium was built, #84; the pretend payment is now in Booking & payment):** returns `checkoutUrl = {frontend}/premium/result` and, after a few seconds, calls
  `activate` itself, so the whole flow works locally (the same idea as the frontend mocks). The stub is a bean of the
  **dev profile only** (`@Profile("dev")`), so it can never grant Premium in the deployed build.

### 4.5 What Premium needs from Notifications (#35)

The Premium **expiry** notice (CP-SUB-S02) and, if wanted, a "Premium activated" notice go through Nhật Anh's
**Notification API**, as agreed with #35 (PR #62, open question 1):

```java
// in NotificationApi (#35)
void notifyPremiumActivated(UUID customerId, UUID subscriptionId, LocalDate activeTo);
void notifyPremiumExpired(UUID customerId, UUID subscriptionId, LocalDate activeTo);    // in-app + email (CP-SUB-S02)
```

`subscriptionId` is needed because each `notification` row points to exactly one event, order or subscription, and
it makes the notice unique (`PREMIUM_EXPIRED:{subscriptionId}`), so a retried call never sends it twice. Premium has
it at both calls: in `activate` (`PremiumPaymentSucceeded.subscriptionId`) and in the expiry job
(`ExpiredPeriod.subscriptionId`).

**Decided 13 Dec (open question 3):** the SRS evidence for CP-SUB-S02 says "Expiry updates status/access and **sends
configured emails**", so the expiry email is required. A background job (#124, every hour)
calls `PremiumApi.claimExpiredPeriods`, then `NotificationApi.notifyPremiumExpired`, then
`markExpiryNotified`. It is sent **on the day Premium ends**; there is no earlier reminder. This needs one new column,
`premium_subscription.expiry_notified_at timestamptz null` (data dictionary §6 and the ERD, so a restart never sends
the email twice).

**Built (#124):** `PremiumExpiryJob` in the Premium module, run by `PremiumExpiryTimer` every hour, at five past
(`cp.premium.expiry-cron`; `cp.premium.expiry-job=false` switches it off). A period ends at the
time of day it was paid, so one run a day could tell the customer a day late. One period per transaction:
- `claimExpiredPeriods` must run inside the caller's transaction (`Propagation.MANDATORY`). It locks the periods with
  `FOR UPDATE OF p SKIP LOCKED`, so a second instance of the job skips them instead of sending the notice again.
- The notice is saved and `markExpiryNotified` is called in that same transaction: a crash before the commit leaves
  neither, and the next run sends it. Notifications also make the notice unique per subscription (above).
- A notice that fails is left for the next run; the job goes on with the other periods. Time the app was down is
  caught up by the next run, because the job takes every period that has ended.

**Where `paymentRef` and `failureReason` are kept:** in two new nullable columns, `premium_subscription.payment_ref`
and `failure_reason` (#33 §10). Premium copies them from `activate` and `recordFailure`; it never reads
`payment_attempt`, which belongs to Booking & payment.

### 4.6 Premium eligibility (internal meeting #6, insight 3)

- **When the Premium module is called:** on every Premium-only request, server-side: `GET /events`, favourite,
  `GET /events/favorites` (Events, through `PremiumApi.isActivePremium`), the tier for a quote (Booking & payment),
  and again by the Reminder scheduler at send time (E3). It is one indexed query on `premium_subscription`
  (`customer_id`, PAID, `starts_at <= now < ends_at`), so no cache is needed.
- **Expiry can't be bypassed:** the access token carries **no Premium claim**, and the frontend's stored status only
  drives the UI. The backend never trusts either; the answer is worked out from the paid period at request time, so
  access ends at the exact `ends_at` instant, with no job and no token refresh needed.
- **How changes reach the frontend:** after Stripe, the result page re-reads `GET /subscriptions/me` while
  `lastPurchase.purchaseStatus` is `PENDING_PAYMENT` (contract 5a). The app reads it again on sign-in and page
  reload. Any `403 PREMIUM_REQUIRED` makes the frontend reload its status, so a tab left open past expiry switches to
  Standard on its next Premium call. The in-app "Premium activated" and "Premium expired" notices (§4.5) also arrive
  live through the notification channel.

---

## 5. Events

### 5.1 Request and response DTOs

```java
// GET /events, admin responses
record EventResponse(
    UUID eventId, long version, String name, String cityId, String timeZone, String location,
    Instant startsAt, Instant endsAt, String description, EventStatus status,
    Boolean isFavorite                // GET /events only; null in admin responses
) {}

record EventPage(List<EventResponse> items, String nextCursor, Long total) {}   // the contract's Page shape (total is always null here); not Spring Data's Page

// POST /events/{eventId}/favorite → 201 (200 when already a favourite)
record FavoriteResponse(UUID favoriteId, UUID eventId, Instant favoritedAt, Instant notifyAt) {}

// POST /admin/events
record CreateEventRequest(
    @NotBlank String name, @NotBlank String cityId, @NotBlank String location,
    @NotNull Instant startsAt, @NotNull Instant endsAt, String description
) {}

// PUT /admin/events/{eventId}: only the fields being changed, plus version
record UpdateEventRequest(
    @NotNull Long version, String name, String cityId, String location,
    Instant startsAt, Instant endsAt, String description, EventStatus status
) {}

enum EventStatus { PUBLISHED, CANCELLED }
```

### 5.2 Internal API (used by the controllers)

```java
interface EventInternalApi {
    EventPage listPublished(UUID customerId, String cityId, Instant from, String cursor);
    EventPage listFavorites(UUID customerId, String cursor);
    SavedFavorite favorite(UUID customerId, UUID eventId);      // the favourite, and whether it is new (201 or 200)
    void unfavorite(UUID customerId, UUID eventId);             // no favourite → still 204

    EventResponse create(UUID adminAccountId, CreateEventRequest request);
    EventResponse update(UUID eventId, UpdateEventRequest request);
}
```

### 5.3 Rules

| Rule | Where it comes from |
|---|---|
| List, favourite and the favourites list need **active Premium** → else `403 PREMIUM_REQUIRED` (checked with `PremiumApi.isActivePremium`) | 5b, CP-EVENT-M01 |
| Unfavourite does **not** need Premium, so a page opened before Premium ended can still remove a favourite instead of failing with 403. Standard customers have no favourites screen, and the reminder job re-checks Premium at send time (E3), so old favourites cause no reminders | proposal |
| The list shows `PUBLISHED` events that have not ended yet, soonest first: `from` is compared with `endsAt` (`endsAt > from`; default: now), so an ongoing event stays listed and can be favourited, and an ended one drops off | 5b, CP-EVENT-U03; agreed in #64 (question 9) |
| Favouriting twice returns the existing favourite (200) | 5b |
| Favouriting an unknown or cancelled event → `404 EVENT_NOT_FOUND` (only a stale tab or a hand-made call can do this) | to add to the contract (contract-sync) |
| Admin update: a stale `version` → `409 VERSION_CONFLICT`; a changed `startsAt` recomputes `notify_at` of unsent favourites; `CANCELLED` events are never deleted | 5b, E2 |

### 5.4 `notify_at`: worked out when the customer favourites

`POST /events/{eventId}/favorite` returns `notifyAt`, so it is worked out in the Events part, as a small pure class
that is easy to test with the SRS examples:

```java
final class NotifyAtCalculator {
    // max(favoritedAt, 00:00 in zone on (local start date − 2 calendar months − 1 day))
    static Instant notifyAt(Instant startsAt, ZoneId zone, Instant favoritedAt) { … }
}
```

- 12 April 2027 (Hồ Chí Minh time) → 00:00 on **11 Feb** → `2027-02-10T17:00:00Z`. A favourite on 15 Feb → now.
- Month ends: 30 April → `minusMonths(2)` gives 28 Feb (clamped) → minus 1 day → **27 Feb** (decision E2).
- The time zone comes from the **Search** module's city list through its external API:
  `search.api.SearchApi.timeZoneOf(String cityId) → ZoneId` (the "City time zone" line on the container diagram; open
  question 5). `SearchApi` is on the agreed interface list (naming audit, 15 Dec).
- `scheduled_event_version` = the event's version when `notify_at` was worked out.

### 5.5 External API: `EventApi` (what the Reminder scheduler calls)

The **Reminder scheduler** (the M1 Events component; class `ReminderScheduler`, built by Nhật Anh in #136) claims due
favourites and re-checks them at send time (decision E3). It goes through this API, never through the repositories.
Three calls go through `EventApi`: `claimDueFavorites` and `markNotified` (the scheduler), and `findNotifiable`
(Notifications, below).

```java
interface EventApi {
    // notified_at is null, notify_at <= now, not claimed, event PUBLISHED and not over; claims them for 5 minutes
    List<DueFavorite> claimDueFavorites(Instant now, int limit);
    void markNotified(UUID favoriteId, Instant notifiedAt);        // only while the favourite is still claimed
}

// External DTO: everything the job needs to decide and to build event.favorited
record DueFavorite(
    UUID favoriteId, UUID customerId, UUID eventId, String cityId,
    Instant startsAt, Instant endsAt, EventStatus status,
    long eventVersion, long scheduledEventVersion
) {}
```

**The claim (#136, agreed with Edward on 27 Dec).** `claimDueFavorites` sets `event_favorite.claimed_until` to 5 minutes
from now, in the same transaction that finds the rows (`FOR UPDATE … SKIP LOCKED`). So two copies of the backend never
take the same favourite, and a crash after the claim doesn't lose the reminder: it is free again after 5 minutes. An
admin edit clears the claim.

**One round of the job,** every 10 seconds, at most 50 favourites:

1. `claimDueFavorites`.
2. For each one, `findNotifiable` (below) checks everything again: Premium, the favourite, `PUBLISHED`, not over. The
   event's version must be the claimed one; after an edit the favourite waits for a later round.
3. `EventFavoritedSender.send`, then `markNotified`. If `send` throws, nothing is marked and the favourite is tried
   again when its claim ends.

```java
// in eventnotification.api; the Kafka sender is #132
interface EventFavoritedSender {
    void send(DueFavorite favorite);   // returns once the broker has stored it; throws when it couldn't
}
```

- `notified_at` means: Kafka has stored our request. PP's answer, and with it the notice, comes later.
- `markNotified` does nothing when an edit cleared the claim during the sending, so the reminder for the new time still
  goes out.
- Without a sender (Kafka off) the job claims nothing and the reminders wait. The sender is `EventMessages` (#132):
  it saves the request in `kafka_request` (kept, sent again for about an hour), waits for the broker and closes the
  request when PP's `event.notification` comes on `cp.events`, which it hands to `NotificationApi.notifyEventSuggestion`.
- A customer whose Premium has ended gets no reminder. The favourite stays unsent, so it goes out if they buy Premium
  again before the event is over. Until then the job claims it again every 5 minutes, on purpose.
- `cp.events.reminders=false` switches the job off.

**For Notifications (#35, PR #62, open question 3):** PP's event suggestion comes back later, and the notice is pushed
later still. Nhật Anh's module asks again at both moments, through the same API:

```java
// in EventApi
// Empty when the favourite is gone, Premium is inactive, the event is cancelled or over,
// or its version changed since notify_at was worked out (decision E3).
// Locks the event and the favourite until the caller's transaction ends (#111): call it inside the
// transaction that saves the notice, so an admin edit or a removal waits until the notice is committed.
Optional<NotifiableFavorite> findNotifiable(UUID favoriteId, Instant now);

record NotifiableFavorite(
    UUID favoriteId, UUID customerId, UUID eventId, long eventVersion,
    String name, String cityId, String location, Instant startsAt
) {}
```

- It changes no data, and the Premium check inside it goes through `PremiumApi`, so Notifications never needs Premium
  rules of its own.
- **Empty** means "do not notify". A failure (for example the database is down) is thrown as an error, never returned
  as empty, so the caller retries instead of dropping the notice.

---

## 6. Tests planned with the code

- `NotifyAtCalculator`: the SRS example (12 Apr → 11 Feb), favourite after the mark (→ now), the 30 April month end,
  and an Australian city across a daylight-saving change.
- `PremiumService`: same key → same purchase; a second key while pending → 409; a second key after a `502`, once the
  pending purchase is 35 minutes old → it is marked `FAILED` and the new purchase starts; a second key while an opened
  page's result is still unknown (paid at minute 29, webhook at minute 36) → 409; `activate` twice → one PAID
  period; renewal starts at the end of the current period; tier at the exact `ends_at` instant is STANDARD.
- `EventService` list: an event that has started but not ended is listed; one ending exactly at `from` is not.
- Controllers (`@WebMvcTest`): JSON field names match the contract; `403 PREMIUM_REQUIRED`; `409 VERSION_CONFLICT`.

---

## 7. Open questions

| # | Question | Ask | Proposal |
|---|---|---|---|
| 1 | Who builds the admin event endpoints? Sprint planning #2 gives Edward "the simple part" (status, favourites, list) | Ngọc Tài | **Decided 13 Dec:** Edward builds them too: they share the `Event` shape and service, and the frontend admin page needs them |
| 2 | Card #34 asks for a **favourites list**, but the contract has no such endpoint; `GET /events` only marks `isFavorite` | Ngọc Tài | **Decided 13 Dec:** add `GET /events/favorites` (same `PageResponse<EventResponse>`), since favourites can span cities; added to the Internal contract in the contract-sync |
| 3 | Premium expiry notice (CP-SUB-S02). Expiry itself needs nothing: Premium is derived from the paid period (D8), so the customer becomes Standard by themselves. But the "Premium expiring" email needs something to trigger it | Ngọc Tài (Background jobs), Nhật Anh (#35) | **Decided 13 Dec:** required by the SRS evidence. Ngọc Tài's daily job, sent on the day Premium ends, no earlier reminder (§4.3, §4.5); new column `expiry_notified_at` |
| 4 | `GET /subscriptions/me` after expiry: the contract says `activeTo` is null when not Premium, but the frontend shows "Expired on [date]" | Ngọc Tài | **Accepted 13 Dec:** return the last period's `activeFrom` / `activeTo` with `membershipTier: STANDARD`; the contract wording becomes "null when never Premium" (contract-sync) |
| 5 | Search's external API must give a city's time zone; nobody owns the Search backend in sprint planning #2 | Ngọc Tài | **Accepted 13 Dec:** the time zone comes from CP's city copy (synced from PP, decision B1); Ngọc Tài provides `timeZoneOf(cityId) → ZoneId` with the city sync; until then a stub **of `SearchApi`, inside the Search module**, reads the `city` table, so Events never reads Search's table |
