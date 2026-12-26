# Review of Team 11's API contract draft (3 Dec)

> **Archived 26 Dec 2026.** No longer kept up to date. The current contract starts at [docs/api-contract](../../api-contract/README.md).

> **Historical (16 Dec 2026).** This was our review of Team 11's 3 Dec draft. Several points have changed since: the
> search fields, the 7 amenity codes, Kafka access and the resend rules. The current rules are in
> [`CP-PP-Agreement.md`](../../api-contract/PP-Agreement/CP-PP-Agreement.md).

From Team 12 (Customer Portal). Thanks for the draft and for the sharding update. Most of it matches what we agreed on 27 Nov. Below are the places where it differs, what is missing, what we changed on our side, and answers to your open questions. Our side of the contract is `Team12_API_Contract_External.md` in the shared repository (updated 3 Dec), with a one-page summary in `CP-PP-Agreement.md`. Please align your draft to it, so we both build against the same text.

## 1. Please change to match what we agreed

| Your draft | What we agreed |
|---|---|
| Statuses `pending`, `confirmed`, `cancelled`, `successful` | Upper case: booking `PENDING_APPROVAL`, `CONFIRMED`, `CANCELLED`, `REJECTED`; payout `PENDING`, `SUCCEEDED`, `FAILED`. |
| K7 has no `REJECTED` and no outcome id (K7 and K8 stay two messages) | If a paid booking cannot be made (codes in section 3), PP sends an outcome with status `REJECTED`, no booking reference and the code as `rejectionReason`, and returns the money by payout. Every message has its own `outcomeId`, so a repeated message is ignored. K8 also needs an `outcomeId`, and the payout amount. |
| K4 reply `requestStatus: accepted/rejected`, `status: pending` | Accepted: `bookingStatus` `PENDING_APPROVAL`. Rejected: an error reply (`ok: false` with an error code), no booking created. |
| The operation list has no city list | PP owns the city list and CP fetches it (`catalogue.cities.list`): id, name, country and time zone. City ids look like `VN-HCM`. |
| Provider type `Hostel/Motel` (K1 `roomCategory`) | Use exactly these four values: `Resort`, `Hotel`, `Motel/Hostel`, `Homestay`. Your SRS uses both spellings; we picked `Motel/Hostel` for search and event suggestions. |
| "Open: formats, common fields, order, security" | These are already written in our contract: camelCase names; plain string ids minted by their owner; money as `{ amount, currency }`, with the amount in whole minor units (cents for AUD and USD, whole dong for VND); times in ISO-8601 UTC; stay dates as `YYYY-MM-DD` in the property's local calendar; time zones as IANA names such as `Asia/Ho_Chi_Minh`; the request/response envelope with `correlationId`; the error shape `{ code, message, details[] }`; pay first, then book; PP calculates the price and rounds half up: AUD and USD to the cent, VND to the nearest 1,000 dong. |

**Field names.** Your draft lists the data; our contract fixes the names. Where they differ, please use ours:

| Operation | Your draft | Our contract |
|---|---|---|
| K1 request | `searchTerm`, `city`, `roomCategory` | `term`, `cityId`, `providerType` |
| K1 result | `providerName`, `providerIcon`, `services`, `quantity` | `name`, `logoUrl`, `amenities`, and `quantityAvailable` inside each `roomSummaries` entry |
| K2 result | `availableQuantity`; `pricePerNight` + `currency` | `quantityAvailable`; `pricePerNight` as `{ amount, currency }` |
| K3 reply | `subtotal`, `discount`, `total`, `currency` | `price.subtotal`, `price.discount`, `price.total`, each `{ amount, currency }` |
| K3 reply | `packageId`, `packageVersion` | `discountPolicy.packageId`, `discountPolicy.version` (null when no discount applies) |
| K4 request | `paymentRef`, `paidAmount`, `paidCurrency`, `paidAt` | `payment.paymentRef`, `payment.amount` (`{ amount, currency }`), `payment.paidAt` |
| K4, K5 and K7 | `requestStatus`, `status` | `bookingStatus`; a refusal is an error reply instead of `requestStatus: rejected` |
| K6 reply | `checkIn`, `checkOut` | `eligibleFrom` (the first stay day) and `timeZone` |
| K8 | `payoutStatus`, `payoutRef`, `failureReason` | `returnPayout.status`, `returnPayout.payoutRef`, `returnPayout.failureReason`, plus `returnPayout.amount` |
| K10 | `providerName`; `pricePerNight` + `currency` | `name`; `pricePerNight` as `{ amount, currency }` |

