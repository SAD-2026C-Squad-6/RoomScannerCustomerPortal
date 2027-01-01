# Notifications module: interface and DTOs (#35)

**Card:** #35 · **Owner:** Nhật Anh · **Reviewer:** Kiếm Minh
**Sources:** API contract Internal §9a; BE component docs (Events & notifications, decisions E3 – E8); data dictionary §8
and §11; Shared ERD; Premium and events interface (PR #57); WebSocket plan (PR #51).
Prepared with AI assistance; design decisions by Nhật Anh.

This is the shape of the notification module before it is built: what the frontend calls, what other modules call, and
how a notice reaches the browser and the mailbox. Java is shown as signatures only.

---

## 1. Scope

| Part | Built by | In this card |
|---|---|---|
| Inbox: list, mark as read | Nhật Anh | ✅ |
| `NotificationApi`: what other modules call to tell a customer something | Nhật Anh | ✅ |
| Push to the browser: `/ws/notifications` | Kiếm Minh (#42) | the `NotificationPusher` interface and a version that only logs |
| Email through Mailtrap | Nhật Anh | the `EmailSender` interface and our two templates |
| Kafka consumer of `cp.events`, hourly Premium job, job runner | Ngọc Tài | what they call |
| Events, favourites, Premium status | Edward (#34) | what we need from them (§8) |

---

## 2. Rules and packages

The rules in [#34 §2](34-premium-events-interface.md) apply here too: layers, interfaces between modules, DTOs, the
customer from the token, errors, Java style.

```
com.roomscanner.cp.eventnotification          ← shared with Edward's Event… classes (#34)
  ├─ api/          NotificationApi, NotificationPusher, NotificationPushEligibility + external DTOs
  │                ← the only door for other modules
  ├─ controller/   NotificationController
  ├─ service/      NotificationService, NotificationInternalApi, NotificationPushEligibilityService,
  │                NotificationEmailComposer, NotificationLoggingPusher
  ├─ repository/   NotificationRepository + entities
  └─ dto/          internal DTOs
com.roomscanner.cp.shared.email   EmailSender, EmailTemplate, MailtrapEmailSender
```

The module and folders follow the 15 Dec package rule (team notes, "Backend package rule"; card #26): Events and
notifications are one M1 module, `eventnotification`. My classes start with `Notification…` and Edward's with
`Event…`, so we never edit the same files; in the shared `api/` folder each interface is its own file.

---

## 3. Endpoints

| Endpoint | Who may call | Answer |
|---|---|---|
| `GET /notifications?unreadOnly=&cursor=` | signed in | 200, a page of notifications |
| `POST /notifications/{notificationId}/read` | signed in, own notices only | 204 |

- **Order:** newest first, by `created_at` then `notification_id`, so two notices saved at the same moment keep a fixed
  order. 20 per page. The cursor is opaque to the frontend.
- **`unreadOnly`** is `false` when it is missing. `total` counts what the filter matches, so with `unreadOnly=true` it is
  the number on the bell.
- **Mark as read** twice still answers 204 and keeps the first `readAt`.
- **Unknown notice, or another customer's:** `404 NOTIFICATION_NOT_FOUND` for both, so nobody can find out which ids
  exist. The same answer for a notice that is hidden (§7) or that is an email row.

### 3.1 DTOs (the contract's JSON)

```java
record NotificationView(
    UUID notificationId, NotificationKind kind, String title, String body,
    Instant createdAt,
    Instant readAt,                                    // null while unread, and always sent
    @JsonInclude(NON_NULL) EventInfo event,            // EVENT only
    @JsonInclude(NON_NULL) List<SuggestedProvider> suggestions,   // EVENT only, 0 to 2
    @JsonInclude(NON_NULL) String searchLink,          // EVENT only: /search?cityId=…
    @JsonInclude(NON_NULL) BookingInfo booking,        // BOOKING only
    @JsonInclude(NON_NULL) SubscriptionInfo subscription   // SUBSCRIPTION only
) {}

record EventInfo(UUID eventId, String name, String cityId, String location, Instant startsAt) {}
record SuggestedProvider(
    UUID providerId, String name, String logoUrl, ProviderType type,
    BigDecimal overallRating,                          // null = no ratings yet
    Money pricePerNight, String roomName, RoomType roomType
) {}
record BookingInfo(
    UUID orderId, String bookingRef,                   // bookingRef is null when a paid order was rejected
    BookingStatus bookingStatus, PayoutStatus returnPayoutStatus,  // null when no money goes back
    String cancellationStatus                          // REJECTED = PP refused the cancellation, otherwise null (23 Dec)
) {}
record SubscriptionInfo(LocalDate activeTo) {}

enum NotificationKind { EVENT, BOOKING, SUBSCRIPTION }
enum BookingStatus { PENDING_APPROVAL, CONFIRMED, CANCELLED, REJECTED }
enum PayoutStatus { PENDING, SUCCEEDED, FAILED }
```

- The list is a `NotificationPage` (`items`, `nextCursor`, `total`).
- `NotificationView` is in `api/`, because the same object is sent by `GET /notifications` and by the socket (§5). A
  pushed notice and a listed notice can then never look different.
- `Money`, `ProviderType` and `RoomType` are shared types with the codes of the contract.
- `title` and `body` are plain text. The frontend never renders them as HTML.

### 3.2 Internal API (used by the controller)

```java
interface NotificationInternalApi {
    NotificationPage list(UUID customerId, boolean unreadOnly, String cursor);
    void markRead(UUID customerId, UUID notificationId);
}
```

---

## 4. `NotificationApi`: what other modules call

```java
interface NotificationApi {
    void notifyBookingOutcome(BookingNotice notice);           // Booking & payment
    void notifyCancellationRefused(CancellationRefusedNotice notice);   // Booking & payment (#120)
    void notifyEventSuggestion(EventSuggestionNotice notice);  // the cp.events consumer
    void notifyPremiumActivated(UUID customerId, UUID subscriptionId, LocalDate activeTo);   // Premium
    void notifyPremiumExpired(UUID customerId, UUID subscriptionId, LocalDate activeTo);     // the hourly job
    void deliverPending(int limit);                            // the job runner, every few seconds (decision E4)
}

record BookingNotice(
    UUID customerId, UUID orderId, long version,               // PP's version of this outcome
    BookingNoticeType type, String bookingRef,
    BookingStatus bookingStatus, PayoutStatus returnPayoutStatus,
    String hotelName, String roomName, LocalDate checkIn, LocalDate checkOut,
    int quantity, Money total                                  // for the text and the confirmation email
) {}
enum BookingNoticeType { CONFIRMED, CANCELLED, REJECTED, PAYOUT_SUCCEEDED, PAYOUT_FAILED }

record CancellationRefusedNotice(
    UUID customerId, UUID orderId, UUID commandId,             // commandId: the cancel request PP refused
    String bookingRef, BookingStatus bookingStatus, String hotelName   // the booking keeps its status
) {}

record EventSuggestionNotice(
    UUID favoriteId, long eventVersion,                        // both from our own request, not from PP's answer
    List<SuggestedProvider> providers                          // 0 to 2
) {}
```

| Call | In-app | Email | Event part of `dedupe_key` |
|---|---|---|---|
| Booking `CONFIRMED` | ✅ | ✅ CP-MONEY-S01 | `BOOKING:{orderId}:{version}` |
| Booking `CANCELLED`, `REJECTED` | ✅ CP-MONEY-M02 | no | `BOOKING:{orderId}:{version}` |
| Booking `PAYOUT_SUCCEEDED`, `PAYOUT_FAILED` | ✅ CP-MONEY-M02 | no | `PAYOUT:{orderId}:{version}` (#120) |
| Cancellation refused by PP | ✅ CP-MONEY-M02 | no | `CANCEL_REFUSED:{commandId}` |
| Event suggestion | ✅ CP-EVENT-M03, U02 | no (decision E7) | `EVENT:{favoriteId}:{eventVersion}` |
| Premium activated | ✅ | no | `PREMIUM_ACTIVATED:{subscriptionId}` |
| Premium expired | ✅ | ✅ CP-SUB-S02 | `PREMIUM_EXPIRED:{subscriptionId}` |

- **The full `dedupe_key`** is `{customerId}:{channel}:` + the event part above (e.g.
  `…:IN_APP:BOOKING:{orderId}:{version}`), as in the data dictionary (#59): customer + channel + a stable event identity.
  So one unique index on `dedupe_key` covers the in-app row and the email row separately.
- **Why `subscriptionId`** (also in #34 §4.5): the `notification` table needs exactly one of event, order or
  subscription, so the notice can't be saved without it.
- **Why `version` and not `outcomeId`:** when the customer cancels, PP answers directly and there is no `outcomeId`.
  The version is always there, and PP never repeats one for the same order. The booking and the money have separate keys,
  because PP's answer to a cancellation can carry both under one version. The seed's payout notice (N8) keeps the old key.
- **Why `commandId` for a refused cancellation:** a refusal brings no new version, and the version we have belongs to the
  confirmation notice. The customer may ask again, and a second refusal is a second notice.
- **No notice for a payout that is only `PENDING`:** the cancellation notice already says the money is on its way.
- **Event suggestions:** PP's message doesn't say which customer it is for. The consumer finds the favourite from the
  `correlationId` of our own request. The customer and the event then come from our database, never from PP's message
  (`kafka_request.aggregate_key`, §8). An empty provider list still creates a notice.
- **A late answer is dropped.** The event can be moved while we wait for PP: version 1 was asked, the event is now
  version 2, and then the answer for version 1 arrives. We compare the `eventVersion` of the request with the event's
  version now (`findNotifiable`, §8). Not the same: no notice is saved, so the `dedupe_key` of version 2 stays free and
  its own answer still creates the notice.

---

## 5. `NotificationPusher`: to the browser

```java
interface NotificationPusher {          // implemented by Request handling (#42)
    PushResult pushToCustomer(UUID customerId, NotificationView notice);
}
enum PushResult { ACCEPTED, OFFLINE, RETRY }
```

- `ACCEPTED`: at least one open socket of this customer took the notice into its queue. It doesn't prove that the customer
  saw it.
- `OFFLINE`: no open socket. Nothing more to do, the notice is in the inbox.
- `RETRY`: a technical problem, no socket took it. Try again later (§7).
- **Until the WebSocket channel exists,** `NotificationLoggingPusher` logs the notice's id and kind, never its text, and
  answers `OFFLINE`. It is replaced by Minh's adapter.

### 5.1 May this customer still get it? `NotificationPushEligibility`

```java
interface NotificationPushEligibility {   // implemented here, by NotificationPushEligibilityService
    boolean mayPush(UUID customerId, UUID notificationId);   // throws when the check itself can't be done
}
```

An event notice can wait in a socket's queue. One check before the queue is therefore not enough: the customer may remove
the favourite while the notice waits. So the same question is asked twice, for event notices only:

| Answer | 1. Our worker, before the queue | 2. The socket adapter (#42), right before sending |
|---|---|---|
| `true` | Call `pushToCustomer` | Send the notice |
| `false` | Don't push, `delivery_status` = `SUPPRESSED` | Drop the notice |
| It throws (e.g. the database is down) | Try again later, like `RETRY` (§7) | Send nothing and close that socket with code 1011. The page connects again and loads the inbox |

- **The notice is never deleted.** It keeps its inbox row and `published_at`; §7 says when the inbox shows it.
- **After `ACCEPTED` the result doesn't change.** If the second check stops the notice, `delivery_status` stays `SENT`.
- **What it checks:** the notice belongs to this customer, and `findNotifiable` (§8) still returns its favourite with the
  same event version as the saved notice.
- **The rules stay in this module.** The socket adapter only asks; it doesn't know Premium, favourites or events.
- **Its own class:** it doesn't use `NotificationPusher` or `NotificationService`. Otherwise the adapter and our module would
  need each other at start-up, and Spring would stop.

---

## 6. `EmailSender`: to the mailbox

```java
interface EmailSender {                 // shared support, so Account can use it for the activation email
    void send(String to, EmailTemplate template, Map<String, String> data);   // throws when it can't be sent
}
enum EmailTemplate { BOOKING_CONFIRMED, PREMIUM_EXPIRED }
```

| Template | Data |
|---|---|
| `BOOKING_CONFIRMED` | hotel, room, check-in, check-out, number of rooms, total, booking reference |
| `PREMIUM_EXPIRED` | the date Premium ended, link to the Premium page |

- `MailtrapEmailSender` uses Spring Mail. Host, port, user and password come from environment variables, never from Git.
- The address is read when the email is sent, through `AccountApi` (§8). It is not stored in our tables and never logged.
- **No address:** the row is `FAILED` at once, because trying again doesn't help. **Account can't answer:** try again (§7).
- **The activation email:** Account puts it in our outbox through `ActivationQueueApi` (`ACCOUNT_ACTIVATION`, #159), and our worker sends it with
  Account's own template.

---

## 7. Save first, send after

1. **Save, in the caller's transaction.** One `notification` row per channel, up to 2 `notification_suggestion` rows,
   and one `core_outbox` row per `notification` row (`SEND_IN_APP` or `SEND_EMAIL`). If the booking update is rolled
   back, the notice is too. In-app rows get `published_at` here; it stays null for email rows.
2. **Send, after the commit.** `deliverPending` takes the outbox rows that are due and calls the pusher or the email
   sender. Nothing is sent inside the caller's transaction.
3. **Retry** as in the WebSocket plan: after 1, 5, 15 and 60 seconds. After the fifth failure the row is `FAILED` and
   kept. The notice stays in the inbox. A failed attempt is saved in a new transaction, after the failed one is undone;
   saved in the same one, it would be lost and the notice tried forever.

| `delivery_status` | Meaning |
|---|---|
| `PENDING` | waiting to be sent |
| `SENT` | the push was accepted (§5.1) or the customer was offline; or the email was sent |
| `FAILED` | five failures, or no email address |
| `SUPPRESSED` | an event notice the customer may no longer get, so it was not pushed |

- **Two rows, so two results:** a failed email never blocks the in-app notice.
- **The same notice twice:** the insert uses `ON CONFLICT (dedupe_key) DO NOTHING`. A normal insert would fail, and
  PostgreSQL would then cancel the whole booking update. If the row already exists, its suggestions and its `core_outbox`
  row are skipped too.
- **A crash between sending and saving the result** can send a notice twice. The frontend ignores a repeated
  `notificationId`. A second email is possible but rare.

### Who sees what

The list, `total` and mark as read all use the same condition: the customer's own rows, channel `IN_APP`,
`published_at` set. Event notices are also **hidden while Premium is inactive** and come back when the customer renews
(proposed in PR #51, accepted here). Booking and membership notices are always visible.

---

## 8. What this module needs from others

```java
// EventApi (Edward): empty when the favourite is gone, Premium is inactive, the event is cancelled or over,
// or its version changed (decision E3)
Optional<NotifiableFavorite> findNotifiable(UUID favoriteId, Instant now);
record NotifiableFavorite(
    UUID favoriteId, UUID customerId, UUID eventId, long eventVersion,
    String name, String cityId, String location, Instant startsAt
) {}

// account.api.AccountApi (Kiếm Minh), on the agreed interface list (naming audit, 15 Dec): for the two emails
Optional<String> emailOf(UUID customerId);   // empty = no address; throws when Account can't answer

// PremiumApi (Edward): already in #34 §4.3, for the inbox condition in §7
boolean isActivePremium(UUID customerId, Instant at);
```

- `findNotifiable` is called when the suggestion arrives, and again by `mayPush` (§5.1). When the suggestion arrives, the
  result must have the `eventVersion` of the request. Empty or another version: no notice is saved.
- **The `cp.events` consumer (Ngọc Tài)** finds our request by `correlationId` and gives us its favourite and event version.
  Both are saved with the request before it is sent: `kafka_request.aggregate_key` = `<favoriteId>:<eventVersion>` (#59).
  PP's messages don't change.
- An **error** is not the same as empty: the message is then tried again later, not dropped.

**Changes for other documents** (not made in this PR):

| Document | Change | Where |
|---|---|---|
| Internal contract §9a | `404 NOTIFICATION_NOT_FOUND`; 20 per page; what `total` counts | #59 |
| Data dictionary §8, §11 | `published_at`; `dedupe_key` as in §4; `content_snapshot` also keeps the event, booking or subscription details of §3.1; the index `(customer_id, created_at DESC, notification_id DESC)`; `kafka_request.aggregate_key` | #59 |
| BE component diagram | the event suggestion arrives through `NotificationApi` | Ngọc Tài, with the other diagram updates |

---

## 9. Tests planned with the code

- **Inbox:** another customer's notice → 404; mark as read twice keeps the first `readAt`; event notices disappear when
  Premium ends and come back after a renewal; two notices with the same time are never skipped between pages.
- **Saving:** the same outcome twice → one notice, and the booking update still succeeds; a rollback leaves no notice.
- **Event suggestions:** the same answer twice, with two suggestions → one notice, two suggestion rows, one `core_outbox`
  row. A late answer for version 1 after the event became version 2 → no notice, and the answer for version 2 still
  creates one. The same when the event changes at the moment the notice is saved.
- **Push check (§5.1):** the favourite is removed while the notice waits in the queue → nothing is sent, the notice keeps
  its inbox row. The check fails before the queue → tried again. It fails after the queue → nothing is sent, and only that
  socket is closed with 1011.
- **Sending:** customer offline → `SENT` and in the inbox; the email fails → the in-app notice is not affected; five
  failures → `FAILED`; no email address → `FAILED` at once; Account can't answer → tried again.
- **JSON:** field names match the contract; `readAt: null` is sent; fields of other kinds are left out.

---

## 10. Decisions

The questions of the first version, with their answers.

| # | Question | Decision | By |
|---|---|---|---|
| 1 | The Premium calls had no subscription id | `subscriptionId` is in both calls (§4) | Edward, #57 |
| 2 | Who finds the favourite behind PP's event message? | The `cp.events` consumer, from our saved request (§8) | Follows the dictionary draft in #59 |
| 3 | A check for "may this customer still get this notice?" | `EventApi.findNotifiable` (§8) | Edward, #57 |
| 4 | Which module gives the customer's email address? | `AccountApi.emailOf` (§8) | Kiếm Minh, Ngọc Tài |
| 5 | When is `published_at` set? | When the in-app notice is saved (§7) | Kiếm Minh |
| 6 | `dedupe_key` without an `outcomeId` | Customer, channel, then order id and PP's `version` (§4) | Ngọc Tài |
| 7 | Where are the details of a notice kept? | In `content_snapshot` | Dictionary draft in #59 |
| 8 | The error for an unknown notice | `404 NOTIFICATION_NOT_FOUND` (§3) | Kiếm Minh |
| 9 | Module and folder names | `eventnotification` with the five folders (§2) | Ngọc Tài |
| 10 | A second check right before an event notice is sent | `NotificationPushEligibility.mayPush` (§5.1) | Ngọc Tài, proposed by Kiếm Minh |
