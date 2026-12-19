# Kafka with Team 11: hosting, timeline, topics and message rules (#37)

**Card:** #37 · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh
**Status:** proposal; waiting for Team 11's written answers (`docs/team11-qna-questions-note.md`, sent 16 Dec). Once they
answer, the Internal contract, the CP–PP agreement and the hosting plan's record are updated to match (§12) and this
becomes the frozen reference.
**Update 16 Dec (from Team 11 in chat):** there is no shared broker during development. Each team runs its own Kafka
in Docker, and the two portals connect **only at the demo, over the local network (LAN)**, to Team 11's broker. §1, §2
and §10 are changed to match; the topics, envelope, keys, permissions and resend rules (§3 – §8) are unchanged.
**Sources:** Kafka hosting plan (`docs/infra/38-kafka-hosting-plan.md`, PR #53: who hosts, network, security,
storage); Internal contract "Kafka topics and envelope", "Resend and repeats", "Kafka access"; CP–PP agreement
(`docs/api-contract/PP-Agreement/CP-PP-Agreement.md`: channels, resends, trust); Team 11's External contract v2.1
(3 Dec, `SharedDocumentation/API Contract/Team11/`); rating read plan (PR #52, comment paging); data dictionary §11
(`kafka_request`, `inbox_message`, `core_outbox`); M2 key dates (`docs/M2-contribution-tracker.md` §1); team notes
of 12–13 Dec.

This one document is everything both teams need for Kafka: **where** the broker runs and **how** to connect (§1),
**when** each step happens (§2), and **what** travels on it (§3–§8). Our open questions to Team 11 are in
`docs/team11-qna-questions-note.md`.

**What "frozen" means:** from 22 Dec both portals build against exactly these topics, keys, envelope and rules.
A change after that needs both teams to agree in writing. A change to a message body that the other side can't ignore
also raises `schemaVersion` (`"1.0"` → `"1.1"`); adding an optional field does not.

---

## 0. At a glance

| | Decided (CP side) | Team 11 to confirm or tell us |
|---|---|---|
| **Where** | Each team develops on its **own local broker**; at the demo CP connects to **Team 11's** broker over **LAN** | the LAN address on the day, a main + backup contact |
| **How** | username/password (SASL), port 9092, both machines on the same network | the Kafka version, the SASL variant and whether they use TLS (A2) |
| **When** | local development from 22 Dec; a joint test on Team 11's broker before the demo, proposed by **Thu 31 Dec** | the test date (A4) |
| **What** | the same 7 topics, 1 partition each, 7-day retention; per-topic write/read permissions; message keys; resend, retry and replay rules | the 10 points in §9 |

---

## 1. Hosting: where and how

Decided by Tài on 13 Dec (hosting plan #38, PR #53) that Team 11 hosts; changed on 16 Dec to a LAN connection at the
demo only.

### 1.1 Who and where

- **Development:** each team runs its own `apache/kafka` broker in Docker on its own machine (CP: with the fake Provider
  Portal, `39-fake-pp-responder-plan.md`). Nothing is shared.
- **Demo:** **Team 11 runs the broker** that both portals use. They create the logins, so logins, permissions and topics
  stay in one place. CP connects from the same local network.
- **Team 11 names a main and a backup contact** who can restart the broker for the joint test and the demo.
- If the two machines can't reach each other on the venue network (some Wi-Fi blocks devices from seeing each other),
  use a phone hotspot or a cable. Check this at the joint test, not on the day.

### 1.2 The broker

| Setting | Value |
|---|---|
| Software | the official **`apache/kafka`** Docker image, KRaft mode (no ZooKeeper), one combined broker/controller |
| Version | one exact version tag, never `latest`; Team 11 picks it and tells us, so both teams' clients match |
| Storage | data and metadata in named Docker volumes: a restart keeps everything; volumes are never deleted during troubleshooting |
| Automatic topic creation | **off** (`auto.create.topics.enable=false`) |
| Single-broker limits | replication 1 for the topics and Kafka's own offsets topic. This is a development setup, not a high-availability one: if the machine goes down, both teams stop until it's back |

### 1.3 Network

- **LAN only:** both teams' machines on the same network. No public address, VPN or firewall allow-list.
- **Client port 9092**; Team 11's machine must allow it in from the local network.
- The broker **advertises its LAN address** (an external listener), not `localhost` or a Docker service name, so the
  address Kafka hands back works from our machine **and from inside our backend container**. Without this, the port
  opens but the connection fails.
- **Controller port 9093** stays inside their Docker network.
- Browsers never connect to Kafka; each frontend talks only to its own backend.

### 1.4 Security and the logins

- A **username and password** (SASL) on the client port. The variant (PLAIN or SCRAM) and whether TLS is used on the LAN
  are open with Team 11 (A2); CP's settings read both from environment variables.
- **Team 11 creates both logins** (one for CP, one for PP) and the permissions in §6.
- They send CP's username and password (and a CA certificate, if they use TLS) **privately** (a direct message to Tài or Minh), never
  in a repository or the group chat. We keep them in our private `infra/.env`, which git ignores.
- On Kafka the login replaces the shared `X-Service-Auth` header; the header stays for REST calls (§6).

### 1.5 How both backends connect

Both teams use the same client settings (each maps them to its own Kafka client):

| Setting | Value |
|---|---|
| Bootstrap servers | `<Team 11's LAN address>:9092` (development: the local broker) |
| Security protocol | `SASL_PLAINTEXT` or `SASL_SSL`, as Team 11 answers (development: `PLAINTEXT`) |
| SASL mechanism | as Team 11 answers (A2) |
| Producer | `acks=all`, idempotence on |
| Client id | `sea-cp-<environment>` / `sea-pp-<environment>` |
| Consumer group | `sea-cp` / `sea-pp` (§6) |

On CP's side this goes into the backend's `application.yml` as environment variables (`KAFKA_BOOTSTRAP_SERVERS`, …),
with the values only in `infra/.env`. Only the **Partner client** connects to Kafka.

### 1.6 When the broker is down

- Messages in flight follow the resend rules (§7). A timeout never counts as proof that a booking or payment failed.
- The host restarts the broker **with the same volumes**; both clients reconnect by themselves.
- The contact named in §1.1 is who we message.

---

## 2. Timeline: when

Changed on 16 Dec: nothing is shared until the joint test. Team 11 confirms the test date (A4).

| By | What | Who |
|---|---|---|
| **Mon 21 Dec** | Team 11 answers the questions file | Team 11 |
| **22–31 Dec** (Sprint 4) | CP builds the Kafka link against its local broker and the fake PP | Tài |
| **by Thu 31 Dec** (to agree) | Joint test on Team 11's broker over LAN: §10 rows 1–7, then a booking with its outcome and payout status | both teams |
| **Fri 1 Jan, 18:00** | M2 API contract in the squad repo, with this frozen version | both teams |
| **Wed 6 Jan** | Code freeze: no topic, key or message change after this | both teams |
| **Wed 13 Jan, 18:00** + interview | Both machines on the same network; Team 11's broker running | both teams |

---

## 3. The seven topics

The names were agreed on 3 Dec and are the same in both teams' contracts. What's new here is who writes, who reads and
the key, plus the topic settings the hosting plan (#38) left to this card.

| Topic | Created by | Written by | Read by | Message key | Carries |
|---|---|---|---|---|---|
| `pp.requests` | PP | **CP** | PP | see §5 | CP's requests to PP: `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `pp.responses` | PP | **PP** | CP | `correlationId` | PP's replies to those requests, except `event.favorited` (its answer comes on `cp.events`) |
| `booking.outcome` | PP | **PP** | CP | `cpOrderId` | `booking.outcome.record`: booking confirmed, cancelled or rejected |
| `payout.status` | PP | **PP** | CP | `cpOrderId` | `payout.status.record`: return-payout updates |
| `cp.requests` | CP | **PP** | CP | `providerId` | PP's requests to CP: `rating.stats.get` |
| `cp.responses` | CP | **CP** | PP | `correlationId` | CP's replies to `rating.stats.get`, and CP's acknowledgement (`recorded` / `duplicate`) of every `booking.outcome` and `payout.status` message |
| `cp.events` | CP | **PP** | CP | `eventId` | `event.notification`: the event suggestion with its top 2 providers. It **is the reply** to `event.favorited`: it repeats that request's `correlationId` (External contract 5c) |

"Created by" follows the contract: CP creates `cp.events` itself (PP SRS, PP-EVENT-U01), so CP's login is allowed to
create its three topics (§6).

**The answer to `event.favorited` is `event.notification` on `cp.events`**, with the request's `correlationId`. This
is the **one exception** to the usual rule that a reply repeats the request's `operation`. There is no second answer
on `pp.responses`. It uses the reply envelope of §4, keyed by the request's `eventId` (§5):

- **Success:** `ok: true`, `error: null`, `data` = the suggestion. A city with no providers to suggest is still a
  success, with `providers: []` (as agreed for a city with no providers).
- **Failure:** `ok: false`, `data: null`, `error` set, same `correlationId`.

CP's resend logic (§7) waits on `cp.events` for this operation; waiting on `pp.responses` would resend a request that
already succeeded, forever. Team 11 confirms this in their answers (questions file).

**Settings for every topic:**

| Setting | Value | Why |
|---|---|---|
| Partitions | **1** | One broker, low volume; every topic keeps strict order. The keys in §5 still matter if partitions are ever added. |
| Replication factor | 1 (min in-sync replicas 1) | Only one broker exists. A development limit, not a reliability claim. |
| Retention | **7 days**, delete (no compaction) | Long enough for resends, later retries and debugging. |
| Message format | JSON, UTF-8, the envelope of §4 as the message value | |

---

## 4. Envelope

Unchanged from the 3 Dec agreement; both contracts already match.

```jsonc
// Request
{ "schemaVersion": "1.0", "messageId": "…", "correlationId": "…", "operation": "catalogue.search",
  "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-01-05T03:00:00Z", "data": { … } }

// Reply: the same fields plus
{ …, "ok": true, "data": { … }, "error": null }
{ …, "ok": false, "data": null, "error": { "code": "QUOTE_EXPIRED", "message": "…", "details": [] } }
```

- `messageId`: new for every message; a **resend keeps it**.
- Every reply carries both `ok` and `error`, including `event.notification` (§3). Our External contract §5c example
  still shows a successful `event.notification` without them; the contract sync adds `"ok": true, "error": null`.
- `correlationId`: chosen by the requester; the reply repeats it.
- `booking.outcome.record` and `payout.status.record` are sent by PP like requests, with their own `messageId` and
  `correlationId`; CP's acknowledgement on `cp.responses` repeats the `correlationId`. The `outcomeId` inside `data`
  is a separate id: CP ignores a repeated `outcomeId` (External contract 7e).

---

## 5. Message keys

The key decides the partition. Every key below is a field the message already carries, so the sender never has to
invent one.

| Messages | Key | Reason |
|---|---|---|
| `booking.create`, `booking.cancel` | `cpOrderId` | both are on `pp.requests`, so a cancel never overtakes its create |
| `booking.quote.create` | `correlationId` | a quote comes **before** the order exists, so there is no `cpOrderId` yet (External 7a) |
| `booking.eligibility.get` | `bookingRef` | the review check is about one booking (External 6c) |
| `booking.outcome.record`, `payout.status.record` | `cpOrderId` | keeps each topic's messages for one order together |
| `event.favorited`, `event.notification` | `eventId` | |
| `rating.stats.get` | `providerId` | |
| `catalogue.*` requests | `correlationId` | no ordering needed |
| every other reply (`pp.responses`, `cp.responses`) | `correlationId` | |

**What a key can't do.** A key keeps order **inside one topic** only. A booking outcome (`booking.outcome`) and a
payout update (`payout.status`) for the same order can arrive in either order, for example payout v4 before
cancellation v3. So CP never relies on arrival order across topics: it keeps the **last applied version of the booking
part and of the payout part separately** (External 7e) and applies each message whose version is higher than the last
one **for its own part**. In that example, with the booking part at v2, CP applies payout v4 and then still applies
cancellation v3. §10 row 8 tests this.

**Partitions stay at 1 until the interview.** Adding partitions moves keys to different partitions, which can reorder
messages for one key in flight. It's a change to this frozen setup, so both teams would have to agree it first.

---

## 6. Who may write and read: the permission table

The 11 Dec wording, "each team writes only to its own request topics and reads only its own reply topics", is too
literal: PP could never answer on `pp.responses`, and CP could never read `booking.outcome`. This table replaces it.
It is what the broker's access rules (ACLs) enforce, per login:

| Login | May **create** | May **write** to | May **read** from | Consumer group |
|---|---|---|---|---|
| CP (the username PP issues to CP) | `cp.requests`, `cp.responses`, `cp.events` | `pp.requests`, `cp.responses` | `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events` | `sea-cp` |
| PP (PP's own username) | `pp.requests`, `pp.responses`, `booking.outcome`, `payout.status` | `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events` | `pp.requests`, `cp.responses` | `sea-pp` |

- **Names:** the consumer groups reuse the system names of the envelope (`sea:cp`, `sea:pp`), with a hyphen instead of
  the colon, keeping to the characters Kafka allows in topic names (letters, digits, `.`, `_`, `-`) so every Kafka
  name follows one style. The usernames are whatever PP issues (agreed 11 Dec).
- **On CP's side only the Partner client** (BE container diagram) connects to Kafka, with this login and group.
- **One consumer group per team**, and only one running instance per team joins it during integration. A developer's
  laptop or the fake PP (#39) must never join these groups or use these logins; the fake runs on its own local broker.
- **No `X-Service-Auth` header on Kafka.** On Kafka, the SASL/SCRAM login and this table are the trust check. The shared
  header stays for REST calls only (Team 11's v2.1 says "every partner message carries the header"; §9 item 3).

---

## 7. Resends, repeats and reply replay

The 11 Dec rule, written once for both sides, with the details both teams need to build it: what is stored, for how
long, and what happens after a restart.

**1. Resends.** The requester waits **5 s** for a reply. With no reply it resends **up to 3 times**, waiting **1 s, 3 s
and 9 s** between tries. Each resend keeps the same `messageId` and `correlationId`.

**2. After the last resend**, the requester treats the partner as unavailable:
- **Read requests are dropped** and a late reply is ignored: `catalogue.*`, `booking.quote.create`,
  `booking.eligibility.get`, `rating.stats.get`. A customer waiting on screen already got `504 PARTNER_TIMEOUT` after
  the first 5 s. Asking again later is a **new** request with new ids.
- **Commands are kept and retried later** with the same ids: `booking.create`, `booking.cancel`, `event.favorited`,
  and PP's `booking.outcome.record` and `payout.status.record`. Nothing that moves money or sends a notification is
  dropped. A late reply to a kept command is **still accepted**: on CP's side it closes the `UNKNOWN` booking command,
  because the request stays open (`kafka_request.status = PENDING`) until a reply or the end of the retry window.

**3. The retry window: 1 hour.** After the 1/3/9 s resends, a kept command is retried **every 60 seconds** for up to
**1 hour** after its first send. That covers a backend restarting or a laptop waking up. After that the sender stops,
marks it `FAILED` and alerts a person, who settles it with the other team. A booking command stays `UNKNOWN` until
then: CP never books or charges again with new ids.

The replay records in point 5 are kept for **7 days**, much longer than this window, so every resend is still
recognised as a repeat. 7 days also matches the topic retention (§3): a consumer that restarts can read a message
from the topic again even without a resend, and that has to be caught as a repeat too.

**4. Same ids after a restart.** The ids of a kept command are saved **before** its first send, in the same database
transaction as the business change, so a restart resends with exactly the same ids:
- on CP's side, `messageId` = `core_outbox.message_id` and `correlationId` = `kafka_request.request_id` (data dictionary
  §11). This covers `booking.create`, `booking.cancel` **and** `event.favorited` (the **Reminder scheduler**, M1 BE component, writes both rows when a
  suggestion falls due);
- on PP's side, the same for its outcome and payout messages (PP's own pending-message table).

**5. Replay: the receiver does the work once and stores its answer.** For every request it handles, the receiver saves
the **request's `messageId`, a hash of its body and the answer it sent**, and keeps them for at least **7 days**:
- **A repeat** (same `messageId`, same hash) gets the **stored answer** again. The work is not redone, and a read is not
  recomputed: a rating reply resent after a review changed must be the original reply, not a new page or
  `COMMENTS_CHANGED`. The one exception is CP's acknowledgement of a repeated outcome or payout (point 6).
- **A conflict** (same `messageId`, different body) is not processed. The receiver puts it aside for a person to check
  (CP: `inbox_message.status = QUARANTINED`) and answers `ok: false`, `INVALID_REQUEST`, "messageId reused with a
  different body".
- **Order of steps:** save the answer, commit, then send. A crash after the commit and before the send is safe: the
  resend gets the saved answer.
- **On CP's side** this is `inbox_message`, keyed by the envelope `messageId` (an outcome's `outcomeId` as well, so a
  repeated outcome sent under a new `messageId` is still caught). Today that table stores only what came in, so it gets
  two columns for the answer: `response` and `responded_at` (§12, data dictionary). For a **new** rating request, CP
  reads the provider's statistics version on the selected review shard, then looks up the aggregates in Cache Redis
  **under that version**; comments and any missing aggregates are read on the same shard snapshot (#36 §4). The reply
  is saved in the core database before it is sent, and an identical retry replays the saved reply. So a cached older
  version is never served to a fresh request, and if the shard is down a fresh request reports unavailability even on
  a cache hit.
- **On PP's side** PP keeps its replies to CP's requests the same way.

**6. Acknowledgements for outcomes and payouts.** CP answers each `booking.outcome.record` and `payout.status.record`
on `cp.responses`:
- **first time** — `recorded: true, duplicate: false`: applied now (or ignored because its version is not higher for
  its part, §5); saved with the change in one transaction;
- **a repeat with the same data** — `recorded: true, duplicate: true`: this `messageId` or `outcomeId` was already handled with the same content, for example
  because the first acknowledgement was lost after a crash.

Both mean "CP has it": PP stops resending on either. A message with no acknowledgement is resent by points 1–3.

**This is the one exception to the replay in point 5:** a repeated outcome or payout gets the `duplicate`
acknowledgement, not a copy of the first one, so PP can tell a repeat from a first delivery. The first acknowledgement
stays saved unchanged. Replies to reads and to other commands are replayed exactly as stored.

**Same `outcomeId`, different data is a conflict, not a repeat.** `duplicate: true` is only for an outcome or payout
with the **same data**. If outcome O1 was applied from message M1 and O1 comes again in a new message M2 with a
different order, status or version content, CP does **not** apply M2 and does **not** call it a duplicate. It puts M2
aside for a person to check (as in point 5, `QUARANTINED`), answers `ok: false`, `INVALID_REQUEST`, "outcomeId reused
with different data", and the original result stays available for replay. Test: apply O1 under M1, then receive O1
under M2 with a different status; the booking is unchanged, M2 is quarantined and M1's acknowledgement can still be
replayed.

---

## 8. Message bodies

The bodies are those in the Internal contract (CP's side) and Team 11's External contract (PP's side). The Kafka body
(`data`) is the REST body of the same operation, **plus every id that REST puts in the path or query string**, because
a Kafka message has no URL. For example, `booking.cancel` carries `bookingRef` in `data` (REST:
`POST /bookings/{bookingRef}/cancel`), `booking.eligibility.get` carries `bookingRef` and `customerId`,
`catalogue.provider.get` carries `providerId` with the search fields, and `catalogue.search` carries its query fields.
The names are the same as in REST.

**Search fields (agreed at the squad meeting on 11 Dec).** `catalogue.search` uses the new names; `catalogue.provider.get`
takes the same data plus `providerId`:

```json
{"cityId":"VN-HCM","keyword":"wifi","providerTypes":["HOTEL"],"roomTypes":["DOUBLE"],"amenities":["FREE_WIFI"],"checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}
```

Team 11's v2.1 §§2.1–2.2 still shows the old names (`term`, single filters, `services`, `guests`). A receiver that
ignores unknown fields would silently drop our filters, so both sides test this exact message (§9 row 11).

One more body changed after 3 Dec:

**`rating.stats.get` (PP → CP), comment paging** (agreed in chat on 13 Dec, PR #52):

- Request `data`: `providerId`; optional `scope[]`; optional **`commentsCursor`**; optional **`commentsLimit`**
  (1–20, default 20).
- Reply `data`: as before, with up to `commentsLimit` comments and the next `commentsCursor` (null on the last page).
- New errors (reply `ok: false`):
  - `COMMENTS_CHANGED`: a review was added, edited or deleted since the first page; load again from page one;
  - `INVALID_COMMENTS_LIMIT`: `commentsLimit` outside 1–20.

These are optional fields with a default, so `schemaVersion` stays `"1.0"`.

---

## 9. Where the two contracts differ today

What Team 11 must confirm so both documents say the same thing:

| # | Topic | CP's contract (after 11 Dec) | Team 11's v2.1 (3 Dec) | Proposal |
|---|---|---|---|---|
| 1 | First wait before resending | 5 s, then 1/3/9 s | resends after 1/3/9 s (no first wait) | **5 s first** (agreed at Squad Meeting 2), as in §7 |
| 2 | What is kept after the last resend | only event requests | booking, cancel, outcome, payout and event messages; read requests dropped | **Team 11's list** (CP already retries booking commands with the same identity), as in §7 |
| 3 | Trust on Kafka | SASL/SCRAM login over TLS | the shared header on every partner message | **login + permission table on Kafka; header on REST only** (§6) |
| 4 | Topic permissions | "own request topics / own reply topics" | not written | **the table in §6** |
| 5 | Rating comment paging | External §6b has `commentsCursor`; `commentsLimit`, `COMMENTS_CHANGED` and `INVALID_COMMENTS_LIMIT` were agreed on 13 Dec and are added by the contract sync (#59) | `commentsCursor`, newest 20 | **§8** |
| 6 | Hosting, dates, keys, partitions, retention, consumer groups | hosting plan only | not written | **§1, §2, §3, §5, §6** |
| 7 | The answer to `event.favorited` | External §5c: `event.notification` repeats the request's `correlationId` (the example has no `ok` / `error`) | §2.10 names `cp.events`, but doesn't say it is the only answer | **that message is the only answer: `ok: true, error: null` on success, `ok: false, data: null` on failure, `providers: []` is a success; nothing on `pp.responses`** (§3) |
| 8 | Ids in the URL on Kafka | not written | not written | **inside `data`, same names** (§8) |
| 9 | Retry window and ids after a restart | "retried later" | "retried later" | **every 60 s for up to 1 hour, ids saved before the first send** (§7 points 3–4) |
| 10 | Replay of answers | PP replays; CP re-reads ratings | PP replays stored replies | **both sides store the answer with the `messageId` and a body hash for 7 days; a different body is refused; a repeated outcome or payout gets `duplicate: true`** (§7 points 5–6) |
| 11 | Search fields | `cityId`, `keyword`, `providerTypes[]`, `roomTypes[]`, `amenities[]`, `checkIn`, `checkOut`, `cursor`, `pageSize` (agreed 11 Dec) | §§2.1–2.2: `term`, single filters, `services`, `guests` | **the agreed names**; both sides decode the §8 example (§8) |

---

## 10. Checks at the joint test

From the hosting plan (#38 §6). Each row is recorded with the date, who ran it and from where; passwords are never
shown in the evidence.

| # | Check | Passes when | By |
|---|---|---|---|
| 1 | Network | our machine **and backend container** reach `<Team 11's LAN address>:9092` | joint test |
| 2 | Address | each client is handed the LAN address, not `localhost` or a container name | joint test |
| 3 | Logins and permissions | the right login works; a wrong password fails; each team can't write or read outside §6 | joint test |
| 4 | Topics | exactly the 7 names, with the §3 settings; a misspelt topic is not created automatically | joint test |
| 5 | Round trip | a test message each way on a temporary topic `test.cp-pp`: the host creates it with write and read for both logins for that day only, then deletes the topic and those permissions | joint test |
| 6 | Real messages | `catalogue.cities.list` CP → PP and back; `rating.stats.get` PP → CP and back; one successful and one failed `event.notification`, and one with `providers: []`; `catalogue.search` with the §8 example; a booking with its outcome, payout status and acknowledgements | Sprint 4 |
| 7 | Repeats | a resent message with the same `messageId` gets the stored answer and nothing happens twice; a rating reply resent after a review changed is still the original; an answer whose send was cut off after the commit is sent on the resend; the same `messageId` with a different body is put aside; a repeated outcome or payout gets `duplicate: true`; the same `outcomeId` with different data is quarantined, not acknowledged as a duplicate (§7 point 6) | Sprint 4 |
| 8 | Order across topics | payout v4 arrives before cancellation v3 while the booking part is at v2: CP applies both (§5) | Sprint 4 |
| 9 | Restart | the host restarts the broker with its volumes; topics and consumer positions are still there; both sides reconnect. A backend restarted with a kept command pending resends it with the same ids | Sprint 4 |

---

## 11. Message to Team 11

Replaced on 16 Dec: the questions were sent as group A of `docs/team11-qna-questions-note.md` (A1 – A15), together with
the other open questions. Record Team 11's answers there.

---

## 12. After Team 11 confirms

- [ ] **Tài:** record their answer on card #37 (screenshot or quote) and set **Status** above to "frozen on <date>".
- [ ] **Minh:** fill the hosting plan's agreement record (#38 §8) with their answers (address, version, contacts,
      SCRAM variant), and point its "Topic/group/retention freeze reference" row to this file. Card #38 can then move on.
- [ ] **Internal and External contracts, and `Team12_API_Endpoints.md`** (all three repeat these sections), "Kafka topics and envelope": add the written-by / read-by / key columns; replace the
      "Kafka access" permission sentence with the §6 table; update "Resend and repeats" to §7 (the kept-and-retried
      list and the reply replay).
- [ ] **CP–PP agreement**: the channels, resends and trust rules (the same three changes, in plain words).
- [ ] **SharedDocumentation**: Team 12's contract files; Team 11 updates its own External contract (items 1, 3, 5 of §9).
- [ ] **Data dictionary (Tài):** `inbox_message` "Enforced by" says "authenticate the PP caller (X-Service-Auth)":
      add "on Kafka: the broker login and the §6 permissions". Add `response` (jsonb) and `responded_at` for the stored
      answer (§7 point 5), keep rows at least 7 days, and note that `event.favorited` also goes through `core_outbox` +
      `kafka_request` (§7 point 4). `kafka_request.next_retry_at`: after the 1/3/9 s resends, every 60 seconds up to
      1 hour, then `FAILED`. `kafka_request.reply_topic`: its example says `'pp.responses'`; add `'cp.events'` for
      `event.favorited` (§3). Also (Minh, #66 review):
      - store the **first-send time or the retry deadline** on `kafka_request`, so a restart at minute 59 doesn't
        start another hour;
      - `inbox_message` has one source-event id today: write how **both** identities are enforced (the envelope
        `messageId` and an outcome's `outcomeId`, e.g. a unique index on each);
      - a conflicting body (§7 point 5) is stored as its own quarantined row and **never overwrites** the original
        replay record;
      - **a second row reusing an `outcomeId` must not fail to insert** (Minh, #66 review): with a unique index on each
        id, the conflicting message (§7 point 6, same `outcomeId`, different data) couldn't even be saved. Keep the
        quarantine evidence in a **separate place** (a quarantine table or column), or make the unique indexes cover
        only the accepted, canonical rows.
- [ ] **External contract §5c:** add `"ok": true, "error": null` to the `event.notification` example, plus a failure
      example (§3).
- [ ] **Backend (Minh / Tài):** add the §1.5 Kafka settings to `application.yml` and `infra/.env.example` (values only
      in the private `.env`).
- [ ] **Fake PP (#39)**: builds on §3–§8, on its own local broker.
