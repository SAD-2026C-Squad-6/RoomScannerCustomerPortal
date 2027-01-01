# What Team 11 and Team 12 agreed

**Updated:** 1 Jan 2027 · **"You"** = Team 11 (Provider Portal), **"we"** = Team 12 (Customer Portal)

This is the result of our questions of 16 Dec, your answers of 21 Dec, your chat of 22 Dec, our replies of 24 Dec and your answers of
28 and 30 Dec, in one place. You don't need those files any more.

It adds to the agreement of 27 Nov between our teams. Where the two differ, this note is the newer one: room prices in USD,
four amenities, and Kafka instead of REST.

Your payment document of 26 Dec is in here too: its six points are in [part 5](#payments).

| Part | What it covers |
|---|---|
| [1. Connection](#1-connection) | Broker, login, joint test |
| [2. Topics](#2-topics) | Who creates, writes and reads each one, message keys |
| [3. Resends and repeats](#3-resends-and-repeats) | What happens when no answer comes, or the same message comes twice |
| [4. Search, rooms and quotes](#4-search-rooms-and-quotes) | Fields and rules |
| [5. Bookings and returns](#5-bookings-and-returns) | Outcomes and their order, payments with Stripe |
| [6. Events](#6-events) | The answer to an event request |
| [7. Ratings](#7-ratings) | Statistics, comments, errors |
| [8. Test data](#8-test-data) | Providers, rooms, prices, bookings |
| [9. Contracts](#9-contracts) | Deadline and what you update |
| [10. Still open](#10-still-open) | Everything we still need from you, in one list: four questions, what to send us, what to check before the joint test, and new rules for your contract |
| [11. Answered](#11-answered) | The questions you already answered, and where the answer is |

---

## 1. Connection

- **Every call between our portals goes over Kafka**, in both directions. Neither team needs the other's REST address. (You
  confirmed this on 28 Dec for your Catalogue service, and on 30 Dec for your Booking service: booking outcomes and payouts.)
- **Development:** each team runs its own Kafka. **Joint test and demo:** we connect to your broker over **Tailscale**.

| Setting | Agreed |
|---|---|
| Image | `confluentinc/cp-kafka:8.3.3`, KRaft mode |
| Address | The broker machine's **Tailscale** address (your answer of 28 Dec) on port `9092`. You send it before the joint test, and again if it changes for the demo |
| Login | SASL/SCRAM-SHA-512, with a username and password you create and send privately |
| Encryption | `SASL_PLAINTEXT` today, `SASL_SSL` later with your CA certificate. We keep both in configuration, so the switch needs no code change |

**Joint test:** one session by **Thu 31 Dec**, as soon as both sides are ready.

1. Connection only: log in, then send and read on `test.cp-pp`. This can happen earlier.
2. One full booking round trip:
   1. We ask for a quote and you answer.
   2. We send the paid booking and you accept it as pending.
   3. Your receptionist approves it.
   4. You send the outcome, we record it and acknowledge it.

## 2. Topics

One partition each until the interview. Automatic topic creation is off on your broker, so every topic is created explicitly.

| Topic | Created by | Written by | Read by |
|---|---|---|---|
| `pp.requests` | You | Us | You |
| `pp.responses` | You | You | Us |
| `booking.outcome` | You | You | Us |
| `payout.status` | You | You | Us |
| `cp.requests` | You | You | Us |
| `cp.responses` | You | Us | You |
| `cp.events` | **Us**, when our backend starts (you give our login permission) | You | Us |
| `test.cp-pp` | You, only for the joint test | Both | Both |

- The broker's permissions follow this table. The login and these permissions replace the shared header.
- **Consumer groups:** ours is `sea-cp`, or any name starting with `sea-cp.` Yours are `sea-pp.catalogue` and `sea-pp.booking`.

| Message | Key |
|---|---|
| Booking, cancel, outcome, payout | `cpOrderId` |
| Quote | `correlationId` (there is no order yet) |
| Review check | `bookingRef` |
| Events | `eventId` |
| Ratings of one provider | `providerId` |
| Ratings of several providers | `correlationId` |
| Everything else | `correlationId` |

## 3. Resends and repeats

**No answer.** The sender waits 5 seconds, then resends up to 3 times, after 1, 3 and 9 seconds, with the same `messageId`.

- **Reads** stop there, and so do our quote requests.
- **Booking, cancel, outcome, payout and event messages** are kept and resent every 60 seconds for up to an hour. After that, a
  person from each team settles it.

**The same message again.** Saved answers are kept for at least 7 days.

| What is repeated | What the receiver does |
|---|---|
| A quote, booking, cancel or event request | You send the saved answer |
| A read (city list, search, rooms, review check) | You run it again, with current prices and availability and the same `correlationId` |
| A rating request | We send the saved first answer, also when it was an error |
| A booking outcome or payout status | We answer `recorded: true, duplicate: true`. The first time it is `duplicate: false`. Both mean you can stop resending |
| The same `messageId` with a different body | `INVALID_REQUEST`. The first one stays. One exception: correcting a rating request, see [part 10](#10-still-open) |
| The same outcome ID with different data | `INVALID_REQUEST`. We keep the first one, and a person checks the new one |

**Errors** always look like `{ code, message, details }`. `retryable` and `recoveryCpOrderId` are dropped.

## 4. Search, rooms and quotes

IDs go inside `data`. Search (`catalogue.search`) and a provider's rooms (`catalogue.provider.get`) take the same fields; the
second one also takes `providerId`:

```json
{"cityId":"VN-HCM","keyword":"wifi","providerTypes":["HOTEL"],"roomTypes":["DOUBLE"],"amenities":["FREE_WIFI"],"checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}
```

| Field | Rule (anything else gets `INVALID_REQUEST`) |
|---|---|
| `cityId`, `checkIn`, `checkOut` | Required |
| `keyword` | Optional, 1 to 100 characters |
| `providerTypes` | `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` |
| `roomTypes` | `BUNK`, `SINGLE_TWIN`, `DOUBLE` |
| `amenities` | Four: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`. The other three from 11 Dec are dropped |
| Dates | `checkIn` not before today in the city's time zone, `checkOut` after `checkIn`, at most 30 nights |
| `pageSize` | 1 to 50, default 20 |

- **Answers use the same codes**, so a provider's `type` is `HOTEL`, not `Hotel`.
- **Room list:** you send all matching rooms in one answer, with `nextCursor: null`. `cursor` and `pageSize` are ignored there.
- **Another city or type:** if the `cityId` or the provider type doesn't match the provider, the room list is empty (`ok: true`), not an
  error.
- **`NOT_FOUND` for a room list:** the provider doesn't exist, or it has no room on sale at the moment.
- **Number of free rooms:** `quantityAvailable`, in the room list and in the quote.
- **Prices:** every room is priced in **USD**, in both countries, with no conversion. This covers search, quotes, payments and
  returns. Amounts are sent in cents, so 70.00 USD is `7000`. Our Premium membership stays USD 100.
- **Cities (your list of 30 Dec):** you own the list. An ID is always `{country}-{code}`, and both portals use the same ones in search
  and events. The name is only for display. We keep a copy, and we ask for your list (`catalogue.cities.list`) once each time our
  backend starts. Your new cities, names and time zones are taken over then.

| Vietnam | Name | Australia | Name |
|---|---|---|---|
| `VN-HAN` | Hanoi | `AU-SYD` | Sydney |
| `VN-HCM` | Ho Chi Minh City | `AU-MEL` | Melbourne |
| `VN-DAD` | Da Nang | `AU-BNE` | Brisbane |
| `VN-HOI` | Hoi An | `AU-OOL` | Gold Coast |
| `VN-HUE` | Hue | `AU-CNS` | Cairns |
| `VN-NHA` | Nha Trang | `AU-PER` | Perth |
| `VN-HLG` | Ha Long | `AU-ADL` | Adelaide |
| `VN-DLI` | Da Lat | `AU-CBR` | Canberra |
| `VN-PQC` | Phu Quoc | `AU-HBA` | Hobart |
| `VN-VTR` | Viet Tri | `AU-DRW` | Darwin |

## 5. Bookings and returns

- You send booking outcomes on `booking.outcome` and return payouts on `payout.status`, and nowhere else.
- They can arrive in either order. Each order has one version counter, and we keep the last number of the booking part and
  of the payout part separately.
- `bookingRef` and `quoteId` are in your format: a `bookingRef` starts with the number of your database (for example `17-…`), and a
  `quoteId` is a UUID that carries the same number.

### <a id="payments"></a>Payments (your document of 26 Dec)

We said yes to all six points.

| Point | Agreed |
|---|---|
| **1. Shared Stripe account** | You manage it, turn on Stripe Connect and send us its test key (`sk_test_…`) privately. You don't register a webhook for us: we receive the events with `stripe listen` and the same key |
| **2. Returns account** | One test account receives every return. You create it, we finish its setup through your link, and tell you when it can receive transfers |
| **3. `paymentRef`** | The Stripe PaymentIntent ID (`pi_…`). `paidAt` is the time Stripe charged the card |
| **4. Labels** | Each team sets `metadata.system` to `cp` or `pp` and ignores events with the other label. Our booking payments also carry `cpOrderId`, `customerId` and `quoteId`. You can ignore `purpose` and `idempotencyKey` |
| **5. A failed return, tried again** | We accept `PENDING` after `FAILED` when the `version` is higher, and show the return as pending again |
| **6. Only USD** | All prices, payments and returns are in USD, and the shared account settles in USD. We refuse to charge a quote in another currency |

**In the joint tests:** we pay with `4000 0000 0000 0077`, so the money is available for the return at once. In your test 2 (declined card),
the customer sees the reason on Stripe's page and can try another card. You receive nothing until a payment succeeds.

## 6. Events

Your `event.notification` on `cp.events` is the only answer to our `event.favorited`, for success and for failure. It carries our
`correlationId`.

| Case | What you send |
|---|---|
| Providers found | `ok: true` with up to two providers |
| Fewer than two have ratings | Unrated providers fill the places, with `overallRating: null` |
| No providers in the city | `ok: true` with an empty `providers` list |
| The city isn't in your list | `ok: false` with `INVALID_REQUEST` |
| The same request again | The same notification again. While the first is still being worked on, you ignore the copy |

**A late notification is fine.** You need our ratings to rank the providers. If our rating service doesn't answer, you try again
every 5 minutes, then every hour, and we use the notification whenever it arrives.

## 7. Ratings

You ask with `rating.stats.get`.

- **`scope`:** leaving it out means all categories.
- **No reviews yet:** `count: 0` and `average: null`, never 0.
- **Rounding:** we round half up to one decimal (4.25 → 4.3). You show our numbers exactly as we send them.
- **Comments:** `commentsLimit` is 1 to 20, default 20. A `commentsCursor` is valid for 15 minutes.
- **Several providers at once:** send `providerIds` (a list) with `scope: ["OVERALL"]`. You get one short entry per provider, with the
  overall rating and the review count. The exact shape is in our contract.
  - At most 50 providers in one request. The message key is the `correlationId`.
  - All or nothing: if we can't read the ratings of one provider, the whole request gets `REVIEW_READ_UNAVAILABLE`, and you ask
    again later with new IDs. A provider without reviews isn't a failure.

| Error | When | What you do |
|---|---|---|
| `INVALID_PROVIDER_ID` | The ID isn't a valid UUID | Fix the request |
| `INVALID_SCOPE` | `scope` is an empty list or has an unknown value | Fix the request |
| `INVALID_COMMENTS_LIMIT` | The limit isn't 1 to 20 | Fix the request |
| `INVALID_CURSOR` | The cursor is broken, too old or from another query | Start again from page one |
| `COMMENTS_CHANGED` | A review changed between two pages | Start again from page one |
| `REVIEW_READ_UNAVAILABLE` | Our review database is down | Show "Ratings are unavailable right now". To ask again, use a new `messageId` and `correlationId`: with the old ones you get the same error again |

## 8. Test data

| Provider | Type | City | Provider ID | Room ID | Price per night |
|---|---|---|---|---|---|
| Saigon River Boutique | `HOTEL` | `VN-HCM` | `a0000000-0000-4000-8000-000000000001` | `b0000000-0000-4000-8000-000000000001` | 70.00 USD |
| Ben Thanh Guesthouse | `HOMESTAY` | `VN-HCM` | `a0000000-0000-4000-8000-000000000002` | `b0000000-0000-4000-8000-000000000002` | 37.00 USD |
| Harborview Hostel | `MOTEL_HOSTEL` | `AU-SYD` | `a0000000-0000-4000-8000-000000000003` | `b0000000-0000-4000-8000-000000000003` | 78.00 USD |
| Bondi Coast Suites | `RESORT` | `AU-SYD` | `a0000000-0000-4000-8000-000000000004` | `b0000000-0000-4000-8000-000000000004` | 160.00 USD |
| Yarra Laneway Inn | `HOTEL` | `AU-MEL` | `a0000000-0000-4000-8000-000000000005` | `b0000000-0000-4000-8000-000000000005` | 123.00 USD |
| Hung Temple Hotel | `HOTEL` | `VN-VTR` | `a0000000-0000-4000-8000-000000000012` | `b0000000-0000-4000-8000-000000000012` | 29.00 USD |

**Discount package:** `c0000000-0000-4000-8000-000000000004`, 10% off the Bondi Coast Suites room for Premium customers.

**Test bookings:** you have our list (27 Dec). You load the bookings with your own `bookingRef` and `quoteId` and send back a table: our
reference → your two values. We then use your values in our test data.

## 9. Contracts

- Both contracts must say the same by **Fri 1 Jan 2027, 18:00**. You send us your draft first, so we can compare them.
- You add to yours: the search fields and four amenities, the answer to an event request, resends and repeats, the Kafka login,
  the rating rules, `nextCursor`, `quantityAvailable`, and room prices in USD.
- **Shared ERD:** your team approved the 23 fixes on 30 Nov, and they are in version 2. You later moved prices, quantity,
  discount packages and nightly availability to your Booking service. The IDs we store don't change.

## 10. Still open

This is everything we still need from you, in one list (2 Jan). What you already answered is in [part 11](#11-answered).

### Please answer

Questions 1, 5, 6 and 8 to 11 are about your Booking service, question 7 is about your Catalogue service, and question 12 is about your
ratings page. We kept the old numbers. On 1 Jan we read your public code to see what already fits, so for questions 5, 6, 8, 9, 10 and 12 a
short "yes" is enough.

- **Question 1, names in the quote.** Could your quote answer (`booking.quote.create`) also return `providerName`, `roomName`,
  `roomType` and `images` (web addresses, an empty list if there are none)? We keep a copy of the room with the order, so My
  Bookings still shows it if the room changes later. If you can't add them, please tell us: we then read them from your search
  (`catalogue.search`) and your room list (`catalogue.provider.get`), so the quoted room must be in both for the same dates.
- **Question 5, the review check when the answer is "no".** When a customer may not review (`eligible: false`), could you still send
  every field: `bookingRef`, `customerId`, `providerId`, `eligibleFrom`, `timeZone`, `reason` and `checkedAt`? We check your answer
  with them. If one is missing, we can't use the answer, and the customer sees an error instead of the reason. **Your code already sends
  all of them (1 Jan).** Please confirm that it stays like this.
- **Question 6 (new, 28 Dec), the booking and payout messages.** Could you always send every field of both messages, with `null` when
  there is no value? For example `cancelledBy` and `rejectionReason` are `null` in a confirmed booking. If a field is missing, we
  answer `INVALID_REQUEST`, and the customer's booking doesn't change. **Added on 29 Dec:** the same for your answer to a
  cancellation (`booking.cancel`). Please always send `returnPayout` in it with all four fields: `payoutRef`, `status`, `amount` and
  `failureReason`. While the money is on its way, `status` is `PENDING`, and `payoutRef` and `failureReason` can be `null` (not an empty text).
  Without it we can't use the answer, and the customer keeps seeing "Cancellation requested". **Your booking message and your answer to a
  cancellation already have every field (1 Jan), and so does the payout message on your branch that isn't merged yet.** Please confirm that it
  stays like this.
- **Question 7 (new, 1 Jan), a room without a price.** When you don't know a room's price, your search and your room list send the room with
  `quantityAvailable` and `pricePerNight` as `null`, and your event suggestions can have a `null` price too. Our contract says that they
  always have a value. We now leave such a room out ourselves, so the other rooms still show. Could you leave it out on your side too?
- **Question 8 (new, 1 Jan, changed on 2 Jan), the guest's name.** Your booking table needs a name for the guest, and your receptionist searches
  by it. We now ask the customer for it in the booking form, and send it as `guestName` in `booking.create`. It is always there: 1 to 100
  characters, with letters of any language, for example `"guestName": "Trần Thị Lan"`. It can be another person than the customer. Is that right?
  Our 42 test bookings have no names, so please use `Guest` for them.
- **Question 9 (new, 1 Jan), the provider of a paid booking.** Your code needs the `providerId` to find the database of a booking, and our
  message only had the `quoteId`. We now send `providerId` in `booking.create` too, the same one as in the quote. Is that enough for you?
- **Question 10 (new, 1 Jan), two error codes that aren't in our contract.**
  - `INTERNAL`, when something fails on your side: for a booking, a cancellation and an event request we count it as "no answer yet". We send the same
    message again for about an hour, with the same IDs. Please don't save `INTERNAL` as your answer, or we would only get it again.
  - `SOLD_OUT`, at the quote: we understand it, and the customer sees that there are not enough rooms. Our contract calls it
    `INSUFFICIENT_AVAILABILITY`. In your answer to a paid booking, please use only the codes of the contract: we don't guess what happens with the
    money for another code, so a person has to ask you.
- **Question 11 (new, 1 Jan), guests per room.** Your document says that we must only offer rooms that fit the guests. Our contract has no number of
  guests per room, so we only check that there are not more rooms than guests. Is that enough for the demo? If not, we agree on a field
  `capacity` in the room list first; your code already sends one.
- **Question 12 (new, 1 Jan), feedback in the ratings.** Your ratings page sorts the feedback options by a field `starGroup` and hides an option without
  it. We now send it with every option, with your values: `STARS_1_2`, `STAR_3` and `STARS_4_5`. Is that right?

### Our answer to your question

- **Cancelling a booking that is already cancelled:** yes, your way is fine. You answer with the existing cancellation, with its own
  `cancelledBy` and `version`, and nothing changes. `cancelledBy` is `CUSTOMER` or `RECEPTIONIST`, as in the contract.

### Please send us

**For the connection test:**

- access to your Tailscale network (an invitation, or the broker machine shared with us), and the broker's address there;
- our username and password (privately). Please name the user `sea-cp`: your broker only allows a consumer group that starts with the
  username, and ours is `sea-cp`;
- the day and time when your side is ready, and which part you want to test first;
- who can restart the broker during the test.

**For bookings and payments:**

- the day when your answers to `booking.quote.create` and `booking.create` are connected. Your document says "not connected yet", and we can't
  test a booking without them;
- the table of your `bookingRef` and `quoteId` values for our 42 test bookings;
- the Stripe test key and the setup link for the returns account (both privately).

**Your contract:** the current version. Ours is final since 1 Jan, and the new points above are marked as open in it.

**Later:** the CA certificate, when your broker moves to TLS.

### Please check before the joint test

- **Broker address:** the address your broker gives back to clients (`advertised.listeners`) is its Tailscale address, not `localhost` or
  a Docker name. Otherwise we can log in, but not send or read. In your setup this is `KAFKA_PUBLIC_HOST`, which is `localhost` if nobody
  sets it.
- **Topics:** the six topics you create and `test.cp-pp` exist, and our login has the permissions from [part 2](#2-topics), also the
  one to create `cp.events`. Your setup script doesn't create `test.cp-pp` yet.
- **Test providers:** the six providers in [part 8](#8-test-data) are loaded with these IDs and prices, and their rooms are on sale.
- **Cities:** nothing to do. The 20 cities in your code have the same IDs, names and time zones as ours (1 Jan). Every city keeps its
  `timeZone`; if one is missing, we can't use the list.
- **When a quote has expired:** please compare the end of the quote with `payment.paidAt`, the time the customer paid, as in the contract. Your
  code compares it with the time we sent the order. The message can reach you later, so an order that was paid in time could be refused.
- **Pictures:** the addresses in `images` and `logoUrl` are full web addresses that work from another computer. Without Cloudinary your code
  sends a path on your own machine, and our customers would see no pictures.
- **Test bookings:** all 42 are loaded with exactly the dates in our list, also the stays in the past.
- **Booking outcomes and payouts are requests:** `booking.outcome.record` and `payout.status.record` have no `ok` and no `error`. If `ok` is
  `true` or `false`, we ignore the message and send no answer.
- **A failed payout says why:** when `status` is `FAILED`, `failureReason` is never `null` or empty, in the payout message and in your answer
  to a cancellation. Without the reason we can't use the message. `SUCCEEDED` always has a `payoutRef`, and `failureReason` is `null`
  unless the status is `FAILED`.

### New rules, please add them to your contract too

- **Longest text:** `messageId`, `correlationId` and every other text field around `data`, and also `outcomeId` and `payoutRef`, have at most
  512 characters.
- **Each field once:** a message never has the same field twice, and no text has a zero character (`U+0000`).
- **If a message to us breaks one of these two rules,** we answer `INVALID_REQUEST`, or nothing at all when the problem is in the fields
  around `data`.
- **Correcting a rating request:** if we refuse `rating.stats.get` because a field in `data` is there twice, you can send it again,
  corrected. Please keep the same `messageId`, `correlationId` and message key; with others we refuse it again.

## 11. Answered

You answered these on 28 Dec, and question 4 for your Booking service on 30 Dec. Nothing is left to do for them; each answer is also written in the part it belongs to.

| Question | Your answer | Part |
|---|---|---|
| **2. Room list for another city or type.** An empty list when the `cityId` or the provider type doesn't match the provider? | Yes, an empty list. `NOT_FOUND` only when the provider doesn't exist or has no room on sale | [4](#4-search-rooms-and-quotes) |
| **3. Ratings of several providers.** At most 50 per request, the message key is the `correlationId`, and all or nothing? | Yes to all three | [2](#2-topics), [7](#7-ratings) |
| **4. No REST.** No `X-Service-Auth` header, no REST fallback for rating statistics, and booking outcomes and payouts only over Kafka? | Yes, for your Catalogue service (28 Dec) and your Booking service (30 Dec) | [1](#1-connection) |
| **How we reach your broker** for the joint test and the demo | Over Tailscale | [1](#1-connection) |

**Also done:** we sent you the list of test bookings on 27 Dec.
