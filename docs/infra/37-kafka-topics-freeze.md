# Kafka with Team 11: hosting, timeline, topics and message rules (#37)

**Card:** #37 · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh
**Status:** proposal; waiting for Team 11's written confirmation (§11). Once they confirm, the Internal contract, the
CP–PP agreement and the hosting plan's record are updated to match (§12) and this becomes the frozen reference.
**Sources:** Kafka hosting plan (`docs/infra/38-kafka-hosting-plan.md`, PR #53: who hosts, network, security,
storage); Internal contract "Kafka topics and envelope", "Resend and repeats", "Kafka access"; CP–PP agreement
(`docs/api-contract/PP-Agreement/CP-PP-Agreement.md`: channels, resends, trust); Team 11's External contract v2.1
(3 Dec, `SharedDocumentation/API Contract/Team11/`); rating read plan (PR #52, comment paging); data dictionary §11
(`kafka_request`, `inbox_message`, `core_outbox`); M2 key dates (`docs/M2-contribution-tracker.md` §1); team notes
of 12–13 Dec.

This one document is everything both teams need for Kafka: **where** the broker runs and **how** to connect (§1),
**when** each step happens (§2), and **what** travels on it (§3–§8). The chat message in §11 asks Team 11 to confirm
all of it at once.

**What "frozen" means:** from Sprint 3 both portals build against exactly these topics, keys, envelope and rules.
A change after that needs both teams to agree in writing. A change to a message body that the other side can't ignore
also raises `schemaVersion` (`"1.0"` → `"1.1"`); adding an optional field does not.

---

## 0. At a glance

| | Decided (CP side) | Team 11 to confirm or tell us |
|---|---|---|
| **Where** | Team 11 hosts **one** Kafka broker in Docker on a machine with a stable public address | the address, the machine, a main + backup contact |
| **How** | TLS + username/password (SASL/SCRAM), port 9092, firewall allows only our two teams, no VPN | the SCRAM variant, the Kafka version, how they send us the login and certificate |
| **When** | broker up and topics created by **Fri 18 Dec**, connection tested by **Mon 21 Dec**, real messages in Sprint 4, kept running until the interview | that the dates work for them |
| **What** | the same 7 topics, 1 partition each, 7-day retention; per-topic write/read permissions; message keys; resend rules | the 6 differences in §9 |

---

## 1. Hosting: where and how

Decided by Tài on 13 Dec (hosting plan #38, merged in PR #53). Team 11 still has to confirm it (§11).

### 1.1 Who and where

- **Team 11 hosts and runs the broker.** They already create the Kafka logins (agreed 11 Dec), and logins live on the
  broker, so hosting it keeps logins, permissions and topics in one place.
- **Team 11 names a main and a backup contact** who can restart the broker, from setup until the interview.
- **One machine with a stable public address**, preferably a DNS name (otherwise a fixed IP). It runs
  **continuously** from setup until **Wed 13 Jan 2027, 18:00 and the interview**, with sleep turned off. Machine and
  any cost are Team 11's choice; they tell us what they picked.
- **If Team 11 can't host** by the date in §2, they tell us by **Wed 16 Dec** and both teams agree a fallback (one
  nominated machine, same settings). It's recorded in the hosting plan with its limits.

### 1.2 The broker

| Setting | Value |
|---|---|
| Software | the official **`apache/kafka`** Docker image, KRaft mode (no ZooKeeper), one combined broker/controller |
| Version | one exact version tag, never `latest`; Team 11 picks it and tells us, so both teams' clients match |
| Storage | data and metadata in named Docker volumes: a restart keeps everything; volumes are never deleted during troubleshooting |
| Automatic topic creation | **off** (`auto.create.topics.enable=false`) |
| Single-broker limits | replication 1 for the topics and Kafka's own offsets topic. This is a development setup, not a high-availability one: if the machine goes down, both teams stop until it's back |

### 1.3 Network

- **Client port 9092**, reachable only from the two teams' backend addresses (firewall allow-list). Each team sends its
  backend's public address(es) to the host.
- **Controller port 9093 is never opened** to the internet.
- **No VPN.**
- The broker **advertises its public address**, not `localhost` or a Docker service name, so the address Kafka hands
  back to clients works from both teams' machines **and from inside their backend containers**.
- Browsers never connect to Kafka; each frontend talks only to its own backend.

### 1.4 Security and the logins

- **TLS** on the client port, plus **SASL/SCRAM** username and password (proposed `SCRAM-SHA-256`).
- **Team 11 creates both logins** (one for CP, one for PP) and the permissions in §6.
- They send CP's username, password and the **CA certificate privately** (a direct message to Tài or Minh), never
  in a repository or the group chat. We keep them in our private `infra/.env`, which git ignores.
- On Kafka the login replaces the shared `X-Service-Auth` header; the header stays for REST calls (§6).

### 1.5 How both backends connect

Both teams use the same client settings (each maps them to its own Kafka client):

| Setting | Value |
|---|---|
| Bootstrap servers | `<public address>:9092` |
| Security protocol | `SASL_SSL` |
| SASL mechanism | `SCRAM-SHA-256` (or the variant Team 11 confirms) |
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

Proposed dates, built back from the M2 deadlines. Team 11 confirms or proposes others (§11).

| By | What | Who |
|---|---|---|
| **Wed 16 Dec** | Team 11 confirms this document (or sends changes) and answers the hosting questions in §11 | Team 11 |
| Wed 16 Dec | CP sends its backend address(es) for the allow-list | Tài / Minh |
| **Fri 18 Dec** | Broker running at the public address; PP's 4 topics created; both logins and the §6 permissions set up; CP's login and CA certificate sent privately | Team 11 |
| Fri 18 Dec | CP creates its 3 topics (`cp.requests`, `cp.responses`, `cp.events`) with its own login, using the §3 settings | Minh |
| **Mon 21 Dec** (Sprint 3 ends) | Connection checks from both teams' backend containers: §10 rows 1–5 | Minh + a Team 11 member |
| **22–31 Dec** (Sprint 4) | Real messages both ways: city list, rating statistics, an event suggestion, a booking with its outcome and payout status. End-to-end test with Team 11 by **Thu 31 Dec** | both teams |
| **Fri 1 Jan, 18:00** | M2 API contract in the squad repo, with this frozen version | both teams |
| **Wed 6 Jan** | Code freeze: no topic, key or message change after this | both teams |
| **Wed 13 Jan, 18:00** + interview | The broker stays up at the same address with the same data, for the demo | Team 11 |

---

## 3. The seven topics

The names were agreed on 3 Dec and are the same in both teams' contracts. What's new here is who writes, who reads and
the key, plus the topic settings the hosting plan (#38) left to this card.

| Topic | Created by | Written by | Read by | Message key | Carries |
|---|---|---|---|---|---|
| `pp.requests` | PP | **CP** | PP | see §5 | CP's requests to PP: `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `pp.responses` | PP | **PP** | CP | `correlationId` | PP's replies to those requests |
| `booking.outcome` | PP | **PP** | CP | `cpOrderId` | `booking.outcome.record`: booking confirmed, cancelled or rejected |
| `payout.status` | PP | **PP** | CP | `cpOrderId` | `payout.status.record`: return-payout updates |
| `cp.requests` | CP | **PP** | CP | `providerId` | PP's requests to CP: `rating.stats.get` |
| `cp.responses` | CP | **CP** | PP | `correlationId` | CP's replies to `rating.stats.get`, and CP's acknowledgement (`recorded` / `duplicate`) of every `booking.outcome` and `payout.status` message |
| `cp.events` | CP | **PP** | CP | `eventId` | `event.notification`: the event suggestion with its top 2 providers |

"Created by" follows the contract: CP creates `cp.events` itself (PP SRS, PP-EVENT-U01), so CP's login is allowed to
create its three topics (§6).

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
- `correlationId`: chosen by the requester; the reply repeats it.
- `booking.outcome.record` and `payout.status.record` are sent by PP like requests, with their own `messageId` and
  `correlationId`; CP's acknowledgement on `cp.responses` repeats the `correlationId`. The `outcomeId` inside `data`
  is a separate id: CP ignores a repeated `outcomeId` (External contract 7e).

---

## 5. Message keys

The key decides the partition. With one partition it doesn't change anything today, but it's fixed now so that adding
partitions later can't break ordering.

| Messages | Key | Reason |
|---|---|---|
| `booking.create`, `booking.cancel`, `booking.quote.create`, `booking.eligibility.get` | `cpOrderId` (eligibility: `bookingRef`) | everything about one order stays in order (a cancel never overtakes its create) |
| `booking.outcome.record`, `payout.status.record` | `cpOrderId` | the per-order version numbers are applied in order |
| `event.favorited`, `event.notification` | `eventId` | |
| `rating.stats.get` | `providerId` | |
| `catalogue.*` requests | `correlationId` | no ordering needed |
| every reply (`pp.responses`, `cp.responses`) | `correlationId` | |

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

The 11 Dec rule, written once for both sides:

1. The requester waits **5 s** for a reply.
2. With no reply it resends **up to 3 times**, waiting **1 s, 3 s and 9 s** between tries. Each resend keeps the same
   `messageId` and `correlationId`. On CP's side, Background jobs resend through the Partner client using the
   `kafka_request` row (`request_id` = `correlationId`, `next_retry_at`, `attempt_count`; data dictionary §11).
3. After the last resend the requester treats the partner as unavailable and **ignores any late reply**:
   - **read requests are dropped**: `catalogue.*`, `booking.quote.create`, `booking.eligibility.get`,
     `rating.stats.get`. A customer waiting on screen already got `504 PARTNER_TIMEOUT` after the first 5 s;
   - **these are kept and retried later**, with the same `messageId`, until they get a reply: `booking.create`,
     `booking.cancel`, `event.favorited`, and PP's `booking.outcome.record` and `payout.status.record` (until CP
     acknowledges them). Nothing that moves money or sends a notification is ever lost. On CP's side, a booking
     command stays `UNKNOWN` in `booking_command` and is retried with the same identity; a command's `messageId` is its
     `core_outbox.message_id`.
4. **Reply replay:** the receiver does the work once. For a `messageId` it has already handled, it answers again
   without redoing the work:
   - **PP** keeps its replies to CP's requests and sends the stored reply again;
   - **CP** records each incoming PP message id in `inbox_message` (an outcome's `outcomeId`, otherwise the envelope
     `messageId`). A repeated booking outcome or payout status is answered `duplicate` (point 5). A repeated
     `rating.stats.get` only reads, so CP simply answers it again.
   - These records are kept for at least **7 days** (the topic retention), so any resend or later retry is still
     recognised.
5. **Acknowledgements:** CP acknowledges each outcome and payout message on `cp.responses` with `recorded`, or with
   `duplicate` when it had already applied it. PP resends an unacknowledged one by the same rule.

---

## 8. Message bodies

The bodies are those in the Internal contract (CP's side) and Team 11's External contract (PP's side). The Kafka body
(`data`) is always the same as the REST body of the same operation. Only one body changed after 3 Dec:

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
| 5 | Rating comment paging | `commentsCursor` + `commentsLimit`, `COMMENTS_CHANGED` | `commentsCursor`, newest 20 | **§8** |
| 6 | Hosting, dates, keys, partitions, retention, consumer groups | hosting plan only | not written | **§1, §2, §3, §5, §6** |

---

## 10. Checks once the broker is up

From the hosting plan (#38 §6). Each row is recorded with the date, who ran it and from where; passwords are never
shown in the evidence.

| # | Check | Passes when | By |
|---|---|---|---|
| 1 | Network | both teams' machines **and backend containers** reach `<address>:9092`; another address is refused; port 9093 is closed from outside | Mon 21 Dec |
| 2 | Address | each client is handed the public address, not `localhost` or a container name | Mon 21 Dec |
| 3 | Logins and permissions | the right login works; a wrong password fails; each team can't write or read outside §6 | Mon 21 Dec |
| 4 | Topics | exactly the 7 names, with the §3 settings; a misspelt topic is not created automatically | Mon 21 Dec |
| 5 | Round trip | a test message each way on a temporary test topic agreed with the host, removed afterwards | Mon 21 Dec |
| 6 | Real messages | `catalogue.cities.list` CP → PP and back; `rating.stats.get` PP → CP and back; one `event.notification`; a booking with its outcome, payout status and acknowledgements | Sprint 4 |
| 7 | Repeats | a resent message with the same `messageId` gets the same answer, and nothing happens twice | Sprint 4 |
| 8 | Restart | the host restarts the broker with its volumes; topics and consumer positions are still there; both sides reconnect | Sprint 4 |

---

## 11. Message to Team 11 (draft)

Plain words, no agreement codes. Tài sends it in the squad chat and attaches this file (Team 11 can't open our repo).
It replaces the separate hosting questions from the team note "Ask Team 11 to confirm the Kafka setup", so Team 11
answers everything at once. Their reply in the chat is the written confirmation the card asks for.

> Hi Team 11! Before Sprint 3 we'd like to agree the whole Kafka setup so both portals build against the same thing.
> The full write-up is attached (37-kafka-topics-freeze.md). Could you confirm these, or tell us what you'd change, by
> **Wed 16 Dec**?
>
> **Hosting**
> 1. You host one Kafka broker (the official apache/kafka image in Docker) on a machine with a fixed public address,
>    running until our interview after 13 Jan. Who are the main and backup contacts if it goes down?
> 2. What address and version will it be? We'd like port 9092 with TLS and a username/password (SCRAM-SHA-256), a
>    firewall that only lets in our two teams' backends, no VPN, and port 9093 closed to the outside.
> 3. Please send our username, password and the CA certificate privately (a direct message), not in the group chat.
>    Which of our addresses do you need for the firewall? We'll send them.
>
> **Dates**
> 4. Broker up and topics created by **Fri 18 Dec**; a connection test from both backends by **Mon 21 Dec**; real
>    messages both ways during 22–31 Dec, with an end-to-end test by **Thu 31 Dec**; no changes after **Wed 6 Jan**.
>    Do these work for you?
>
> **Topics and rules**
> 5. **Topics:** the same seven names as now. You create pp.requests, pp.responses, booking.outcome and
>    payout.status; we create cp.requests, cp.responses and cp.events with our login. One partition each, 7-day
>    retention, automatic topic creation off.
> 6. **Who writes and reads:** we write to pp.requests and cp.responses and read the other five; you write to
>    pp.responses, booking.outcome, payout.status, cp.requests and cp.events and read pp.requests and cp.responses.
>    (The earlier wording "write only your own request topics, read only your own reply topics" would stop either of us
>    answering, so we'd like to use this list for the broker's permissions.) Consumer groups: sea-cp and sea-pp (like
>    the sea:cp / sea:pp names in our messages).
> 7. **Message keys:** cpOrderId for booking messages and outcomes/payouts, eventId for events, providerId for rating
>    requests, correlationId for everything else.
> 8. **Resends:** wait 5 s, then resend up to 3 times (1 s, 3 s, 9 s apart) with the same messageId. After that, read
>    requests are dropped; booking, cancel, outcome, payout and event messages are kept and retried later. A repeated
>    messageId never repeats the work: you send your stored reply again, and we answer "duplicate" for an outcome or
>    payout we already have. Your contract says 1/3/9 without the first 5 s wait. Could you add it?
> 9. **Login on Kafka:** the username and password, plus the permissions above, replace the shared header on Kafka.
>    The header stays on REST calls. Your contract currently says every partner message carries it.
> 10. **Rating comments:** rating.stats.get gets an optional commentsLimit (1–20, default 20) next to commentsCursor,
>     and two new errors: COMMENTS_CHANGED (start again from the first page) and INVALID_COMMENTS_LIMIT. This is
>     what we agreed in chat on 13 Dec, so we only need it in your contract too.
>
> Thanks!

---

## 12. After Team 11 confirms

- [ ] **Tài:** record their answer on card #37 (screenshot or quote) and set **Status** above to "frozen on <date>".
- [ ] **Minh:** fill the hosting plan's agreement record (#38 §8) with their answers (address, version, contacts,
      SCRAM variant), and point its "Topic/group/retention freeze reference" row to this file. Card #38 can then move on.
- [ ] **Internal contract**, "Kafka topics and envelope": add the written-by / read-by / key columns; replace the
      "Kafka access" permission sentence with the §6 table; update "Resend and repeats" to §7 (the kept-and-retried
      list and the reply replay).
- [ ] **CP–PP agreement**: the channels, resends and trust rules (the same three changes, in plain words).
- [ ] **SharedDocumentation**: Team 12's contract files; Team 11 updates its own External contract (items 1, 3, 5 of §9).
- [ ] **Data dictionary (Tài):** `inbox_message` "Enforced by" says "authenticate the PP caller (X-Service-Auth)":
      add "on Kafka: the broker login and the §6 permissions".
- [ ] **Backend (Minh / Tài):** add the §1.5 Kafka settings to `application.yml` and `infra/.env.example` (values only
      in the private `.env`).
- [ ] **Fake PP (#39)**: builds on §3–§8, on its own local broker.
