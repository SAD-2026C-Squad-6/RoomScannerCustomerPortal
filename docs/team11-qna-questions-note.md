# Questions for Team 11 (Provider Portal)

Every open question we have for Team 11, in one place. When something new comes up for them, add it here first; when
they answer, write the answer and the date next to it, then update the doc it came from.

**How to use this file**
- Questions are written in plain words, so they can be pasted into the squad chat as they are.
- **Status:** `to send` → `sent <date>` → `answered <date>`. Tài sends the messages; anyone may add a question.
- Their reply in the squad chat is the written confirmation. Quote or screenshot it on the card named in "Source".

**Last updated:** 15 Dec 2026

---

## Summary

| Group | Questions | Send how | Status |
|---|---|---|---|
| A. Kafka setup | A1 – A15 | one message: `docs/infra/37-kafka-topics-freeze.md` §11, with that file attached | to send, once Minh approves PR #66 |
| B. Test data | B1 – B2 | add to the same message (they need the A answers anyway) | to send |
| C. Contract details | C1 – C4 | with the External contract changes, once Minh's contract-sync PR #59 is merged | waiting for PR #59 |
| D. Older items to check | D1 – D3 | short follow-up in the chat | to check |

**Asked for by:** A answers by **Wed 16 Dec** (or two days after sending, if later), because the broker has to be up
by **Fri 18 Dec**. B and C before real messages start (22 Dec).

---

## A. Kafka setup (card #37, PR #66)

The full text is the message in `docs/infra/37-kafka-topics-freeze.md` §11. One line each here, so answers can be
tracked.

