# Kafka with Team 11: broker, topics and message rules (#37)

**Card:** #37 · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh · **Updated:** 28 Dec 2026

**Status: agreed.** Team 11 answered our questions in writing on 21 Dec, we replied on 24 Dec, and they answered the last Kafka
details in chat on 28 Dec. Four points still wait for their Booking service ([§9](#9-what-changed-and-what-is-still-open)). Nothing has been tested on their broker yet.

| Looking for | Read |
|---|---|
| What the two teams agreed, in plain words | [`team11-agreements.md`](../../team11-agreements.md), parts 1 to 3 |
| The exact message format and rules, as in our contract | [`Team12_API_Shared_Rules.md`](../../api-contract/Team12_API_Shared_Rules.md), parts 1 to 4 |
| The broker, the joint test and the evidence to keep | [`38-kafka-hosting-plan.md`](38-kafka-hosting-plan.md) (#38) |
| Our local broker and the fake Provider Portal | [`39-fake-pp-responder-plan.md`](39-fake-pp-responder-plan.md) (#39) |

This page puts the Kafka rules in one place and adds what our own backend does with them. If it ever differs from the agreements
note, the note counts.

**Frozen** means: both teams build against these topics, keys, envelope and rules. A change needs both teams to agree in writing.
A new optional field needs no new `schemaVersion`. A change that the other side can't ignore gets the next main number (`"1.0"` →
`"2.0"`), and both teams switch together. `"1.1"` would not be enough: our backend reads every version that starts with `1.`, so an
older one would still take the message.

---

## 0. At a glance

| | Agreed |
|---|---|
| **Where** | Each team develops on its **own local broker**. For the **joint test and the demo**, we connect to **Team 11's** broker over **Tailscale** |
| **How** | Port 9092, SASL/SCRAM-SHA-512 with the username and password Team 11 gives us. No encryption today, TLS later |
| **When** | Joint test as soon as both sides are ready, by **Thu 31 Dec** |
| **What** | 7 topics with 1 partition each. Team 11 creates six, we create `cp.events` |
| **Rules** | Fixed message keys, who may write and read, resends after 1, 3 and 9 s, saved answers for repeats |
| **No REST** | Every call between the portals goes over Kafka, so there is no `X-Service-Auth` header. Team 11's Booking side still has to confirm it for booking outcomes (§9) |

---

## 1. The broker

### 1.1 Who and where

- **Development:** each team runs its own broker in Docker. Ours is in `infra/docker-compose.yml`: `--profile fake-pp` starts the
  broker and the fake Provider Portal that answers us, `--profile kafka` only the broker.
- **Joint test and demo:** Team 11 runs the broker. They create the logins, the permissions and six of the topics.
- **Contact:** Team 11 hasn't told us yet who can restart the broker. Ask before the joint test (hosting plan §8).

### 1.2 Team 11's broker

| Setting | Value |
|---|---|
| Image | `confluentinc/cp-kafka:8.3.3`, KRaft mode, one broker |
| Storage | A named Docker volume, so a restart keeps topics and messages. Never delete it while looking for a problem |
| Automatic topic creation | Off: a misspelt topic gives an error, not a new topic |
| Copies of each message | 1, because there is one broker. If its machine is off, both teams wait until it is back |

### 1.3 Network

- **We connect over Tailscale** (Team 11's answer of 28 Dec): a private network between our machines, also when they aren't in the same
  room. Team 11 invites us, or shares the broker machine with us.
- **Port 9092** is the one we use. The ports 9093 and 29092 stay inside Team 11's Docker network.
- The broker **advertises the address** that Team 11 sets in `KAFKA_PUBLIC_HOST`. It must work from our machine **and from inside our
  backend container**. If it says `localhost`, the port opens but the connection still fails.
- Team 11 sends the address before the joint test, and again if it changes for the demo.
- **Use the Tailscale IP address** (`100.…`), not its name, unless the name also works inside our container. Check this first at the
  joint test ([§10](#10-checks-at-the-joint-test), rows 1 and 2).
- **If Tailscale doesn't work on the day:** both machines on one local network. Team 11 then sets the new address on the broker, and we
  set the same one in `KAFKA_BOOTSTRAP_SERVERS`.
- Browsers never connect to Kafka. Each frontend talks only to its own backend.

### 1.4 Login

- Team 11 creates our username and password and sends them **privately**, with their CA certificate once they use TLS.
- We keep them only in our own `infra/.env`, never in Git, a screenshot or the group chat.
- Until TLS is on, Kafka itself doesn't encrypt the messages. Tailscale does, between the two machines. Still use only test data.

### 1.5 Settings of our backend

The backend reads all of them from the environment (`cp.kafka.*` in `application.yml`):

| Variable | Our local broker (the default) | Team 11's broker |
|---|---|---|
| `CP_KAFKA_ENABLED` | `true` (off without it) | `true` |
| `CP_PARTNER_CLIENT` | `kafka`; without it the backend asks its own stub | `kafka` |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092`, or `kafka-local:9092` in a container | `<Team 11's Tailscale address>:9092` |
| `KAFKA_SECURITY_PROTOCOL` | `PLAINTEXT` | `SASL_PLAINTEXT` today, `SASL_SSL` with TLS |
| `KAFKA_SASL_MECHANISM` | not used | `SCRAM-SHA-512` |
| `KAFKA_USERNAME`, `KAFKA_PASSWORD` | empty | from Team 11 |
| `KAFKA_CA_FILE` | empty | path of Team 11's certificate, only with `SASL_SSL` |
| `KAFKA_CONSUMER_GROUP` | `sea-cp-local` | `sea-cp`, or a name starting with `sea-cp.` |

- **Rating answers also need the `reviews` profile** of the backend. [The full setup](../../setup/full-stack.md) switches it on together with
  Kafka.
- Moving to TLS changes settings only, no code.
- **The backend checks these at start-up** and stops with a clear message when they don't fit together: for example the shared group
  on the local broker, Team 11's address without a login, or the `dev` profile with an address that isn't local.
- Only the Partner client (`shared/partner/kafka`) connects to Kafka.

### 1.6 When the broker is down

- Messages follow the resend rules (§7). A missing answer never means that a booking or payment failed.
- Team 11 restarts the broker with the same volume. Both backends connect again by themselves.

---

## 2. Dates

| By | What | Who |
|---|---|---|
| **Thu 31 Dec** | Joint test: first the connection, then one full booking ([§10](#10-checks-at-the-joint-test)) | both teams |
| **Fri 1 Jan, 18:00** | Final API contract, with these rules | both teams |
| **Wed 6 Jan** | Code freeze: no topic, key or message changes after this | both teams |
| **Wed 13 Jan, 18:00**, and the interview | Team 11's broker running, both machines on Tailscale | both teams |

---

## 3. The seven topics

| Topic | Created by | Written by | Read by | Carries |
|---|---|---|---|---|
| `pp.requests` | Team 11 | **us** | Team 11 | our requests: `catalogue.cities.list`, `catalogue.search`, `catalogue.provider.get`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `pp.responses` | Team 11 | Team 11 | us | the answers to them, except for `event.favorited` |
| `booking.outcome` | Team 11 | Team 11 | us | `booking.outcome.record`: a booking was confirmed, rejected or cancelled |
| `payout.status` | Team 11 | Team 11 | us | `payout.status.record`: news about money going back to the customer |
| `cp.requests` | Team 11 | Team 11 | us | `rating.stats.get` |
| `cp.responses` | Team 11 | **us** | Team 11 | our rating answers, and our answer to every outcome and payout |
| `cp.events` | **us** | Team 11 | us | `event.notification`, the only answer to `event.favorited` |

- **`cp.events` is ours to create** (PP-EVENT-U01). Our backend creates it when it starts and it is missing, and keeps trying until
  the broker answers. Team 11 gives our login permission for this one topic.
- **Every topic:** 1 partition until the interview, messages kept for 7 days, JSON in UTF-8.
- **`test.cp-pp`** is a temporary eighth topic for the joint test. Team 11 creates it and removes it afterwards.

**The answer to an event request.** Normally an answer repeats the request's `operation`. This is the one exception:
`event.favorited` is answered by `event.notification` on `cp.events`, with the request's `correlationId`. Nothing comes on
`pp.responses`.

| Case | Team 11 sends |
|---|---|
| Providers found | `ok: true` with up to two providers. If fewer than two have ratings, unrated ones fill the places (`overallRating: null`) |
| No providers in the city | `ok: true` with an empty `providers` list |
| The city isn't in their list | `ok: false` with `INVALID_REQUEST` |

---

## 4. Envelope

```jsonc
// Request
{ "schemaVersion": "1.0", "messageId": "…", "correlationId": "…", "operation": "catalogue.search",
  "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-01-05T03:00:00Z", "data": { … } }

// Answer: the same fields, plus ok and error
{ …, "ok": true, "data": { … }, "error": null }
{ …, "ok": false, "data": null, "error": { "code": "QUOTE_EXPIRED", "message": "…", "details": [] } }
```

- `messageId` is new for every message. A **resend keeps it**.
- `correlationId` is chosen by the side that asks. The answer repeats it, and that is how we find the request it belongs to.
- Team 11 sends `booking.outcome.record` and `payout.status.record` like requests. Our answer on `cp.responses` repeats the
  `correlationId`. The `outcomeId` inside `data` is a separate ID ([§7](#7-resends-and-repeats)).
- Every answer has both `ok` and `error`, also `event.notification`.

---

## 5. Message keys

| Message | Key |
|---|---|
| `booking.create`, `booking.cancel`, `booking.outcome.record`, `payout.status.record` | `cpOrderId` |
| `booking.quote.create` | `correlationId` (there is no order yet) |
| `booking.eligibility.get` | `bookingRef` |
| `event.favorited`, `event.notification` | `eventId` |
| `rating.stats.get` with `providerId` | that `providerId` |
| `rating.stats.get` with the list `providerIds`, also when it has only one ID | `correlationId` |
| `catalogue.*`, and every other answer on `pp.responses` and `cp.responses` | `correlationId` |

**Ratings:** the field decides, not the number of providers. An event in a city with one matching provider still sends a list with one
ID, so its key is the `correlationId`.

**Order.** A key keeps the order inside one topic only. An outcome and a payout are on different topics, so they can arrive in either
order. Each order has one version counter, and we keep the last number of the booking part and of the payout part separately. For
example, the booking part is at version 2 and payout version 4 arrives before cancellation version 3: we use both.

**One partition until the interview.** With more partitions, a key can move to another one, and messages could overtake each other.

---

## 6. Who may create, write and read

Team 11's broker allows exactly this for each login:

| Login | Create | Write | Read | Consumer groups |
|---|---|---|---|---|
| **Ours** | `cp.events` | `pp.requests`, `cp.responses` | `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events` | `sea-cp`, or any name starting with `sea-cp.` |
| **Team 11's** | the other six | `pp.responses`, `booking.outcome`, `payout.status`, `cp.requests`, `cp.events` | `pp.requests`, `cp.responses` | `sea-pp.catalogue` and `sea-pp.booking` |

- **Why Team 11 has two groups:** two of their services read `pp.requests` and `cp.responses`. In one shared group, each message would
  reach only one of them.
- **Only one backend of ours uses `sea-cp`** on Team 11's broker. A second one would take some of the messages away from it. For a
  quick check, use another group, for example `sea-cp.check`.
- **A laptop in development and the fake Provider Portal** never use these logins or groups.
- The login and this table decide who is trusted. They replace the `X-Service-Auth` header.

---

## 7. Resends and repeats

**1. No answer.** The sender waits **5 s**, then sends the same message again up to **3 times**, after **1, 3 and 9 s**, with the same
`messageId` and `correlationId`. A customer who waits on the screen gets `504 PARTNER_TIMEOUT` after the first 5 s.

**2. After the last resend:**

| Message | What happens |
|---|---|
| **Questions:** cities, search, rooms, quote, review check, ratings | Dropped, and a late answer is ignored. Asking again is a new request with new IDs |
| **Changes:** booking, cancel, outcome, payout, event request | Kept, and sent again every **60 s** for up to **one hour** |

After the hour, a person from each team settles it. We never book or charge again with new IDs. **Our order in the meantime:**

| Status | When | Customer sees |
|---|---|---|
| `SENT` | From the first send, during all resends | `AWAITING_PP` |
| `UNKNOWN` | After the last send, or after an answer we can't use. A person checks it | `AWAITING_PP` |

A correct answer that comes late is accepted in both. So a test of the resends must expect `SENT`, not `UNKNOWN`.

- **Our hour is counted in sends** (64 in all), not by the clock. It pauses while our backend is off, so we don't give up on a paid
  booking just because we restarted.
- **An answer that comes late** still closes a booking or a cancellation.
- **`event.notification` may come after the hour.** Team 11 needs our ratings to choose the providers. If they can't get them, they try
  again every 5 minutes, then every hour. We use the notification whenever it arrives.

**3. The same IDs after a restart.** We save a booking or a cancellation in `kafka_request`, in the same transaction as the change to
the order, **before** the first send. The row holds the whole message, so every resend is the same text with the same `messageId`.
`kafka_request.request_id` is the `correlationId`. The message is saved only there, not in `core_outbox`. Event requests follow the
same way with #132.

**4. The same message again:**

| What is repeated | What the receiver does |
|---|---|
| A quote, booking, cancel or event request | Team 11 sends its saved answer. While it still works on an event request, it has none yet and ignores the repeat |
| Cities, search, rooms, review check | Team 11 runs it again, with current prices and rooms and the same `correlationId` |
| A rating request | We send our **first** answer again, also when it was an error. For new numbers, Team 11 asks with new IDs |
| An outcome or payout with the same `outcomeId` and the same data | We answer `recorded: true, duplicate: true`. The first time it was `duplicate: false`. Both mean "stop sending" |
| A change with the same `messageId` but another body | `INVALID_REQUEST`. The first one stays |
| The same `outcomeId` with other data | `INVALID_REQUEST`. The first one stays, and a person checks the new one |

**5. What we save.** Both sides keep their saved answers for at least 7 days. On our side everything is in `inbox_message`:

| Row | Saved under |
|---|---|
| An outcome or payout that we used, or that waits for its booking | `outcome:<outcomeId>` (**pending:** comes with PR #152) |
| A rating request, with the exact answer we sent | `rating:<messageId>` |
| A message we can't use, set aside for a person | `set-aside:<messageId>` |

- We save first and answer afterwards. If our backend stops in between, the resend gets the saved answer.
- **We never delete these rows**, so a very late resend is still recognised after the 7 days. (Resends of up to an hour can stay on the
  broker for another 7 days.)
- A message that is set aside never replaces the first one, and its ID can still come again with correct data. That is why every row
  has a prefix: Team 11 chooses its IDs freely, and one of them could look like a name of ours.
- **New rating numbers:** a new rating request reads the provider's version number on the review shard first, then the cache under that
  version. So an old cached number is never sent to a new request (rating read plan, #36 §4).

---

## 8. Message bodies

`data` is what the contract lists for each operation, with every ID inside it, because a Kafka message has no URL: `bookingRef` for a
cancel and for the review check, `providerId` for a provider's rooms.

**Search and rooms** take the same fields. The rooms request also has `providerId`:

```json
{"cityId":"VN-HCM","keyword":"wifi","providerTypes":["HOTEL"],"roomTypes":["DOUBLE"],"amenities":["FREE_WIFI"],"checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}
```

**Ratings** (`rating.stats.get`): `commentsLimit` is 1 to 20 (default 20), and the answer has the `commentsCursor` of the next page. If
a review changed between two pages, the answer is `COMMENTS_CHANGED`, and Team 11 starts again from page one.

All fields and rules: [External contract](../../api-contract/Team12_API_Contract_External.md).

---

## 9. What changed and what is still open

**Changed by Team 11's answers,** compared with our proposal of 16 Dec:

| Our proposal | Agreed |
|---|---|
| Image `apache/kafka`, login type open | `confluentinc/cp-kafka:8.3.3`, SASL/SCRAM-SHA-512 |
| We create our three topics | Team 11 creates six, we create only `cp.events` |
| One consumer group for each team | Team 11 uses two. Ours may also start with `sea-cp.` |
| Every repeat gets the saved answer | Team 11 runs repeated reads again |
| Event answers within the hour | A late `event.notification` is accepted |
| REST stays possible, with the shared header | No REST between the portals (booking outcomes: not confirmed yet) |
| Connect over the local network | Connect over Tailscale (28 Dec) |

**Still open with Team 11** (part 10 of the [agreements note](../../team11-agreements.md#10-still-open)):

- from their Booking service: `providerName`, `roomName`, `roomType` and `images` in a quote answer (question 1), booking
  outcomes and payouts only over Kafka (question 4), which fields come back when a customer may not review (question 5), and every field in the two outcome messages
  (question 6). Their Catalogue service already said yes to no REST;
- access to their Tailscale network, the broker's address, our login, the certificate for TLS, and who can restart the broker.

---

## 10. Checks at the joint test

For each row, note the date, who ran it and from where, without passwords. The order of the session and the evidence to keep are in
the hosting plan §6.

| # | Check | Passes when |
|---|---|---|
| 1 | Network | our machine **and our backend container** reach `<Team 11's Tailscale address>:9092` |
| 2 | Address | the address that the broker gives back works too, and is not `localhost` or a container name |
| 3 | Login and permissions | our login works, a wrong password doesn't, and nobody can write or read more than §6 allows |
| 4 | Topics | the 7 names, 1 partition each. A misspelt topic isn't created. Our backend creates `cp.events`, and starts again when it already exists |
| 5 | Both directions | on `test.cp-pp`, each team reads a message from the other. We read with the group `sea-cp.check` and Team 11 with a test group of its own, so the real groups stay untouched. Afterwards Team 11 removes the topic and its extra permissions |
| 6 | Real messages | cities; search with the example from §8; ratings; an event with providers, one without and one for an unknown city; one booking from quote to approval, outcome and our answer; one payout |
| 7 | Repeats | the same booking message twice gives one booking. The same outcome twice gets `duplicate: true`. The same `outcomeId` with other data gets `INVALID_REQUEST`. A repeated rating request gets the first answer, also after a review changed |
| 8 | Order | payout version 4 before cancellation version 3: we use both (§5) |
| 9 | Restart | after a restart of the broker, the topics are still there and both backends connect again. After a restart of our backend, a waiting booking is sent again with the same IDs |

---

## 11. What still has to be done

- [x] Contract: topics, keys, permissions, resends and repeats are in `Team12_API_Shared_Rules.md`, and the `event.notification`
  example has `ok` and `error` (lock 2, #116).
- [x] Agreement in plain words for Team 11: `team11-agreements.md` (26 Dec).
- [x] Hosting record with Team 11's answers (#38 §8, PR #98).
- [x] Backend: settings and start-up checks, `cp.events`, saved requests and resends (#117), rating answers (#126, PR #155).
- [ ] Outcomes, payouts and cancelling: PR #152. The review check (`booking.eligibility.get`): PR #154. Event requests: #132.
- [x] Data dictionary §11: a booking message is saved only in `kafka_request`, not also in `core_outbox` (28 Dec).
- [ ] The joint test (§10), and the contact who can restart the broker (Tài and Minh, #139).
