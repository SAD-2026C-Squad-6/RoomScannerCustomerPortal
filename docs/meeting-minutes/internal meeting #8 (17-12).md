# Internal Meeting #8 — 17 Dec 2026 (Thu)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài, Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (all four members)
**Held:** Discord call, 21:30 – 22:00, right after the sprint planning
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** each member confirms their cards, reviewers and dates in [sprint planning #3](sprint%20planning%20%233%20(17-12).md), and the stand-up since internal meeting #7 (13 Dec)

## Stand-up — required (TW-S04)

_Rows checked against the board and the PRs._

| Member | Did | Do | Blocks |
|--------|-----|----|--------|
| Ngọc Tài | Merged #49, #50, #51, #55, #57, #59, #62, #69 and the other Sprint 2 design PRs; opened PR #70 (contract lock 1) and updated the Kafka plan in PR #66; sent the questions file to Team 11 (16 Dec); created the 19 Sprint 3 cards and rebalanced them; #72 interface stubs built and tested locally | #72 (PR), #75 and #77 (migrations), #79 (booking & payment core); reviews of PR #90, #91, #92 | No project blocker. Internship course takes time, so keeping up is harder |
| Kiếm Minh | Opened PR #90 (#71 `AccountApi` + dev email stub) and PR #91 (#76 identity and token migrations) on 17 Dec; reviews on #66 | #81 (Dockerfiles), #82 (account + security), #83 (profile backend), #38 (Kafka hosting); review PR #66 and #70 | None |
| Edward | His PRs #55 and #57 merged (15 – 16 Dec); fixed the review comments on PR #56 (16 Dec); opened PR #92 (#73 `PremiumApi` + `EventApi` with dev stubs) on 17 Dec | #84 (Premium), #85 (events), #86 and #87 (pages); PR #56 after Update branch | No project blocker. Recovering from an ear operation, so less time this week |
| Nhật Anh | Reviewed and approved PR #55 and fixed three points on it (16 Dec); answered the review on PR #61; started #30 (seed loader) | #74 and #78 (notification stubs and migrations), #80 (search backend), #88 (notifications), #89 (search pages), #30 (seed loader); review PR #56 | No project blocker. Cyber security test coming up |

## Topics discussed

- **Confirmation of the Sprint 3 plan:** each member went through their own cards (table below): what it is, the reviewer
  and the target date. Kiếm Minh and Edward sent written feedback (next section); Nhật Anh is fine with the plan.
- **Load:** 15 / 15 / 14 / 14 points after the 16 Dec rebalancing; heaviest cards are #79 and #82.
- **Order of work:** the migrations (#75 – #78) come before the seed loader (#30); #72 waits for PR #92 (`PremiumApi`).
- **Kafka with Team 11:** no shared broker during development; each team runs its own Kafka in Docker, and we connect to
  theirs over the local network at the demo. Sprint 3 stays on the PP stub.
- **PR review:** the three PRs opened on 17 Dec (#90, #91, #92) wait for Ngọc Tài; #66 and #70 wait for Kiếm Minh; #56 needs
  Update branch and Nhật Anh's review; #61 needs Edward's re-review.
- Kiếm Minh's last three open issues (migration order, `core_outbox`, the Kafka wording in the contract) were taken into
  the plan the same day (decisions below).

## Feedback on the plan (chat)

| Who | Point | What we did |
|---|---|---|
| Kiếm Minh (15 Dec) | 1. The seed is due Sat 19, the backend modules Mon 21, so each owner migrates their module first | Migration cards #75 – #78, due Fri 18 Dec |
| | 2. The review shards are Sprint 4, but the seed needs reviews on both shards | The review schema (both shards + bucket map) is optional in #76; routing and the cache stay in Sprint 4 |
| | 3. No card for the search backend (cities, search, provider rooms) | Card #80 (now Nhật Anh's) |
| | 4. The Kafka connection test on Mon 21 must run from the backend container, but Compose has only the data stores | Dockerfile card #81. The Mon 21 test itself is off: Team 11 has no shared broker before the demo |
| | 5. Cross-module interfaces (`EmailSender`, `AccountApi`, review eligibility) need stubs early, like `BookingPaymentApi` | Stub cards #71 – #74, due Thu 17 Dec; review eligibility comes with the review module in Sprint 4 |
| Edward (16 Dec) | Agrees with Kiếm Minh's five points and adds seven (rows below) | |
| | 1. The Premium & events card is big: three PRs (A stubs + migration Thu 17, B Premium Sat 19, C events + favourites + admin events); admin events goes to Sprint 4 first if late | #73 and #77 (A), #84 (B), #85 (C) |
| | 2. His migration needs `customer` and `city` first; the dictionary needs `expiry_notified_at`, `payment_ref`, `failure_reason` | Order in the decisions below; the three columns were added in PR #59 (15 Dec) |
| | 3. Favourites need `SearchApi.timeZoneOf` already in Sprint 3; Nhật Anh gives `NotificationApi` with `notifyPremiumActivated` | `timeZoneOf` in #72; `notifyPremiumActivated` in #74, #84 and #88 |
| | 4. Booking payment pages stay on mocks (booking core is due late); Premium goes on the real backend with the payment stub | #86 |
| | 5. The frontend switch to cookie / CSRF sessions is on no card | Added to #87 |
| | 6. Many cards are due Mon 21 with review on Mon 21: use the PR-open date as the target | Rule in the sprint planning |
| | 7. Without Dockerfiles for backend and frontend, no card passes the Deployment stage | #81 covers both; the tracker's `openPremiumCheckout` row was corrected |
| Kiếm Minh (17 Dec) | 1. Fix one Flyway order across #75 – #78, so no foreign key points at a table that doesn't exist yet | A shared order (version slots) in `docs/team-rules.md` §2 and on cards #75, #77, #78 |
| | 2. `core_outbox` is in Sprint 4 in #75, but Notifications (#88) needs it | Moved into #75 (Sprint 3); `inbox_message` stays in Sprint 4 |
| | 3. The contract (PR #70) still says SASL/SCRAM over TLS as agreed, while the Q&A with Team 11 is still open | Reworded in the contract files on PR #70: a SASL login, the variant and TLS still open |
| Nhật Anh | Fine with the sprint plan | Nothing to change |

## Decisions

- **All four members confirmed their cards, reviewers and target dates** in the sprint planning. Kiếm Minh and Edward added
  points (above); Nhật Anh had none.
- **One Flyway order for the migrations #75 – #78**, by version slots (table in `docs/team-rules.md` §2). A migration's
  version is later than every migration that creates a table it points to.
- **`core_outbox` moves into #75** (Sprint 3) for Notifications; `inbox_message` stays in Sprint 4.
- **Kafka wording:** the contract no longer says "SASL/SCRAM over TLS" as agreed; the variant and TLS stay open until
  Team 11 answers.
- Build PRs open by Sun 20 Dec; reviews within a day.
- If a card runs late, admin events (part of #85) then the account pages (#87) move to the start of Sprint 4; the seed and
  migrations do not slip.

## Task assignments (confirmed)

Roles — **Owner** = who assigned the task · **Assignee** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).
Full list with targets and points: [sprint planning #3](sprint%20planning%20%233%20(17-12).md#sprint-backlog).

| Member (assignee) | Cards | Owner | Reviewer | Confirmed |
|---|---|---|---|---|
| Ngọc Tài | #72, #75, #77, #79 · #37 | Ngọc Tài | Edward (#72), Kiếm Minh (#75, #79 BE, #37), Nhật Anh (#77), Edward (#79 FE) | ✓ (owner) |
| Kiếm Minh | #71, #76, #81, #82, #83 · #38, #29 | Ngọc Tài | Ngọc Tài (#71, #76, #82 BE, #83 BE, #38), Edward (#81, #82 FE, #83 FE) | ✓ (feedback: overall fine, three points) |
| Edward | #73, #84, #85, #86, #87 | Ngọc Tài | Ngọc Tài (#73, #84, #85), Nhật Anh (#86, #87) | ✓ (agrees, seven points) |
| Nhật Anh | #74, #78, #80, #88, #89 · #30 | Ngọc Tài | Kiếm Minh (#74, #78, #80, #88), Edward (#89), Ngọc Tài (#30) | ✓ (fine with the plan) |

## Action items (progress updated at the next meeting)

- [ ] Review PR #90, #91 and #92 (#71, #76, #73) — Ngọc Tài
- [ ] Approve PR #66 (Kafka plan) and review PR #70 (contract lock 1) — Kiếm Minh
- [ ] Press **Update branch** on PR #56 so CI runs; then review it — Edward, Nhật Anh
- [ ] Re-review PR #61 (changes requested) — Edward
- [ ] Migrations #75 – #78 merged, then the seed loader (#30) runs on them — each owner, Nhật Anh
- [ ] Dockerfiles (#81) ready on Sat 19 Dec — Kiếm Minh
- [ ] Open the PR for every build card by Sun 20 Dec — everyone
- [ ] Record Team 11's answers and agree a joint test date — Ngọc Tài

## Next meeting

Internal meeting #9 (stand-up), Discord call: **Sat 19 Dec**, evening. Then the Sprint 3 review and retro, and Sprint 4
planning, on **Mon 21 Dec**.
