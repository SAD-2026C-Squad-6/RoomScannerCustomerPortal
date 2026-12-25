# Sprint Planning #4 — 23 Dec 2026 (Wed) · Sprint 4 (22 – 31 Dec 2026)

> **Agreed 23 Dec** (planned in writing: the draft from 22 Dec, each member's feedback below, all four agreed).
> Cards created 23 Dec: **#117 – #139**, plus #79 (carried) and #102 (moved in from the backlog).

**Type:** Sprint planning for Sprint 4, after the [Sprint 3 review (internal meeting #9)](internal%20meeting%20%239%20(22-12).md)
**Team:** Huỳnh Ngọc Tài · Trương Kiếm Minh · Nguyen Vo Truong Toan (Edward) · Kim Nhật Anh
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Present:** all four, in writing · **Held:** on Discord, 22 – 23 Dec (written feedback, no call)

## Sprint goal

**CP and PP work together over Kafka, and every Ultimo feature is built.**

- **Done when:** a booking goes from CP search to a PP outcome and back on a local broker with the fake PP; the joint
  test on Team 11's broker passes; and the M2 API contract is final for **Fri 1 Jan, 18:00** (nothing in it changes
  after that).
- **Ends:** Thu 31 Dec. Sprint 5 (1 – 6 Jan) is finishing and fixing only; the code freeze is **Wed 6 Jan**.
- **Rule kept from Sprint 3:** a build card's target date is the day its PR opens. This sprint, PRs open by **Mon 28 Dec**
  so reviews fit before the 31st (the holidays fall in this sprint).

### What changed since the Sprint 3 plan (22 Dec)

- **Kafka for every call between CP and PP**, both directions (decided by Tài, 22 Dec, after Team 11's answers). No
  partner REST and no shared header. The "REST calls PP makes to CP" card becomes the rating request over Kafka.
- **Room prices in USD** (cents) with Team 11's UUID room and package IDs, and **four amenities** (`FREE_WIFI`,
  `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`). This touches the PP stub, the seed, the search filters, the price
  display and the contract.
- **Team 11's Kafka setup is known:** `confluentinc/cp-kafka:8.3.3` (KRaft), SASL/SCRAM-SHA-512, plain text now and TLS
  later. Joint test by Thu 31 Dec in two steps: connection first, then one full booking round trip. We create
  `cp.events`.
- **Ratings for several providers at once** (Team 11's question): yes, up to 50 per request.

## First: finish Sprint 3 (open PRs)

These merge first, in this order. Each one's details are in `docs/team-notes.md`.

| Card | PR | Waiting for | Then |
|---|---|---|---|
| #80 search backend (Nhật Anh) | #110 | Minh's approval | merge; then `dev` into #114 |
| #82 account + security (Minh) | #96 | Edward's frontend-side review | merge; Minh takes #97 (#83) off draft |
| #84 Premium (Edward) | #112 | Edward's fixes (customer lock, README, 2 tests) | Tài approves and merges |
| #85 events (Edward) | #113 (on #112) | Edward's fixes (`findForShare`, `@Size`, 3 tests) | merges after #112 |
| #88 notifications (Nhật Anh) | #111 | Minh's review; sync after #96, #112, #113 | merges after #96 |
| #79 part 1, orders and My Bookings (Tài) | #114 | Minh (backend), Edward (frontend use) | merges after #110 |
| #37 Kafka freeze (Tài), #38 Kafka hosting (Minh) | #66, #98 | Team 11's answers are in: finish both | merge |

**`dev` → `main`** after #110 (overdue since 14 Dec): a teammate opens it, Tài approves.

## Sprint backlog

Roles: **Owner** = who assigned the task · **Assignee** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).
Sizes as on the board: XS 1, S 2, M 3, L 5. Target date: the PR opens by **Mon 28 Dec** (contract lock 2 and the joint test: Thu 31 Dec).

| Card | Task | Assignee | Reviewer | Size |
|---|---|---|---|---|
| #79 | #79 part 2: Stripe payment (`POST /payments`, webhook, real `paySubscription` for Premium, the 5-minute sweep, `recordFailure` for an expired page) | Tài | Minh (BE), Edward (FE) | 2 (carried) |
| #117 | #79 part 3 + partner link over Kafka: partner client replacing the PP stub (settings, resends, outbox / inbox), the booking command | Tài | Minh | 3 |
| #118 | Fake PP responder (#39), part 1: **answers CP's requests** (search, rooms, cities, quote, booking, cancel), with test data matching the seed (#32) | **Edward** (was Tài) | Tài (wrote the #39 plan) | 2 |
| #119 | Fake PP responder (#39), part 2: **PP's own messages to CP** (booking outcomes, payout status, event notifications, rating requests) | Edward | Tài | 2 |
| #120 | Booking outcomes, cancellation and return payouts (booking-confirmed email) | Tài | Minh | 2 |
| #121 | **New:** USD prices, Team 11's room and package IDs, four amenities: PP stub and contract | Tài | Minh | 1 |
| #122 | **New:** USD prices and four amenities: seed and search pages | Nhật Anh | Edward | 1 |
| #123 | **New:** USD prices: payment pages (price display) | Edward | Nhật Anh | 1 |
| #124 | Premium-expiry daily job (in Edward's Premium module) | **Edward** (was Tài) | Tài | 1 |
| #125 | Review module (#36): write / edit / delete, my reviews, rating stats, shards, cache, `BookingReviewReadApi` for My Bookings | Minh | Tài (BE), Nhật Anh (FE) | 3 |
| #126 | Rating requests over Kafka (`rating.stats.get` on `cp.requests`, incl. up to 50 providers at once); needs Tài's partner-link Kafka setup first | Minh | Tài | 1 |
| #127 | **New:** Review ↔ My Bookings, backend: 7f's `reviewId` and the Not Reviewed group from `BookingReviewReadApi` (today #114 assumes nothing is reviewed) | Tài | Minh | 1 |
| #128 | Google sign-in (#41), including the Google Cloud setup (OAuth client; its keys only in `.env`) | Minh | Tài (BE), Edward (FE) | 3 |
| #129 | WebSocket live notices (#42), backend, incl. the live booking path | Minh | Nhật Anh | 2 |
| #130 | **New:** WebSocket live notices, frontend (connect, auth frame, toasts, reconcile with the inbox; contract §9a.1) | Nhật Anh | Minh | 1 |
| #131 | M2 API contract final, contract lock 2 (Kafka only, USD, Team 11's answers, the new error codes) | Tài | Minh | 1 |
| #132 | Event notices over Kafka (`event.favorited` → `event.notification`) | Edward | Tài | 2 |
| #133 | Booking payment pages on the real backend (#43) | Edward | Nhật Anh | 1 |
| #134 | Admin events page (an admin creates, edits and cancels events) | Edward | Nhật Anh | 1 |
| #135 | Stretch, only if time: 2 headless components (frontend Ultimo point) | Edward | Nhật Anh | — |
| #136 | 2-month reminder scheduler, claiming each due favourite before sending | Nhật Anh | Edward | 2 |
| #137 | Reviews / events / notifications pages (#46), on the real backend where it is ready | Nhật Anh | Edward | 3 |
| #138 | Review seed on both shards; seed fixes from Sprint 3 testing | Nhật Anh | Tài | 1 |
| #102 | #102 automatic check of the module rules (ArchUnit) | Nhật Anh | Minh | 2 |
| #139 | Joint test with Team 11: **connection** as soon as Team 11 sends the broker address (aim 26 – 27 Dec); **booking, rating and event round trips 29 – 30 Dec**; **31 Dec** for fixes and retesting | Tài, Minh | — | — |

### Load (updated 23 Dec after Minh's and Edward's feedback)

39 points in total, **about 10 each**. Every card has one assignee and one reviewer, as the contribution sheet needs.

| Person | Sprint 4 cards (size) | Points | Also carrying |
|---|---|---|---|
| Ngọc Tài | #79 part 2 Stripe (2), #79 part 3 + Kafka partner link (3), booking outcomes / cancellation / return payouts (2), USD + new IDs + four amenities: PP stub and contract (1), contract lock 2 (1), Review ↔ My Bookings backend (1) | **10** | lead work, reviews, joint test with Team 11 |
| Kiếm Minh | review module (3), rating requests over Kafka (1), Google sign-in incl. Google Cloud setup (3), WebSocket backend (2) | **9** | merging #97; reviews contract lock 2 |
| Edward | fake PP part 1 (2), fake PP part 2 (2), event notices over Kafka (2), booking payment pages on the real backend (1), admin events page (1), Premium-expiry job (1), USD: payment pages (1) | **10** | headless components only if time |
| Nhật Anh | reviews / events / notifications pages (3), 2-month reminder scheduler (2), #102 ArchUnit (2), review seed (1), USD + four amenities: seed and search pages (1), WebSocket frontend (1) | **10** | #110 / #111 |

**What moved from the tracker's draft, and why**
- **Fake PP responder (3): Tài → Edward.** Tài builds the partner client on the other side of the same messages, so
  the two are written by different people and check each other. Tài reviews it, because he wrote the #39 plan.
- **Premium-expiry job (1): Tài → Edward.** It lives in Edward's Premium module (`claimExpiredPeriods` is his code).
- **USD change: three cards of 1**, one per area (PP stub and contract, seed and search pages, payment pages), so each has
  one worker.
- **Contract lock 2 (1): Tài**, reviewed by Minh (was shared).
- **M1 diagram updates (2): moved to Sprint 5** (its architecture task), to keep Sprint 4 on the Kafka work.

**If someone is away over the holidays:** Minh's WebSocket (2) can go to Nhật Anh, who owns notifications; Edward's
admin events page (1) can go to Nhật Anh too.

## Small follow-ups carried into Sprint 4

Recorded in `docs/team-notes.md` (Code notes); none blocks a merge.

- **Minh:** the 5 points from the PR #91 review; pin the nginx image (PR #95); "resend activation email".
- **Edward:** tests from the PR #108 and #109 reviews; `429 AUTH_RATE_LIMITED` handling in the account pages (#96).
- **Nhật Anh:** the 3 points from the PR #94 review; the unread-count index (#88).
- **Tài:** the 8 small #114 follow-ups; the data dictionary §8 sentence.
- **Everyone:** Docker evidence on the cards in Staging.

## Risks

- **Holidays:** each member says at the meeting which days they're away.
- **Kafka first:** Minh's rating requests over Kafka need the Kafka setup from Tài's partner-link card, so that part of
  the partner link lands first.
- **Seed booking references:** they change only after Team 11 creates our test bookings and sends back their
  `bookingRef` / `quoteId` table (Tài sends the booking list first). Room IDs and USD prices can change now.
- **Critical path:** the partner link (Tài) and the fake PP (Edward) must agree on the messages early; both start from
  the frozen topics in #37 and Team 11's answers. Stripe stays with Tài.
- **Team 11:** the joint test depends on their broker address, their Booking service being ready and a date by the 31st.
- **USD change:** it touches five areas at once. Do it early in the sprint, in one go, so tests and mocks agree.
- **Merge order:** #110 → #114, #96 → #97 and #111, #112 → #113. Merging `dev` in before the final approval avoids
  approvals being reset.

## Decisions

- **The plan above is agreed** (23 Dec), with the changes from Edward's and Minh's feedback: 39 points, about 10 each.
- **Kafka for every CP↔PP call**, both directions; no partner REST, no shared header (22 Dec).
- **USD cents, Team 11's UUID room and package ids, four amenities**: changed early, in one go (#121, #122, #123).
- **Fake PP by Edward, partner link by Tài**, so each side checks the other; they agree the message shapes first.
- **Joint test** (#139): connection 26 – 27 Dec, round trips 29 – 30 Dec, 31 Dec for fixes.
- **M1 diagram updates move to Sprint 5**; headless components stay a stretch (#135, Product Backlog).

## Feedback

Written feedback before the meeting (23 Dec), and what changed in the plan:

| Who | Point | What we did |
|---|---|---|
| Edward | Fine with the plan; the fake PP responder isn't built yet and looks heavy, so split it into two cards | Split into part 1 (answers CP's requests, 2) and part 2 (PP's own messages, 2): 4 points instead of 3 |
| Kiếm Minh | 2. The 4-point review card holds CRUD, sharding, Redis cache and Kafka batch requests: split it | Review module (3) + rating requests over Kafka (1); the Kafka part waits for Tài's partner-link Kafka setup |
| | 3. The batch rating request (up to 50 providers): message key, reply shape and partial failure | Reply shape is in the contract (one entry per provider, in the order asked). Proposed: key = `correlationId`; all or nothing (one unreadable shard → `REVIEW_READ_UNAVAILABLE` for the whole request); an unknown provider gets empty stats. Asked of Team 11 as F3 |
| | 4. The seed depends on quote ID formats: confirm UUIDs, USD and sample quotes with Team 11 first | USD and room / package UUIDs are agreed (change now); booking refs and quote IDs wait for Team 11's table after our booking list (B2); the quote's name fields wait for F1 |
| | 5. Who owns the Google Cloud setup, the WebSocket frontend, and Review ↔ My Bookings | Google Cloud setup: Minh, in #41. WebSocket frontend: Nhật Anh (new card, 1). Review ↔ My Bookings: Minh's `BookingReviewReadApi`, used by Tài in 7f (new card, 1); "Write review" passing the booking stays Nhật Anh's #46 follow-up |
| | 6. Joint test: Kafka connection early, booking / rating / event testing 29 – 30 Dec, 31 Dec for fixes | Adopted (joint-test row) |
| Nhật Anh | OK with the plan | No change |

## Next

Stand-ups twice a week (card #2). Sprint 4 review and retro, and Sprint 5 planning: **Thu 31 Dec**.
