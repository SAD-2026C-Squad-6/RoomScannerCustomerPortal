# Booking outcomes, cancelling and money back (#120): design and plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Card:** #120 · **Owner:** Ngọc Tài · **Reviewers:** Kiếm Minh (backend), Nhật Anh (the new notice in his module) · **Due:** Mon 28 Dec
**Status:** D1 – D7 approved by Tài on 25 Dec, built the same day. §4 lists what was decided while building.

**Goal:** the customer sees what the provider decided, can cancel before the stay starts, and sees where the money is.

**Architecture:** a new Kafka listener reads Team 11's news, saves each message once and hands it to the booking module. Cancelling uses the same saved message and resend job as paying (PR #151). The booking module changes its own tables and calls `NotificationApi` in the same transaction.

**Tech stack:** Spring Boot 4.2, Java 25, Spring Kafka, `JdbcClient`, PostgreSQL and Kafka in Testcontainers, JUnit 5.

**Spec:** contract 7d and 7e (`Team12_API_Contract_External.md`), 7f, 7h and 7j (`Team12_API_Contract_Internal.md`), both in PR #116; `37-kafka-topics-freeze.md` §7 (PR #66); `35-notifications-interface.md` §4.

**Built on:** PR #151 (paid bookings) and PR #111 (notifications). It merges after both. **No new tables or columns.**

---

## 1. What happens

**The provider decides**
1. Team 11 sends `CONFIRMED`, `CANCELLED` or `REJECTED` on `booking.outcome`.
2. In one step we save the message, change the booking and save the notice. Then we tell Team 11 "recorded".
3. The customer sees the new status and a notice. `CONFIRMED` also sends the email.

**The customer cancels**
1. `POST /orders/{id}/cancel` checks the rules, saves the request and answers `202`. The booking shows "Cancellation requested".
2. The resend job sends `booking.cancel` to Team 11, like a paid booking.
3. **Cancelled:** the booking becomes `CANCELLED`, with a notice. **Refused:** the booking stays as it was, with a notice.

**The money comes back.** Team 11 sends `PENDING`, then `SUCCEEDED` or `FAILED` on `payout.status`. The customer sees it on the booking, and gets a notice for the last two.

## 2. Decisions (approved by Tài, 25 Dec)

| # | Decision | Why |
|---|---|---|
| **D1** | **One PR for the whole card, in two commits:** first the outcomes and money back, then cancelling. | Minh already has many PRs open. Two commits let him review it in two steps. |
| **D2** | **News that arrives before the answer to the booking counts at once.** The booking is saved from the news itself. | The two come on different topics, so the order isn't sure. Otherwise a confirmed booking could still show "waiting for the provider". |
| **D3** | **A refused cancellation is shown to the customer for all three refusal codes.** `NOT_FOUND` and `INVALID_REQUEST` also log an error for us. | Only `CANCELLATION_CLOSED` should happen. The other two mean the teams disagree about a booking, but the customer must still learn that it isn't cancelled. |
| **D4** | **If the provider cancels while the customer's request is open, the request is closed as done.** No "refused" notice. | The booking is cancelled, which is what the customer wanted. |
| **D5** | **News that doesn't fit our booking changes nothing.** It is set aside, answered with `INVALID_REQUEST`, and logged as an error. | Example: `CONFIRMED` for a booking that is already cancelled. A person must look at it. The contract has this rule for a repeated id with other data; we use it for every message that doesn't fit. |
| **D6** | **The stub plays the receptionist too:** it confirms after 10 s, accepts a cancellation, and returns the money 5 s later. | Then the Docker evidence for this card doesn't wait for the fake Provider Portal (#118). It knows only bookings made since it started, so cancelling a seeded booking is refused in stub mode. |
| **D7** | **The notice for a cancelled or refused booking says "Your money is on its way back" at once,** also when the payout message isn't there yet. | Team 11 agreed to return the money in these cases. Not for `NOT_FOUND` / `INVALID_REQUEST`: there both teams return it by hand. |

