# Team 12 (Customer Portal): our replies to Team 11's answers

> **Archived 26 Dec 2026.** Kept as the record of what each team wrote. The result is in
> [`team11-agreements.md`](../../team11-agreements.md): use that one.

**Replied:** 22 Dec 2026, updated 24 Dec · **To:** Team 11's answers of 21 Dec and your chat of 22 Dec

Thanks for the answers. Everything you said "yes" to is fine with us as written, except the REST parts (see D1). Below are
the points where you asked us for a change or an answer. Each one repeats what you asked, so you don't need the questions
file open; the numbers are only there if you want to look something up.

## Kafka

**A4. Joint test.**
- **You said:** yes to a joint test, with one full booking round trip once your Booking service is ready.
- **Our reply:** let's do it as soon as both sides are ready. What to test:
  1. We ask for a quote and you answer.
  2. We send the paid booking and you accept it as pending.
  3. Your receptionist approves it.
  4. You send the outcome, we record it and acknowledge it.

**A5. Topics.**
- **You said:** you create six of the seven topics, and we create `cp.events`, with one partition, because automatic topic
  creation is off on your broker.
- **Our reply:** OK. Our backend creates it when it starts. Please give our login permission to do that.

**A8. Search fields.**
- **You said:** these are the rules you check for search and for a provider's rooms, and anything else gets
  `INVALID_REQUEST`:
  - `cityId`, `checkIn` and `checkOut` are required.
  - `keyword` is optional, 1 to 100 characters.
  - `providerTypes`: `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`.
  - `roomTypes`: `BUNK`, `SINGLE_TWIN`, `DOUBLE`.
  - `amenities`, now only four (your chat of 22 Dec): `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`.
  - `checkIn` is not before today in the city's time zone, `checkOut` is after `checkIn`, and a stay is at most 30 nights.
  - `pageSize` is 1 to 50, default 20.
- **Our reply:** OK to all of them. We drop `PRIVATE_BATHROOM`, `AIR_CONDITIONING` and `DISABLED_FACILITIES` from our
  search filters, test data and contract.

**A9. Late event notification.**
- **You asked:** please accept an `event.notification` that comes after our one-hour limit, because you keep retrying when
  our rating service doesn't answer.
- **Our reply:** OK. We use it whenever it arrives.

**A11. Resent reads.**
- **You asked:** if we resend a read (city list, search, rooms or review check), can you run it again instead of saving the
  first answer? The reply keeps the same `correlationId`, with current prices and availability.
- **Our reply:** OK. We don't expect the saved answer for these.

**D1. REST.**
- **You asked:** which of your REST addresses do we plan to call?
- **Our reply:** none. **Every call between our two portals goes over Kafka**, in both directions, so neither side needs to
  send a REST address. This also changes three earlier points:
  - The `X-Service-Auth` header, which you agreed to keep for REST calls (C4), is no longer needed.
  - Booking outcomes no longer come by REST (C8), only on `booking.outcome` and `payout.status`.
  - The REST fallback for rating statistics in section 2.9 of your contract is no longer needed.

## Test data

**B1. Prices and IDs.**
- **You asked:** can all rooms be priced in USD, in both countries, with no conversion, and can we use your UUIDs for the
  rooms and the discount package?
- **Our reply:** yes to both. Amounts are sent in cents (70.00 USD is `7000`). Premium membership stays USD 100. We'll
  change our test data to these values:

| Provider | Room ID | Price per night |
|---|---|---|
| Saigon River Boutique | `b0000000-0000-4000-8000-000000000001` | 70.00 USD |
| Ben Thanh Guesthouse | `b0000000-0000-4000-8000-000000000002` | 37.00 USD |
| Harborview Hostel | `b0000000-0000-4000-8000-000000000003` | 78.00 USD |
| Bondi Coast Suites | `b0000000-0000-4000-8000-000000000004` | 160.00 USD |
| Yarra Laneway Inn | `b0000000-0000-4000-8000-000000000005` | 123.00 USD |
| Hung Temple Hotel | `b0000000-0000-4000-8000-000000000012` | 29.00 USD |

Discount package (10% off the Bondi Coast Suites room): `c0000000-0000-4000-8000-000000000004`.

**B2. Test bookings.**
- **You said:** you can load our test bookings, but with your own `bookingRef` and `quoteId`. You need our list with order
  IDs, customer IDs, dates, rooms, quantity, amounts and status.
- **Our reply:** OK. We'll send you the list. Please send back the table of our reference → your `bookingRef` and `quoteId`,
  and we'll use your values in our test data.

## Ratings

**C2. Rating statistics.**
- **You asked us to confirm:** leaving `scope` out still means all categories (only an empty list or an unknown value gets
  `INVALID_SCOPE`), and a provider with no reviews gets `count: 0` and `average: null`, not 0.
- **Our reply:** yes to both.

**E1. Ratings for several providers at once.**
- **You asked:** can `rating.stats.get` also accept `providerIds` (a list) with `scope: ["OVERALL"]`, so you can rank a
  city's providers with one request instead of one per provider?
- **Our reply:** yes, up to 50 providers per request, with one short entry per provider (overall rating and review count).
  We'll build it with our review service and put the exact shape in our contract.

## Three more questions from us

**F1. Names in the quote.** Could your quote answer (`booking.quote.create`) also return `providerName`, `roomName`,
`roomType` and `images` (web addresses, an empty list if there are none)? We keep a copy of the room with the order (so
My Bookings still shows it if the room changes later), and the quote is the only answer we have at that moment.

**F2. Room list for another city or type.** When we ask for a provider's rooms (`catalogue.provider.get`) with a
`cityId` or a provider type that doesn't match that provider, could you answer with an empty list
(`ok: true`, no rooms) instead of an error? An unknown `providerId` would still be `NOT_FOUND`.

**F3. Ratings for several providers: key and failures.** For your request with `providerIds` (up to 50), we
propose: the message key is the `correlationId` (there is no single `providerId` to use); the answer is all or
nothing, so if we can't read the ratings of any one provider, the whole request gets `REVIEW_READ_UNAVAILABLE` and
you send it again later; a provider with no reviews is not a failure and gets empty statistics (`count: 0`,
`average: null`). Is that OK?

## Still to come from you

- The broker address (A1), and our username and password, sent privately (A3). We need both to connect.
- The CA certificate when your broker moves to TLS (A2).
- A message when your side is ready for the joint test (A4).
- The table of your `bookingRef` and `quoteId` values, after we send our booking list (B2).
- Your answers to F1, F2 and F3, if possible with your contract draft.
- Your contract draft before Fri 1 Jan, 18:00 (D3), so we can compare it with ours.
