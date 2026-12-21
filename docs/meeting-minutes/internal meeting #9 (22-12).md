# Internal Meeting #9 — 22 Dec 2026 (Tue) · Sprint 3 review

**Type:** Internal CP team meeting (TW-S04): Sprint 3 review and retro
**Present:** Huỳnh Ngọc Tài, Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (all four members)
**Held:** Discord call, 22:00
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** what Sprint 3 (15 – 21 Dec) delivered against [sprint planning #3](sprint%20planning%20%233%20(17-12).md), what
is still open and why, the stand-up since [internal meeting #8](internal%20meeting%20%238%20(17-12).md), and the retro.
Sprint 4 is planned **tomorrow, Wed 23 Dec**.

## Stand-up — required (TW-S04)

_Rows checked against the board and the PRs on 22 Dec._

| Member | Did | Do | Blocks |
|--------|-----|----|--------|
| Ngọc Tài | Merged #72 (PR #93) and #75 + #77 (PR #103); opened PR #114 (#79 part 1: orders and My Bookings, 243 tests); reviewed and merged #90, #91, #92, #95, #104, #105, #107, #108 and #109; lead checks on #110 and #96 | #79 part 2 (Stripe) and part 3 (booking command); re-review #96; Team 11 answers and contract lock 2; open `dev` → `main` | No project blocker. Internship course takes time, so keeping up is harder |
| Kiếm Minh | Merged #71 (PR #90), #76 (PR #91) and #81 (PR #95); #82 ready for review (PR #96), #83 stacked on it (PR #97, draft); reviews on #104, #105, #110 and #111 | Merge #96, then #97; approve #110; review #114 (backend) | None |
| Edward | Merged #73 (PR #92), #44 (PR #56), #87 (PR #108) and #86 (PR #109); opened PR #112 (#84 Premium) and PR #113 (#85 events, stacked on #112) | Fixes after review on #112 and #113; review #114 (frontend use) | No project blocker. Recovering from an ear operation, so less time this week |
| Nhật Anh | Merged #45 (PR #61), #89 (PR #94), #74 (PR #104), #78 (PR #105), #30 (PR #107) and the #46 mock fixes (PR #106); opened PR #110 (#80 search) and PR #111 (#88 notifications); reviewed #108 and #109 | Merge #110 and #111 after approval; #102 (module rules check) if confirmed tomorrow | No project blocker. Cyber security test coming up |

## Sprint 3 review

**Goal:** the Simplex + Medium core and the seed data on the partner (PP) stub, with their pages, running in Docker.

**Result:** the foundation is in: every interface stub, all the migrations, the seed, Docker, and the search, account and
payment pages. Most of the backend features are built but still in review: 7 build PRs were opened on 20 – 21 Dec, so
they could not all be reviewed and merged by Mon 21. About **29 of 58 points** are merged; the other 29 are in open PRs.

| Card | What | Where it stands (22 Dec) |
|---|---|---|
| #71, #72, #73, #74 | Interface stubs | Merged → Staging |
| #75, #76, #77, #78 | Migrations | Merged → Staging (one shared Flyway order) |
| #30 (+ #29) | Seed loader; the dev user is seeded A1 | Merged → Staging |
| #81 | Backend and frontend in Compose | Merged → Staging |
| #89, #87, #86 | Search & booking pages, account pages, payment & Premium pages | Merged → Staging (#86 and #87 on 22 Dec) |
| #80 | Search backend | PR #110: Minh's points fixed, waiting for his approval |
| #82, #83 | Account + security, profile backend | PR #96 ready, waiting for Tài's re-review; PR #97 (draft) stacked on it |
| #79 | Booking & payment core | Part 1 in PR #114 (orders, My Bookings); Stripe (part 2) and the booking command (part 3) not started |
| #84, #85 | Premium, events and favourites | PR #112 and PR #113 (stacked), waiting for review |
| #88 | Notifications core | PR #111, Minh's points fixed, waiting for review |
| #37, #38 | Kafka with Team 11 | PR #66 and PR #98 (draft): Team 11 has not answered the questions file yet |

**Why the rest is not merged**
- Build PRs opened late (most on 20 – 21 Dec) and **reviews piled up** on the last day; Tài is reviewer or lead on most.
- **Stacked PRs** (#97 on #96, #113 on #112) wait for the PR below them.
- **Approvals reset** on every push, and GitHub showed **false conflicts** (#107, #110, #109) that needed `dev` merged in.
- **#79 was the biggest card** and grew on 16 Dec (real Premium payment, the 5-minute clean-up); it was split into three
  PRs on 21 Dec.
- **Team 11** has not answered the questions file (asked by Mon 21), so #37, #38 and contract lock 2 are on hold.

## Retro

_Proposed by Tài and discussed with the whole team._

- **Keep:** reviews with real test runs merged with `dev`; the team notes and the trackers updated on every merge; the
  shared Flyway order (no migration clashes); stub-first interfaces, so cards could start in parallel.
- **Change:** open PRs **earlier and smaller** (one part of a card, not the whole card on the last day); approve when
  there is no blocker instead of only commenting; avoid stacking PRs where possible; merge `dev` into a branch before
  asking for the final approval, so the approval isn't reset.

## Decisions

- **Sprint 3 closes today.** Its open PRs are finished first in Sprint 4, in this order: #110 → #114 (both edit the PP
  stub), #96 → #97, #112 → #113, #111 (needs the real `AccountApi.emailOf` from #96 first).
- **Unfinished Sprint 3 cards move to Sprint 4** unchanged (#79, #80, #82, #83, #84, #85, #88, #37, #38).
- **Sprint 4 planning tomorrow, Wed 23 Dec**: the new cards, #102 (module rules check), the load and the dates up to the
  sprint end (31 Dec) and the code freeze (6 Jan).
- **`dev` → `main`** is opened after #110 merges.

## Action items (progress updated at the next meeting)

- [x] Merge #108 and #109 (#87, #86) — Ngọc Tài
- [ ] Re-review PR #96 — Ngọc Tài
- [ ] Approve PR #110, then review PR #111 and PR #114 (backend) — Kiếm Minh
- [ ] Review PR #114 (frontend use) — Edward
- [ ] Add a teammate reviewer to PR #111, #112 and #113 — Nhật Anh, Edward
- [ ] Docker evidence on the Staging cards (rule of 20 Dec in `docs/team-rules.md`) — each card owner
- [ ] Open `dev` → `main` after #110 merges — Ngọc Tài
- [ ] Each member brings their Sprint 4 cards and dates to the planning — everyone

## Next meeting

**Sprint planning #4: Wed 23 Dec**, Discord call. Then the Sprint 4 stand-ups (twice a week).