**Approaches considered** for reading the news

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Save the message and its effect together, then answer | If anything fails, nothing is saved, Team 11 sends it again, and we apply it then |
| B | Save the message first, apply it later with a job | Survives more errors, but adds a job and a delay, and Team 11 already resends for an hour |
| C | Apply it without saving the message | A repeat could send a second notice, and we couldn't answer "duplicate" |

## 3. Rules

**What each message does**

| Message | Booking | Notice |
|---|---|---|
| `CONFIRMED` | `CONFIRMED` | yes, and the email |
| `CANCELLED` | `CANCELLED`, with who and when; an open cancel request is closed | yes |
| `REJECTED` | order `REJECTED` with the reason, if it wasn't already | yes |
| Payout `PENDING` | money "on its way" | no |
| Payout `SUCCEEDED` / `FAILED` | money returned / failed, with the reason | yes |

**Repeats, order and wrong messages**
- Each `outcomeId` is saved once in `inbox_message`. The same id with the same data: answer `duplicate: true`, nothing changes.
- The booking and the payout each keep their own last `version`. A message whose version isn't higher is recorded and changes nothing. So a payout may arrive before its cancellation.
- **A payout can even arrive before we know the booking or the refusal it belongs to.** Then it waits in `inbox_message` with status `RECEIVED`, and Team 11 gets "recorded". Nothing is saved in `return_payout` and the customer sees nothing yet. As soon as the booking or the refusal is known, the waiting payouts are checked in the order of their `version`: the same booking number counts, or no number for a refused order. Any other one is set aside.
- A notice is sent only when the status really changes.
- Set aside (D5): a missing or wrong field; a field with a value that must be `null` for this status (`cancelledBy` only with `CANCELLED`, `rejectionReason` only with `REJECTED`); the same `outcomeId` with other data; another booking number or payment than ours; a payout with a booking number for a refused order, or without one for a booked order; a refusal with a booking number; a message on the topic of the other kind; an order nobody paid; `CONFIRMED` after `CANCELLED`; `REJECTED` for an accepted booking, or other booking news for a refused one; a payout without an amount, in another currency, or `SUCCEEDED` without `payoutRef`.
- An order we don't have: answered with `NOT_FOUND`, not saved.
- **How much comes back:** for a refused order exactly the amount paid (contract 7c), otherwise the payout is set aside. For a cancelled booking the provider decides, so any amount above 0 in the same currency counts.
- A failed payout followed by a new one gets a new row, so the history stays.

**When a customer may cancel:** checked in this order, with the order locked so a double click makes one request.

| Check | Otherwise |
|---|---|
| The reason, if given, has at most 500 characters | `400 VALIDATION_FAILED` |
| The order is theirs | `404 ORDER_NOT_FOUND` |
| Status `PENDING_APPROVAL` or `CONFIRMED`, and no other request is open | `409 NOT_CANCELLABLE` |
| Today, at the property, is before check-in | `409 CANCELLATION_WINDOW_CLOSED` |

**What the cancel request becomes**

| Team 11's answer | Request | Customer sees |
|---|---|---|
| Cancelled | `ACCEPTED` | `CANCELLED`, money on its way |
| `CANCELLATION_CLOSED`, `NOT_FOUND`, `INVALID_REQUEST` | `REJECTED` + code | the old status, "refused", and a notice |
| Nothing after 64 sends, an unknown code, or an answer that doesn't fit | `UNKNOWN`, error logged | "Cancellation requested"; a late answer still counts |

Only the first answer we can use counts for each request. So a repeated "refused" can't close a newer request. After a refusal the customer may ask again.

## 4. Decided while building