## 2. Please add (we need these)

- **K1 and K2 request:** the stay dates (`checkIn`, `checkOut`) and the guest count (`guests`). A room counts as available only if it is free for every night. In K2 they are optional; we send them whenever the customer has picked dates.
- **K1 result:** the provider `type`, and for each matching room a `roomSummaries` entry with `roomId`, `roomType`, `quantityAvailable` and `pricePerNight`. Our result cards show the provider type and "From A$120 / night", the lowest of these prices. Also `nextCursor` for the next page.
- **K2 room list:** `branchId`, `amenities` (`FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`) and the room's Premium discount package. The discount comes inside the room details, with no separate call.
- **K3 quote reply:** `roomId`, `providerId` and the property's `timeZone` (we need it for the cancellation limit and the first review day), the number of `nights` and the `availableQuantity`.
- **K4 request:** please use the `payment` block (`paymentRef`, `amount`, `paidAt`) as in our contract. Besides `quoteId` we also send the room, dates, quantity, guests and membership; they always match the quote.
- **K5 cancel reply:** the booking status and who cancelled, the original payment reference, a `version`, and the payout part (payout status, amount, reason if failed).
- **K6 review eligibility:** a reason when the answer is no (`STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED`, `NOT_OWNER`), the first day the customer may review, and the time zone.
- **K7 and K8 `version`:** keep it, as in your draft, with these rules. Use one counter per order. It starts at 1 and goes up with every change to the order (confirmation, cancellation, payout status or payout reference), and it never goes down. If one change produces both messages, both may carry the same version. We keep the last version we applied for the booking part and for the payout part separately, and ignore any message whose version is not higher. So please never reuse a version for a different change. Give each message its own `outcomeId`, even when two messages come from one change.

## 3. Changes on our side (so you build against the final text)

- **Your sharding update is accepted:**
  - K3: we send `providerId` in the quote request. We take it from the search result.
  - `quoteId` and `bookingRef`: we store them as text exactly as you send them (your format, up to 64 characters) and send them back unchanged. We never read anything out of them.
  - K6: we send `bookingRef` and `customerId`, as you proposed.
- **Channel names:** we adopted yours: `pp.requests`, `pp.responses`, `booking.outcome` and `payout.status`. We follow the same style for the ones you did not name: `cp.requests` (your rating requests to us), `cp.responses` (our replies and our acknowledgements) and `cp.events` (the event notification, created by CP). Please confirm these three.
- **Booking outcome and payout status are two messages**, as in your K7 and K8: `booking.outcome.record` on `booking.outcome` and `payout.status.record` on `payout.status`. Each message has its own `outcomeId`, so a repeat is ignored. The `version` rules are in section 2. The payout message also carries the payout amount. We acknowledge each one on `cp.responses`.
- **K5 cancel request:** we send what your draft lists: `bookingRef`, `cpOrderId` and `customerId`, plus an optional `reason`.
- **K2 room list request:** now also carries the optional `checkIn`, `checkOut` and `guests`.
- **Search request:** now also has `providerType` (the four values in section 1). Your `roomCategory` is the same idea. We keep `roomType` (`BUNK`, `SINGLE_TWIN`, `DOUBLE`) as a separate filter, because our SRS allows either.
- `overallRating` in a search result is optional. We show it on result cards when you send it.
- **K9 parts:** send `scope` as a list of any of `OVERALL`, `SERVICE`, `FRIENDLINESS`, `ROOM`, or leave it out to get all of them. `OVERALL` includes the comments. Parts you did not ask for come back as null.
- **Event suggestions:** for each of the two providers we expect the provider name, logo, provider type, overall rating, the lowest nightly price, and the **name and type of the room** that price belongs to (`roomName`, `roomType`). The SRS lists both "type, name" and "the provider's name", so we read the first pair as the room's.
- **Error codes** (used by both sides in the `error` of a reply):
  - `INSUFFICIENT_AVAILABILITY`: K3 or K4, not enough free rooms.
  - `AMOUNT_MISMATCH`: K4, the paid amount is not the quote total.
  - `QUOTE_EXPIRED`: K4, paid after the quote expired. This should not happen, because we close the payment page when the quote expires.
  - `CANCELLATION_CLOSED`: K5, the first stay day has started in the property's time zone.
  - `NOT_FOUND`: unknown provider, room, quote or booking.
  - `INVALID_REQUEST`: a field is missing or wrong; `details[]` says which.
  - `UNAUTHORIZED`: the `X-Service-Auth` secret is missing or wrong.

  For K4, the first three all mean the same thing: no booking, the money goes back by payout, and you send a `REJECTED` outcome with that code as `rejectionReason`.

