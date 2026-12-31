# Fake Provider Portal (fake PP) responder: plan (#39)

**Card:** #39 · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh · **Built in:** Sprint 3 (15 – 21 Dec)
**Builds on:** `docs/plans/infra/37-kafka-topics-freeze.md` (topics, envelope, keys, resends, permissions) and
`docs/plans/infra/38-kafka-hosting-plan.md` §4 and §6 (isolation rules). Message bodies: `docs/api-contract/Team12_API_Contract_External.md` §4–§7.

> **Built (28 Dec).** This page is the plan, kept to explain why the fake works this way. **To use it, read the
> [Docker guide](../../setup/docker-guide.md#the-fake-provider-portal-118).** Corrected on 28 Dec where the built app differs.

**Why:** Team 11's broker is only reachable at the joint test and the demo, so each of us develops against a local one;
real messages with Team 11 wait for the joint test (by Thu 31 Dec). Our Kafka code (Partner
client, outcome handling, rating replies, event notifications) has to be written and tested before that. The fake PP
plays Team 11's part on a **local broker on your own machine**, with fixed test data, so each of us can run the whole
CP side alone.

**What it is not:** proof of integration with Team 11 (#38 says so too). It replaces PP on Kafka, the only link
between the portals (no REST). It is used until the joint test and kept afterwards for local work.

**Status (27 Dec, #118):** built in two parts. **Part A** (PR #180): the app in `tools/fake-pp/`, the Compose service
under the `fake-pp` profile, the envelope and the replay rule, the §3 catalogue operations and the quote, the §6 reply
modes and `empty-results`, the §7 checks 1–4, and a CI job. **Part B** (PR #181): `booking.create`,
`booking.cancel`, `booking.eligibility.get`, the §6 `create-error` mode and the §8 bookings, dated from
`FAKE_PP_SEED_DATE`. **#119** (PR #182): `event.favorited`, the PP → CP messages of §4 and the §5 control calls, the other §6
modes (`receptionist`, `payout`, `ack-wait`). CP's acknowledgements are read on `cp.responses`.
Fixtures follow Team 11's answer B1 (21 Dec) and the backend stub: their room ids and USD prices, as in §8.

---

## 0. At a glance

| Question | Answer |
|---|---|
| What answers? | A small Spring Boot app, `tools/fake-pp/`, separate from the backend, so it never ships in CP's jar |
| Which broker? | Its own local `confluentinc/cp-kafka:8.3.3` broker in Docker, the image Team 11 uses, no login (plaintext), reachable only from your machine |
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
- A small control page on `http://localhost:8099/fake/...` (§5) triggers the PP → CP messages. **Only your own machine
  can reach it:** Compose publishes it as `127.0.0.1:8099:8099`, and inside the container the app listens on all
  container interfaces (`0.0.0.0:8099`). If the app listened on the container's own loopback (`127.0.0.1`), the port
  published on the host would reach nothing and the control page would not open.

### 1.2 Docker

Added to `infra/docker-compose.yml` under the Compose profile `fake-pp`, so the normal stack is unchanged:

| Service | Image | What it does |
|---|---|---|
| `kafka-local` | `confluentinc/cp-kafka:8.3.3`, the image of Team 11's broker | One KRaft broker, plaintext, automatic topic creation **off**. Two listeners: `kafka-local:9092` for containers and `localhost:29092` for a backend run from the IDE. The port is published on `127.0.0.1` only. |
| `kafka-local-init` | same image | Creates Team 11's six topics with #37 §3 settings (1 partition, replication 1, 7-day delete retention), then exits, like `object-store-init`. The CP backend creates the seventh, `cp.events`, when it starts, as on their broker |
| `fake-pp` | built from `tools/fake-pp/Dockerfile` | Starts once `kafka-local-init` has finished |

```bash
docker compose --profile fake-pp up -d        # data stores + local broker + fake PP
docker compose logs -f fake-pp                # every message in and out, one line each
docker compose --profile fake-pp down         # stop everything; CP's data and the broker volume stay, the fake's memory is lost (§1.1)
```

**Why a reset needs care.** The fake keeps its replay records in memory (§1.1), so a fake that restarts has forgotten
every reply it gave. CP does **not** forget: stopping the CP backend keeps its unsent messages in the database
(`kafka_request` rows still `PENDING`). If the fake and broker are reset while CP still holds such a
row, CP resends the same command to a fake with no record of it, and the fake books it a second time. So there are two
safe ways to reset:

1. **A fresh run of everything (the default).** Stop the backend, then
   `docker compose --profile fake-pp down -v`. `-v` deletes **every** volume of the project (CP's databases, Redis,
   object store **and** the broker), so CP and the fake start empty together. Reload the seed afterwards (#30).
   Don't use `-v` if you want to keep your CP data.
2. **Broker and fake only, keeping CP's data. Only while CP's data still matches the original seed:** no test since
   the last fresh run has changed a seeded order (no confirm, reject, cancel or payout), and no fake outcome or payout is
   still pending. Empty queues are not enough. Example: cancel B7, let payout v4 and every acknowledgement arrive; both
   queues are empty, but CP has B7 `CANCELLED` at v3 while a restarted fake reloads B7 `CONFIRMED` at v2 and counts its
   two rooms as taken again, so the next test starts from data that disagree. **After any test that changed state, use
   option 1** (both sides back to the same seed date). When the data still match, first make CP **quiet**: stop the
   backend and check that nothing is waiting to be sent: no `kafka_request` row with status `PENDING`. Only then:

   ```bash
   docker compose --profile fake-pp rm -sf fake-pp kafka-local kafka-local-init   # stop and remove the 3 containers
   docker volume ls --filter label=com.docker.compose.project=roomscanner-cp --filter label=com.docker.compose.volume=kafka-local-data
   docker volume rm <the one volume that command printed>                          # the broker's own data only
   docker compose --profile fake-pp up -d                                           # fresh broker, topics and fake
   ```

   The project is named `roomscanner-cp` (`infra/docker-compose.yml`), so the volume is **not** called
   `infra_kafka-local-data`. Never type a volume name from memory: run the `ls` line, check that it prints exactly one
   volume and that it belongs to `kafka-local`, and only then remove it.

**The opposite case needs no reset.** To test CP restarting (the retry after a restart, the same ids), restart **only
the CP backend** and keep the fake and the broker running. That is the restart the fake's guarantees are built for.

### 1.3 The CP backend against the fake

The backend doesn't know it is talking to a fake: it only changes where it connects.

| Setting | `dev` profile (fake PP) | Joint test and demo with Team 11 |
|---|---|---|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (IDE) or `kafka-local:9092` (container) | Team 11's address `:9092` |
| `KAFKA_SECURITY_PROTOCOL` | `PLAINTEXT` | `SASL_PLAINTEXT` today, `SASL_SSL` later, with SCRAM-SHA-512 (#37 §1.5) |
| Consumer group | `sea-cp-local` | `sea-cp`, or a name starting with `sea-cp.` (one backend only, #37 §6) |
| Client id | not set: the Kafka library makes one | the same |

Also needed: `CP_KAFKA_ENABLED=true` and `CP_PARTNER_CLIENT=kafka`, otherwise the backend asks its own stub.
The local values are the backend's defaults, so `.env.example` only shows Team 11's names, as comments. Team 11's address and our login are never written there (#37 §1.4).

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
| `catalogue.search` | Providers from the fixtures that match, filtered and ordered by the 11 Dec rules (city and provider type narrow; keyword words, room types and amenities score one point each; best room's score, then name). `quantityAvailable` per room: see "Rooms left" below the table. Pages of `pageSize` with an opaque `nextCursor`. | `INVALID_REQUEST`: no `cityId`, check-out not after check-in, more than 30 nights, check-in before today in the city's time zone, a code the contract doesn't have, a wrong `pageSize` or `cursor`. `NOT_FOUND`: unknown city (Team 11 answers an empty list, agreed 28 Dec; CP never sends a city it doesn't know) |
| `catalogue.provider.get` | That provider's rooms with `premiumDiscount` (or `null`), rooms left as below | `NOT_FOUND`: unknown `providerId` or city; `INVALID_REQUEST`: wrong dates |
| `booking.quote.create` | `quoteId`, `nights`, `quantityAvailable`, `price` (as in External 7a): `price.subtotal` = nightly price × nights × quantity, `price.discount` (a **zero** Money value, with `discountPolicy: null`, for a Standard customer or a room without a package; otherwise only when `membershipTier` is `PREMIUM` and the room has a package; percent or fixed; rounded as in Conventions: AUD/USD to the cent, VND to 1,000 ₫), `price.total`; `discountPolicy` (package id + version, `null` for Standard or no package), `timeZone`, `expiresAt` = now + 15 min | `INSUFFICIENT_AVAILABILITY` (quantity above rooms left), `INVALID_REQUEST` (quantity > adults + children, wrong dates, unknown `membershipTier`), `NOT_FOUND` (unknown provider or room) |
| `booking.create` | `bookingRef` (the fake's own format `bkg_<checkIn yyyyMMdd>_<8 characters>`; CP never reads anything out of it), `PENDING_APPROVAL`, `version: 1`, the `paymentRef` echoed. Then the receptionist step of §4. | `QUOTE_EXPIRED` only when **`payment.paidAt`** is after the quote's `expiresAt`. A payment made in time is accepted even if the message arrives late (a slow broker or a resend must not cancel a paid order). `AMOUNT_MISMATCH` (paid amount ≠ quote total), `INSUFFICIENT_AVAILABILITY` (rooms left, below). Each sends a `REJECTED` outcome **with an automatic return payout** (§4.1). `NOT_FOUND` / `INVALID_REQUEST` after payment (mode `create-error`, §6): a `REJECTED` outcome with `returnPayout: null`, because that money goes back **by hand** (External 7c/7e). |
| `booking.cancel` | `CANCELLED`, `cancelledBy: CUSTOMER`, `originalPaymentRef`, next `version`, `returnPayout` with status `PENDING` in the same reply. Then the final payout of §4. | `CANCELLATION_CLOSED` (first stay day has started in the property's time zone); `NOT_FOUND` for an unknown `bookingRef` or another customer's; `INVALID_REQUEST` for a `reason` over 500 characters |
| `booking.eligibility.get` | `eligible: true` once check-in has arrived in the property's time zone; otherwise `false` with `STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED` or `NOT_OWNER` | `NOT_FOUND`: unknown `bookingRef` |
| `event.favorited` | Nothing on `pp.responses`: the answer is the `event.notification` on `cp.events` with the same `correlationId` (#37 §3; §4.2) | `INVALID_REQUEST` (no `cityId`), also on `cp.events` with the same `correlationId` |

**Rooms left.** For a room and a stay `[checkIn, checkOut)`, the fake takes each night separately: fixture stock minus
the active bookings (not cancelled or rejected) that include that night. **Rooms left is the lowest of those nights.**
Example: stock 2, one booking on night 1 and another on night 2 → a two-night search still shows 1 left. The same
number is used everywhere: search, a provider's rooms, the quote check and the booking check.

**Same request again (#37 §7 point 5):** for every change (`booking.quote.create`, `booking.create`, `booking.cancel`),
the fake saves the `messageId`, the body and the reply it sent, **before** sending the reply.
- The same `messageId` and body again gets the **saved reply** and nothing is done twice (no second quote, booking,
  outcome or payout).
- The same `messageId` with a different body is refused with `INVALID_REQUEST`, "messageId reused with a different
  body", and logged.
- A `booking.create` with a `cpOrderId` it already booked returns that booking, even under a new `messageId` (External
  7c: a repeated `cpOrderId` is the same booking).
- A resent `booking.quote.create` gets the same `quoteId`, not a new quote.
- Reads (`catalogue.cities.list`, `catalogue.search`, `catalogue.provider.get`, `booking.eligibility.get`) are not saved:
  a resend is answered again from the current state.

---

## 4. What it sends by itself

### 4.1 Booking outcomes and payouts

The fake follows the contract's version rule: one counter per `cpOrderId`, every message takes the next number
(accepted 1 → confirmed 2 → cancelled by the customer 3, with the pending payout in the same reply → payout succeeded 4). When the
receptionist cancels, the pending payout is a message of its own, so there is one number more. Each message has its own `outcomeId`
and `messageId`, and its `correlationId` is the `outcomeId` (as in the contract example).

| After… | The fake sends | When |
|---|---|---|
| `booking.create` accepted | `booking.outcome.record` `CONFIRMED` | after `fake-pp.receptionist-delay` (default **10 s**), unless the receptionist mode says otherwise (§6) |
| receptionist mode `reject` | `booking.outcome.record` `CANCELLED`, `cancelledBy: RECEPTIONIST`, then `payout.status.record` `PENDING`, then `SUCCEEDED` | same delay, then 5 s between payout messages |
| `booking.cancel` by the customer | `payout.status.record` `SUCCEEDED` (or `FAILED` with `payout_failed: recipient_account_invalid`, §6). The `PENDING` was already in the cancel reply | after 5 s |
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
  The ratings in `fixtures/providers.json` are those of CP's test reviews (seed data, plan 32), so search, the details
  page and the suggestions show the same numbers: Saigon River Boutique 4.0 (24 reviews), Ben Thanh Guesthouse 4.3 (4),
  Harborview Hostel 3.7 (3), Bondi Coast Suites 4.3 (3), Yarra Laneway Inn no rating yet (0);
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
| `/fake/outcomes/{cpOrderId}/out-of-order` | for a booking at v2: payout `PENDING` **v4 first**; **waits for CP's acknowledgement of that message**; only then the cancellation **v3**. If the first acknowledgement doesn't arrive within 30 s, it stops and logs `FAILED: no acknowledgement for payout v4` (it never sends v3 anyway) | the final booking is `CANCELLED` at **v3** and its payout is still `PENDING` at **v4**: CP applies both, because it keeps the booking part and the payout part separately (#37 §5) |
| `/fake/mode` | changes the §6 modes without a restart | |
| `GET /fake/state` | quotes, bookings, unacknowledged outcomes, the last 50 messages | |

The same calls are what our Sprint 3 automated tests use (§9).

**Why the out-of-order call waits.** Publishing payout v4 first does not mean CP *applies* it first: the two topics can be
consumed in either order (#37 §5). If CP happened to read cancellation v3 first, even a broken single version counter
would pass the test. So the call sends v4, waits for CP's acknowledgement (which CP sends only after it has committed the
change, #37 §7 point 6), and only then releases v3. Nothing in it is a sleep, so it is repeatable.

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
| room `b0000000-0000-4000-8000-000000000099` (a fake-only extra room of P1, stock 1) booked twice for the same nights | the second `booking.create` → `INSUFFICIENT_AVAILABILITY` + `REJECTED` outcome with a return payout |
| booking B7 (future, confirmed, 2 rooms) | cancellable; eligibility `STAY_NOT_STARTED` |
| booking B6 (waiting for the receptionist) | stays `PENDING_APPROVAL` until a tester presses confirm or reject (§5) |
| booking B8 (stay in the past, not reviewed) | not cancellable (`CANCELLATION_CLOSED`); eligibility `eligible: true` |
| booking B11 (already cancelled), or B7 after you cancel it | eligibility `BOOKING_CANCELLED`; not reviewable |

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
   | any other | Team 11's address (or the local broker, with the row above: `PLAINTEXT` and `sea-cp-local`) | `SASL_PLAINTEXT` or `SASL_SSL`, always with a login | `sea-cp`, or a name starting with `sea-cp.` |

   Any other combination stops the backend with an error naming the setting. So a `dev` backend given Team 11's
   address **and** `SASL_SSL` still refuses to start, and Team 11's login is never sent to the local broker. Test:
   start the `dev` profile with a dummy non-local address, `SASL_SSL` and dummy credentials, and check it stops before
   connecting.

The #38 §6 isolation check ("fake profile rejects the integration endpoint …") is run against points 1, 2 and 5.

---

## 8. Test data

The fixtures use **the same cities, providers and bookings as Nhật Anh's seed plan (#32, `docs/plans/data/32-seed-data-plan.md`)**,
so CP's seeded orders and the fake's bookings match on a fresh start. The fake owns what is PP's data (rooms, stock,
prices, discount packages, `bookingRef`s); #32 owns CP's data (customers, orders, reviews).

- **Cities:** `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL` with their time zones, as in #32. Every city has at least one
  provider; the "no providers" case uses the mode `empty-results` (§6), not a special city.
- **Providers:** P1 – P6 of #32, with **#32's `providerId`s**, types and cities, and the room ids and USD prices of the
  backend stub (`b0000000-0000-4000-8000-0000000000NN`; Team 11's answer B1). P5 is in `AU-MEL`. The fake adds what #32 doesn't have: stock, amenities, more rooms per provider, and
  Premium discount packages (`c0000000-0000-4000-8000-000000000004`: 10 % `PERCENT` on P4, as in #32; plus one `FIXED` package of
  5 USD, fake-only), so every provider type, room type and amenity
  code appears at least once.
- **Extra room:** `b0000000-0000-4000-8000-000000000099` (P1, stock 1) for the sold-out case. Rooms are PP's data, so a fake-only room needs
  nothing in CP's seed.
- **Bookings:** the fake knows each #32 order the way PP would, with the **same `cpOrderId`**
  (`40000000-0000-4000-8000-0000000000NN`). References are fixed and carry no dates: `bookingRef` = `bkg_seed_bNN`,
  `quoteId` = `qte_seed_bNN`, and the discount package above. (PP's references are text in its own format that CP stores and
  never reads into (contract Conventions); seed refs carry no date because seed dates move with the day the seed is
  loaded.) When Team 11 gives us real ids,
  the fixtures and #32 switch together.

**Ground rules**
1. **The fake sends nothing by itself when it starts.** No row of #32 waits to be sent. It answers only when CP asks, or
   when a tester presses a button on the control page (§5).
2. **Dates are relative** to the day the seed is loaded (D). Reset CP and the fake together before a demo (§1.2).
3. **One version counter per order for every message, payouts included:** accepted 1 → confirmed 2 → cancelled 3 →
   payout succeeded or failed 4 (customer), or payout pending 4 → succeeded or failed 5 (receptionist, and the seeded B11 and
   B12). A rejected order starts at 1 with its rejection.
4. `kafka_request` is empty in the seed (#32 §10), so **an ordinary seed load can never trigger a resend**.

**Orders (agreed with Nhật Anh in #32; the fake builds from this table)**

| Order | State in CP | In the fake | Use |
|---|---|---|---|
| B1 | DRAFT, payment failed | nothing: CP never sent it | not shown in My Bookings |
| B2 | PAID, no command yet | no booking; knows quote `qte_seed_b02` | if CP sends it, the fake accepts it (paid before the quote expired, §3) |
| B3 | SENT, no mirror | **no booking, and the fake stays silent at start-up**; knows quote `qte_seed_b03` | PP never received it: CP's resend creates the booking then |
| B4 | UNKNOWN, no mirror | **already booked** (`bkg_seed_b04`, `PENDING_APPROVAL`, v1) with its reply saved | the lost-reply case, see below |
| B5 | REJECTED (`INSUFFICIENT_AVAILABILITY`), payout PENDING | no booking; counter at v2 | shows as rejected, money on its way back |
| **B6** | ACCEPTED, mirror `PENDING_APPROVAL` v1 | `bkg_seed_b06`, `PENDING_APPROVAL`, v1, **stays pending until a tester presses confirm or reject** (§5) | the receptionist test: confirm → `CONFIRMED` v2 live; reject → cancelled v2, payout v3 and v4 |
| **B7** | ACCEPTED, mirror `CONFIRMED` v2, 2 rooms of P5, D+45 → D+48 | `bkg_seed_b07`, `CONFIRMED`, v2 | **the cancellation fixture:** cancel → `CANCELLED` v3 with the pending payout, payout succeeded v4 |
| B8 | ACCEPTED, past, no review | `bkg_seed_b08`, `CONFIRMED`, v2 | write a review: eligible; cancel: `CANCELLATION_CLOSED` |
| B9, B10 | CONFIRMED v2, past, reviewed | `bkg_seed_b09`, `bkg_seed_b10` | eligible; CP already has the reviews |
| **B11** | **CANCELLED** v3 by the customer, payout succeeded | `bkg_seed_b11`, `CANCELLED`, counter at v5 | **not reviewable:** `BOOKING_CANCELLED` |
| B12 | CANCELLED v3 by the receptionist, payout failed | `bkg_seed_b12`, `CANCELLED`, payout `FAILED` (`recipient_account_invalid`), v5 | the "payout failed" screen |
| B13 | CONFIRMED v2, Premium 10% off on P4 | `bkg_seed_b13`, package `c0000000-0000-4000-8000-000000000004` v1 | a Premium booking with a discount |
| B14 – B46 | CONFIRMED v2, past (B46's review was deleted) | `bkg_seed_b14` … `bkg_seed_b46` | the bookings behind the rating statistics |

**B4 (lost reply) can't be tested from the seed alone.** Nothing resends B4 by itself, because `kafka_request` is empty.
To test the recovery, choose one:
- **In the test:** write the matching `kafka_request` row for B4 yourself (the same ids the fake
  saved the reply for) and let CP's retry send them; **or**
- **A fresh booking with `fake-pp.reply=lose-first-reply` (§6):** create a new booking, the fake does the work and
  loses the first reply, and CP's resend gets the saved one. This needs no hand-written rows and is the better first test.

All 42 bookings of the fake match the seed files (checked again on 28 Dec).

---

## 9. Building it in Sprint 3

Built in Sprint 4 as cards #118 (PRs #180 and #181) and #119 (PR #182). The list below is what the plan asked for; what was
checked, with the evidence, is on the two cards.

**Done when:**

- [ ] `docker compose --profile fake-pp up -d` starts the local broker, creates the topics and starts the fake;
      plain `docker compose up` still starts only the data stores.
- [ ] Each of the 8 operations in §3 gets the contract-shaped reply, and each listed error can be produced.
- [ ] A booking runs the whole way: quote → create → confirmed outcome → cancel → payout succeeded,
      with versions 1–4 and CP's acknowledgements logged.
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
- [ ] **Order across topics:** start with a confirmed booking at v2; `/fake/outcomes/{cpOrderId}/out-of-order` sends
      payout v4, waits for CP's acknowledgement and checks the payout is recorded, only then releases cancellation v3.
      The final booking is `CANCELLED` at v3 and its payout still `PENDING` at v4. The call times out and fails if the
      first acknowledgement never arrives.
- [ ] **Reset:** after `down -v` (CP and fake together) a booking runs the whole way again; the broker-only reset
      commands in §1.2 print exactly one `kafka-local` volume; the control page opens at `http://localhost:8099/fake/state`
      from the host.
- [ ] §7 checks: the fake started with a non-local address or a SASL setting stops with a clear error; the CP
      backend's `dev` profile with a dummy non-local address + `SASL_SSL` stops before connecting.
- [ ] Tests in `tools/fake-pp` (Testcontainers Kafka) cover §3, the replay rule and the §7 checks, and run in CI.
- [ ] A short "How to use the fake PP" section in `docs/setup/backend-skeleton-guide.md`.
- [ ] `infra/docker-compose.yml` (header comment "Kafka is not here") and `docs/setup/docker-guide.md` ("What isn't
      here: Kafka") say that Team 11's broker is still not here, and the local broker runs only under the `fake-pp`
      profile.

---

## 10. Open points

All five points of this plan are settled:

| Point | Settled |
|---|---|
| The broker's version | `confluentinc/cp-kafka:8.3.3`, the image Team 11 uses |
| The answer to `event.favorited` | the `event.notification` on `cp.events`, also for errors; no separate acknowledgement |
| The key of a quote | `correlationId` |
| The bookings of §8 | agreed with Nhật Anh and built (PR #181) |
| The backend's Kafka settings and the check of the profile | built with the Partner client (#117) |
