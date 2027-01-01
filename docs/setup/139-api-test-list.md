# APIs to test with Team 11 (#139)

Every message between our portal (CP) and Team 11's (PP), by topic and function: how to start it, what must come back, and
whether it works. **PR #217 covers parts 1 and 2** (connection and catalogue). The other parts get their own branches.

- **Fill in "Result"** while testing: ✅ or ❌ with the date, or "blocked" with the reason. No passwords or full messages.
- **A mistake on our side** is fixed on the branch of that part. A mistake on their side goes into the
  [agreements note](../team11-agreements.md), part 10.
- Fields and examples: [External contract](../api-contract/Team12_API_Contract_External.md). Session steps, test data and evidence:
  [joint test sheet](139-joint-test.md).

## Overview

| # | Topic | Function | API (operation) | Who asks | We start it with | Our code |
|---|---|---|---|---|---|---|
| 1 | [Connection](#connection) | Reach the broker, log in, permissions | none (`test.cp-pp`) | both | by hand, then the backend | on `dev` |
| 2a | [Catalogue](#catalogue) | City list | `catalogue.cities.list` | CP | starting the backend ([log](#cities)) | PR #217 |
| 2b | | Search | `catalogue.search` | CP | `GET /search` | on `dev` |
| 2c | | Rooms of one provider | `catalogue.provider.get` | CP | `GET /providers/{providerId}/rooms` | on `dev` |
| 3 | [Ratings](#ratings) | Rating statistics | `rating.stats.get` | **PP** | PP sends it | on `dev` |
| 4a | [Booking](#booking) | Exact price | `booking.quote.create` | CP | `POST /orders` | on `dev` |
| 4b | | Paid booking | `booking.create` | CP | paying the order (Stripe) | on `dev` |
| 4c | | Cancel | `booking.cancel` | CP | cancel in My Bookings | PR #152 |
| 5a | [Outcomes and returns](#outcomes) | Booking confirmed, cancelled or refused | `booking.outcome.record` | **PP** | PP sends it | PR #152 |
| 5b | | Return payout | `payout.status.record` | **PP** | PP sends it | PR #152 |
| 6 | [Review check](#review-check) | May this customer review? | `booking.eligibility.get` | CP | `POST /reviews` | PR #154 |
| 7 | [Events](#events) | Two places to stay for an event | `event.favorited` → `event.notification` | CP | `POST /events/{eventId}/favorite` | PR #192 |

---

## 1. <a id="connection"></a>Connection

**Needs from Team 11:** access to their Tailscale network, the broker's address, our username and password, the topic `test.cp-pp`.
How to start our side: [full setup, part 3](full-stack.md#3-start-it-with-team-11s-kafka).

| ID | Function | Do this | Must happen | Result |
|---|---|---|---|---|
| C1 | Network | Reach `<Tailscale address>:9092` from our machine | The port answers | |
| C2 | Network | The same from inside our backend container | The port answers | |
| C3 | Address | Look at the address the broker gives back | The same Tailscale address, not `localhost` or a container name | |
| C4 | Login | Start the backend with our username and password | The log has no `disconnected` and no `Authentication failed` | |
| C5 | Login | Try a wrong password | Refused | |
| C6 | Both directions | On `test.cp-pp`: we send a marker, PP reads it and sends another one back | Each team reads the other's message. We use the group `sea-cp.check` | |
| C7 | Topics | List the topics | The seven topics of the [contract](../api-contract/Team12_API_Shared_Rules.md#1-topics-and-keys), one partition each | |
| C8 | Topics | Start our backend twice | The first start creates `cp.events`, the second start works too | |
| C9 | Permissions | Try to write to `pp.responses` with our login | Refused | |

## 2. <a id="catalogue"></a>Catalogue (PP's service)

**Needs from Team 11:** part 1 works, their Catalogue service is running, and the six test providers are loaded
([list](../team11-agreements.md#8-test-data)). No payment and no test bookings are needed.

**How to call:** start the stack from `dev` (PR #217 is merged). Open the link in a browser or use PowerShell:

```powershell
$api = 'http://localhost:5173/api'
Invoke-RestMethod "$api/search?cityId=VN-HCM&checkIn=2027-01-15&checkOut=2027-01-18" | ConvertTo-Json -Depth 8
```

### <a id="cities"></a>2a. City list: `catalogue.cities.list`

The backend sends this request once, each time it starts with Kafka, so nobody has to call anything. `GET /cities` shows our
own copy, which has the 20 cities from the start. The result is in the backend's log, in `infra/` (`$stack` is from the
[joint test sheet, part 3](139-joint-test.md)):

```powershell
docker compose @stack logs backend | Select-String "CityListFetch"
```

It asks 15 seconds after the start, so wait about half a minute. Without an answer it tries 4 more times, a minute apart. To
ask again later, restart the backend: `docker compose @stack restart backend`.

| ID | Function | Do this | Must come back | Result |
|---|---|---|---|---|
| L1 | Whole list | Start the backend | `PP's city list: 20 cities, …`. An answer without `cityId`, `name`, `countryCode` or `timeZone` in every city is refused, and the log names the field (`KafkaPartnerClient`) | |
| L2 | Same list | Read the same line | `0 added, 0 changed, 0 skipped`, and no line `PP no longer lists` | |
| L3 | Time zones | Look for `PP changed` | No such line. We filled our time zones in ourselves, so a difference is most likely in Brisbane, Gold Coast, Cairns or Canberra. Theirs is taken over. Reminders already planned keep their time until the event is edited | |
| L4 | PP is off | Start the backend while PP's Catalogue service is stopped | `not fetched (try 1 of 5)`, the backend is up, and `GET /cities` still has 20 cities | |

### 2b. Search: `catalogue.search` (`GET /search`)

The dates are `checkIn=2027-01-15&checkOut=2027-01-18`, unless the row says something else.

| ID | Function | Call | Must come back | Result |
|---|---|---|---|---|
| S1 | City | `/search?cityId=VN-HCM&…` | Saigon River Boutique (70.00 USD) and Ben Thanh Guesthouse (37.00 USD), with their IDs | |
| S2 | Price | the same answer | `amount` in cents (`7000`), `currency` always `USD` | |
| S3 | Other cities | `cityId=AU-SYD`, `AU-MEL`, `VN-VTR` | Their test providers, with the right type | |
| S4 | City without stays | a city where PP has no provider | 200 with an empty list, not an error | |
| S5 | Provider type | `providerTypes=HOMESTAY` | Only Ben Thanh Guesthouse | |
| S6 | Room type | `roomTypes=DOUBLE` | Only rooms of that type in `roomSummaries` | |
| S7 | Services | `amenities=FREE_WIFI,KITCHEN` | Rooms with at least one of them; the best match first | |
| S8 | Keyword | `keyword=homestay`, then `keyword=single bed free wifi` | "homestay" works like the filter. The second one puts providers with both first | |
| S9 | Order | the same search twice | The same order | |
| S10 | Pages | only if PP has a city with more than 20 providers (a page is always 20): `cursor=<nextCursor>` | No provider twice, none missing; the last page has `nextCursor: null` | |
| S11 | Ratings | any provider | `overallRating` is a number, or `null` without reviews (never 0) | |
| S12 | Past date | `checkIn` yesterday | 400 `VALIDATION_FAILED`, with PP's field details | |
| S13 | Long stay | 31 nights | 400 `VALIDATION_FAILED` | |
| S14 | Broken cursor | `cursor=abc` | 400 `VALIDATION_FAILED` | |
| S15 | Room without a price | only if PP has a room whose price it doesn't know (sent as `null`) | That room is left out, here and in the room list, and so is a provider with no other room. The log says `Left out 1 of …` (`AnswerCheck`) | |

### 2c. Rooms of one provider: `catalogue.provider.get` (`GET /providers/{providerId}/rooms`)

The same fields as the search. Take the `providerId` from S1 or S3.

| ID | Function | Call | Must come back | Result |
|---|---|---|---|---|
| P1 | Room list | Saigon River Boutique, `cityId=VN-HCM` | Its rooms, with name, price, free rooms, images and services; `nextCursor: null` | |
| P2 | Same numbers | compare with S1 | The same room IDs, prices and `quantityAvailable` as in the search | |
| P3 | Premium discount | Bondi Coast Suites, `cityId=AU-SYD` | `premiumDiscount` with 10 percent. Rooms without a package have `null` | |
| P4 | Other city | Saigon River Boutique with `cityId=AU-SYD` | 200 with an empty `rooms` list | |
| P5 | Other type | Saigon River Boutique with `providerTypes=RESORT` | 200 with an empty `rooms` list | |
| P6 | Unknown provider | a random UUID | 404 `NOT_FOUND` | |
| P7 | No room on sale | a provider that PP closed for the test | 404 `NOT_FOUND` | |

### 2d. When Team 11 doesn't answer

| ID | Function | Do this | Must happen | Result |
|---|---|---|---|---|
| T1 | No answer | PP stops its Catalogue service, then S1 | 504 `PARTNER_TIMEOUT` after about 5 s; the search page says "Provider Portal is not responding. Please try again." | |
| T2 | Back again | PP starts it again, then S1 | Works without restarting our backend | |
| T3 | Late answer | after T1, look at our log | The late answer changes nothing and causes no error | |

---

## Later parts

Their steps are in the [joint test sheet, part 4](139-joint-test.md#4-run-and-record-each-scenario); its IDs are in brackets.

### 3. <a id="ratings"></a>Ratings: `rating.stats.get`

PP asks on `cp.requests`, we answer on `cp.responses`.

| Function | Check | Result |
|---|---|---|
| One provider | averages, counts, percentages and comments (R1) | |
| Several providers | 1 and 50 IDs with `scope: ["OVERALL"]`; 51 IDs get `INVALID_REQUEST` (R1, R2) | |
| No reviews | `count: 0` and `average: null` | |
| Comment pages | `commentsCursor`; a broken one gets `INVALID_CURSOR` | |
| The same request again | the first answer (R2) | |

### 4. <a id="booking"></a>Booking

| Function | API | Check | Result |
|---|---|---|---|
| Exact price | `booking.quote.create` | USD, 15 minutes, the names or our search instead (B1) | |
| Too many rooms | `booking.quote.create` | `INSUFFICIENT_AVAILABILITY` | |
| Paid booking | `booking.create` | `PENDING_APPROVAL` and a `bookingRef` (B2) | |
| The same booking twice | `booking.create` | one booking, the same `bookingRef` (B3) | |
| Refused after payment | `booking.create` | `INSUFFICIENT_AVAILABILITY`, `AMOUNT_MISMATCH` or `QUOTE_EXPIRED`, and the money comes back (B5) | |
| Cancel | `booking.cancel` | the pending `returnPayout` is in the answer | |
| Cancel too late | `booking.cancel` | `CANCELLATION_CLOSED` | |

### 5. <a id="outcomes"></a>Outcomes and returns

PP sends, we answer each message on `cp.responses`.

| Function | API | Check | Result |
|---|---|---|---|
| Receptionist confirms or cancels | `booking.outcome.record` | My Bookings and the inbox show it; we answer `recorded: true` (B2) | |
| Return payout | `payout.status.record` | `PENDING`, then `SUCCEEDED` with Stripe's `tr_…` | |
| Failed return, tried again | `payout.status.record` | `FAILED`, then `PENDING` with a higher `version` | |
| The same message twice | both | `duplicate: true` (B3) | |
| Wrong order | both | payout 4 before cancellation 3: both are used (B4) | |
| Empty fields | both | sent as `null`, never left out | |

### 6. <a id="review-check"></a>Review check: `booking.eligibility.get`

| Function | Check | Result |
|---|---|---|
| Allowed | a past stay of this customer: the review is saved (R3) | |
| Not allowed | a stay in the future: `eligible: false` with every field (R3) | |

### 7. <a id="events"></a>Events: `event.favorited` → `event.notification`

| Function | Check | Result |
|---|---|---|
| Two places to stay | at most two providers, and one notice in the inbox (E1) | |
| City without providers | `ok: true` with an empty list (E2) | |
| Unknown city | `INVALID_REQUEST` (E2) | |
| Late answer | still used (E2) | |