## 4. Answers to your open questions

| # | Answer |
|---|---|
| 1 | We adopted your four channel names and added three in the same style (section 3). |
| 2 | Quote, then pay, then book. |
| 3 | Stripe sandbox. CP's sandbox account stands in for the provider's account, so nothing about a payee is exchanged. For a payout, PP uses the original payment reference. PP checks that the paid amount equals the quote total; no other check against Stripe is needed. |
| 5 | The event topic is created by CP and the transport is Kafka. CP sends `event.favorited` and PP answers with `event.notification` on `cp.events`. Ids are `eventId` and `cityId`. CP decides when to send (two months before), and CP builds the search link, so you do not need to. The two providers are the highest `overallRating`, a tie going to the one with more reviews. Fields: see section 3. |
| 6 | Envelope, `correlationId` and error shape are in our contract; the error codes are in section 3. Resend: our plan is a wait of 1 s, 3 s, then 9 s, then stop and raise an alert. Trust: a shared squad secret in `X-Service-Auth`; on Kafka we propose sending it as a message header. Acknowledgement: yes, we answer each booking outcome and payout message on `cp.responses`. Please confirm the resend plan and the header. |
| 7 | See the last row of the first table in section 1, and the field names table. Your provider ids can stay UUIDs. We store them as text, and we only ever use the lower-case form with hyphens. Your `quoteId` and `bookingRef` format is fine (section 3). |
| 8 | Filter values are the four amenities above. Results use a cursor: we send `cursor`, you return `nextCursor`. Logos and room images are public web addresses that PP serves and the browser loads. |
| 9 | A quote holds 15 minutes, and a quote paid before it expired is honoured. If no room is left, the paid amount is wrong, or the payment came after the quote expired, PP rejects the booking and returns the money by payout (codes in section 3). A customer can cancel until the first stay day starts, in the property's time zone; after that PP answers `CANCELLATION_CLOSED`. |
| 10 | Agreed with your proposal: CP sends `bookingRef` and `customerId`. Only a `CONFIRMED` booking can be reviewed, from midnight (property time zone) of the first stay day; a cancelled one cannot. |
| 11 | Our rating-stats section already lists the reply: overall and the three subcategory averages with counts, feedback counts and percentages, total reviews, and the newest 20 comments, with `commentsCursor` for older ones. A percentage is the reviews that picked that option, divided by all reviews with that subcategory, times 100. Reviews that picked nothing still count, so a subcategory's percentages can add up to more than 100 % (two picks are allowed). You send `providerId` (our shard key, so we read one shard) and optionally `scope` (section 3). |
| 12 | PP calculates the price. CP sends the customer's membership as verified by CP (`STANDARD` or `PREMIUM`), fixed when the quote is made. |
| 13 | CP does not take part in the PMS exchange, so there is nothing to agree from our side. |
| 14 | Agreed: CP sends `providerId` in the quote request. |

Your sections 3 and 4 (PP's own REST API and internal Kafka messages) are yours, so we have no comments on them.
