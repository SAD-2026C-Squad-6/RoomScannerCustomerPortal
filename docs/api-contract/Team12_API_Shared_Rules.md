# RoomScanner API Contract · Shared rules

These rules hold for every message between **CP** (Customer Portal, Team 12) and **PP** (Provider Portal, Team 11).
The names, IDs, dates, money and codes also hold for CP's own endpoints.

The operations themselves: [External](Team12_API_Contract_External.md) (CP ↔ PP) and
[Internal](Team12_API_Contract_Internal.md) (inside CP). Every operation in one table: [README](README.md).

| Part | |
|---|---|
| [1. Topics and keys](#1-topics-and-keys) | who creates, writes and reads each topic |
| [2. Message envelope](#2-message-envelope) | the fields around every request and reply |
| [3. Resends and repeats](#3-resends-and-repeats) | no answer, or the same message twice |
| [4. Connection and login](#4-connection-and-login) | broker, login, joint test |
| [5. Names, IDs, dates and money](#5-names-ids-dates-and-money) | |
| [6. Fixed codes](#6-fixed-codes) | room types, amenities, provider types |
| [7. Common types](#7-common-types) | `Error`, `Money`, `Page` |
| [8. Error codes in partner replies](#8-error-codes-in-partner-replies) | |

---

## 1. Topics and keys

**Kafka is the only way the two portals talk** (INT-U01–U03). There are no REST calls between them, so there is no
shared header (`X-Service-Auth`) either (agreed, 30 Dec). REST is only used
inside CP and between CP and Stripe, and a WebSocket only for CP's live notifications. The `operation` field says what
is asked.

| Topic | Created by | Written by | Read by | Carries |
|---|---|---|---|---|
| `pp.requests` | PP | CP | PP | requests to PP: `catalogue.search`, `catalogue.provider.get`, `catalogue.cities.list`, `booking.quote.create`, `booking.create`, `booking.cancel`, `booking.eligibility.get`, `event.favorited` |
| `pp.responses` | PP | PP | CP | PP's replies, matched by `correlationId` |
| `booking.outcome` | PP | PP | CP | booking changes: `booking.outcome.record` |
| `payout.status` | PP | PP | CP | return payouts: `payout.status.record` |
| `cp.requests` | PP | PP | CP | requests to CP: `rating.stats.get` |
| `cp.responses` | PP | CP | PP | CP's replies, and its acknowledgement of each `booking.outcome` and `payout.status` message |
| `cp.events` | **CP**, when its backend starts (PP-EVENT-U01) | PP | CP | `event.notification` |

- Every topic has **one partition** until the interview. Automatic topic creation is off on PP's broker.
- The broker's permissions follow this table.
- **Consumer groups:** CP uses `sea-cp`, or any group starting with `sea-cp.`; PP uses `sea-pp.catalogue` and
  `sea-pp.booking`, because two of its services read `pp.requests` and `cp.responses`.
- Topic names have no version: every message carries `schemaVersion`.

| Message | Key |
|---|---|
| `booking.create`, `booking.cancel`, `booking.outcome.record`, `payout.status.record` | `cpOrderId` |
| `booking.quote.create` | `correlationId` (there is no order yet) |
| `booking.eligibility.get` | `bookingRef` |
| `event.favorited`, `event.notification` | `eventId` |
| `rating.stats.get` | `providerId`; with `providerIds`: `correlationId` |
| `catalogue.*` requests, and every other reply | `correlationId` |

## 2. Message envelope

```jsonc
// Request envelope (sender → the target portal's requests topic)
{
  "schemaVersion": "1.0",
  "messageId": "string",       // unique per message; a repeat follows its operation's rule (see "Repeats"): a change and a rating request get the saved reply, PP runs a read again
  "correlationId": "string",   // chosen by the requester; the response echoes it (INT-U02)
  "operation": "string",       // e.g. "catalogue.search" — an operation name, not a topic
  "source": "sea:cp|sea:pp",  // Team 11's system names
  "target": "sea:cp|sea:pp",
  "sentAt": "date-time",       // our addition to Team 11's envelope (resends, debugging)
  "data": {}                   // operation-specific body (see each section)
}
// Response envelope (receiver → its own portal's responses topic)
{
  "schemaVersion": "1.0",
  "messageId": "string",
  "correlationId": "string",   // same as the request (INT-U02)
  "operation": "string",       // same as the request
  "source": "sea:cp|sea:pp",
  "target": "sea:cp|sea:pp",
  "sentAt": "date-time",       // when the reply was sent
  "ok": "boolean",
  "data": {},                  // null when ok = false
  "error": {}                  // Error (part 7) when ok = false, else null; the requester may resend (INT-U03)
}
```

- **Longest text:** every text field of the envelope (`messageId`, `correlationId`, …) has at most **512 characters**, and
  so do `outcomeId` and `payoutRef` inside `data`. An emoji counts as one character (Unicode code points, as in
  PostgreSQL's `char_length`). No text has a zero character (`U+0000`).
- **If a field breaks this rule:** in the envelope, CP drops the message without an answer, because it can't trust the IDs
  it would answer with. In `data` of a booking outcome or a payout status, CP answers `INVALID_REQUEST`.
- **`ok` belongs only in a response.** A rating request, a booking outcome and a payout status are requests. CP drops one that has
  `ok: true` or `ok: false`, without an answer.

## 3. Resends and repeats

**No answer.** The requester waits **5 s**, then resends up to **3 times**, after **1 s, 3 s and 9 s**, with the same
`messageId` and `correlationId`. After the last resend:

| Message | What happens |
|---|---|
| **Read** (city list, search, room list, review check, rating statistics) or **quote** | Dropped. The requester reports the partner as unavailable and ignores a late reply. For a quote, the customer has already been told to try again, which asks for a new quote with new ids; an unused quote expires after 15 minutes. |
| **Booking, cancel, booking outcome, payout status, event request** | Kept and retried **every 60 seconds for up to one hour**. After that a person from each team settles it. |

- **The hour of a booking or a cancellation** is counted in sends (64 in all), so it pauses while CP's backend is off:
  the same message can still arrive later than an hour after the first send. PP recognises it by its `messageId` and
  `cpOrderId`, so nothing is booked or cancelled twice.
- **Event requests:** the only answer is `event.notification` on `cp.events`, and it can come after the hour. PP needs
  CP's ratings to rank the providers and retries those every 5 minutes, then every hour. CP accepts a late
  notification and uses it.
- **`INTERNAL` counts as no answer** for these messages: PP had a fault and decided nothing. The requester keeps sending the
  same message as above (Open with Team 11).
- **A customer waiting on the screen** (search, room list, quote): CP stops waiting after the first 5 s and answers
  the browser `504 PARTNER_TIMEOUT`. This is CP's own choice and doesn't change what PP does.

**The same message again.**

| Repeat | Answer |
|---|---|
| A **change** (quote, booking, cancel, event request) | The saved reply. The receiver keeps the `messageId`, a hash of the body and its reply for at least **7 days**. |
| A **read** at PP (city list, search, room list, review check) | PP saves nothing and runs it again: current prices and availability, same `correlationId`. |
| `rating.stats.get` at CP | The saved first reply, so PP resends the same ids only when a reply was lost. After `REVIEW_READ_UNAVAILABLE`, a fresh read needs a new `messageId` and `correlationId`. Only a request refused because a field is there twice in `data` may be corrected, under the same ids and the same key. |
| `booking.outcome` or `payout.status` with the same `outcomeId` and data | `recorded: true, duplicate: true` (the first time `duplicate: false`). Both mean "stop resending". |
| A change with the same `messageId` but a **different body** | `INVALID_REQUEST`; the first one is kept. |
| The same `outcomeId` with **different data** | `INVALID_REQUEST`; CP keeps the first one and sets the new one aside for a person to check. |

## 4. Connection and login

| | |
|---|---|
| **Broker** | PP runs `confluentinc/cp-kafka:8.3.3` in KRaft mode. Each team develops on its own broker. For the joint test and the demo, CP connects to PP's broker over Tailscale, at the address PP sends before the joint test. |
| **Login** | SASL/SCRAM-SHA-512. PP creates CP's username and password and sends them privately. |
| **Encryption** | `SASL_PLAINTEXT` today, `SASL_SSL` with PP's CA certificate later. CP keeps both in configuration, so the switch needs no code change. |
| **Who is trusted** | Only the login and the topic permissions count (INT-M03). The broker refuses a login it doesn't know at the connection, so there is no error message for it. |
| **Backup services** | CP always reaches PP through the topics, never a specific server, so PP's backup booking service can take over without a change at CP (PP-BOOK-U01). |
| **Until PP's system is there** | CP tests against a mock of PP's operations: first a stub inside CP's backend, then a fake PP on a local broker (INT-S01, S02). The real PP replaces it. |
| **Joint test** | Temporary topic `test.cp-pp`, which both logins can write and read, removed afterwards. First the connection (log in, send and read), then one full booking round trip (quote, booking, approval, outcome). |

## 5. Names, IDs, dates and money

- **Names:** JSON fields in `camelCase`; enum values and error codes in `UPPER_SNAKE`. CP's database columns stay
  `snake_case`.
- **IDs** are plain strings made by their owner, with no `sea:` prefix, and never change:

  | Made by | IDs | Format |
  |---|---|---|
  | CP | `customerId`, `cpOrderId`, `reviewId`, `eventId` | UUID, lower case with hyphens |
  | PP | `providerId`, `roomId`, `packageId` | UUID, lower case with hyphens |
  | PP | `quoteId`, `bookingRef` | PP's own text, up to 64 characters. A `bookingRef` starts with the number of the PP database that holds the booking (e.g. `17-3f9a…`); a `quoteId` is a UUID that carries the same number. CP stores them as received, sends them back unchanged and reads nothing out of them. |
  | Stripe | `paymentRef` (`pi_…`), `payoutRef` (`tr_…`) | Stripe's PaymentIntent and transfer id |

- **Times** in ISO-8601, UTC (`2027-04-12T00:00:00Z`). **Stay dates** (`checkIn`, `checkOut`, `eligibleFrom`) as
  `YYYY-MM-DD` in the property's local calendar. **Time zones** as IANA names (`Asia/Ho_Chi_Minh`).
- **Money** is a whole number of cents plus the currency. **Every price is in `USD`**, in both countries, with no
  conversion between CP and PP (the payment gateway handles any on the card's side): search, quotes, payments and
  return payouts. Premium costs USD 100 a year (CP-SUB-S01).
- **Rounding:** PP rounds computed prices (discounts, totals) half-up to the cent.
- **Sign-in:** only CP's own frontend calls use a token (`Authorization: Bearer <token>`, see Internal).

## 6. Fixed codes

Messages carry codes, in requests and replies (a provider's `type` is `HOTEL`, not `Hotel`). Each portal shows its own
labels. New codes may be added later; existing ones are never renamed or removed.

| | Codes |
|---|---|
| Room types | `BUNK`, `SINGLE_TWIN`, `DOUBLE` |
| Amenities | `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED` |
| Provider types | `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` |

The 18 feedback codes of a review are in [External §6](Team12_API_Contract_External.md#feedback-catalogue).

## 7. Common types

```jsonc
// Error — the `error` of a reply with `ok: false` (and the body of CP's own REST errors)
{
  "code": "string",            // machine code, e.g. "DUPLICATE_EMAIL"
  "message": "string",         // human-readable summary
  "details": [                 // always an array, [] when there are no field-level problems
    { "field": "string", "issue": "string" }
  ]
}

// Money
{
  "amount": "integer",         // minor units: cents (×100)
  "currency": "string"         // ISO-4217: "USD" for every price (rooms and Premium)
}

// Page — wraps list responses
{
  "items": [],                 // the rows
  "nextCursor": "string|null",// pass back to fetch the next page
  "total": "integer|null"      // total count where cheap to compute
}
```

```json
// Example — Error
{
  "code": "DUPLICATE_EMAIL",
  "message": "This email is already registered.",
  "details": [ { "field": "email", "issue": "already_registered" } ]
}
```

```json
// Example — Money: a room in Ho Chi Minh City at US$70.00 a night
{ "amount": 7000, "currency": "USD" }
```

```json
// Example — Money: a room in Sydney at US$78.00 a night
{ "amount": 7800, "currency": "USD" }
```

```json
// Example — Money: a year of Premium, US$100.00
{ "amount": 10000, "currency": "USD" }
```

## 8. Error codes in partner replies

The code travels in the reply's `error`, with `ok: false`. There are no HTTP status codes between the portals. When a
specific code fits, it is used instead of `INVALID_REQUEST`. The codes CP sends to the browser are in
[Internal](Team12_API_Contract_Internal.md#browser-errors).

| Code | Used in | Meaning |
|---|---|---|
| `INSUFFICIENT_AVAILABILITY` | 7a, 7c | Not enough free rooms. In 7c the paid order is rejected and the money returned (7e `REJECTED`). |
| `AMOUNT_MISMATCH` | 7c | The paid amount isn't the quote total. Rejected and returned the same way. |
| `QUOTE_EXPIRED` | 7c | `paidAt` is after the quote's deadline. Rejected and returned the same way, even if CP closed the Stripe page late. |
| `CANCELLATION_CLOSED` | 7d | The first stay day has started in the property's time zone. |
| `NOT_FOUND` | lookups, 7e | Unknown provider, room, quote or booking; from CP in 7e, an unknown `cpOrderId`. A provider without reviews is not "not found": it gets empty statistics (6b). |
| `INVALID_REQUEST` | any | A field is missing or wrong (`details[]` names it); a change with a repeated `messageId` or `outcomeId` but different content; an event request for a city PP doesn't know. |
| `INTERNAL` | requests to PP | **Open with Team 11.** A fault on PP's side. Nothing was decided or saved, so CP sends a booking, a cancellation or an event request again ([part 3](#3-resends-and-repeats)). For a search, a room list, a quote or a review check, the customer sees that the partner isn't available and can try again. |
| `INVALID_PROVIDER_ID` | 6b | The provider id isn't a UUID. |
| `INVALID_SCOPE` | 6b | `scope` is an empty list or has an unknown value; with `providerIds`, anything other than `["OVERALL"]`. |
| `INVALID_COMMENTS_LIMIT` | 6b | `commentsLimit` is outside 1–20. |
| `INVALID_CURSOR` | 6b | `commentsCursor` is malformed, belongs to another query, or is older than 15 minutes (checked first). |
| `COMMENTS_CHANGED` | 6b | Reviews changed between two comment pages: start again without a cursor. |
| `REVIEW_READ_UNAVAILABLE` | 6b | CP can't read its review data, or can't trust what is stored. Never sent as zero ratings; PP shows "Ratings are unavailable right now". |
