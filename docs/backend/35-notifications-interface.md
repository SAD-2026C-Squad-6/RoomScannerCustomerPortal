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
| Kafka consumer of `cp.events`, daily Premium job, job runner | Ngọc Tài | what they call |
| Events, favourites, Premium status | Edward (#34) | what we need from them (§8) |

---

## 2. Rules and packages

The rules in [#34 §2](34-premium-events-interface.md) apply here too: layers, interfaces between modules, DTOs, the
customer from the token, errors, Java style.

```
com.roomscanner.cp.eventnotification          ← shared with Edward's Event… classes (#34)
  ├─ api/          NotificationApi, NotificationPusher + external DTOs   ← the only door for other modules
  ├─ controller/   NotificationController
  ├─ service/      NotificationService, NotificationInternalApi, NotificationEmailComposer, NotificationLoggingPusher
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
  exist (open question 8).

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
    BookingStatus bookingStatus, PayoutStatus returnPayoutStatus   // null when no money goes back
) {}
record SubscriptionInfo(LocalDate activeTo) {}

enum NotificationKind { EVENT, BOOKING, SUBSCRIPTION }
enum BookingStatus { PENDING_APPROVAL, CONFIRMED, CANCELLED, REJECTED }
enum PayoutStatus { PENDING, SUCCEEDED, FAILED }
```

- The list uses the shared `PageResponse<NotificationView>` from #34 §5.1.
- `NotificationView` is in `api/`, because the same object is sent by `GET /notifications` and by the socket (§5). A
  pushed notice and a listed notice can then never look different.
- `Money`, `ProviderType` and `RoomType` are shared types with the codes of the contract.
- `title` and `body` are plain text. The frontend never renders them as HTML.

### 3.2 Internal API (used by the controller)

```java
interface NotificationInternalApi {
    PageResponse<NotificationView> list(UUID customerId, boolean unreadOnly, String cursor);
    void markRead(UUID customerId, UUID notificationId);
}
```

---

## 4. `NotificationApi`: what other modules call

```java
interface NotificationApi {
    void notifyBookingOutcome(BookingNotice notice);           // Booking & payment
    void notifyEventSuggestion(EventSuggestionNotice notice);  // the cp.events consumer
    void notifyPremiumActivated(UUID customerId, UUID subscriptionId, LocalDate activeTo);   // Premium
    void notifyPremiumExpired(UUID customerId, UUID subscriptionId, LocalDate activeTo);     // the daily job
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

record EventSuggestionNotice(UUID favoriteId, List<SuggestedProvider> providers) {}   // 0 to 2
```

| Call | In-app | Email | Event part of `dedupe_key` |
|---|---|---|---|
| Booking `CONFIRMED` | ✅ | ✅ CP-MONEY-S01 | `BOOKING:{orderId}:{version}` |
| Booking `CANCELLED`, `REJECTED`, `PAYOUT_SUCCEEDED`, `PAYOUT_FAILED` | ✅ CP-MONEY-M02 | no | `BOOKING:{orderId}:{version}` |
| Event suggestion | ✅ CP-EVENT-M03, U02 | no (decision E7) | `EVENT:{favoriteId}:{eventVersion}` |
| Premium activated | ✅ | no | `PREMIUM_ACTIVATED:{subscriptionId}` |
| Premium expired | ✅ | ✅ CP-SUB-S02 | `PREMIUM_EXPIRED:{subscriptionId}` |

- **The full `dedupe_key`** is `{customerId}:{channel}:` + the event part above (e.g.
  `…:IN_APP:BOOKING:{orderId}:{version}`), as in the data dictionary (#59): customer + channel + a stable event identity.
  So one unique index on `dedupe_key` covers the in-app row and the email row separately.
- **`subscriptionId` is new** compared with #34 §4.5. The `notification` table needs exactly one of event, order or
  subscription, so the notice can't be saved without it (open question 1).
- **Why `version` and not `outcomeId`:** when the customer cancels, PP answers directly and there is no `outcomeId`.
  The version is always there, and PP never repeats one for the same order (open question 6).
- **No notice for a payout that is only `PENDING`:** the cancellation notice already says the money is on its way.
- **Event suggestions:** PP's message doesn't say which customer it is for. The consumer finds the favourite from the
  `correlationId` of our own request. The customer and the event then come from our database, never from PP's message
  (open question 2). An empty provider list still creates a notice.

---

## 5. `NotificationPusher`: to the browser

```java
interface NotificationPusher {          // implemented by Request handling (#42)
    PushResult pushToCustomer(UUID customerId, NotificationView notice);
}
enum PushResult { ACCEPTED, OFFLINE, RETRY }
```

- `ACCEPTED`: handed to at least one open socket. It doesn't prove that the customer saw it.
- `OFFLINE`: no open socket. Nothing more to do, the notice is in the inbox.
- `RETRY`: a technical problem, try again later (§7).
- **We check, the socket sends.** For an event notice, the module asks again whether the customer may still get it (§8)
  right before the push. The socket part never needs Premium or event rules.
- **Until the WebSocket channel exists,** `NotificationLoggingPusher` logs the notice's id and kind, never its text, and
  answers `OFFLINE`. It is replaced by Minh's adapter.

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
- The address is read when the email is sent, through `AccountApi` (§8), so it is not stored in our tables.

---

## 7. Save first, send after

1. **Save, in the caller's transaction.** One `notification` row per channel, up to 2 `notification_suggestion` rows,
   and one `core_outbox` row per `notification` row (`SEND_IN_APP` or `SEND_EMAIL`). If the booking update is rolled
   back, the notice is too. In-app rows get `published_at` here (open question 5).
2. **Send, after the commit.** `deliverPending` takes the outbox rows that are due and calls the pusher or the email
   sender. Nothing is sent inside the caller's transaction.
3. **Retry** as in the WebSocket plan: after 1, 5, 15 and 60 seconds. After the fifth failure the row is `FAILED` and
   kept. The notice stays in the inbox.

| `delivery_status` | Meaning |
|---|---|
| `PENDING` | waiting to be sent |
| `SENT` | the push was accepted or the customer was offline; or the email was sent |
| `FAILED` | five failures |
| `SUPPRESSED` | an event notice the customer may no longer get, so it was not pushed |

- **Two rows, so two results:** a failed email never blocks the in-app notice.
- **The same notice twice:** the insert uses `ON CONFLICT (dedupe_key) DO NOTHING`. A normal insert would fail, and
  PostgreSQL would then cancel the whole booking update.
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
String emailOf(UUID customerId);

// PremiumApi (Edward): already in #34 §4.3, for the inbox condition in §7
boolean isActivePremium(UUID customerId, Instant at);
```

- `findNotifiable` is called when the suggestion arrives and again right before the push. Empty when it arrives → no
  notice is saved.
- An **error** is not the same as empty: the message is then tried again later, not dropped.

**Changes for other documents** (not made in this PR):

| Document | Change |
|---|---|
| Internal contract §9a | `404 NOTIFICATION_NOT_FOUND`; 20 per page; what `total` counts |
| Data dictionary §8 | `dedupe_key` as in §4; `content_snapshot` also keeps the event, booking or subscription details of §3.1, no new column; index `(customer_id, created_at DESC, notification_id DESC)` |
| BE component diagram | the event suggestion arrives through `NotificationApi` |

---

## 9. Tests planned with the code

- **Inbox:** another customer's notice → 404; mark as read twice keeps the first `readAt`; event notices disappear when
  Premium ends and come back after a renewal; two notices with the same time are never skipped between pages.
- **Saving:** the same outcome twice → one notice, and the booking update still succeeds; a rollback leaves no notice.
- **Sending:** customer offline → `SENT` and in the inbox; the email fails → the in-app notice is not affected; five
  failures → `FAILED`.
- **JSON:** field names match the contract; `readAt: null` is sent; fields of other kinds are left out.

---

## 10. Open questions

| # | Question | Ask | Proposal |
|---|---|---|---|
| 1 | The Premium calls in #34 have no subscription id, and the table needs one | Edward, Ngọc Tài | Add `subscriptionId`; `ExpiredPeriod` already has it |
| 2 | Who finds the favourite behind PP's event message? | Ngọc Tài | The consumer, from `correlationId` → `kafka_request`, then it passes `favoriteId` |
| 3 | `EventApi` has no check for "may this customer still get this notice?" | Edward | Add `findNotifiable` (§8) |
| 4 | Which module gives the customer's email address? | Kiếm Minh | `AccountApi.emailOf` (§8) |
| 5 | When is `published_at` set? PR #51 sets it later, in the delivery worker | Kiếm Minh | When the notice is saved: the check is done in the same transaction, and the inbox never waits for the worker |
| 6 | `dedupe_key` uses `outcomeId` in the data dictionary, but a cancellation by the customer has none | Ngọc Tài | Order id + PP's `version` (§4) |
| 7 | `content_snapshot` lists only title, body and link, but the inbox returns more | Ngọc Tài | Keep the details in the same JSON column |
| 8 | No error is agreed for marking an unknown notice as read | Kiếm Minh | `404 NOTIFICATION_NOT_FOUND`, added in the contract PR (#59) |
| 9 | Folder names: card #26 and #34 differ | Ngọc Tài | Card #26's names, plus `api/` |
