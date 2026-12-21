# Sprint Planning #4 — 23 Dec 2026 (Wed) · Sprint 4 (22 – 31 Dec 2026)

> **DRAFT for the meeting** (prepared 22 Dec from the Sprint 4 draft in `docs/M2-contribution-tracker.md` §3, the
> Sprint 3 review and Team 11's answers). Owners, sizes and dates are proposals to confirm at the meeting.

**Type:** Sprint planning for Sprint 4, after the [Sprint 3 review (internal meeting #9)](internal%20meeting%20%239%20(22-12).md)
**Team:** Huỳnh Ngọc Tài · Trương Kiếm Minh · Nguyen Vo Truong Toan (Edward) · Kim Nhật Anh
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Present:** _to fill in at the meeting_ · **Held:** Discord call, _time_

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

## Sprint backlog (proposal)

Roles: **Owner** = who assigned the task · **Assignee** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).
Sizes as on the board: XS 1, S 2, M 3, L 5. New cards are created after the meeting.

| Task | Assignee | Reviewer | Size |
|---|---|---|---|
| #79 part 2: Stripe payment (`POST /payments`, webhook, real `paySubscription` for Premium, the 5-minute sweep, `recordFailure` for an expired page) | Tài | Minh (BE), Edward (FE) | 2 (carried) |
| #79 part 3 + partner link over Kafka: partner client replacing the PP stub (settings, resends, outbox / inbox), the booking command | Tài | Minh | 3 |
| Fake PP responder (#39), with test data matching the seed (#32) | **Edward** (was Tài) | Tài (wrote the #39 plan) | 3 |
| Booking outcomes, cancellation and return payouts (booking-confirmed email) | Tài | Minh | 2 |
| **New:** USD prices, Team 11's room and package IDs, four amenities: PP stub and contract | Tài | Minh | 1 |
| **New:** USD prices and four amenities: seed and search pages | Nhật Anh | Edward | 1 |
| **New:** USD prices: payment pages (price display) | Edward | Nhật Anh | 1 |
| Premium-expiry daily job (in Edward's Premium module) | **Edward** (was Tài) | Tài | 1 |
| Review module (#36): write / edit / delete, my reviews, rating stats, shards, cache; rating requests over Kafka incl. several providers at once | Minh | Tài (BE), Nhật Anh (FE) | 4 |
| Google sign-in (#41) | Minh | Tài (BE), Edward (FE) | 3 |
| WebSocket live notices (#42), incl. the live booking path | Minh | Nhật Anh | 2 |
| M2 API contract final, contract lock 2 (Kafka only, USD, Team 11's answers, the new error codes) | Tài | Minh | 1 |
| Event notices over Kafka (`event.favorited` → `event.notification`) | Edward | Tài | 2 |
| Booking payment pages on the real backend (#43) | Edward | Nhật Anh | 1 |
| Admin events page (an admin creates, edits and cancels events) | Edward | Nhật Anh | 1 |
| Stretch, only if time: 2 headless components (frontend Ultimo point) | Edward | Nhật Anh | — |
| 2-month reminder scheduler, claiming each due favourite before sending | Nhật Anh | Edward | 2 |
| Reviews / events / notifications pages (#46), on the real backend where it is ready | Nhật Anh | Edward | 3 |
| Review seed on both shards; seed fixes from Sprint 3 testing | Nhật Anh | Tài | 1 |
| #102 automatic check of the module rules (ArchUnit) | Nhật Anh | Minh | 2 |
| Joint test with Team 11 (connection, then one booking round trip) | Tài, Minh | — | — |

### Load (confirmed by Tài, 22 Dec; to agree at the meeting)

36 points in total, **9 each**. Every card has one assignee and one reviewer, as the contribution sheet needs.

| Person | Sprint 4 cards (size) | Points | Also carrying |
|---|---|---|---|
| Ngọc Tài | #79 part 2 Stripe (2), #79 part 3 + Kafka partner link (3), booking outcomes / cancellation / return payouts (2), USD + new IDs + four amenities: PP stub and contract (1), contract lock 2 (1) | **9** | lead work, reviews, joint test with Team 11 |
| Kiếm Minh | review module + ratings over Kafka (4), Google sign-in (3), WebSocket live notices (2) | **9** | merging #96 / #97; reviews contract lock 2 |
| Edward | fake PP responder (3), event notices over Kafka (2), booking payment pages on the real backend (1), admin events page (1), Premium-expiry job (1), USD: payment pages (1) | **9** | #112 / #113 fixes; headless components only if time |
| Nhật Anh | reviews / events / notifications pages (3), 2-month reminder scheduler (2), #102 ArchUnit (2), review seed (1), USD + four amenities: seed and search pages (1) | **9** | #110 / #111 |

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
- **Critical path:** the partner link (Tài) and the fake PP (Edward) must agree on the messages early; both start from
  the frozen topics in #37 and Team 11's answers. Stripe stays with Tài.
- **Team 11:** the joint test depends on their broker address, their Booking service being ready and a date by the 31st.
- **USD change:** it touches five areas at once. Do it early in the sprint, in one go, so tests and mocks agree.
- **Merge order:** #110 → #114, #96 → #97 and #111, #112 → #113. Merging `dev` in before the final approval avoids
  approvals being reset.

## Decisions

_To fill in at the meeting._

## Feedback

_Each member's points on the plan._

## Next

Stand-ups twice a week (card #2). Sprint 4 review and retro, and Sprint 5 planning: **Thu 31 Dec**.
