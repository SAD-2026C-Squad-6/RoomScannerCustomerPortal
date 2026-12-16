# Questions for Team 11 (Provider Portal) from Team 12 (Customer Portal)

**Sent:** 16 Dec 2026

This is our full list of open questions. Please answer under each one, or in the squad chat with the question number
(for example "A3: …"). "Yes" is enough where you agree.

**By when:** Mon 21 Dec if you can, because we start building the Kafka link from 22 Dec.

| Group | Questions |
|---|---|
| [A. Kafka setup](#a-kafka) | A1 – A15 |
| [B. Test data](#b-test-data) | B1 – B2 |
| [C. Contract details](#c-contract) | C1 – C8 |
| [D. Older items](#d-older) | D1 – D3 |

---

## <a id="a-kafka"></a>A. Kafka setup

From our chat: each team runs its own Kafka in Docker while developing, and at the demo we connect to your broker.
These questions make sure both sides build the same thing, so that it works the first time we connect.

### Connecting

**A1. Connecting at the demo.** How will our backend reach your broker on demo day: both teams' machines on the same
network, or a public address? Kafka also has to advertise that address (an external listener), or a connection from
another machine fails even when the port is open. Which address will you set?

Answer: over the local network (LAN). (Chat, 16 Dec)

**A2. Version and login.** Which Kafka version or Docker image do you use, so ours matches? You said we log in with a
username and password: is it SASL/PLAIN or SCRAM, and with or without TLS?

Answer:

**A3. Your setup.** Could you share the Kafka part of your docker-compose, without passwords? Then our local broker
matches yours (listeners, login type, topics). When you have our username and password (and a certificate, if you use
TLS), please send them privately, not in the group chat.

Answer:

### Dates

**A4. A joint test before the demo.** We agreed to test the connection before the demo. Can we fix a date? We suggest
one session by **Thu 31 Dec**, covering the connection and one full booking round trip, so there is time to fix things
before we stop changing code on **Wed 6 Jan**.

Answer:

### Topics and rules

**A5. Topics.** The same seven names as now: `pp.requests`, `pp.responses`, `booking.outcome` and `payout.status`
(yours), and `cp.requests`, `cp.responses` and `cp.events` (ours). Will your broker have all seven when we connect, or
should our login be allowed to create ours? We use one partition each.

Answer:

**A6. Who writes and reads.** We write to `pp.requests` and `cp.responses` and read the other five. You write to
`pp.responses`, `booking.outcome`, `payout.status`, `cp.requests` and `cp.events`, and read `pp.requests` and
`cp.responses`. The earlier wording ("write only your own request topics, read only your own reply topics") would stop
either of us answering, so we'd like to use this list for the broker's permissions. Consumer groups: `sea-cp` and
`sea-pp` (like the `sea:cp` / `sea:pp` names in our messages).

Answer:

**A7. Message keys.** `cpOrderId` for booking create and cancel, outcomes and payouts; `correlationId` for a quote
(there is no order yet); `bookingRef` for the review check; `eventId` for events; `providerId` for rating requests;
`correlationId` for everything else. We keep one partition per topic until the interview.

Answer:

**A8. IDs and search fields.** IDs that REST puts in the address go inside `data` on Kafka, with the same names (for
example `bookingRef` for a cancel and for the review check, and `providerId` for a provider's rooms). Your contract's
search example (sections 2.1 – 2.2) still uses `term`, `services`, `guests` and single filters. Could you update it to
the names we agreed on 11 Dec? An old name would be ignored and drop a filter without any error. Can both of us read
this `catalogue.search` data, and the same plus `providerId` for `catalogue.provider.get`?

```json
{"cityId":"VN-HCM","keyword":"wifi","providerTypes":["HOTEL"],"roomTypes":["DOUBLE"],"amenities":["FREE_WIFI"],"checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}
```

Answer:

**A9. The answer to an event request.** Normally a reply repeats the request's operation. This is the one exception:
your `event.notification` on `cp.events` (with our `correlationId`) is the only answer to `event.favorited`, for both
success and failure, and nothing comes on `pp.responses`. On success it has `ok: true` and `error: null`; a city with
no hotels to suggest is still a success, with an empty `providers` list. On failure it has `ok: false`, `data: null`
and the error. If we resend the same request, you publish the same `event.notification` again. Is that OK, or would
you rather send a separate short acknowledgement?

Answer:

**A10. Resends.** Wait 5 s, then resend up to 3 times (1 s, 3 s and 9 s apart) with the same `messageId`. After that,
read requests are dropped; booking, cancel, outcome, payout and event messages are kept and retried every 60 seconds
for up to an hour, then a person from each team settles it. Your contract has 1/3/9 without the first 5 s wait. Could
you add it?

Answer:

**A11. Repeats.** Whoever receives a request saves the `messageId`, a hash of the body and the answer it sent, for at
least 7 days.
- The same `messageId` again gets the saved answer, even for a read (so a resent rating request gets the first reply,
  not a new one).
- For your outcome and payout messages, we answer `recorded: true, duplicate: false` the first time, and
  `recorded: true, duplicate: true` for a repeat with the same outcome ID and the same data. Both mean we have it, so
  you can stop resending. This is the one case where a repeat doesn't get a copy of the first answer.
- The same `messageId` with a different body, or the same outcome ID with different data, is a conflict: we keep the
  first one, set the new one aside for a person to check, and answer `INVALID_REQUEST`.

Answer:

**A12. Order of outcomes and payouts.** They are on different topics, so they can arrive in either order. We keep the
last version of the booking part and of the payout part separately, as your contract says. Nothing to change on your
side, just confirming.

Answer:

**A13. Login on Kafka.** The username and password, plus the permissions in A6, replace the shared header on Kafka.
The header stays on REST calls. Your contract currently says every partner message carries it.

Answer:

**A14. Rating comments.** `rating.stats.get` gets an optional `commentsLimit` (1 – 20, default 20) next to
`commentsCursor`, and two new errors: `COMMENTS_CHANGED` (start again from the first page) and
`INVALID_COMMENTS_LIMIT`. We agreed this in chat on 13 Dec, so we only need it in your contract too.

Answer:

**A15. Test topic.** For the joint test, could you add a temporary topic `test.cp-pp` that both logins can write and
read, and remove it afterwards?

Answer:

---

## <a id="b-test-data"></a>B. Test data

We don't need these for our own local testing. They matter when we test together, so that the same test steps work on
both portals.

**B1. Test providers and rooms.** Do you already have IDs for your test providers, rooms and Premium discount packages?
If not, could you use ours? Our bookings and reviews store your IDs, so if yours are different we change our test data.

| Provider | `providerId` | `roomId` | Type | City | Price per night |
|---|---|---|---|---|---|
| Saigon River Boutique | `a0000000-0000-4000-8000-000000000001` | `room-saigon-river-twin` | `HOTEL` | `VN-HCM` | 1,800,000 VND |
| Ben Thanh Guesthouse | `a0000000-0000-4000-8000-000000000002` | `room-ben-thanh-bunk` | `HOMESTAY` | `VN-HCM` | 950,000 VND |
| Harborview Hostel | `a0000000-0000-4000-8000-000000000003` | `room-harborview-twin` | `MOTEL_HOSTEL` | `AU-SYD` | 120.00 AUD |
| Bondi Coast Suites | `a0000000-0000-4000-8000-000000000004` | `room-bondi-double` | `RESORT` | `AU-SYD` | 245.00 AUD |
| Yarra Laneway Inn | `a0000000-0000-4000-8000-000000000005` | `room-yarra-double` | `HOTEL` | `AU-MEL` | 189.00 AUD |
| Hung Temple Hotel | `a0000000-0000-4000-8000-000000000012` | `room-hung-temple-twin` | `HOTEL` | `VN-VTR` | 750,000 VND |

Premium discount package: `pkg_seed_p4_10` (10% off the Bondi Coast Suites room).

Answer:

**B2. Test bookings.** Could you load the same test bookings on your side? You normally create booking references and
quote IDs; for test data, can you use ours (booking references `bkg_seed_b04` to `bkg_seed_b46`)? Cancelling or
reviewing one of these bookings asks your system, so without them those pages fail in the joint test. If you can, we'll
send you the list with our order IDs, owners, dates and rooms.

Answer:

---

## <a id="c-contract"></a>C. Contract details

So far these are written only on our side.

**C1. Rating comment pages.** A cursor that is broken, or belongs to another query, gets `INVALID_CURSOR`. A cursor is
valid for 15 minutes; after that you also get `INVALID_CURSOR` (expiry is checked first). After either, start again
from page one. OK?

Answer:

**C2. Rating statistics errors.** An ID that isn't a valid UUID → `INVALID_PROVIDER_ID`; an empty or unknown scope →
`INVALID_SCOPE`; a provider with no reviews gets empty statistics (not "not found"); if our review database is down you
get `REVIEW_READ_UNAVAILABLE`, never zero ratings. OK?

Answer:

**C3. Rounding.** Averages and percentages in the rating statistics are rounded half up to one decimal (4.25 → 4.3). Is
that how you want to show them? Both portals should show the same numbers.

Answer:

**C4. REST login.** For REST calls we still use the shared header (`X-Service-Auth`). Do you want to replace it with a
token or API key, or keep the header for Milestone 2?

Answer:

**C5. Room list pages.** The room list (`GET /providers/{providerId}/rooms`, and `catalogue.provider.get` on Kafka)
takes `cursor` and `pageSize`, but its answer had no `nextCursor`. We added `nextCursor` (null on the last page), the
same as search. Can you return it?

Answer:

**C6. Error object.** Our error object is `{ code, message, details }`. Your draft also had `retryable` and
`recoveryCpOrderId`. Do you want to keep them? If yes, we add them as optional fields; if no, please drop them from
your side.

Answer:

**C7. One name for the room count.** The quote answer calls it `availableQuantity` and the room list calls it
`quantityAvailable`. Can we use one name for both? We suggest `quantityAvailable`.

Answer:

**C8. Booking outcomes by REST.** When you send us a booking outcome with `POST /booking-outcomes`, we answer 200
(`recorded`, `duplicate`), or 400 `INVALID_REQUEST` (a field is wrong), 401 `UNAUTHORIZED` (header missing or wrong) or
404 `NOT_FOUND` (we have no order with that `cpOrderId`). OK?

Answer:

---

## <a id="d-older"></a>D. Older items

**D1. REST addresses.** We also call each other by REST. What address will your REST API have on demo day, and can your
backend reach ours the same way? We'll send ours.

Answer:

**D2. ERD changes.** On 29 Nov we sent you suggested changes to your ERD. Did you apply them, or do you want to discuss
any?

Answer:

**D3. Your contract.** When will you update your External contract (v2.1 of 3 Dec) with A10, A13, A14 and your answers
to group C? Both contracts must say the same in the Milestone 2 submission (Fri 1 Jan).

Answer:
