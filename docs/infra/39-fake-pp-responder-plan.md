# Fake Provider Portal (fake PP) responder: plan (#39)

**Card:** #39 · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh · **Built in:** Sprint 3 (15 – 21 Dec)
**Builds on:** `docs/infra/37-kafka-topics-freeze.md` (topics, envelope, keys, resends, permissions) and
`docs/infra/38-kafka-hosting-plan.md` §4 and §6 (isolation rules). Message bodies: `docs/api-contract/Team12_API_Contract_External.md` §4–§7.

**Why:** Team 11's broker is planned for Fri 18 Dec and real messages for 22 – 31 Dec (#37 §2). Our Kafka code (Partner
client, outcome handling, rating replies, event notifications) has to be written and tested before that. The fake PP
plays Team 11's part on a **local broker on your own machine**, with fixed test data, so each of us can run the whole
CP side alone.

**What it is not:** proof of integration with Team 11 (#38 says so too). It replaces PP on Kafka only; the REST
fallback is not covered. It is used until the Sprint 4 end-to-end test and kept afterwards for local work.

---

## 0. At a glance

| Question | Answer |
|---|---|
| What answers? | A small Spring Boot app, `tools/fake-pp/`, separate from the backend, so it never ships in CP's jar |
| Which broker? | Its own local `apache/kafka` broker in Docker, same version as Team 11's, no login (plaintext), reachable only from your machine |
| How do I start it? | `docker compose --profile fake-pp up -d` (plain `docker compose up` doesn't start it) |
| What does it answer? | All 8 operations CP sends on `pp.requests` (§3) |
| What does it send by itself? | Booking outcomes, payout status and event notifications, the way PP would (§4) |
| What does it ask CP? | `rating.stats.get`, when you trigger it (§5) |
| Can it misbehave on purpose? | Yes: slow, silent, drop the first copy, repeat a message, return each error code (§6) |
| How is the real broker protected? | It refuses any address but the local broker, holds no Team 11 login, and uses its own consumer group (§7) |

---

## 1. Where it lives and how it starts

### 1.1 The app

- `tools/fake-pp/`: its own Maven project, with the same stack as the backend (Java 25, Spring Boot 4.2, Spring for
  Apache Kafka). Package `com.roomscanner.fakepp`.
- The test data lives in `tools/fake-pp/src/main/resources/fixtures/` as JSON (cities, providers, rooms, discount
  packages, seeded bookings; §8), so anyone can change the data without touching code.
- It keeps its state (quotes, bookings, stored replies, unacknowledged outcomes) **in memory**. A restart starts clean
  from the fixtures. That keeps it simple, with one limit: **its guarantees hold for one run of the fake.** Restarting
  the CP backend is fine at any time (that's what CP's restart tests need). Restarting the fake is not, because the
  local broker still holds old messages the fake no longer knows about. So a fake restart always goes with a
  **broker reset** (§1.2): both start empty together.
- A small control page on `http://localhost:8099/fake/...` (§5) triggers the PP → CP messages. It listens on
  `127.0.0.1` only.

### 1.2 Docker

Added to `infra/docker-compose.yml` under the Compose profile `fake-pp`, so the normal stack is unchanged:

| Service | Image | What it does |
|---|---|---|
| `kafka-local` | `apache/kafka:<the same pinned version as Team 11's broker>` | One KRaft broker, plaintext, automatic topic creation **off**. Two listeners: `kafka-local:9092` for containers and `localhost:29092` for a backend run from the IDE. The port is published on `127.0.0.1` only. |
| `kafka-local-init` | same image | Creates the 7 topics with #37 §3 settings (1 partition, replication 1, 7-day delete retention), then exits, like `object-store-init` |
| `fake-pp` | built from `tools/fake-pp/Dockerfile` | Starts once `kafka-local-init` has finished |

```bash
docker compose --profile fake-pp up -d        # data stores + local broker + fake PP
docker compose logs -f fake-pp                # every message in and out, one line each
docker compose --profile fake-pp down         # stop everything, keep all data
```

**Don't use `down -v` to reset the fake.** `-v` deletes **every** volume of the Compose project, including CP's
databases, Redis and object store, not just the broker. To reset only the fake and its broker:

```bash
docker compose --profile fake-pp rm -sf fake-pp kafka-local kafka-local-init   # stop and remove the 3 containers
docker volume rm infra_kafka-local-data                                       # the broker's data only (check the name: docker volume ls)
docker compose --profile fake-pp up -d                                         # fresh broker, topics and fake
```

Before a reset, stop the CP backend or let its pending requests finish: a request still waiting would be resent to a
fake that has never seen it.

### 1.3 The CP backend against the fake

The backend doesn't know it is talking to a fake: it only changes where it connects.

| Setting | `dev` profile (fake PP) | Integration with Team 11 |
|---|---|---|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (IDE) or `kafka-local:9092` (container) | Team 11's public address `:9092` |
| `KAFKA_SECURITY_PROTOCOL` | `PLAINTEXT` | `SASL_SSL` + SCRAM-SHA-256 (#37 §1.5) |
| Consumer group | `sea-cp-local` | `sea-cp` (one nominated instance only, #37 §6) |
| Client id | `sea-cp-local` | `sea-cp-<env>` |

These go in `.env.example` with the local values. Team 11's address and our login are never written there (#37 §1.4).

---

## 2. Topics it uses

The same 7 topics, names and directions as #37 §3. The fake reads and writes as **PP** would:

| Topic | Fake PP… | Why |
|---|---|---|
| `pp.requests` | **reads** | CP's 8 operations (§3) |
| `pp.responses` | **writes** | its replies |
| `booking.outcome` | **writes** | confirmed / cancelled / rejected (§4) |
| `payout.status` | **writes** | return-payout updates (§4) |
| `cp.requests` | **writes** | `rating.stats.get` (§5) |
| `cp.responses` | **reads** | CP's rating replies and CP's `recorded` / `duplicate` acknowledgements |
| `cp.events` | **writes** | `event.notification` (§4) |

Every message uses the #37 §4 envelope: `source: "sea:pp"`, `target: "sea:cp"`, `schemaVersion: "1.0"`, a new
`messageId` per message, the request's `correlationId` repeated in the reply, and the #37 §5 keys.

---

## 3. What it answers on `pp.requests`

Each reply goes on `pp.responses`, with the bodies of the External contract. "Error" means a reply with `ok: false` and
the code shown.

| Operation | Normal reply | Errors it can give |
|---|---|---|
| `catalogue.cities.list` | The 4 cities of §8 (`VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`) with time zones | — |
| `catalogue.search` | Providers from the fixtures that match, filtered and ordered by the 11 Dec rules (city and provider type narrow; keyword words, room types and amenities score one point each; best room's score, then name). `quantityAvailable` per room: see "Rooms left" below the table. Pages of `pageSize` with an opaque `nextCursor`. | `INVALID_REQUEST`: no `cityId`, check-out not after check-in, more than 30 nights, check-in before today in the city's time zone |
| `catalogue.provider.get` | That provider's rooms with `premiumDiscount` (or `null`), rooms left as below | `NOT_FOUND`: unknown `providerId` |
| `booking.quote.create` | `quoteId`, `nights`, `subtotal` = price × nights × quantity, `discount` (only when `membershipTier` is `PREMIUM` and the room has a package; percent or fixed; rounded as in Conventions: AUD/USD to the cent, VND to 1,000 ₫), `total`, `timeZone`, `expiresAt` = now + 15 min | `INSUFFICIENT_AVAILABILITY` (quantity above rooms left), `INVALID_REQUEST` (quantity > adults + children), `NOT_FOUND` |
| `booking.create` | `bookingRef` (`bkg_<checkIn yyyyMMdd>_<4 digits>`), `PENDING_APPROVAL`, `version: 1`, the `paymentRef` echoed. Then the receptionist step of §4. | `QUOTE_EXPIRED` only when **`payment.paidAt`** is after the quote's `expiresAt`. A payment made in time is accepted even if the message arrives late (a slow broker or a resend must not cancel a paid order). `AMOUNT_MISMATCH` (paid amount ≠ quote total), `INSUFFICIENT_AVAILABILITY` (rooms left, below). Each sends a `REJECTED` outcome **with an automatic return payout** (§4.1). `NOT_FOUND` / `INVALID_REQUEST` after payment (mode `create-error`, §6): a `REJECTED` outcome with `returnPayout: null`, because that money goes back **by hand** (External 7c/7e). |
| `booking.cancel` | `CANCELLED`, `cancelledBy: CUSTOMER`, `originalPaymentRef`, next `version`, `returnPayout` with status `PENDING`. Then the payout updates of §4. | `CANCELLATION_CLOSED` (first stay day has started in the property's time zone); `NOT_FOUND` for an unknown `bookingRef` |
| `booking.eligibility.get` | `eligible: true` once check-in has arrived in the property's time zone; otherwise `false` with `STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED` or `NOT_OWNER` | `NOT_FOUND`: unknown `bookingRef` |
| `event.favorited` | Nothing on `pp.responses`: the answer is the `event.notification` on `cp.events` with the same `correlationId` (#37 §3; §4.2) | `INVALID_REQUEST` (no `cityId`), also on `cp.events` with the same `correlationId` |

**Rooms left.** For a room and a stay `[checkIn, checkOut)`, the fake takes each night separately: fixture stock minus
the active bookings (not cancelled or rejected) that include that night. **Rooms left is the lowest of those nights.**
Example: stock 2, one booking on night 1 and another on night 2 → a two-night search still shows 1 left. The same
number is used everywhere: search, a provider's rooms, the quote check and the booking check.

**Same request again (#37 §7 point 5):** for every request, the fake saves the `messageId`, a hash of the body and the
reply it sent, **before** sending the reply.
- The same `messageId` and body again gets the **saved reply** and nothing is done twice (no second quote, booking,
  outcome or payout).
- The same `messageId` with a different body is refused with `INVALID_REQUEST`, "messageId reused with a different
  body", and logged.
- A `booking.create` with a `cpOrderId` it already booked returns that booking, even under a new `messageId` (External
  7c: a repeated `cpOrderId` is the same booking).
- Read requests are replayed too: a resent `booking.quote.create` gets the same `quoteId`, not a new quote.

---

## 4. What it sends by itself

### 4.1 Booking outcomes and payouts

The fake follows the contract's version rule: one counter per `cpOrderId`, every message takes the next number
(accepted 1 → confirmed 2 → cancelled 3 → payout pending 4 → payout succeeded 5). Each message has its own `outcomeId`
and `messageId`, and its `correlationId` is the `outcomeId` (as in the contract example).

| After… | The fake sends | When |
|---|---|---|
| `booking.create` accepted | `booking.outcome.record` `CONFIRMED` | after `fake-pp.receptionist-delay` (default **10 s**), unless the receptionist mode says otherwise (§6) |
| receptionist mode `reject` | `booking.outcome.record` `CANCELLED`, `cancelledBy: RECEPTIONIST`, then `payout.status.record` `PENDING`, then `SUCCEEDED` | same delay, then 5 s between payout messages |
| `booking.cancel` by the customer | `payout.status.record` `PENDING`, then `SUCCEEDED` (or `FAILED` with `payout_failed: recipient_account_invalid`, §6) | 5 s apart |
| `booking.create` refused after payment with `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH` or `QUOTE_EXPIRED` | `booking.outcome.record` `REJECTED`, `bookingRef: null`, `rejectionReason` = the code, `version: 1`; then `payout.status.record` `PENDING` (v2) → `SUCCEEDED` (v3) for the paid amount | at once, then 5 s apart |
| `booking.create` refused after payment with `NOT_FOUND` or `INVALID_REQUEST` | `booking.outcome.record` `REJECTED`, `bookingRef: null`, `rejectionReason` = the code, `version: 1`, `returnPayout: null`. **No payout messages:** the money is returned by hand | at once |

**Acknowledgements:** the fake reads CP's `{ recorded, duplicate }` on `cp.responses` by `correlationId` and logs it.
With no acknowledgement, it resends by the #37 §7 rule: 5 s, then 1 / 3 / 9 s, then **every 60 s for up to 1 hour**,
always with the same `messageId`. After the hour it stops, logs `FAILED` and shows the message under "unacknowledged"
in `GET /fake/state`, where a tester can resend it by hand (§5).

### 4.2 Event notifications

On `event.favorited` it publishes `event.notification` on `cp.events` straight away (PP runs no scheduler):

- the `eventId`, `cityId` and `event` block **echoed** from the request;
- the **top 2 providers** in that city from the fixtures: highest `overallRating`, then most reviews, then name.
  Unrated providers fill the gaps with `overallRating: null`;
- each with its **lowest base (undiscounted)** nightly price and that room's `roomName` and `roomType`;
- `searchPath: "/search?cityId=<cityId>"`;
- an **empty `providers` list** when the city has no providers. The seed data gives every city providers (§8), so
  this case is reached with the mode `empty-results` (§6);
- the same `correlationId` as the `event.favorited`, which tells CP this is its answer. A resent `event.favorited` gets
  the **saved** `event.notification` again (same `messageId`), not a new one.

---

## 5. What it asks CP: the control page

PP → CP requests don't come from a CP action, so a tester triggers them. All are `POST`, local only:

| Call | Sends | Checks |
|---|---|---|
| `/fake/rating-stats?providerId=…&scope=…&commentsLimit=…` | `rating.stats.get` on `cp.requests` | logs CP's reply from `cp.responses` and checks the `correlationId` matches. Follows `commentsCursor` to the last page when `&allPages=true`. |
| `/fake/bookings/{bookingRef}/confirm` · `/reject` | the receptionist's outcome now, instead of waiting for the delay | |
| `/fake/outcomes/{outcomeId}/resend` | the same outcome again, same `messageId` | CP must answer `duplicate` and change nothing |
| `/fake/outcomes/{cpOrderId}/old-version?part=booking\|payout` | a message for that part whose `version` is **not higher than the last one CP applied for the same part** | CP must ignore it |
| `/fake/outcomes/{cpOrderId}/out-of-order` | for a booking at v2: payout `PENDING` **v4 first**, then cancellation **v3** | CP must apply **both**, because it keeps the booking part and the payout part separately (#37 §5) |
| `/fake/mode` | changes the §6 modes without a restart | |
| `GET /fake/state` | quotes, bookings, unacknowledged outcomes, the last 50 messages | |

The same calls are what our Sprint 3 automated tests use (§9).

---

## 6. Misbehaving on purpose

So we can test the #37 §7 rules without Team 11. Set with environment variables or `/fake/mode`:

| Mode | Values (default first) | What it tests on CP's side |
|---|---|---|
| `fake-pp.reply` | `normal` · `slow` (replies after 7 s) · `silent` (never replies) · `drop-first` (ignores the first copy of each `messageId`, answers the resend) | 5 s wait, `504 PARTNER_TIMEOUT` on screen, resends 1 / 3 / 9 s with the same ids, late replies ignored, booking commands staying `UNKNOWN` and retried later |
| `fake-pp.reply` (cont.) | `lose-first-reply`: **does the work** for the first copy (a booking is really made) but doesn't send the reply; answers the resend with the saved reply | the lost-reply case: CP's resend gets the original reply, one reservation exists and one outcome sequence follows |
| `fake-pp.reply-twice` | `false` · `true` (sends every reply twice) | CP handles the same reply once |
| `fake-pp.create-error` | `none` · `not-found` · `invalid-request` (the next `booking.create` only) | the post-payment rejections with money returned by hand (§4.1) |
| `fake-pp.empty-results` | `off` · `on` | empty search results and an event suggestion with an empty `providers` list |
| `fake-pp.receptionist` | `confirm` · `reject` · `manual` (waits for `/fake/bookings/…/confirm`) | each outcome screen and notification |
| `fake-pp.payout` | `succeed` · `fail` | the failed-payout cause shown to the customer |
| `fake-pp.ack-wait` | `on` · `off` (never resends outcomes) | CP's duplicate handling when on; a quiet log when off |

A few **fixture values** also trigger cases directly, so frontend testers can reach them through the normal pages
(labels from the #32 seed plan, §8):

| Use | Gets |
|---|---|
| room `room-last-one` (a fake-only extra room of P1, stock 1) booked twice for the same nights | the second `booking.create` → `INSUFFICIENT_AVAILABILITY` + `REJECTED` outcome with a return payout |
| booking B6 or B7 (future, accepted) | cancellable; eligibility `STAY_NOT_STARTED` |
| booking B8 (stay in the past) | not cancellable (`CANCELLATION_CLOSED`); eligibility `eligible: true` |
| a booking cancelled in the fake (cancel B6 first) | eligibility `BOOKING_CANCELLED` |

---

## 7. Keeping it away from Team 11's broker

The #38 §4 and §6 rules, as controls the fake enforces itself:

1. **Local broker only.** At start-up the fake checks `KAFKA_BOOTSTRAP_SERVERS`. Anything other than `kafka-local:9092`
   or `localhost:29092` (or `127.0.0.1:29092`) stops it with an error naming the address.
2. **No logins.** If any SASL or SSL setting is present, it stops. `.env.example` has no Team 11 variables for it, and
   its Compose service gets none.
3. **Its own consumer group,** `fake-pp-local`, never `sea-pp` or `sea-cp`. Client id `fake-pp-local`.
4. **Loud about what it is:** a start-up banner and every log line say `FAKE PP`, and every message it sends has
   `"source": "sea:pp"` but a `messageId` starting with `fake-`, so a stray one is easy to spot.
5. **The CP backend checks too, by profile.** The check runs at start-up on the **final** settings, after every
   environment override, and before any Kafka connection is opened. The active profile decides what is allowed:

   | Profile | Allowed address | Protocol | Consumer group |
   |---|---|---|---|
   | `dev` | `kafka-local:9092`, `localhost:29092` or `127.0.0.1:29092` only | `PLAINTEXT` only | `sea-cp-local` only |
   | `integration` | anything **except** those local addresses | `SASL_SSL` only | `sea-cp` only |

   Any other combination stops the backend with an error naming the setting. So a `dev` backend given Team 11's
   address **and** `SASL_SSL` still refuses to start, and the integration backend can't fall back to the fake. Test:
   start the `dev` profile with a dummy non-local address, `SASL_SSL` and dummy credentials, and check it stops before
   connecting.

The #38 §6 isolation check ("fake profile rejects the integration endpoint …") is run against points 1, 2 and 5.

---

## 8. Test data

The fixtures use **the same cities, providers and bookings as Nhật Anh's seed plan (#32, `docs/data/32-seed-data-plan.md`)**,
so CP's seeded orders and the fake's bookings match on a fresh start. The fake owns what is PP's data (rooms, stock,
prices, discount packages, `bookingRef`s); #32 owns CP's data (customers, orders, reviews).

- **Cities:** `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL` with their time zones, as in #32. Every city has at least one
  provider; the "no providers" case uses the mode `empty-results` (§6), not a special city.
- **Providers:** P1 – P6 of #32, with **#32's `providerId`s** and room ids (`room-saigon-river-twin` …), types, cities
  and prices. P5 is in `AU-MEL`. The fake adds what #32 doesn't have: stock, amenities, more rooms per provider, and
  Premium discount packages (one `PERCENT` in VND, one `FIXED` in AUD), so every provider type, room type and amenity
  code appears at least once.
- **Extra room:** `room-last-one` (P1, stock 1) for the sold-out case. Rooms are PP's data, so a fake-only room needs
  nothing in CP's seed.
- **Bookings:** one fake booking for each #32 order that PP knows about (SENT, ACCEPTED, UNKNOWN), with the **same
  `cpOrderId`** (`40000000-…-0000000000NN`) and the `bookingRef` stored in #32's `booking_mirror` row. A DRAFT or PAID
  order (B1, B2) has no booking in the fake, because CP hasn't sent it yet.

| #32 order | State in CP | In the fake |
|---|---|---|
| B1, B2 | DRAFT, PAID | no booking yet |
| B3 | SENT | `PENDING_APPROVAL`, the receptionist confirms on start-up (or stays pending with `receptionist=manual`) |
| B4 | UNKNOWN | **booked**, so CP's retry with the same ids gets the saved reply and closes `UNKNOWN` |
| B5 | REJECTED | `REJECTED`, no booking |
| B6, B7 | ACCEPTED, future | `CONFIRMED`, cancellable |
| B8 – B11 | ACCEPTED, past | `CONFIRMED`, stay over, reviewable |

**To agree with Nhật Anh** before the fixtures are written: this mapping, the `bookingRef` of each order, and the
seeded customers who own them. When Team 11 confirms their ids (#32's "Q1"), the fixtures and #32 switch together.

---

## 9. Building it in Sprint 3

Proposed Sprint 3 card: **"[Integration] Build the fake PP responder"**, Ngọc Tài, reviewer Kiếm Minh, size 3.
It needs #26 (skeleton) merged and the backend's Kafka settings (#37 §12).

**Done when:**

- [ ] `docker compose --profile fake-pp up -d` starts the local broker, creates the 7 topics and starts the fake;
      plain `docker compose up` still starts only the data stores.
- [ ] Each of the 8 operations in §3 gets the contract-shaped reply, and each listed error can be produced.
- [ ] A booking runs the whole way: quote → create → confirmed outcome → cancel → payout pending → payout succeeded,
      with versions 1–5 and CP's acknowledgements logged.
- [ ] `event.favorited` gives an `event.notification` with the top 2 and the request's `correlationId`, and an empty
      list with `empty-results=on`; a resent `event.favorited` gets the saved notification.
- [ ] `/fake/rating-stats` gets CP's reply (once CP's rating handler exists; until then the request is sent and the
      missing reply is logged).
- [ ] The §6 modes work; a resent request gets the saved reply and nothing happens twice; a reused `messageId` with
      a different body is refused.
- [ ] **Lost reply:** with `lose-first-reply`, a booking is made, its reply is lost, CP resends the same ids and gets
      the original reply: one reservation and one outcome sequence.
- [ ] **Rooms left:** stock 2 with one booking on each of two different nights still shows 1 left for both nights, in
      search, a provider's rooms, the quote and the booking.
- [ ] **Paid in time:** a `booking.create` paid before the quote expired but delivered after it is accepted.
- [ ] **Post-payment rejections:** `INSUFFICIENT_AVAILABILITY` / `AMOUNT_MISMATCH` / `QUOTE_EXPIRED` send payouts;
      `NOT_FOUND` / `INVALID_REQUEST` send `returnPayout: null` and no payouts.
- [ ] **Order across topics:** `/fake/outcomes/{cpOrderId}/out-of-order` → CP applies payout v4 and then cancellation v3.
- [ ] §7 checks: the fake started with a non-local address or a SASL setting stops with a clear error; the CP
      backend's `dev` profile with a dummy non-local address + `SASL_SSL` stops before connecting.
- [ ] Tests in `tools/fake-pp` (Testcontainers Kafka) cover §3, the replay rule and the §7 checks, and run in CI.
- [ ] A short "How to use the fake PP" section in `docs/setup/backend-skeleton-guide.md`.

---

## 10. Open points

| # | Point | Who / when |
|---|---|---|
| 1 | The broker version: use the one Team 11 pins (#37 §1.2), once they confirm | Tài, after Team 11's reply (Wed 16 Dec) |
| 2 | The answer to `event.favorited`: proposed as the `event.notification` on `cp.events`, errors included (#37 §3). Asked in the #37 message (§11 item 9). If Team 11 want a separate acknowledgement instead, the fake adds it | Tài, after Team 11's reply |
| 3 | The quote's message key is `correlationId` (#37 §5, a quote has no `cpOrderId`). It's in the #37 message (§11 item 7); the fake hard-codes it only after Team 11 confirm | Tài, after Team 11's reply |
| 4 | The §8 mapping with #32 (orders, `bookingRef`s, owners) | Tài + Nhật Anh, before the fixtures are written |
| 5 | The backend's Kafka settings and the profile check (§1.3, §7 point 5) are written with the Partner client work, not in the fake | whoever takes the Partner client card in Sprint 3 |
