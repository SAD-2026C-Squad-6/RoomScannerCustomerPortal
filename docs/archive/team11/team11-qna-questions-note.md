# Questions for Team 11 (Provider Portal) from Team 12 (Customer Portal)

> **Archived 26 Dec 2026.** Kept as the record of what each team wrote. The result is in
> [`team11-agreements.md`](../../team11-agreements.md): use that one.

**Sent:** 16 Dec 2026 · **Answered by Team 11:** 21 Dec 2026 (their answers are under each question) · **Changed in chat:**
22 Dec 2026 (A8: four amenities; B1: they asked again whether USD is OK)

**Need a change or a reply from us:** A5 (we create `cp.events`), A8 (four amenities), A9 (accept a late
notification), A11 (resent reads are run again, not saved), B1 (room prices in USD; UUID room and package IDs), B2
(send our booking list), D1 (which REST calls we make), E1 (ratings for several providers at once).

**Team 11 still owes us:** the broker address (A1), the TLS certificate (A2) and the test date (A4). No REST address is
needed: every call between us goes over Kafka (our reply to D1).

**Our replies (22 Dec):** in [`team11-qna-replies.md`](team11-qna-replies.md), the short file we send back.

| Group | Questions |
|---|---|
| [A. Kafka setup](#a-kafka) | A1 – A15 |
| [B. Test data](#b-test-data) | B1 – B2 |
| [C. Contract details](#c-contract) | C1 – C8 |
| [D. Older items](#d-older) | D1 – D3 |
| [E. Team 11's question for us](#e-ours) | E1 |
| [Appendix: Team 11's Kafka setup](#appendix) | |

---

## <a id="a-kafka"></a>A. Kafka setup

From our chat: each team runs its own Kafka in Docker while developing, and at the demo we connect to your broker.
These questions make sure both sides build the same thing, so that it works the first time we connect.

### Connecting

**A1. Connecting at the demo.** How will our backend reach your broker on demo day: both teams' machines on the same
network, or a public address? Kafka also has to advertise that address (an external listener), or a connection from
another machine fails even when the port is open. Which address will you set?

**Answer:** **Address to confirm.** Our broker already has a listener for other machines on port `9092`, and it advertises whatever
address we put in `KAFKA_PUBLIC_HOST`. We'll set that to the broker machine's address on demo day. If both teams are on
the same network, it's that machine's LAN IP. We'll send you the address before the joint test, and again if it changes
for the demo.

**A2. Version and login.** Which Kafka version or Docker image do you use, so ours matches? You said we log in with a
username and password: is it SASL/PLAIN or SCRAM, and with or without TLS?

**Answer:** Image `confluentinc/cp-kafka:8.3.3`, in KRaft mode (no ZooKeeper). You log in with **SASL/SCRAM-SHA-512**.

TLS: we agreed on 11 Dec to use it, but our dev broker doesn't have it yet, so today it is `SASL_PLAINTEXT`. We'll move
it to `SASL_SSL` and send you the CA certificate. Please keep the protocol and certificate in configuration, so the
switch needs no code change on your side.

**A3. Your setup.** Could you share the Kafka part of your docker-compose, without passwords? Then our local broker
matches yours (listeners, login type, topics). When you have our username and password (and a certificate, if you use
TLS), please send them privately, not in the group chat.

**Answer:** Yes, it's in the [appendix](#appendix), with no passwords in it. The settings your client needs:

```properties
bootstrap.servers=<our address>:9092
security.protocol=SASL_PLAINTEXT
# becomes SASL_SSL once TLS is on
sasl.mechanism=SCRAM-SHA-512
sasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username="<yours>" password="<yours>";
```

The topic list in that file is our internal one. We'll add the seven shared topics (A5). We'll send your username,
password and certificate privately.

### Dates

**A4. A joint test before the demo.** We agreed to test the connection before the demo. Can we fix a date? We suggest
one session by **Thu 31 Dec**, covering the connection and one full booking round trip, so there is time to fix things
before we stop changing code on **Wed 6 Jan**.

**Answer:** Yes to one session by **Thu 31 Dec**; we'll confirm the day and time. We suggest two steps, so a problem in one doesn't
hold up the other:

1. Connection only: log in, then send and read on `test.cp-pp` (A15). This can happen earlier.
2. One full booking round trip: quote, booking, approval, outcome. Our Booking service is still at an early stage, so
   this step depends on it being ready.

### Topics and rules

**A5. Topics.** The same seven names as now: `pp.requests`, `pp.responses`, `booking.outcome` and `payout.status`
(yours), and `cp.requests`, `cp.responses` and `cp.events` (ours). Will your broker have all seven when we connect, or
should our login be allowed to create ours? We use one partition each.

**Answer:** Yes, the same seven names, with one partition each. They aren't on our broker yet; we'll add them before the joint test.

- We create six of them: `pp.requests`, `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests` and
  `cp.responses`.
- **You create `cp.events`**, because our SRS (PP-EVENT-U01) says CP creates the event topic. We'll give your login
  permission to create it. Automatic topic creation is off on our broker, so please create it explicitly, with one
  partition.

**A6. Who writes and reads.** We write to `pp.requests` and `cp.responses` and read the other five. You write to
`pp.responses`, `booking.outcome`, `payout.status`, `cp.requests` and `cp.events`, and read `pp.requests` and
`cp.responses`. The earlier wording ("write only your own request topics, read only your own reply topics") would stop
either of us answering, so we'd like to use this list for the broker's permissions. Consumer groups: `sea-cp` and
`sea-pp` (like the `sea:cp` / `sea:pp` names in our messages).

**Answer:** Yes to the read and write list. We'll use it for the broker's permissions.

**Consumer groups, one change on our side.** Two of our services read `pp.requests` and `cp.responses`: Catalogue
(cities, search, rooms, events, ratings) and Booking (quotes, bookings, cancels, eligibility, outcome acknowledgements).
In one shared group, each message would reach only one of them. So we'll use `sea-pp.catalogue` and `sea-pp.booking`.

For you, we'll allow `sea-cp` and any group that starts with `sea-cp.`

**A7. Message keys.** `cpOrderId` for booking create and cancel, outcomes and payouts; `correlationId` for a quote
(there is no order yet); `bookingRef` for the review check; `eventId` for events; `providerId` for rating requests;
`correlationId` for everything else. We keep one partition per topic until the interview.

**Answer:** Yes, to all of these keys and to one partition per topic until the interview.

**A8. IDs and search fields.** IDs that REST puts in the address go inside `data` on Kafka, with the same names (for
example `bookingRef` for a cancel and for the review check, and `providerId` for a provider's rooms). Your contract's
search example (sections 2.1 – 2.2) still uses `term`, `services`, `guests` and single filters. Could you update it to
the names we agreed on 11 Dec? An old name would be ignored and drop a filter without any error. Can both of us read
this `catalogue.search` data, and the same plus `providerId` for `catalogue.provider.get`?

```json
{"cityId":"VN-HCM","keyword":"wifi","providerTypes":["HOTEL"],"roomTypes":["DOUBLE"],"amenities":["FREE_WIFI"],"checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}
```

**Answer:** Yes. IDs go inside `data` with the same names, and we'll update sections 2.1 and 2.2 to the 11 Dec names. Both sides can
read your example, and the same fields plus `providerId` for `catalogue.provider.get`.

The rules we check (anything else gets `INVALID_REQUEST`):

| Field | Rule |
|---|---|
| `cityId`, `checkIn`, `checkOut` | Required, for both operations |
| `keyword` | Optional, 1 to 100 characters |
| `providerTypes` | `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` |
| `roomTypes` | `BUNK`, `SINGLE_TWIN`, `DOUBLE` |
| `amenities` | **Four only** (changed in chat, 22 Dec, see below): `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` |
| Dates | `checkIn` not before today in the city's time zone, `checkOut` after `checkIn`, at most 30 nights |
| `pageSize` | 1 to 50, default 20 |

Our replies carry codes too, so a provider's `type` is `HOTEL`, not `Hotel` as section 2.1 says now.

**Change from Team 11 (squad chat, 22 Dec):** amenities are down to four: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE` and
`PETS_ALLOWED`. `PRIVATE_BATHROOM`, `AIR_CONDITIONING` and `DISABLED_FACILITIES` are dropped. This replaces the seven
agreed on 11 Dec.

**A9. The answer to an event request.** Normally a reply repeats the request's operation. This is the one exception:
your `event.notification` on `cp.events` (with our `correlationId`) is the only answer to `event.favorited`, for both
success and failure, and nothing comes on `pp.responses`. On success it has `ok: true` and `error: null`; a city with
no hotels to suggest is still a success, with an empty `providers` list. On failure it has `ok: false`, `data: null`
and the error. If we resend the same request, you publish the same `event.notification` again. Is that OK, or would
you rather send a separate short acknowledgement?

**Answer:** Yes, `event.notification` is the only answer, for success and failure. No separate acknowledgement is needed.

- A city with no providers: `ok: true` with an empty `providers` list.
- A city that isn't in our list: `ok: false` with `INVALID_REQUEST`.
- Fewer than two rated providers: we fill the places with unrated ones and send `overallRating: null`, so you can show
  "no ratings yet".
- The same request again: we publish the same notification again. If the first is still being worked on, we ignore the
  copy, and you get one answer when it's done.

**Please accept a late notification.** We need your ratings to rank the providers. If your rating service doesn't answer,
we keep the request and retry every 5 minutes, then every hour, so the answer can come after your one-hour limit in A10.

**A10. Resends.** Wait 5 s, then resend up to 3 times (1 s, 3 s and 9 s apart) with the same `messageId`. After that,
read requests are dropped; booking, cancel, outcome, payout and event messages are kept and retried every 60 seconds
for up to an hour, then a person from each team settles it. Your contract has 1/3/9 without the first 5 s wait. Could
you add it?

**Answer:** Yes. The 5-second wait is what we agreed on 11 Dec, and we'll add it to our contract. We're also fine with retrying the
kept messages every 60 seconds for up to an hour, then passing them to a person from each team.

One exception: `event.favorited`, as explained in A9.

**A11. Repeats.** Whoever receives a request saves the `messageId`, a hash of the body and the answer it sent, for at
least 7 days.
- The same `messageId` again gets the saved answer, even for a read (so a resent rating request gets the first reply,
  not a new one).
- For your outcome and payout messages, we answer `recorded: true, duplicate: false` the first time, and
  `recorded: true, duplicate: true` for a repeat with the same outcome ID and the same data. Both mean we have it, so
  you can stop resending. This is the one case where a repeat doesn't get a copy of the first answer.
- The same `messageId` with a different body, or the same outcome ID with different data, is a conflict: we keep the
  first one, set the new one aside for a person to check, and answer `INVALID_REQUEST`.

**Answer:** Yes for anything that changes data: quote, booking, cancel and event requests. We'll save the `messageId`, a hash of the
body and the answer for at least 7 days. The same `messageId` with a different body gets `INVALID_REQUEST`, and we keep
the first one.

**One change for reads** (city list, search, rooms, review eligibility): we'd rather not store these. If you resend one,
we run it again and reply with the same `correlationId`. It changes nothing, and you get current prices and
availability. Is that OK?

Your side is fine as you describe it, including the saved answer for a resent rating request and the
`recorded` / `duplicate` answers for outcomes and payouts.

**A12. Order of outcomes and payouts.** They are on different topics, so they can arrive in either order. We keep the
last version of the booking part and of the payout part separately, as your contract says. Nothing to change on your
side, just confirming.

**Answer:** Yes, confirmed. It matches section 2.8 of our contract: one version counter per order, and you keep the last number for
the booking part and the payout part separately.

**A13. Login on Kafka.** The username and password, plus the permissions in A6, replace the shared header on Kafka.
The header stays on REST calls. Your contract currently says every partner message carries it.

**Answer:** Yes. On Kafka, the login and the A6 permissions replace `X-Service-Auth`. The header stays on REST. We'll update the
"Trust" rule in section 1.

**A14. Rating comments.** `rating.stats.get` gets an optional `commentsLimit` (1 – 20, default 20) next to
`commentsCursor`, and two new errors: `COMMENTS_CHANGED` (start again from the first page) and
`INVALID_COMMENTS_LIMIT`. We agreed this in chat on 13 Dec, so we only need it in your contract too.

**Answer:** Yes. We'll add `commentsLimit` (1 to 20, default 20), `COMMENTS_CHANGED` and `INVALID_COMMENTS_LIMIT` to section 2.9. On
`COMMENTS_CHANGED` we start again from the first page.

**A15. Test topic.** For the joint test, could you add a temporary topic `test.cp-pp` that both logins can write and
read, and remove it afterwards?

**Answer:** Yes. We'll add `test.cp-pp` with read and write for both logins, and remove it after the joint test.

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

**Answer:** We have no fixed test IDs yet, so we'd like to use your list, with these changes:

- **Provider IDs:** fine as they are. They are valid UUIDs.
- **Cities and types:** fine. All four cities are in our list, and the types match our codes.
- **Room and package IDs:** ours are UUIDs, so our databases can't store `room-saigon-river-twin` or `pkg_seed_p4_10`.
  Could you use these instead?

| Your ID | New ID | Price per night |
|---|---|---|
| `room-saigon-river-twin` | `b0000000-0000-4000-8000-000000000001` | 70.00 USD |
| `room-ben-thanh-bunk` | `b0000000-0000-4000-8000-000000000002` | 37.00 USD |
| `room-harborview-twin` | `b0000000-0000-4000-8000-000000000003` | 78.00 USD |
| `room-bondi-double` | `b0000000-0000-4000-8000-000000000004` | 160.00 USD |
| `room-yarra-double` | `b0000000-0000-4000-8000-000000000005` | 123.00 USD |
| `room-hung-temple-twin` | `b0000000-0000-4000-8000-000000000012` | 29.00 USD |
| `pkg_seed_p4_10` | `c0000000-0000-4000-8000-000000000004` | |

- **Prices: we'd like to change these to USD.** We want to price every room in USD, in both countries, with no conversion.
  That covers search, quotes, payments and return payouts. Amounts are sent in cents, so 70.00 USD is `7000`. This changes
  what we agreed before (VND and AUD), so **please tell us if it's OK**. The prices above are only suggestions, close to
  yours; you can pick others.

**B2. Test bookings.** Could you load the same test bookings on your side? You normally create booking references and
quote IDs; for test data, can you use ours (booking references `bkg_seed_b04` to `bkg_seed_b46`)? Cancelling or
reviewing one of these bookings asks your system, so without them those pages fail in the joint test. If you can, we'll
send you the list with our order IDs, owners, dates and rooms.

**Answer:** We can load the same bookings, but not under your references. A `bookingRef` starts with a number that tells us which
database holds the booking (for example `17-…`), and a `quoteId` is a UUID that carries the same number. We couldn't find
a booking called `bkg_seed_b04`.

Please send the list with order IDs, customer IDs, dates, rooms, quantity, amounts and status. We'll create the bookings
and send back a table of your reference → our `bookingRef` and `quoteId`.

---

## <a id="c-contract"></a>C. Contract details

So far these are written only on our side.

**C1. Rating comment pages.** A cursor that is broken, or belongs to another query, gets `INVALID_CURSOR`. A cursor is
valid for 15 minutes; after that you also get `INVALID_CURSOR` (expiry is checked first). After either, start again
from page one. OK?

**Answer:** Yes. After `INVALID_CURSOR` we start again from page one.

**C2. Rating statistics errors.** An ID that isn't a valid UUID → `INVALID_PROVIDER_ID`; an empty or unknown scope →
`INVALID_SCOPE`; a provider with no reviews gets empty statistics (not "not found"); if our review database is down you
get `REVIEW_READ_UNAVAILABLE`, never zero ratings. OK?

**Answer:** Yes, with two details to confirm:

- **Scope:** leaving `scope` out still means all categories, as in section 2.9. Only an empty list or an unknown value gets
  `INVALID_SCOPE`.
- **No reviews:** `count` is 0 and `average` is `null`, not 0, so nobody reads it as a zero rating.

On `REVIEW_READ_UNAVAILABLE` we show "Ratings are unavailable right now".

**C3. Rounding.** Averages and percentages in the rating statistics are rounded half up to one decimal (4.25 → 4.3). Is
that how you want to show them? Both portals should show the same numbers.

**Answer:** Yes. We show your numbers exactly as you send them and never recalculate or round them, so both portals match.

**C4. REST login.** For REST calls we still use the shared header (`X-Service-Auth`). Do you want to replace it with a
token or API key, or keep the header for Milestone 2?

**Answer:** Keep the `X-Service-Auth` header for Milestone 2.

**C5. Room list pages.** The room list (`GET /providers/{providerId}/rooms`, and `catalogue.provider.get` on Kafka)
takes `cursor` and `pageSize`, but its answer had no `nextCursor`. We added `nextCursor` (null on the last page), the
same as search. Can you return it?

**Answer:** Yes, we'll return `nextCursor`. For now it is always `null`, because we send all of a provider's matching rooms in one
reply. You can still send `cursor` and `pageSize`; we'll ignore them for this operation.

**C6. Error object.** Our error object is `{ code, message, details }`. Your draft also had `retryable` and
`recoveryCpOrderId`. Do you want to keep them? If yes, we add them as optional fields; if no, please drop them from
your side.

**Answer:** Drop both. Our contract v2.1 already uses `{ code, message, details }` without them.

**C7. One name for the room count.** The quote answer calls it `availableQuantity` and the room list calls it
`quantityAvailable`. Can we use one name for both? We suggest `quantityAvailable`.

**Answer:** Yes, `quantityAvailable` for both. We'll rename it in the quote reply (section 2.3).

**C8. Booking outcomes by REST.** When you send us a booking outcome with `POST /booking-outcomes`, we answer 200
(`recorded`, `duplicate`), or 400 `INVALID_REQUEST` (a field is wrong), 401 `UNAUTHORIZED` (header missing or wrong) or
404 `NOT_FOUND` (we have no order with that `cpOrderId`). OK?

**Answer:** Yes, these answers are fine. Kafka stays our main way to send outcomes (`booking.outcome` and `payout.status`).

---

## <a id="d-older"></a>D. Older items

**D1. REST addresses.** We also call each other by REST. What address will your REST API have on demo day, and can your
backend reach ours the same way? We'll send ours.

**Answer:** **Address to confirm**, together with A1. Please send us yours.

One question first: which of our REST addresses do you plan to call? In contract v2.1, everything you ask us goes over
Kafka, and our Catalogue service (cities, search, rooms, events) has no REST endpoints for you.

**D2. ERD changes.** On 29 Nov we sent you suggested changes to your ERD. Did you apply them, or do you want to discuss
any?

**Answer:** Yes. On 30 Nov we approved your list of 23 fixes with two changes, and your team applied them to Shared ERD v2 the same
day (Squad Meeting 1 minutes). The two changes: we kept our `topic` column, and we kept the line from Discount Package to
Quote. If your 29 Nov message had anything that isn't in those 23, please send it again.

Since then we moved prices, quantity, discount packages and nightly availability from our Catalogue to our Booking
service. The IDs you store don't change.

**D3. Your contract.** When will you update your External contract (v2.1 of 3 Dec) with A10, A13, A14 and your answers
to group C? Both contracts must say the same in the Milestone 2 submission (Fri 1 Jan).

**Answer:** Before the contract deadline, **Fri 1 Jan at 18:00**. We'll send you the draft first, so you can compare it with yours. It
will cover:

- A8 (field names, codes and the four amenities), A9, A10, A11, A13 and A14
- C1, C2, C3, C5, C7 and C8
- B1, if you agree: room prices in USD (sections 1 and 2.3, where the VND rounding rule goes)

---

## <a id="e-ours"></a>E. Team 11's question for us

**E1. Ratings for several providers at once.** To pick the top two for an event, we need the overall rating and review count of
every provider in that city. `rating.stats.get` takes one `providerId`, so a city with 30 providers means 30 requests. Could
it also accept `providerIds` (a list) with `scope: ["OVERALL"]`, and return one short entry per provider? If not, we'll send one
request per provider.

Answer: see our replies.

---

## <a id="appendix"></a>Appendix: Team 11's Kafka setup

This is the Kafka part of `Backend/services/docker-compose.yml` on our `dev` branch, as of 21 Dec 2026. The names and
passwords come from a `.env` file that isn't included. The seven shared topics, `test.cp-pp`, the `sea-cp` group and TLS
aren't in it yet.

```yaml
services:
  # Kafka Node
  kafka:
    image: confluentinc/cp-kafka:8.3.3
    container_name: kafka
    hostname: kafka
    ports:
      - "9092:9092"
    environment:
      # Controller settings
      KAFKA_PROCESS_ROLES: broker,controller
      CLUSTER_ID: MkU3OEVBNTcwNTJENDM2Qk
      KAFKA_NODE_ID: 1
      KAFKA_CONTROLLER_QUORUM_VOTERS: 1@kafka:9093
      ADMIN_USERNAME: ${KAFKA_ADMIN_USERNAME:?Set KAFKA_ADMIN_USERNAME in .env}
      ADMIN_PASSWORD: ${KAFKA_ADMIN_PASSWORD:?Set KAFKA_ADMIN_PASSWORD in .env}

      # Networking settings
      KAFKA_LISTENERS: HOST://0.0.0.0:9092,DOCKER://0.0.0.0:29092,CONTROLLER://0.0.0.0:9093
      KAFKA_ADVERTISED_LISTENERS: HOST://${KAFKA_PUBLIC_HOST:-localhost}:9092,DOCKER://kafka:29092
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: HOST:SASL_PLAINTEXT,DOCKER:SASL_PLAINTEXT,CONTROLLER:SASL_PLAINTEXT
      KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
      KAFKA_INTER_BROKER_LISTENER_NAME: DOCKER

      # Authentication settings
      KAFKA_SASL_ENABLED_MECHANISMS: PLAIN
      KAFKA_LISTENER_NAME_HOST_SASL_ENABLED_MECHANISMS: SCRAM-SHA-512
      KAFKA_LISTENER_NAME_DOCKER_SASL_ENABLED_MECHANISMS: PLAIN,SCRAM-SHA-512
      KAFKA_SASL_MECHANISM_INTER_BROKER_PROTOCOL: PLAIN
      KAFKA_SASL_MECHANISM_CONTROLLER_PROTOCOL: PLAIN
      KAFKA_AUTHORIZER_CLASS_NAME: org.apache.kafka.metadata.authorizer.StandardAuthorizer
      KAFKA_SUPER_USERS: User:${KAFKA_ADMIN_USERNAME:?Set KAFKA_ADMIN_USERNAME in .env}
      KAFKA_ALLOW_EVERYONE_IF_NO_ACL_FOUND: "false"

      # Broker settings
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 1
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 1

      # Storage settings
      KAFKA_LOG_DIRS: /var/lib/kafka/data
      KAFKA_LOG_RETENTION_HOURS: 168

      # Topic settings
      KAFKA_AUTO_CREATE_TOPICS_ENABLE: "false"
    healthcheck:
      test: ["CMD-SHELL", "kafka-topics --bootstrap-server kafka:29092 --command-config /tmp/admin.properties --list > /dev/null"]
      interval: 10s
      timeout: 20s
      retries: 10
      start_period: 30s
    volumes:
      - kafka_data:/var/lib/kafka/data
    networks:
      - app-net
    entrypoint: ["bash", "/scripts/start-kafka.sh"]
    configs:
      - source: kafka-start
        target: /scripts/start-kafka.sh

  kafka-setup:
    image: confluentinc/cp-kafka:8.3.3
    entrypoint: ["bash", "/scripts/kafka-setup.sh"]
    configs:
      - source: kafka-setup
        target: /scripts/kafka-setup.sh
    environment:
      ADMIN_USERNAME: ${KAFKA_ADMIN_USERNAME:?Set KAFKA_ADMIN_USERNAME in .env}
      ADMIN_PASSWORD: ${KAFKA_ADMIN_PASSWORD:?Set KAFKA_ADMIN_PASSWORD in .env}
      PROVIDER_PORTAL_USERNAME: ${KAFKA_PROVIDER_PORTAL_USERNAME:?Set KAFKA_PROVIDER_PORTAL_USERNAME in .env}
      PROVIDER_PORTAL_PASSWORD: ${KAFKA_PROVIDER_PORTAL_PASSWORD:?Set KAFKA_PROVIDER_PORTAL_PASSWORD in .env}
      CUSTOMER_PORTAL_USERNAME: ${KAFKA_CUSTOMER_PORTAL_USERNAME:?Set KAFKA_CUSTOMER_PORTAL_USERNAME in .env}
      CUSTOMER_PORTAL_PASSWORD: ${KAFKA_CUSTOMER_PORTAL_PASSWORD:?Set KAFKA_CUSTOMER_PORTAL_PASSWORD in .env}
    depends_on:
      kafka:
        condition: service_healthy
    restart: "no"
    networks:
      - app-net

networks:
  app-net:
    driver: bridge

volumes:
  kafka_data:

configs:
  kafka-start:
    content: |
      #!/usr/bin/env bash
      set -euo pipefail
      : "$${ADMIN_USERNAME:?ADMIN_USERNAME is not set}"
      : "$${ADMIN_PASSWORD:?ADMIN_PASSWORD is not set}"

      cat > /tmp/kafka_server_jaas.conf <<EOF
      KafkaServer {
        org.apache.kafka.common.security.plain.PlainLoginModule required
          username="$${ADMIN_USERNAME}"
          password="$${ADMIN_PASSWORD}"
          user_$${ADMIN_USERNAME}="$${ADMIN_PASSWORD}";
        org.apache.kafka.common.security.scram.ScramLoginModule required
          username="$${ADMIN_USERNAME}"
          password="$${ADMIN_PASSWORD}";
      };
      EOF

      cat > /tmp/admin.properties <<EOF
      security.protocol=SASL_PLAINTEXT
      sasl.mechanism=PLAIN
      sasl.jaas.config=org.apache.kafka.common.security.plain.PlainLoginModule required username="$${ADMIN_USERNAME}" password="$${ADMIN_PASSWORD}";
      EOF

      export KAFKA_OPTS="$${KAFKA_OPTS:-} -Djava.security.auth.login.config=/tmp/kafka_server_jaas.conf"
      exec /etc/confluent/docker/run
  kafka-setup:
    content: |
      #!/usr/bin/env bash
      set -euo pipefail

      BOOTSTRAP=kafka:29092
      ADMIN_CFG=/tmp/admin.properties
      DEFAULT_PARTITIONS=3

      PROVIDER="$${PROVIDER_PORTAL_USERNAME:?PROVIDER_PORTAL_USERNAME is not set}"
      CUSTOMER="$${CUSTOMER_PORTAL_USERNAME:?CUSTOMER_PORTAL_USERNAME is not set}"

      cat > "$$ADMIN_CFG" <<EOF
      security.protocol=SASL_PLAINTEXT
      sasl.mechanism=PLAIN
      sasl.jaas.config=org.apache.kafka.common.security.plain.PlainLoginModule required username="$${ADMIN_USERNAME}" password="$${ADMIN_PASSWORD}";
      EOF

      create_account() {
        echo "==> Account $$1"
        kafka-configs --bootstrap-server "$$BOOTSTRAP" --command-config "$$ADMIN_CFG" \
          --alter --entity-type users --entity-name "$$1" \
          --add-config "SCRAM-SHA-512=[iterations=8192,password=$$2]"
      }

      acl() {
        kafka-acls --bootstrap-server "$$BOOTSTRAP" --command-config "$$ADMIN_CFG" --add "$$@" > /dev/null
      }

      owns() {
        echo "    $$1: owns $${2}*  (groups $$1.*)"
        acl --allow-principal "User:$$1" --producer --topic "$$2" --resource-pattern-type prefixed
        acl --allow-principal "User:$$1" --consumer --topic "$$2" --group "$$1." --resource-pattern-type prefixed
      }

      can_read() {
        echo "    $$1: can read $$2"
        acl --allow-principal "User:$$1" --operation Read --operation Describe --topic "$$2"
      }

      create_topic() {
        echo "==> Topic $$1 ($$2 partitions)"
        kafka-topics --bootstrap-server "$$BOOTSTRAP" --command-config "$$ADMIN_CFG" \
          --create --if-not-exists --topic "$$1" --partitions "$$2" --replication-factor 1
      }

      create_account "$$PROVIDER" "$${PROVIDER_PORTAL_PASSWORD}"
      create_account "$$CUSTOMER" "$${CUSTOMER_PORTAL_PASSWORD}"

      echo "==> Ownership"
      owns "$$PROVIDER" provider.
      owns "$$CUSTOMER" customer.

      # p: provider topic that CP may read, c: customer topic that PP may read, i: provider topic for PP only
      TOPICS="p:account.events,i:catalogue.room-events"
      IFS=',' read -ra ENTRIES <<< "$$TOPICS"
      for entry in "$${ENTRIES[@]}"; do
        entry="$${entry//[[:space:]]/}"
        [ -z "$$entry" ] && continue
        IFS=':' read -r side name partitions <<< "$$entry"
        partitions="$${partitions:-$$DEFAULT_PARTITIONS}"

        case "$$side" in
          p) owner_prefix=provider.; reader="$$CUSTOMER" ;;
          c) owner_prefix=customer.; reader="$$PROVIDER" ;;
          i) owner_prefix=provider.; reader="" ;;
          *) echo "Bad TOPICS entry '$$entry': must start with p:, c: or i:" >&2; exit 1 ;;
        esac
        if [[ ! "$$name" =~ ^[A-Za-z0-9._-]+$$ ]]; then
          echo "Bad TOPICS entry '$$entry': topic name may only use letters, digits, . _ -" >&2; exit 1
        fi
        if [[ ! "$$partitions" =~ ^[1-9][0-9]*$$ ]]; then
          echo "Bad TOPICS entry '$$entry': partitions must be a whole number" >&2; exit 1
        fi

        topic="$$owner_prefix$$name"
        create_topic "$$topic" "$$partitions"
        [ -z "$$reader" ] || can_read "$$reader" "$$topic"
      done

      echo "==> Done. Permissions now in place:"
      kafka-acls --bootstrap-server "$$BOOTSTRAP" --command-config "$$ADMIN_CFG" --list
```
