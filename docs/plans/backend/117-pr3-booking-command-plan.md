# Sending paid bookings to Team 11 (#117 part 3 = #79 part 3): design and plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Cards:** #117 and #79, last part · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh · **Due:** Mon 28 Dec
**Status:** D1 – D6 approved by Tài and built on 25 Dec. Minh's review of 25 Dec is worked in (26 Dec). Merged on 27 Dec (PR #151).

**Goal:** a paid booking always reaches Team 11 exactly once, also after a lost message or a restart, and the order shows their answer.

**Architecture:** the payment and the message to Team 11 are saved in one database transaction. The resend job from PR #149 is the only sender, so nothing is sent before the payment is safely saved. The reply is applied by the booking module through a small interface, and the stub uses that same interface.

**Tech stack:** Spring Boot 4.2, Java 25, Spring Kafka, `JdbcClient`, PostgreSQL and Kafka in Testcontainers, JUnit 5.

**Spec:** `Team12_API_Contract_External.md` "Resend and repeats", 7c and the error codes (contract lock 2, PR #116); `docs/plans/infra/37-kafka-topics-freeze.md` §7 (PR #66).

**Built on:** PR #150 (Stripe) and PR #149 (Kafka questions). It merges after both.

---

## 1. What happens

1. Stripe says "paid". In one step we save the payment, the paid order and the finished message for Team 11.
2. Within a second, the job sends the message on `pp.requests`.
3. Team 11 answers on `pp.responses`:
   - **Accepted:** we save their booking number. The customer sees `PENDING_APPROVAL`, until the receptionist decides.
   - **Refused** (for example, the last room is gone): the customer sees `REJECTED`.
   - **No answer:** we send the same message again, with the same ids, for about an hour. The customer sees `AWAITING_PP`.

## 2. Decisions (approved by Tài, 25 Dec)

| # | Decision | Why |
|---|---|---|
| **D1** | **This PR only creates bookings. Cancelling moves to #120.** | Both cards list "cancel". It belongs with outcomes and money back, and the sending part built here is reused for it. This PR stays small enough for Minh by 28 Dec. |
| **D2** | **The message is stored in one table, `kafka_request`.** | The design also puts its id in `core_outbox`. The saved message already contains both ids, so a second row adds nothing and could disagree with the first. The data dictionary and #37 need one changed sentence each. |
| **D3** | **"One hour" is counted in tries: 64 sends, about one hour of running.** | With a clock, a laptop that slept for two hours would give up on a paid booking the moment it wakes. Counting pauses while our backend is off, and while Kafka is down: only a message that Kafka has stored counts as a try. Team 11 recognises the order number, so a late message can't book twice. |
| **D4** | **After the hour, the order becomes `UNKNOWN` and an error is logged, but a late answer still counts.** | The customer has paid, so the real answer must win whenever it comes. Until then they keep seeing `AWAITING_PP`, and a person asks Team 11. |
| **D5** | **A refusal shows as `REJECTED` at once. The notice and the money back come with #120.** | Team 11 sends those separately, as an outcome and a payout. Telling the customer here too would give two notices for one event. |
| **D6** | **The stub answers bookings too.** | Without Kafka, the whole flow from search to `PENDING_APPROVAL` still works for everyone, with the same saving code. After a restart the stub has forgotten its quotes, so it refuses a booking whose quote is older than that. |

**Approaches considered**

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Save the message with the payment; only the job sends | Up to one second slower. One way to send, and a crash can't lose or invent a booking |
| B | Send right after saving, and use the job only for resends | A little faster, but two ways to send, and both must handle a crash |
| C | Send first, then save | A crash in between leaves Team 11 with a booking we know nothing about |

## 3. Rules

**When it is sent:** at once, then 6, 3 and 9 seconds after the previous send (the first gap is the 5 s wait plus 1 s), then every 60 seconds. After send 64 and one more minute without an answer, it stops. The job first takes a message for 30 seconds, then sends it, and counts the try only when Kafka has stored it. If the send fails, it tries again after 5 seconds; if the backend stops in between, the message is due again after those 30 seconds. Both cost a booking no try, and the ids stay the same. Questions (search, rooms, cities, quote) keep their rule: 4 sends, then dropped.

**What the order becomes**

| Situation | `booking_order` | `booking_command` | Customer sees |
|---|---|---|---|
| Paid, message saved | `SENT` | `SENT` | `AWAITING_PP` |
| Accepted | `ACCEPTED`, plus a `booking_mirror` row | `ACCEPTED` | `PENDING_APPROVAL` |
| `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH`, `QUOTE_EXPIRED` | `REJECTED` | `REJECTED` + code | `REJECTED` |
| `NOT_FOUND`, `INVALID_REQUEST` | `REJECTED` | `REJECTED` + code, error logged: money returned by hand | `REJECTED` |
| No answer after the last send | `UNKNOWN` | `UNKNOWN`, error logged | `AWAITING_PP` |
| Unknown error code, or an answer that doesn't fit | `UNKNOWN` | `UNKNOWN`, error logged | `AWAITING_PP` |

- An answer fits when `cpOrderId` and `paymentRef` are ours, `bookingRef` has 1 – 64 characters, `bookingStatus` is `PENDING_APPROVAL`, `version` is exactly 1 (with a higher number we would later ignore the real outcome) and `inventory.reserved` is the number of rooms the customer paid for. Both numbers are checked in the JSON itself (`AnswerCheck.booking`), before Jackson can turn `1.9` or `"1"` into 1.
- An answer that breaks the envelope or doesn't fit closes the request (`REPLIED`), and the order becomes `UNKNOWN`: asking again by itself would bring the same answer. A person asks Team 11, then sends the same message once more with the step in `backend/README.md`; a test runs that step as written there.
- A repeated answer changes nothing. An order that is already `ACCEPTED` or `REJECTED` keeps that. If a later answer says something else (another booking number, or refused after booked), an error is logged: Team 11 may hold a room we don't know about.
- The answer and the closed request are saved together. If saving fails, Kafka gives us the message again; if it still fails, our next resend makes Team 11 repeat its answer.
- **Known limit:** after the last send nobody asks again. If a late answer arrives while our database is down for more than a few seconds, it is lost. The order is already `UNKNOWN` with an error in the log, so a person is asking Team 11; `backend/README.md` shows how to send the message once more.
- **Known limit of the stub (without Kafka only):** it answers after the payment is saved and saves no message of its own. If the backend stops exactly in between, the order stays `SENT` for good and there is no request to send again. With Kafka the message is saved together with the payment, so the joint test and the demo use Kafka.
- The job reads only `kafka_request`. The unfinished seed orders have no row there, so they are never sent.

**Before you update a database that already has paid orders.** Since PR #150 a paid order waits as `PAID`, and nothing sends it.
This version sends only orders that are paid from now on, so look for older ones first (the seed has one on purpose):

```sql
SELECT o.order_id, a.gateway_payment_ref, a.amount_minor, o.created_at
  FROM booking_order o JOIN payment_attempt a ON a.order_id = o.order_id AND a.status = 'SUCCEEDED'
 WHERE o.status = 'PAID' AND o.quote_id NOT LIKE 'qte\_seed\_%';
```

No rows: nothing to do. Every row is a customer who paid and has no booking at Team 11. Never reset the database for it: give the
money back in the Stripe dashboard (search for `gateway_payment_ref`), then close the order, so that My Bookings shows it as
rejected. `INVALID_REQUEST` is the contract's code for "the money is returned by hand".

```sql
BEGIN;
UPDATE booking_command SET status = 'REJECTED', failure_code = 'INVALID_REQUEST', resolved_at = now()
 WHERE order_id = '<order id>' AND kind = 'CREATE' AND status = 'QUEUED' AND request_id IS NULL;
UPDATE booking_order SET status = 'REJECTED', updated_at = now() WHERE order_id = '<order id>' AND status = 'PAID';
COMMIT;
```

## Global Constraints

- Message key and `aggregate_key` = `cpOrderId`; operation `booking.create`; a resend is the same text, letter for letter.
- Nothing from the message body goes into the logs, only ids and codes.
- `shared.partner` never imports a business module.
- Commits: `feat(backend): #117 …`, only when Tài says so, without a co-author line.

## Review Focus

- The payment is saved but the message isn't, or the other way round → both or neither (Task 2).
- The backend stops right after "paid" → the booking is sent after the restart (Task 3).
- Two answers arrive for one booking → one `booking_mirror` row (Task 2).
- The answer comes after the hour → the order still becomes `ACCEPTED` (Task 3).
- Team 11 names another order or payment in its answer → nothing is accepted (Task 2).

---

## Task 1: Combine the two branches

**Files:** `KafkaPartnerClient.java`, `PartnerClient.java`, `StubPartnerClient.java`, `OrderService.java` and their tests; `infra/.env.example`.

- [x] Test in `KafkaPartnerClientTest`: a quote reply with `providerName`, `roomName`, `roomType`, `images` keeps all four. It fails first (it doesn't compile).
- [x] Add the four fields to `QuoteReply`; rename `Quote.availableQuantity` to `quantityAvailable`, the contract's name.
- [x] Remove the second 5 s wait from `OrderService` (`PartnerCalls` already has one; with both, a timeout can show as 502 instead of 504). Move its timeout test to `PartnerCalls`' existing one.
- [x] Run `./mvnw test`. Expected: all tests of both branches pass.

## Task 2: Save the booking with the payment, and apply the answer

**Files:** create `shared/partner/BookingReplies.java`, `bookingpayment/service/BookingAnswers.java`, `bookingpayment/repository/BookingCommandRepository.java`; change `PartnerClient`, `PaymentResults`, `PaymentAttemptRepository`.

**Produces**

```java
// PartnerClient, replacing createBooking. Must run inside the caller's transaction; sends nothing itself.
Optional<UUID> sendBooking(BookingRequest request);   // the kafka_request id; empty with the stub

// shared.partner.BookingReplies, implemented by BookingAnswers
void accepted(UUID cpOrderId, BookingConfirmation booking);
void refused(UUID cpOrderId, String code);
void unclear(UUID cpOrderId, String reason);          // no answer, or one we can't use
```

- [x] Tests (PostgreSQL): one per row of the table in §3; a repeated answer; an answer with another `paymentRef`; `sendBooking` failing rolls the payment back.
- [x] Build it. `PaymentResults.paid` calls `sendBooking` in its own transaction.
- [x] Run the booking tests. Expected: PASS.

## Task 3: Send over Kafka, resend, and read the answer

**Files:** `SavedRequests`, `PartnerResends`, `PartnerCalls`, `KafkaPartnerClient` in `shared/partner/kafka`.

- [x] Tests (PostgreSQL + Kafka with a pretend Team 11): the message equals the contract's 7c example field by field, with the order id as key; nothing is sent when the transaction rolls back; a lost answer gives a resend with the same text; a saved but unsent booking goes out after a restart; send 64 is the last; an answer after that is still applied; questions still stop after 4.
- [x] `SavedRequests.saveKept(...)` (transaction required, first send due now); `takeDue` gets the second rule for bookings, `giveUpKept` stops them.
- [x] `PartnerCalls.onReply` hands `booking.create` answers to `BookingReplies`, in one transaction with closing the request.
- [x] Run the Kafka tests. Expected: PASS.

## Task 4: The stub, the clean-up and the documents

- [x] Test: in stub mode a paid order becomes `ACCEPTED` after the payment is committed, and never before. Build it with the stub's existing booking rules.
- [x] Test and build: once a day, delete answered or dropped **questions** older than 7 days. Bookings are kept.
- [x] `backend/README.md`: how to try it on the local broker. `docs/team-notes.md`: what #120 takes over.
- [x] Full test suite, then a real run on the local broker: pay in `dev`, read the message on `pp.requests`, answer as Team 11, see `PENDING_APPROVAL`; again with a restart in between. Results below.

## Real run on the local broker (25 Dec)

A small script played Team 11. The payments came from the pretend Stripe.

| Situation | Result |
|---|---|
| Team 11 silent, backend killed after 2 sends, then started again | The same message went out twice more. After the answer: `PENDING_APPROVAL`, one booking |
| Team 11 answers at once | 1 message, `PENDING_APPROVAL` 5 s after pressing Pay (the pretend Stripe takes 3 s of that) |
| Team 11 refuses with `INSUFFICIENT_AVAILABILITY` | `REJECTED` |
| Broker off while the customer pays | The payment works and shows `AWAITING_PP`. Within a minute after the broker is back: `PENDING_APPROVAL` |

After a hard kill, Kafka keeps the old reader's place for 45 seconds, so the restarted backend reads answers only after that. A normal stop has no such wait.

**After this PR:** #120 adds cancelling, outcomes, payouts and their notices. The run with the fake Provider Portal waits for Edward's #118.
