# Team 12 (Customer Portal): our replies to Team 11's answers

**Replied:** 22 Dec 2026 · **To:** Team 11's answers of 21 Dec and Hùng's chat of 22 Dec

Thanks for the answers. Everything you said "yes" to is fine with us as written. These are our replies to the
points where you asked us for a change or an answer. The question numbers are the ones in the questions file.

## Kafka

**A5. Topics.** OK. We create `cp.events` ourselves, with one partition, when our backend starts. Please give our login
permission to create it.

**A8. Search fields.** OK to the field names and rules, and to the **four amenities** from Hùng's message (22 Dec):
`FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE` and `PETS_ALLOWED`. We drop the other three from our search filters, test
data and contract.

**A9. Late event notification.** OK. We accept an `event.notification` that comes after our one-hour limit and use it
when it arrives.

**A11. Resent reads.** OK. A resent city list, search, room list or review check is run again and answered with the same
`correlationId`; we don't expect the saved answer for these.

**D1. REST.** We don't need any of your REST addresses. **Every call between our two portals goes over Kafka**, in both
directions, as in your contract v2.1. We'll change our contract to match: the REST versions of search, rooms, cities,
quotes, bookings, cancel, review check and booking outcomes are removed, and `X-Service-Auth` is no longer needed. So
only the broker address (A1) is still to come.

## Test data

**B1. Prices and IDs.** OK to both:
- **All room prices in USD**, in cents (70.00 USD is `7000`), with no conversion. Premium membership stays USD 100.
- **Your UUIDs** for the six rooms and the discount package. We'll change our test data to them and to your suggested
  prices.

**B2. Test bookings.** OK. We'll send you the list of our test bookings (order IDs, customer IDs, dates, rooms, quantity,
amounts and status). Please send back the table of our reference → your `bookingRef` and `quoteId`, and we'll use your
values in our test data.

## Your question

**E1. Ratings for several providers at once.** Yes. `rating.stats.get` will also accept `providerIds`, a list of up to 50
providers, with `scope: ["OVERALL"]`, and return one short entry per provider (overall rating and review count). We'll
build it with our review service and put the exact shape in our contract.

## Still to come from you

- The broker address for the demo (A1).
- The CA certificate when your broker moves to TLS (A2).
- The day and time of the joint test, by Thu 31 Dec (A4).
- Your contract draft before Fri 1 Jan, 18:00 (D3), so we can compare it with ours.
