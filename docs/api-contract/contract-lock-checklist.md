# Contract lock 1 (#70) and lock 2: checklist

**Why:** the M2 API contract is final on **Fri 1 Jan 2027, 18:00**; nothing in it changes after that. This list holds
every change found in the full recheck of 22 Dec (Minh's #70 reviews, Team 11's answers of 21 Dec, our replies, the
decisions of 22 Dec, and a comparison of the contract with the code built in #96, #97, #110, #111, #112, #113, #114).
Tick each line when it is in the contract. Owner: Tài; reviewer: Minh.

Files: External and Internal (`docs/api-contract/`; the old Endpoints copy is in the archive since 27 Dec), the CP–PP Agreement, Minh's Account-Profile addendum, the data dictionary, and the design docs #33, #34, #35.

## Where we are (30 Dec)

**Lock 1 (#70), lock 2 (#116) and the clean-up (#163) are merged since 27 Dec.** Team 11's Catalogue side answered on 28 Dec: the empty
room list, ratings of several providers, and no REST are agreed and written in. On 30 Dec their Booking side agreed to no REST too.
**Left:** three answers of their Booking side (names in the quote, every field in a refused review check, every field of the
booking and payout messages), comparing their draft with ours, and the
last copy to `SharedDocumentation` (the first one is from 29 Dec). The rest of this part is the state of 23 Dec:

- **Lock 1 is done and pushed** (`33be57c` on PR #70); the reply to Minh is posted. Waiting for Minh's approval.
- **#114 fixed** (`d7ee35b`): `cancellationStatus` in 7f and 7j; 253 tests pass. Waiting for Edward's re-approval and
  Minh's backend review.
- **Lock 2 in progress** (23 Dec): **draft PR #116** (branch `docs/tai-contract-lock-2`, stacked on #70; work folder
  `RSCP-lock2`), Minh reviewing as it grows. Done in External, Internal, Endpoints and the Agreement: sections A–G (23 Dec). All
  160 JSON examples parse. **Next:** H (Team 11's draft, SharedDocumentation), after Minh's review and Team 11's two answers.

**Decided by Tài, 23 Dec** (all as recommended):
1. `cancellationStatus` in 7f too, and #114 fixed (done).
2. `GET /cities`: CP keeps its own copy, synced from PP over Kafka later; the contract says so. **Changed 30 Dec:** no sync.
   Team 11 sent the whole list (20 cities), it is in our migrations, and a new city is added when they tell us.
3. Search: one code for "fix your input": CP answers `400 VALIDATION_FAILED` also when PP says `INVALID_REQUEST`
   (small change in #110, Nhật Anh).
4. `GET /events/favorites` keeps listing cancelled and ended events with their status; written down.
5. Avatar file-name rule and a `passportNumber` maximum length: Minh decides; the contract writes down what the code
   does now.
6. The two questions Team 11 was never asked go into our replies to Team 11 (Tài sends; now `docs/team11-agreements.md`, part 10).
7. 7j stays without `adults`, `children` and `nights` (Edward's pages hide those rows).

---

## Lock 1 (#70): Minh's four points

- [x] 1. Premium second checkout: a purchase with an opened Stripe page blocks until the payment result is known; 35
  minutes only without a page (Internal 5a and Endpoints).
- [x] 1b. The same rule in the design docs: #33 §4.5 (lines ~172–190, 300) and #34 rule 2 (~127–130) and its test
  list (~361). Edward offered to do #34; #70 already edits that file. Still old after #113 (22 Dec), which edits
  #34 §5.5 and the data dictionary too: whichever of #70 and #113 merges second keeps both changes.
- [x] 2. Cancellation refused: own notice identity `CANCEL_REFUSED:{commandId}` (Internal, Endpoints, data dictionary);
  `cancellationStatus` from the latest CANCEL command (table, seed B11 / B12); External's `CANCELLATION_CLOSED` reply
  says no new version.
- [x] 2b. **7f** gets `cancellationStatus` too: 7j is "7f's fields plus three", 7h says the result "shows in 7f", and
  the new table says "7f, 7j", but 7f has no such field.
- [x] 2c. **§9 booking notice** gets `cancellationStatus` (`REJECTED` on the refusal notice); otherwise a refusal reads
  like a confirmation (`bookingStatus: CONFIRMED`).
- [x] 3. Team 11's open items (A2, C5, C8): answered on 21 Dec, so lock 2 writes them in (no temporary labels).
- [x] 4. Event example a day late: `2027-02-10T17:00:00Z` (11 Feb, 00:00 in Vietnam) in the three files.
- [x] 5. "Last updated" → 22 Dec in External, Internal and Endpoints.
- [x] 6. Reply to Minh on #70: what changed for each point, and that point 3 is answered by Team 11.

**Checked, fine:** all 162 JSON examples parse; `dev` merges into #70 without conflict; no database rule blocks the new
notice identity; booking payments are already safe through `ORDER_EXPIRED`.

## Lock 2

### A. Kafka for every call between CP and PP (decided 22 Dec)

- [x] Partner sections (search, rooms, cities, quote, booking, cancel, review eligibility, booking outcomes, rating
  statistics) keep their message shape but lose the REST path and HTTP codes; each names its Kafka operation, topic and
  reply. External 21 places, Endpoints ~77 `REST` / `(U: Kafka)` marks (internal frontend APIs stay REST).
- [x] Remove `X-Service-Auth` (External 6, Internal 3, Endpoints 8, Agreement 1) and C4. _Done everywhere (23 Dec)._ Trust is the Kafka login and
  the topic permissions (A13); INT-M03 is met by that.
- [x] Remove `POST /booking-outcomes` (E11 REST, C8); outcomes come only on `booking.outcome` and `payout.status`.
- [x] Agreement line 29 ("REST is the Medium version") and open item 133 (REST base URL) go.
- [x] **Decide:** `GET /cities` is "CP's copy of PP's city list, synced from PP's `GET /cities`", but #110 reads CP's
  own `city` table and no sync exists. Proposal: keep the copy, sync it over Kafka (`catalogue.cities.list`) later, and
  say so.

### B. USD, Team 11's IDs, four amenities, booking references

- [x] Prices in USD cents everywhere (VND: External 21, Internal 14, Endpoints 30, Agreement 2; AUD: 8 / 6 / 9 / 2).
  _Done everywhere (23 Dec)._
  Recompute every example's subtotal, discount and total.
- [x] Agreement G4 (USD only; Premium stays USD 100) and G5 (no VND rounding rule).
- [x] Team 11's room UUIDs (`b0000000-…`) and package UUID (`c0000000-…-000000000004`) in examples.
- [x] Four amenities (`FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`): External 2, Internal 2, Endpoints 2,
  Agreement R10. _Done everywhere (23 Dec)._
- [x] `bookingRef` starts with Team 11's database number (`17-…`) and `quoteId` is a UUID (B2): examples use `bkg_…`
  in 42 places.

### C. Team 11's answers to write in

- [x] A2 / G7: SCRAM-SHA-512; plain SASL now, `SASL_SSL` with their CA certificate later (both in configuration).
- [x] A5: CP creates `cp.events` (one partition); automatic topic creation is off.
- [x] A6 / G7: who writes and reads each topic; groups `sea-pp.catalogue`, `sea-pp.booking`, `sea-cp` and `sea-cp.*`.
- [x] A8 / E1, E2: IDs inside `data`; required `cityId`, `checkIn`, `checkOut`; `keyword` 1–100; type and room-type
  codes; `checkIn` not before today in the city's time zone; at most 30 nights; `pageSize` 1–50, default 20.
- [x] A9 / E4: `event.notification` is the only answer; no providers → `ok: true`, empty list; unknown city →
  `INVALID_REQUEST`; fewer than two rated → unrated ones with `overallRating: null`; a repeat → the same notification;
  a late notification is accepted.
- [x] A10 / K3: the first 5-second wait; kept messages retried every 60 s for an hour, then a person from each team;
  `event.favorited` is the exception.
- [x] A11 / K3: writes saved 7 days; resent reads are run again (not saved); same `messageId` with another body →
  `INVALID_REQUEST`. Our side: the saved answer for rating requests, `recorded` / `duplicate` for outcomes (External
  line ~1325 "still open" can go).
- [x] A13: the Kafka login replaces the header.
- [x] C1 / E10: `INVALID_CURSOR`, 15-minute cursor expiry (External ~620 "proposed" can go).
- [x] C2 / E10: `scope` left out = all; empty or unknown → `INVALID_SCOPE`; no reviews → `count: 0`, `average: null`;
  `REVIEW_READ_UNAVAILABLE` (External ~223, ~622 "proposed" can go).
- [x] C3: half-up to one decimal; PP shows our numbers as sent (External ~636 "proposed" can go).
- [x] C5 / E2: `nextCursor` on the room list, always `null` for now; `cursor` and `pageSize` are ignored there.
- [x] C6 / G8: drop `retryable` and `recoveryCpOrderId`.
- [x] C7 / E7: `quantityAvailable` in the quote (code: `PartnerClient.Quote.availableQuantity`, follow-up).
- [x] E1 / E10: `rating.stats.get` also takes `providerIds` (up to 50) with `scope: ["OVERALL"]`, one short entry each.

### D. Asked to Team 11 (`docs/team11-agreements.md`: the first is still open in part 10, the other two are answered in part 11)

- [x] The quote (7a) also returns `providerName`, `roomName`, `roomType`, `images` (#114 needs them for the order's
  room copy). Until they agree: **proposed**.
- [x] The room list for a provider in another city or of another type: an empty list, not an error (card #72 decision).
- [x] **F3 (agreed by Team 11 on 28 Dec, written into both files):** the batch rating request's message key (`correlationId`) and all-or-nothing
  failure (`REVIEW_READ_UNAVAILABLE` for the whole request). Write it into External 6b and the Agreement E10 once Team 11
  answers.

### E. Built code the contract doesn't describe yet

_Written into Internal and Endpoints on 23 Dec (draft PR #116). Open below: Minh's two profile answers and the code follow-ups._

**Search (#110)**
- [x] `429 SEARCH_RATE_LIMITED` with `Retry-After`: 60 calls a minute per address on `/cities`, `/search` and the room
  list (Internal §4 says only "with throttling").
- [x] CP's own `400 VALIDATION_FAILED` (blank `cityId`, missing dates, `pageSize` other than 20); empty list entries
  ignored, comma-joined and repeated lists both accepted.
- [x] **Decide:** PP's `INVALID_REQUEST` is passed through, while CP's own checks answer `VALIDATION_FAILED`, so the
  frontend sees two codes for the same kind of mistake. Proposal: CP maps it to `400 VALIDATION_FAILED` (Nhật Anh,
  small code change), or the contract lists both.

**Premium (#112)**
- [x] `Idempotency-Key` must be a UUID: missing → `required`, bad → `invalid_format`, another customer's →
  `already_used` (all `400 VALIDATION_FAILED`).
- [x] 201 for a finished purchase: `purchaseStatus` `PAID` or `FAILED`, `checkoutUrl` and `checkoutExpiresAt` null.
- [x] A Premium customer can buy again; the new year starts when the current one ends. Dates are UTC.

**Events (#113)**
- [x] Page size 20; bad `cursor` → `400 VALIDATION_FAILED`; bad `from` → `400 MALFORMED_REQUEST`; `total` is always
  `null` (the example shows `1`).
- [x] Admin `POST` / `PUT`: `400 VALIDATION_FAILED` (`unknown_city`, `must_be_after_startsAt`, `required`, missing
  `version`); `isFavorite` only on GET.
- [x] **Decide:** `GET /events/favorites` also lists cancelled and ended events (with their status) and covers every
  city. Proposal: keep, and write it down.
- [x] Favouriting an ended but still published event works (`notifyAt` = now). Write it down.
- [x] Admin text limits (added in #113, 22 Dec): `name` 200, `location` 300, `description` 4000 → `400 VALIDATION_FAILED`,
  issue `too_long` (already in the data dictionary).

**Booking (#114)**
- [x] 7g request limits (`quantity` ≥ 1, `adults` ≥ 1, `children` ≥ 0, `quantity` ≤ `adults` + `children`, all
  required); `502 PARTNER_UNAVAILABLE` (unusable quote); PP's `404 NOT_FOUND` and `400 INVALID_REQUEST` passed on.
- [x] 7f order inside each group (Pending & Active by check-in, soonest first; the others by check-out, latest first);
  drafts never listed.
- [x] 7j: an `orderId` that isn't a UUID → `404 ORDER_NOT_FOUND`; the payment status mapping is built, so "Proposed"
  (Internal ~1685) goes.
- [x] **Code (Tài, #114, done 23 Dec in `d7ee35b`):** 7j's `cancellationStatus` is missing from `OrderDetail`; add it (and to 7f, item 2b),
  from the latest CANCEL command.
- [x] **Code (Tài, follow-up 6):** 7g's `504 PARTNER_TIMEOUT` has no wait in `OrderService` yet. _Done 23 Dec in #114 (`54965fa`)._
- [x] Edward's #114 note (22 Dec): 7j has no `adults`, `children` or `nights`; the pages hide those rows. Keep as is,
  or add them to 7j (decide).

**Account (#96)**
- [x] `429 AUTH_RATE_LIMITED` with `Retry-After` on register, activate and refresh: four separate windows of 20 per
  60 s per source (Internal describes one login limit).
- [x] Name `503 REFRESH_OUTCOME_UNKNOWN` in the refresh table.
- [x] `503 AUTH_DEPENDENCY_UNAVAILABLE` is built (login, activate, register, refresh): "proposed" goes (Internal ~306,
  ~526, ~625). On register it can mean "account saved, email not sent", and a retry then gets `DUPLICATE_EMAIL`:
  the "resend activation email" endpoint (Sprint 4) must be in the contract.
- [x] Login `400 VALIDATION_FAILED`; refresh with a body, or a birthday that isn't a date → `400 MALFORMED_REQUEST`.
- [x] Every write needs the exact `Origin`; a missing one is `403 CSRF_INVALID`, login and register included.
- [x] Error table: add `CSRF_INVALID`, `ACCESS_TOKEN_EXPIRED`, `ACCESS_TOKEN_INVALID` (prose only now); `FORBIDDEN`
  is listed (code tidy-up: add it to `CommonErrorCodes`).
- [x] `DEV_CUSTOMER_UNAVAILABLE`: dev only, one note, not in the error table.
- [x] Register country: `[A-Z]{2}` and must exist, else `400 countryOfResidence/invalid`.
- [x] To check: `Cache-Control: no-store` on auth and profile success responses (Internal ~471).

**Profile (#97)**
- [x] `503 PROFILE_DEPENDENCY_UNAVAILABLE` with `Retry-After: 1` when two avatar jobs are already running.
- [x] **Settled by #97 (merged 24 Dec): the name rule is built, and the contract has it.** Was: the avatar file name must end in `.png`, `.jpg` or `.jpeg`, else `415`. Write it down
  (Edward's #87 already sends a name), or let the bytes decide.
- [x] No query string on the avatar upload; `phone.x` → `not_editable`; a missing profile row → `404 NOT_FOUND`.
- [x] **Settled by #97: at most 32 characters, else `400` with `too_long`; in the contract since 25 Dec.** Was: a maximum length for `passportNumber`. The contract describes the code as it is
  now (rule written, no length yet) until he answers.

**Notifications (#111)**
- [x] Bad, foreign or wrong-filter cursor → `400 VALIDATION_FAILED` (`cursor/invalid`); a `notificationId` that isn't
  a UUID, or a bad `unreadOnly` → `400 MALFORMED_REQUEST`.
- [x] `404 NOTIFICATION_NOT_FOUND` is built: "proposed" goes (Internal ~1782, ~1798).
- [x] `total` is always a number for the inbox; `createdAt` is the publish time.
- [ ] **Code (built in #152, Tài; waits for its merge):** the booking block of a notice gets `cancellationStatus` (`null` until the cancel
  card; `REJECTED` on the refusal notice), as the contract now says in §9.

**Addendum**
- [x] Minh's `Account-Profile-Addendum-Proposed.md` is built (#96, #97): fold it into Internal, or rename it and drop
  "proposed".

**Follow-ups found while writing E (23 Dec):**
- [x] **Code (Tài; done in #149, `PartnerCalls`):** move the shared 5 s partner wait (search and quote) into one helper in
  `shared/partner`, and use #110's `PARTNER_TIMEOUT` / `PARTNER_UNAVAILABLE` constants.
- [x] **Code (Tài, #114, done 23 Dec in `54965fa`):** answer PP's `INVALID_REQUEST` on a quote as `400 VALIDATION_FAILED` (my call: the same "one
  code for fix your input" as search; the contract says so in 7g).
- [x] **Code (Minh, #96; done):** `BrowserSecurity` still exempted `/booking-outcomes` from CSRF; that REST path no longer exists
  (Kafka only), so drop it from the list.
- [x] **Contract (F):** registration and activation now point to "resend activation" — the endpoint must be added.
- [x] Checked: every response carries `Cache-Control: no-store` (Spring Security's default headers are on), so the
  `no-store` item is met; written into the shared error notes.
- [x] Minh's account and profile addendum: it was merged into Internal on 15 Dec, so it is marked a historical record
  (Internal wins) instead of being folded in again.

### F. Every other "proposed" or "open" marker

- [x] External 7b: "Proposed CP handling after a Checkout return" and "Proposed Premium recovery (5a)" are built (#86):
  "Proposed" dropped (23 Dec).
- [x] **My call (23 Dec):** `REVIEW_DATA_INTEGRITY` (never put to Team 11) is folded into `REVIEW_READ_UNAVAILABLE`, so PP
  handles one "ratings unavailable" case. Minh's review module returns that code for stored data CP can't trust.

Settle each one (keep with the final wording, or drop). Not built yet, but the contract must still be final by 1 Jan:
- [x] Reviews (#36, Sprint 4): `502 REVIEW_ELIGIBILITY_UNAVAILABLE`, `404 REVIEW_NOT_FOUND`, `404 NOT_FOUND` for an
  unknown booking, `503 REVIEW_READ_UNAVAILABLE`, eligibility handling (Internal ~1063–1128, ~1225).
- [x] WebSocket (#42, Sprint 4): the frame protocol and close codes (Internal ~1750–1799, ~1885), visibility (~1772).
- [x] Google sign-in (#41, Sprint 4): the `/auth/sso/*` endpoints.
- [x] Payment returns: Premium recovery and the checkout return handling (External ~1063, ~1084; Internal ~841).
- [x] New endpoint: "resend activation email" (Sprint 4, Minh with #88).

- [x] **Settled 23 Dec (draft PR #116):** reviews and WebSocket lose "Proposed" (complete designs; Minh owns #36 and
  #42 and confirms on #116); Google sign-in had no open markers (agreed in PR #50); the feedback labels are CP's own UI
  wording. **New:** `POST /auth/activation/resend` (always `202`; only a pending local account gets a new email and its
  old link stops working; 20 a minute per source, one email a minute per account) — **Minh confirms** (his module).
- [ ] **Code / design (built in #152, Tài; waits for its merge):** a "cancellation refused" notice type in #35 and
  `NotificationApi` (the contract already carries `cancellationStatus: REJECTED` on the booking notice).
- The only open points left in the contract are the three questions for Team 11's Booking side (see "Where we are").

### G. Agreement file

- [x] "Updated 22 Dec" line: Team 11's answers, Kafka only, USD, four amenities.
- [x] "Still open" list: only what Team 11 still owes (broker address, CA certificate, joint test date), plus our two
  new questions (names in the quote, empty room list), also in the Agreement's "What we need from you".
- [x] `PP-agreement-notes.md` (historical record): banner updated for Kafka only, USD and four amenities.

### H. Before the freeze

- [ ] Compare Team 11's contract draft (D3, before 1 Jan) with ours, line by line.
- [x] Minh reviewed lock 2 and the clean-up (PR #163), and both are merged (27 Dec). Done 29 Dec (`cdfaca2`), and again after #152: copy `README.md`, the shared rules, External, Internal and
  the Agreement to `SharedDocumentation/API Contract/Team12/`, and take the old Endpoints copy and agreement notes out there.
- [x] Code follow-ups from lock 2 went on the Sprint 4 cards (USD and amenities #121 and #122, `quantityAvailable` #149; an order without the 7a fields #176, in review).