- **News before the booking answer (D2):** the order is first saved as booked, then the news is applied. A late first answer then changes nothing.
- **A refused order gets one notice,** when the `REJECTED` news comes. The refusal in the first answer only changes the status.
- **An answer to a cancellation that we can't use** (not readable, no `ok`, a number that isn't a whole number, doesn't fit, unknown code) stops the resends, because Team 11 would repeat it. The request stays open, and a later answer still counts. `backend/README.md` has the step to send it once more.
- **A payout that waited and then doesn't fit** (27 Dec, Minh's review) is set aside under its `outcomeId`, although Team 11 already got "recorded". So a person must tell them: a corrected message needs a new `outcomeId`.
- **After `SUCCEEDED` no other payout news fits:** it is set aside, also when only the amount is different (28 Dec, Minh's review). The same news again only raises the version. A new payout after a failed one is a new row and a new notice.
- **One transfer at a time** (28 Dec, Minh's review). While a transfer is `PENDING`, news with another `payoutRef` is set aside: the first one stays, and the customer hears nothing about the second. A number that comes later (`null`, then `tr_…`) belongs to the same transfer. After `FAILED` a new number is a new transfer, with its own row.
- **No transfer yet is `null`, never an empty text** (28 Dec, Minh's review). An empty or blank `payoutRef`, or one with a control character, is set aside for every status, before anything is saved or waits. Saved as a number, it would make the real transfer look like a second one, and the payout would stay `PENDING`.
- **What our database can't save is refused before the first save** (28 Dec, Minh's review). PostgreSQL has no zero character (`U+0000`), not in a text and not in `jsonb`, its keys have a maximum length, and it doesn't know the year 300000. Without this check the save failed ten times and Team 11 never got an answer. News with a zero character anywhere, an `outcomeId` or `payoutRef` longer than 512 characters (an emoji is one, since 30 Dec), or a time outside the years 1970 to 9999, is answered with `INVALID_REQUEST` and the field's name. It is set aside, with the zero character written out (`payload` is then `{"text": "…"}`), and a corrected message may use the same `outcomeId`. An answer to our own request with a zero character counts as unusable. An envelope whose ids can't be saved is only logged, like one without them.
- **A refusal has one reason** (28 Dec, Minh's review). The first answer and the `REJECTED` news must name the same one, because the reason decides who returns the money (7c). Another reason is set aside, and the customer hears nothing about the money until a person has asked Team 11. If the answer comes last, the first reason stays and an error is logged.
- **Money returned by hand has no payout** (28 Dec, Minh's review). After `NOT_FOUND` or `INVALID_REQUEST` both teams return it by hand (7c), so payout news for such an order is set aside, also when it came before the refusal. Nothing is saved and the customer gets no "Your money has been returned". A person checks it with Team 11.
- **A payout with an impossible booking number never waits** (28 Dec, Minh's review): it is set aside at once, so Team 11 can still correct it under the same `outcomeId`.
- **The payout notice names the amount that came back** and has its own key, `PAYOUT:{orderId}:{version}`: Team 11's answer to a cancellation can carry the cancellation and the payout under one version.
- **Names in `inbox_message`** (28 Dec, Minh's reviews): a message set aside is saved under `set-aside:` and its `messageId`, a used or waiting one under `outcome:` and its `outcomeId`, an answered rating question under `rating:` and its `messageId` (`rating-twice:` when it was refused for a field that is there twice), and the first `correlationId` and key of a rating question under `rating-ids:` and its `messageId`. So Team 11 can send a corrected message with the same `outcomeId`, whatever its ids look like. With a bare id on either side, a corrected message could get "already recorded" and nothing was changed.
- **News that says two things at once** (28 Dec, Minh's review), like `CONFIRMED` with a `rejectionReason` or a returned payout with a `failureReason`, is set aside. We never choose one of the two.
- **A booking number** has at most 64 characters, counted like PostgreSQL does (an emoji is one), and no control character. The same rule holds for the answer to `booking.create`.
- **Every field of contract 7e must be there** (28 Dec, Minh's review); one that has nothing to say is `null`. A field that is left out is a wrong message, also when it could be `null`.
- **The answer to a cancellation always says what happens to the money** (29 Dec, Minh's review). Contract 7d always has `returnPayout`; only its `payoutRef` and `failureReason` can be `null`, and since 30 Dec (Minh's next review) they can't be left out either, as in 7e: the reason of a failed payout would never come. An answer without it is unusable like the ones above: nothing is cancelled yet, and the complete answer under the same request still counts. Before, the half answer closed the request, and a failed payout in the complete one was never read.
- **A failed payout says why** (30 Dec, Minh's review; agreement G10). `FAILED` with a `failureReason` that is `null`, empty or only spaces is refused like the other news that doesn't fit, in the answer to a cancellation (7d) and in the payout news (7e). `payoutRef` may still be `null`. Saved without its reason, the payout would stay so: a corrected message has the same `version`, and we only read a newer one.
- **Known limit:** a cancel reason with a zero character (`\u0000`) gets a `500`, and nothing is saved. News with one is set aside and answered, see above.

**Checked on 25 Dec:** all 693 backend tests pass, and a real run over the local broker with a script that plays Team 11: confirm; the same news twice; a refused cancellation, then a second one; money back; the provider cancels, the payout fails and a new one works; news that doesn't fit; the backend killed between the cancel request and its answer; a refused order with the money back.

**Checked on 27 Dec** (with #149, #151 and Minh's points): all 923 backend tests pass together with `dev`, over Kafka also a payout that comes before its booking.

## Global Constraints

- Message key = `cpOrderId` for `booking.cancel`, `correlationId` for our answers on `cp.responses` (contract 7e); a resend is the same text.
- Our answer is sent after the commit. If that fails we only log it: Team 11 sends the message again.
- Nothing from the message body goes into the logs, only ids and codes. The customer's reason is never logged.
- `shared.partner` never imports a business module; the booking module uses only `eventnotification.api`.
- Commits: `feat(backend): #120 …`, only when Tài says so, without a co-author line.

## Review Focus

- `CONFIRMED` arrives late, after the cancellation → stays `CANCELLED`, no confirmation email (Task 2).
- The database fails while applying news → nothing is saved, no answer is sent, the next delivery is applied (Task 3).
- The payout arrives before the cancellation → both end up right (Task 2).
- Two clicks on Cancel at the same moment → one request, one message (Task 4).
- The property's day starts earlier or later than ours → the property's date decides (Task 4).

---

## Task 1: Combine the two branches

**Files:** `backend/pom.xml`, `application.yml`, `infra/docker-compose.yml` (keep both sides in all three).

- [x] Merge `feature/88-nhatanh-notifications-core` (#111) into this branch as its own commit.
- [x] Run all backend tests. Expected: all tests of both branches pass.

## Task 2: Apply an outcome and a payout

**Files:** create `shared/partner/BookingOutcomes.java`, `bookingpayment/service/OutcomeService.java`, `bookingpayment/repository/ReturnPayoutRepository.java`; change `BookingCommandRepository`.

**Produces**

```java
// shared.partner.BookingOutcomes, implemented by OutcomeService; must run inside the caller's transaction
boolean booking(BookingOutcome news);    // false: we don't have this order
boolean payout(PayoutOutcome news);      // false: we don't have this order
// both throw UnfitOutcomeException(field, issue) for news that must be set aside

record BookingOutcome(String outcomeId, String bookingRef, UUID cpOrderId, long version, String bookingStatus,
        String cancelledBy, String rejectionReason, String originalPaymentRef, Instant occurredAt)
record PayoutOutcome(String outcomeId, String bookingRef, UUID cpOrderId, long version, String originalPaymentRef,
        ReturnPayout returnPayout, Instant occurredAt)
record ReturnPayout(String payoutRef, String status, Money amount, String failureReason)
```

- [x] Tests (PostgreSQL): one per row of "What each message does"; an old version; payout before cancellation; news before the booking answer, then the answer; one per "set aside" case; the notice and its values, and no notice when the transaction rolls back.
- [x] Build it. Run the booking tests. Expected: PASS.

## Task 3: Read the news from Kafka and answer

**Files:** create `shared/partner/kafka/OutcomeMessages.java` (listener on `booking.outcome` and `payout.status`) and `PartnerInbox.java` (also for #126 and #132); change `PartnerMessages.failure` to name the wrong field.

- [x] Tests (PostgreSQL + Kafka with a pretend Team 11): the three contract examples of 7e, field by field; first `duplicate: false`, then `duplicate: true`; the same id with other data; an unknown order; a broken message doesn't block the next one; a database error, then the next delivery works.
- [x] Build it. Run the Kafka tests. Expected: PASS.

## Task 4: Cancel a booking

**Files:** create `bookingpayment/service/CancelService.java`, `dto/CancelOrderRequest.java`, `dto/CancelOrderResponse.java`; change `OrderController`, `PartnerClient`, `BookingReplies`, `BookingAnswers`, `BookingMessages`, `SavedRequests.KEPT`.

**Produces**

```java
// PartnerClient. Inside the caller's transaction, like sendBooking.
Optional<UUID> sendCancel(CancelRequest request);
record CancelRequest(String bookingRef, UUID cpOrderId, UUID customerId, String reason)
record CancelConfirmation(String bookingRef, String bookingStatus, String cancelledBy, Instant cancelledAt,
        String originalPaymentRef, long version, ReturnPayout returnPayout)

// BookingReplies, next to accepted / refused / unclear
boolean cancelled(UUID cpOrderId, CancelConfirmation answer);   // false: not usable, a later answer still counts
boolean cancelRefused(UUID cpOrderId, String code);              // the same
void cancelUnclear(UUID cpOrderId, String reason);
```

- [x] Tests: one per row of the two tables above; two requests at once; the property's date just before and after midnight; the message equals the contract's 7d example; a repeated refusal after a second request; a resend after a restart.
- [x] Build it. Run the booking and Kafka tests. Expected: PASS.

## Task 5: The notice for a refused cancellation

**Files (Nhật Anh's module):** `NotificationApi`, `NotificationService`, `NotificationTexts`, and a line in `35-notifications-interface.md` §4.

```java
// NotificationApi. One notice per cancel request, in-app only: key CANCEL_REFUSED:{commandId} (contract 7h).
void notifyCancellationRefused(CancellationRefusedNotice notice);
record CancellationRefusedNotice(UUID customerId, UUID orderId, UUID commandId, String bookingRef,
        BookingStatus bookingStatus, String hotelName)
```

- [x] Test: title "Your booking was not cancelled", `cancellationStatus: "REJECTED"`, the booking's own status; the same command twice gives one notice; the confirmed notice of the same booking stays.
- [x] Build it. Run the notification tests. Expected: PASS.

## Task 6: The stub, the documents and a real run

- [x] Test: in stub mode a paid booking becomes `CONFIRMED` after the delay; a cancelled one gets its money back; both delays are settings (`cp.partner.stub.confirm-after`, `cp.partner.stub.payout-after`).
- [x] `backend/README.md`: how to try it. `docs/team-notes.md`: the open items.
- [x] Contract (PR #116): the one-hour sentence says "a booking or a cancellation"; 7h names the 500 characters.
- [x] All tests, then a real run on the local broker: confirm; cancel; money back; provider cancels; refused cancellation; the same news twice; backend killed between cancel and answer.

**Not in this PR (frontend, small; in the team notes for Nhật Anh):** My Bookings (#89, Nhật Anh) doesn't read `cancellationStatus` yet. After a reload the "Request cancellation" button is back while a request is open (the backend then answers `409`), and a refusal shows only as a notice. The page should show "Cancellation requested" and "Cancellation refused" from that field.

**After this PR:** the run with the fake Provider Portal (#118, #119), then the joint test with Team 11 (#139).