| # | Question | Why we need it | Status | Answer |
|---|---|---|---|---|
| A1 | You host one Kafka broker (the official apache/kafka Docker image) on a machine with a fixed public address, until our interview after 13 Jan. Who are the main and backup contacts if it goes down? | someone has to restart it during the demo period | to send | |
| A2 | What address and Kafka version? We'd like port 9092 with TLS and username/password (SCRAM-SHA-256), a firewall that only lets in our two backends, no VPN, port 9093 closed. | our connection settings, and the fake PP uses the same version | to send | |
| A3 | Please send our username, password and CA certificate privately (direct message). Which of our addresses do you need for the firewall? | we can't connect without them | to send | |
| A4 | Dates: broker up and topics created by Fri 18 Dec; connection test Mon 21 Dec; real messages 22 – 31 Dec, end-to-end test by Thu 31 Dec; no changes after Wed 6 Jan. Do these work? | the M2 timeline | to send | |
| A5 | Topics: the same seven names. You create pp.requests, pp.responses, booking.outcome, payout.status; we create cp.requests, cp.responses, cp.events. One partition each, 7-day retention, automatic topic creation off. | topic set-up on the broker | to send | |
| A6 | Who writes and reads each topic (the list in the message), and the consumer groups sea-cp and sea-pp. | the broker's permissions; the old "own topics only" wording would block both of us | to send | |
| A7 | Message keys: cpOrderId for booking create, cancel, outcomes and payouts; correlationId for a quote; bookingRef for the review check; eventId for events; providerId for rating requests; correlationId for the rest. One partition per topic until the interview. | both sides must use the same keys | to send | |
| A8 | Ids that REST puts in the address go inside the Kafka message data, with the same names (e.g. bookingRef for a cancel). **Search fields:** your sections 2.1–2.2 still use term, services, guests and single filters; please update them to the names agreed on 11 Dec (cityId, keyword, providerTypes, roomTypes, amenities, checkIn, checkOut, cursor, pageSize). Can both sides read the sample catalogue.search data in the message, and the same plus providerId for catalogue.provider.get? | a Kafka message has no URL; an old search field name would silently drop a filter (Minh, #66) | to send | |
| A9 | The one exception to "a reply repeats the request's operation": your event.notification on cp.events (with our correlationId) is the only answer to event.favorited, nothing on pp.responses. Success: ok true, error null; a city with no hotels is still a success with an empty providers list. Failure: ok false, data null, the error. A resend gets the same event.notification again. OK, or do you want a separate acknowledgement? | otherwise we'd resend an event request that already worked; a strict reply reader needs ok and error (Minh, #66) | to send | |
| A10 | Resends: wait 5 s, then 3 resends (1 s, 3 s, 9 s apart), same messageId. Then read requests are dropped; booking, cancel, outcome, payout and event messages are retried every 60 seconds for up to an hour, then a person from each team settles it. Please add the first 5 s wait to your contract. | both sides must time out the same way | to send | |
| A11 | Repeats: the receiver saves the messageId, a hash of the body and the answer, for at least 7 days. The same messageId gets the saved answer, even for a read; the same messageId with a different body is refused with INVALID_REQUEST. To your outcome and payout messages we answer recorded true, duplicate false the first time and recorded true, duplicate true for a repeat with the same outcome id and the same data (the one case where a repeat doesn't get a copy of the first answer); both mean "stop resending". | nothing happens twice, and a lost answer can be recovered | to send | |
| A12 | Outcomes and payouts on different topics can arrive in either order; we keep a separate last version for the booking part and the payout part (as your contract says). Just confirming. | ordering rule on our side | to send | |
| A13 | On Kafka, the username/password and the permissions replace the shared header; the header stays on REST calls. | your contract says every partner message carries the header | to send | |
| A14 | Rating comments: rating.stats.get gets an optional commentsLimit (1 – 20, default 20) next to commentsCursor, and two new errors: COMMENTS_CHANGED and INVALID_COMMENTS_LIMIT (agreed in chat on 13 Dec). Please add them to your contract. | agreed, but only written on our side | to send | |
| A15 | On Mon 21 Dec, could you create a temporary topic test.cp-pp that both logins can write and read, for that day only, then delete it and its permissions? | the connection test needs somewhere safe to send test messages | to send | |

---

## B. Test data (card #32, Nhật Anh's seed-data plan)

Local testing doesn't need these: the fake PP (#39) uses our ids. They matter when we test against the real Provider
Portal in Sprint 4, so that the same test steps work on both.

| # | Question | Why we need it | Status | Answer |
|---|---|---|---|---|
| B1 | Do you already have ids for your test providers, rooms and Premium discount packages? If not, could you use ours (6 providers with ids `a0000000-0000-4000-8000-00000000000N`, rooms like `room-saigon-river-twin`, list attached)? | our bookings and reviews store your ids, and the provider id also decides which of our two review databases its reviews go to. If your ids differ, our seed data changes | to send | |
| B2 | Could you load the same test bookings on your side (we send the list: our order ids, owners, dates, rooms and the booking refs `bkg_seed_b04` … `bkg_seed_b46`)? You normally create booking refs and quote ids; for test data, can you use ours? | cancelling or reviewing a seeded booking asks you; if you don't have it, those pages fail in the joint test | to send | |

**Attach:** the provider/room table (#32 §4.2) and the booking list (the mapping on card #32), once Nhật Anh has
agreed it.

---

## C. Contract details (from Minh's contract-sync PR #59)

These are small refinements that are only written on our side so far. Send them with the External contract changes
once PR #59 is merged, so Team 11 sees the actual text.

| # | Question | Why we need it | Status | Answer |
|---|---|---|---|---|
| C1 | Rating comments paging: a cursor that is broken or belongs to another query gets INVALID_CURSOR; a cursor is valid for 15 minutes, and after that you also get INVALID_CURSOR (expiry is checked first). After either, start again from page one. OK? | completes the 13 Dec paging agreement | waiting for PR #59 | |
| C2 | Rating statistics errors: an id that isn't a valid UUID → INVALID_PROVIDER_ID; an empty or unknown scope → INVALID_SCOPE; a provider with no reviews gets empty statistics (not "not found"); if our review database is down you get REVIEW_READ_UNAVAILABLE, never zero ratings. OK? | so you know what each answer means | waiting for PR #59 | |
| C3 | Averages and percentages in the rating statistics are rounded half up to one decimal (4.25 → 4.3). Is that how you want to show them? | both portals should show the same numbers | waiting for PR #59 | |
| C4 | For REST calls we still use the shared header (X-Service-Auth). Do you want to replace it with a token or API key, or keep the header for M2? | left open "until the next squad meeting" | to send | |

---

## D. Older items to check

| # | Question | Why we need it | Status | Answer |
|---|---|---|---|---|
| D1 | Base URLs: what is your REST base URL for the M2 deployment? We'll send ours. | agreed to share them before the M2 deployment | to send | |
| D2 | On 29 Nov we sent suggested changes to your ERD (`docs/api-contract/PP-Agreement/PP-ERD-adjustments.md`). Did you apply them, or do you want to discuss any? | the shared ERD should match the agreed API | to check (no reply recorded) | |
| D3 | When will you update your External contract (v2.1 of 3 Dec) with the changes above (A10, A13, A14 and the C answers)? | both contracts must say the same in the M2 submission (Fri 1 Jan) | to send, with A | |

---

## Answered

_Move a question here with its answer and date once Team 11 replies._

| # | Question | Answer | Date | Recorded in |
|---|---|---|---|---|
| | | | | |
