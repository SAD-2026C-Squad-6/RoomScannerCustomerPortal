# Milestone 2 contribution tracker until 31 Dec 2026 (archive)

_The tracker as it was on 1 Jan 2027, before the table cells were shortened. Nothing was changed except the links. It has a link to every review, which
helps to prepare for the interview. The current file is [`M2-contribution-tracker.md`](../M2-contribution-tracker.md)._

---

_Working file for the CP team. Updated by Tài at each sprint review and whenever a PR merges; anyone can fix their own row. Last updated: Thu 31 Dec 2026 (30 Dec: PRs #214, #215, #216; 29 Dec: PRs #211, #212, #213; 28 Dec: PRs #66, #100, #101, #159, #176, #181, #182, #183, #184, #187, #188, #189, #190, #191, #193, #194, #196, #198, #199, #200, #201, #202 and the release #186; 27 Dec: 25 PRs, see the team notes; 26 Dec: PRs #114, #140, #141, #146, #147, #150, #153, #157, #158, #162 and #164 merged; 25 Dec: PRs #110 and #148; 24 Dec: PRs #97, #98, #113 and #143)._

**Why this file exists**
- **Checklist (§2):** everything M2 is marked on, so nothing is missed before 13 Jan.
- **Contribution table (§3):** the same information as the marker's Teamwork Contribution sheet (members side by side, task, target date, date completed), kept up to date as we go. At submission it is copied into `docs/template/TeamworkContribution.xlsx`.
- **Progress by module:** how far each backend and frontend module has got is in `docs/M2-progress-tracker.md`; this file tracks people, that one tracks the product.
- **Interview prep (§4):** in the M2 interview the lecturer asks each member about **every task their name is on**, as worker or reviewer (M2-P01 to P04). A member who can't explain their own task is treated as not having taken part.

**Rule:** this file must match the board. The worker and reviewers are the card's Owner · Assignee · Reviewer line. If someone else reviewed or helped, write it down and mark it ⚠, so the sheet and the cards never disagree (that mismatch confused the M1 interview).

---

## 1. Key dates

| What | When |
|---|---|
| Sprint 2 ends (setup and design) | Mon 14 Dec |
| Sprint review, retro, Sprint 3 planning | by Tue 15 Dec |
| Sprint 3 ends (Simplex + Medium core, seed data) | Mon 21 Dec |
| Sprint 4 ends (partner link over Kafka, Ultimo, end-to-end test with Team 11) | Thu 31 Dec |
| **M2 API contract in the squad repo** (Friday of week N−2) | **Fri 1 Jan 2027, 18:00**, a public holiday, so confirm with the lecturer |
| Retro session with the lecturer (whole squad) | the week before submission (week of 4 Jan) |
| Sprint 5 ends = **code freeze** (finish, harden, deployment evidence; no new features) | Wed 6 Jan |
| Buffer: submission files and interview prep, no code | 7 – 13 Jan |
| Make the repos public (for GitHub statistics) | no earlier than 24 h before submission |
| **M2 submission + interview** | **Wed 13 Jan 2027, 18:00** |
| Peer review (each member, max 1 A4 page) | within 48 h after submission: by Fri 15 Jan, 18:00 |

---

## 2. Milestone 2 checklist

`[x]` done · `[~]` in progress · `[ ]` not started

### 2.1 Deliverables (M2-D01, M2-D02, TW-E01 to E03, penalties P1 to P3)
- [~] **Implementation** in GitHub: frontend + backend in one repo (`frontend/`, `backend/`, `infra/`)
- [~] **Deployment evidence:** the whole stack runs in Docker (`docker compose up`), with screenshots or a recording per feature (every Sprint 3 card has it except #87; the full check on 1 Jan closed eight more cards, 4 are in Staging)
- [x] **Seed data** loads on a fresh start (up to 2 points lost per team without it): #32 plan, #30 loader, #138 reviews; checked in Docker on empty databases (27 Dec)
- [x] **API contract** up to date in `SharedDocumentation` and our `docs/api-contract/` (final on 1 Jan, 17:15: `3c3851a3` here, `40f9a56` there; some answers of Team 11 are still open and are added when they come)
- [ ] **Updated design materials:** the final component diagrams match the code (team notes, part 5)
- [~] **Teamwork records:** stand-up minutes, sprint review/retro minutes, the board
- [ ] **Contribution declaration** (§3 copied into the xlsx), with **GitHub contribution proof** and each member's full name next to their GitHub username (missing it: 3 points)
- [ ] **Project Charter** included again in the final ZIP
- [ ] **Squad final ZIP on GitHub** and submitted to Canvas (missing it: 3 points)
- [~] **Use GitHub frequently:** everyone commits from their own account, small and often (up to 10 points penalty if not)

### 2.2 Implementation, by marking area (from the M2 rubric)
- [~] **UX/UI (6):** responsive on mobile and desktop; at least 7 Nielsen heuristics, listed for the interview; components keep presentation, events and API calls apart (UX checks #204 and #205 are running)
- [~] **Architecture (7), "Good" band for Medium:**
  - each module has controller → service → repository;
  - presentation never touches another module's data;
  - modules call each other only through interfaces + DTOs (Sprint 2 design cards #33 to #36, #40 to #42); checked by a test in every build since 27 Dec (#102).
- [~] **Backend (6):** no crashes in the Simplex/Medium flows; SOLID; clean code (backend check #203 is running)
- [~] **API (2):** expose only the fields Team 11 uses; consistent names; contract kept in sync
- [~] **Deployment (2), aiming for "Sufficient":** everything in Docker on 1–2 machines (ours ✓ 1 Jan); both portals call each other (open, #139)
- [~] **Kafka integration (Ultimo):**
  - broker: Team 11 hosts it, connected only for the joint test and the demo; each team develops on its own local broker (#38, plan merged 24 Dec);
  - topics frozen (#37);
  - fake PP responder: plan #39, built in #118 and #119 (28 Dec);
  - end-to-end test with Team 11: open (#139), planned for 31 Dec, needs a new day.
- [~] **Ultimo features:** Google SSO ✓ (#128, its joint browser check is open), sharded reviews + rating cache ✓ (#125), live notifications ✓ (#129, #130), the 2-month event reminder (#136, sends once #132 is merged)
- [ ] **Presentation (3):** demo data checked, no crashes during the demo (M2-P04); everyone can answer technical questions on any part

### 2.3 Teamwork (TW requirements)
- [x] Board stages: Review → Staging → **Deployment** → Done, never skipped (TW-U02, invalid Done under 10%)
- [x] Every card has an assignee, Size, Estimate and target date (TW-S03)
- [x] DoD checklist on every card, **including the Deployment stage** for development tasks (TW-U01)
- [x] Reviewer ≠ worker on every card; reviewer feedback recorded in the PR (TW-M02)
- [x] Branch per card, PR into `dev`, CI must pass; `dev` → `main` once per sprint (only Tài approves)
- [~] **At least 2 stand-ups a week**, each with the Did / Do / Blocks table, uploaded within 24 h (TW-S04)
- [~] Sprint review + retro at each sprint end (#13)
- [ ] Peer review within 48 h after submission (TW-S08)

### 2.4 Interview (M2-P01 to P04)
- [ ] Each member can justify the advantages and limitations of the delivered architecture, with concrete examples
- [ ] Each member can walk through end-to-end workflows: data exchanged, outputs, partner interactions
- [ ] Each member can explain the frontend and backend architecture and component responsibilities
- [ ] Each member can explain **every task in §3 with their name on it** (use §4)
- [ ] Demo environment and demo data verified the day before

---

## 3. Contribution table

Laid out like the marker's sheet: one column per member. **Read across a row to see who did what on that card.**

**Legend:**
- **Do** = worker.
- Review = reviewer.
- ✓ date = completed: PR merged for workers, review submitted for reviewers.
- … = in progress · — = not started.
- ⚠ = differs from the card, see the note under the table.

**Members:**
- Ngọc Tài = Huỳnh Ngọc Tài (GitHub: Cecil-B-Liv)
- Kiếm Minh = Trương Kiếm Minh (kiemminh000)
- Edward = Nguyen Vo Truong Toan (edward396)
- Nhật Anh = Kim Nhật Anh (NABlackFox)

### Sprint 2 (6 – 14 Dec): setup and design

#### Setup and integration (task of our own choice)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #25 | Repo layout, branch rules, README (PR #48) | 11 Dec | **Do** ✓ 12 Dec | Review ✓ 12 Dec | **Do** ✓ 12 Dec | Review ✓ 12 Dec |
| #28 | docker-compose for the data stores (PR #60) | 12 Dec | **Do** ✓ 15 Dec (both review rounds answered in `3fe7f27`) | Review ✓ 15 Dec (2 rounds, then approved) | | |
| #30 | Seed-data loader | 14 Dec | Review — | | | **Do** … (in progress; the plan #32 and the Flyway skeleton #26 are merged; carried into Sprint 3) |
| #31 | CI: build and test frontend and backend (PR #54) | 13 Dec | | Review ✓ 13 Dec (comment review) | **Do** ✓ 12 Dec | Review ✓ 12 Dec ⚠ |
| #32 | Seed-data plan (PR #69) | 11 Dec | Review ✓ 16 Dec (two rounds: fixes, then approved) | | | **Do** ✓ 16 Dec (late; Minh's password format and Tài's four fixes included) |
| #37 | Freeze Kafka topics and message shapes with Team 11 (PR #66) | 14 Dec | **Do** ✓ 28 Dec (PR #66: rewritten with Team 11's answers, merged) | Review ✓ 14 Dec (comments) · [28 Dec recheck](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66#pullrequestreview-6526341489) (key and retry rules corrected), [approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66#pullrequestreview-6526937448) ✓ 28 Dec | | |
| #38 | Agree where Kafka runs (PR #53) | 12 Dec | Review ✓ 13 Dec | **Do** ✓ 13 Dec (plan; card open until Team 11 confirms) | | |
| #39 | Plan the fake Provider Portal responder (PR #68) | 14 Dec | **Do** ✓ 15 Dec | Review ✓ 15 Dec (approved after several comment rounds) | | |

#### Back-end development (skeleton and module design)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #26 | Backend skeleton: Spring Boot, one package per module (PR #63) | 12 Dec | **Do** ✓ 15 Dec (both review rounds answered in `5d0b205`, M1 package rule) | Review ✓ 15 Dec (2 rounds, then approved) | | |
| #29 | Dev profile with a fake signed-in user (PR #67) | 13 Dec | Review ✓ 15 Dec | **Do** ✓ 15 Dec | | |
| #33 | Interface + DTOs: `BookingPaymentApi.paySubscription` used by Premium (PR #65; first titled "payment port") | 13 Dec | **Do** ✓ 15 Dec | | Review ✓ 15 Dec | |
| #34 | Interface + DTOs: Premium & events (PR #57) | 13 Dec | Review ✓ 15 Dec (approved again after the package rename) | | **Do** ✓ 16 Dec | Review ✓ 16 Dec (Premium eligibility; approved) |
| #35 | Interface + DTOs: notifications (PR #62) | 13 Dec | Review ✓ 16 Dec ⚠ (approved and merged; Minh had no blocker) | Review ✓ 15 Dec (comment review, "no further blocker") | | **Do** ✓ 16 Dec |
| #36 | Interface + DTOs: rating read (PR #52) | 13 Dec | Review ✓ 13 Dec | **Do** ✓ 14 Dec | | Review ✓ 14 Dec |
| #40 | Security plan: JWE tokens and lockout (PR #49) | 13 Dec | Review ✓ 14 Dec (approved; changes requested 13 Dec) | **Do** ✓ 15 Dec | Review ✓ 14 Dec (approved; changes requested 13 Dec) | |
| #40 | Account/profile contract addendum (PR #58) | 13 Dec | Review ✓ 13 Dec | **Do** ✓ 13 Dec | Review ✓ 12 Dec | |
| #41 | Google SSO plan (PR #50) | 13 Dec | Review ✓ 14 Dec (approved again after Minh's fixes) | **Do** ✓ 15 Dec | Review ✓ 14 Dec (approved) | |
| #42 | WebSocket connection and auth plan (PR #51) | 13 Dec | Review ✓ 14 Dec (approved again after Minh's fixes) | **Do** ✓ 16 Dec | | Review ✓ 16 Dec (frontend points answered, approved) |

#### Front-end development (skeleton and page design)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #27 | Frontend skeleton: React + Vite, routing, API client (PR #47) | 11 Dec | | Review ✓ 12 Dec ⚠ | **Do** ✓ 12 Dec | Review ✓ 12 Dec (changes requested) |
| #43 | Components + API calls: payment and Premium pages (PR #55) | 13 Dec | Review ✓ 15 Dec ⚠ (lead review + naming fix) | | **Do** ✓ 16 Dec | Review ✓ 16 Dec (three fixes pushed, then approved) |
| #44 | Components + API calls: account pages and layout (PR #56) | 13 Dec | Lead review ✓ 18 Dec (7 points, all answered) | | **Do** ✓ 19 Dec | Review ✓ 18 Dec |
| #45 | Components + API calls: search, booking, my bookings (PR #61) | 13 Dec | | | Review ✓ 16 Dec (changes requested 14 Dec, then approved) | **Do** ✓ 18 Dec (plan, mocks and the first version of the pages) |
| #46 | Components + API calls: reviews, events, notifications (PR #64; mock fix PR #106, merged 21 Dec) | 13 Dec | | Review ✓ 15 Dec ⚠ (comment review) | Review ✓ 14 Dec · #106 ✓ 20 Dec | **Do** ✓ 15 Dec · #106 ✓ 21 Dec |

#### Reporting, teamwork and records

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #22 | Peer review, Milestone 1 (carried over) | 7 Dec | **Do** ✓ 9 Dec (collected) | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec |
| #24 | Viva prep: cross-explain the design (carried over) | 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec |
| #2 | Internal stand-up minutes (recurring) | each meeting | **Do** … | Review … | Review … | Review … |
| #13 | Sprint review and retro minutes | 19 Dec | **Do** … | **Do** … | Review — | Review — |
| — | PR reviews and merges, rulesets, `dev`/`main` flow, team notes | ongoing | **Do** … (merged #47, #48, #49, #50, #51, #52, #53, #54, #55, #57, #61, #58, #60, #62, #63, #64, #65, #67, #68, #69; small fixes on #49–#53, #55–#57, #62, #68; M1 package rule for all modules, 14 Dec; questions for Team 11 collected in `docs/archive/team11/team11-qna-questions-note.md`) | | | |

**Notes (⚠):**
- **#31:** the card names Kiếm Minh as reviewer. Nhật Anh reviewed and approved PR #54 first (approval reset when the PR moved to `dev`), and Minh then reviewed it too (comment review, 13 Dec). Count Nhật Anh's as an extra review.
- **#27:** Kiếm Minh wasn't the card's reviewer, but he reviewed PR #47 as well and found 4 issues, all fixed before merge. Count it as an extra review.
- **#35:** the card names Kiếm Minh as reviewer; he reviewed PR #62 twice (14 and 15 Dec) with comments and "no further blocker", and Tài approved and merged it (16 Dec). Count Tài's as an extra review.
- **#43:** the card names Nhật Anh as reviewer (approved 16 Dec); Tài also gave a lead review on PR #55 (15 Dec) and pushed a small naming fix. Count Tài's as an extra review.
- **#46:** the card names Edward as reviewer (approved 14 Dec); Kiếm Minh also reviewed PR #64 (comment review, 15 Dec). Count his as an extra review.
- **#25, #31:** Nhật Anh's approvals were reset when the PRs were retargeted to `dev` (12 Dec), so keep the screenshot as evidence.

### Sprint 3 (15 – 21 Dec)

**Plan for Sprint 3, adopted at the planning meeting on Wed 16 Dec; the cards are #71 – #89 (created the same day).**
Goal (§1): Simplex + Medium core, seed data. Owners can still be readjusted: change the card and this table together.
Hand-off cards (backend used by a frontend page) have a backend and a frontend reviewer. Ultimo work (Google sign-in,
WebSocket, review shards + cache, 2-month reminder, event notices over Kafka, end-to-end test with Team 11) is Sprint 4.
So is the real partner link over Kafka: in Sprint 3 the backend talks to a PP stub inside the backend, because the
Kafka contract waits for Team 11's answer (#37).

**Coverage check (16 Dec), against the Simplex and Medium endpoints in `Team12_API_Endpoints.md`:** registration,
login, logout, lockout, profile + avatar, search, provider rooms, cities, quote, order, payment + Stripe webhook,
booking command, My Bookings, Premium, admin events API, events, favourites and the notifications inbox all have a
Sprint 3 card. **Not in Sprint 3, on purpose,** so they must be first in Sprint 4:
- **Reviews** (CP-RATING-S01–S04, M01–M03), **Simplex**: Minh puts auth first (his point, 15 Dec).
- **Booking outcomes, cancellation and return payouts** (CP-MONEY-S01 / M02 / M03) and **event suggestions**
  (CP-EVENT-M02 / M03): they need PP's answers, which come with the partner link over Kafka.
- **Admin events page** (CP-EVENT-S01): the API is in Sprint 3, but no page was planned for it.

**Target dates (Edward's point, 16 Dec):** for a build card, the target is the day its **PR opens**, so the review fits
before the sprint ends: build PRs open by Sun 20 Dec at the latest and are reviewed and merged by Mon 21 Dec. A card
reaches Deployment only once the backend and frontend run in Docker (the Dockerfile card below).

#### Carried over from Sprint 2

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #30 | Seed-data loader (Flyway dev location; the plan #32 is merged) (PR #107) | Sat 19 Dec | Review ✓ 21 Dec (1 fix: the lists became a migration; approved) | | | **Do** ✓ 21 Dec |
| #29 | Dev fake user: follow-up **only if** A1 and the seed don't line up (PR #67 merged) | Sat 19 Dec | Review | **Do** ✓ 21 Dec (they line up; no follow-up needed) · [Docker](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921) | | |
| #37 | Kafka freeze: Team 11's written answer, then merge PR #66 | Wed 16 Dec | **Do** | Review | | |
| #38 | Kafka hosting: §8 filled with Team 11's answers (PR #98); the joint test is card #139 | Mon 21 Dec | Review ✓ 24 Dec (checked against contract lock 2, #66 and Team 11's answers) | **Do** ✓ 24 Dec | | |
| #44 | Sprint 2 design PR (#56): merged 19 Dec; its build card is #87 below (#43 merged 16 Dec, #45 merged 18 Dec) | Thu 17 Dec | Review ✓ 18 Dec (lead review; merged `dev` in to fix a conflict) | | **Do** ✓ 19 Dec | Review ✓ 18 Dec |
| PR #70 | Contract lock 1 (consistency fixes, plain words for Team 11), merged 27 Dec: Minh reviews; then copy the contract files to `SharedDocumentation` and send Team 11 the questions file (`docs/archive/team11/team11-qna-questions-note.md`) | Thu 17 Dec | **Do** | Review ✓ 26 Dec (approved [#70](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/70#pullrequestreview-6515741455)) | | |

#### New build cards (#71 – #89)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #72 | Interface stubs: `BookingPaymentApi`, `SearchApi` (`timeZoneOf`) and the partner (PP) stub (PR #93) | Thu 17 Dec | **Do** ✓ 21 Dec | | Review ✓ 20 Dec (4 points, all fixed, then approved) | |
| #71 | Interface stub: `AccountApi` (PR #90) | Thu 17 Dec | Review ✓ 20 Dec (approved; real `emailOf` to land before #88) | **Do** ✓ 20 Dec | | |
| #73 | Interface stubs: `PremiumApi`, `EventApi` (Premium & events, part A) (PR #92) | Thu 17 Dec | Review ✓ 18 Dec (approved; 4 small points moved to #84) | | **Do** ✓ 18 Dec | |
| #74 | Interface stubs: `NotificationApi`, push and email (PR #104) | Thu 17 Dec | Lead check ✓ 20 Dec | Review ✓ 21 Dec (approved) | | **Do** ✓ 21 Dec |
| #75 | Migrations: bookingpayment and shared tables, plus `kafka_request` and `core_outbox` (shared Flyway order, team rules §2) (PR #103, with #77) | Fri 18 Dec | **Do** ✓ 21 Dec | Review ✓ 21 Dec (approved; quote checks moved to #79) | | |
| #76 | Migrations: account and customer tables (review shards optional) (PR #91; follow-up PR #156, names for the checks, approved by Tài, merged 27 Dec) | Fri 18 Dec | Review ✓ 20 Dec (approved; 5 small points moved to Sprint 4) | **Do** ✓ 20 Dec | | |
| #77 | Migrations: premium and events tables (two slots in the shared Flyway order: `premium_subscription` before `payment_attempt`, events after `city`) (PR #103, with #75) | Fri 18 Dec | **Do** ✓ 21 Dec | | | Review ✓ 21 Dec (comment review, no blockers) |
| #78 | Migrations: notification tables (the last slot: points at orders, subscriptions and events) (PR #105) | Fri 18 Dec | Lead check ✓ 20 Dec | Review ✓ 21 Dec (approved) | | **Do** ✓ 21 Dec |
| #81 | Backend and frontend Dockerfiles in Compose (every card needs them for Deployment; sets up the #38 test) (PR #95; follow-ups PR #157, nginx version, merged 26 Dec, and PR #168, how to update it, approved by Tài, merged 27 Dec) | Sat 19 Dec | Lead check ✓ 20 Dec (ran the stack) | **Do** ✓ 21 Dec · [Docker](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/81#issuecomment-7901091148) | Review ✓ 20 Dec (ran it in Compose; nginx pin suggested) | |
| #84 | Premium subscriptions (Premium & events, part B) (PR #112) | Sat 19 Dec | Review ✓ 22 Dec (two rounds; 217 tests merged with `dev`); merged 23 Dec | | **Do** ✓ 23 Dec | |
| #79 | Booking & payment core: quote, order, Stripe payment + webhook, booking command (PP stub), My Bookings (hand-off to the #43 / #45 pages). Split in 3 PRs: part 1 orders + My Bookings (PR #114, opened 22 Dec, merged 26 Dec), part 2 Stripe, part 3 booking command (both in Sprint 4) | Sun 20 Dec | **Do** (part 1 ✓ 26 Dec) | Review (BE) ✓ 26 Dec (approved) | Review (FE) ✓ 26 Dec (approved) | |
| #80 | Search backend: cities, search, provider rooms (PP stub from #72; real `timeZoneOf`) (PR #110; follow-up PR #215, merged 30 Dec, also for #88) | Sun 20 Dec | Lead check ✓ 21 Dec; merged 25 Dec; #215 ✓ 30 Dec | Review ✓ 25 Dec (three rounds; 291 tests with `dev`); #215 ✓ 30 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/215#pullrequestreview-6555280955)) | | **Do** ✓ 25 Dec; follow-up ✓ 30 Dec |
| #82 | Account + security: register, activate, login, logout, refresh cookie, lockout (hand-off to the #44 pages) (PR #96; follow-up PR #158, approved by Tài, merged 26 Dec; resend activation PR #159, approved by Tài, merged 28 Dec; trackers and Docker evidence of #29, #81, #82 and #83, PR #160, approved by Tài, merged 27 Dec) | Sun 20 Dec | Review (BE) ✓ 22 Dec (two review rounds; 199 tests merged with `dev`); merged 23 Dec | **Do** ✓ 23 Dec · [Docker](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/82#issuecomment-7998383699) | Review (FE) ✓ 22 Dec (approved; #115 handles `AUTH_RATE_LIMITED`) | |
| #83 | Profile backend: view, edit, avatar (gap found 16 Dec; in Minh's account module; hand-off to the #87 pages) (PR #97; follow-ups PR #153, approved by Edward, merged 26 Dec, and PR #167, approved by Tài, merged 27 Dec) | Sun 20 Dec | Review (BE) ✓ 24 Dec (approved) | **Do** ✓ 24 Dec · [Docker](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/83#issuecomment-8068349793) | Review (FE) ✓ 24 Dec (approved) | |
| #85 | Events, favourites and admin events (Premium & events, part C; admin events moves to Sprint 4 first if late) (PR #113) | Sun 20 Dec | Review (BE) ✓ 22 Dec; synced with `dev` and re-approved ✓ 24 Dec (235 tests) | | **Do** ✓ 24 Dec | Review ✓ 24 Dec (approved) |
| #86 | Payment and Premium pages (#43 plan): Premium on the real backend, booking payment on MSW mocks (PR #109); the payment key after a `503` (PR #221, merged 1 Jan) | Sun 20 Dec | Lead check ✓ 21 Dec; merger fix ✓ 22 Dec (`dev` merged in, re-approved); #196 lead check ✓ 28 Dec ([comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/196#issuecomment-8146763270)) | | **Do** ✓ 22 Dec; follow-ups ✓ 28 Dec (PR #196), ✓ 1 Jan (PR #221) | Review ✓ 21 Dec (changes requested, then approved); #196 ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/196#pullrequestreview-6527803308)) |
| #87 | Account pages and layout (#44 plan) + cookie / CSRF sessions (PR #108); follow-up: `429 AUTH_RATE_LIMITED` from #82 (PR #115); the message after a phone login without a country code (PR #191, merged 28 Dec); the look of the Google sign-in messages (PR #200, merged 28 Dec); in Sprint 5: the resend button (PR #195, merged 1 Jan) and profile follow-ups (PR #197, in review) | Sun 20 Dec | Lead check ✓ 21 Dec; #115 lead check ✓ 22 Dec (279 tests with `dev`), merged 23 Dec; #191 lead check ✓ 28 Dec; #200 review ✓ 28 Dec (approved); #195 lead check ✓ 1 Jan (one small test fix, approved) | [Two points on #195](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#pullrequestreview-6527561082) and [two on #197](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6527562649) (28 Dec), fixed the same day ([#195](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#issuecomment-8146236904), [#197](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#issuecomment-8146237591)) · second look 28 Dec, new points on [#195](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#pullrequestreview-6529171505) and [#197](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6529192707), open | **Do** ✓ 22 Dec; #115 ✓ 23 Dec; #191 and #200 ✓ 28 Dec | Review ✓ 21 Dec (CSRF refresh fix asked, then approved); #115 ✓ 23 Dec (approved); #191 ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/191#pullrequestreview-6527432510)) |
| #88 | Notifications core: inbox, mark as read, Mailtrap emails | Sun 20 Dec | | Review ✓ 27 Dec (approved; comments on [#111](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/111#pullrequestreview-6508302522)) | | **Do** ✓ 27 Dec |
| #89 | Search, booking and My Bookings pages (#45 plan): the code on the #45 branch plus the §8 changes in `docs/plans/frontend/search-booking-pages.md` (PR #94; follow-up PR #187, merged 28 Dec) | Sun 20 Dec | Lead check ✓ 20 Dec; #187 ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/187#pullrequestreview-6526986030)) | | Review ✓ 20 Dec | **Do** ✓ 21 Dec (Deployment in Sprint 4, after #80) |
| #13, #2 | Sprint review / retro minutes, stand-up minutes | each meeting | **Do** | **Do** | | |

Contract sync (PR #59, Minh) was merged on 15 Dec, and it added the three `premium_subscription` columns to the data
dictionary, so no separate dictionary card is needed.

**Load check (16 Dec, after rebalancing).** Points are the board's Estimate: XS = 1, S = 2, M = 3, L = 5. The first split
had Edward at 18 against 10 – 13 for the others; on 16 Dec four cards changed hands (#80 Tài → Nhật Anh, #83 Edward →
Minh, #77 Edward → Tài) and two reviewers were swapped (#87, #81).

| Person | Sprint 3 cards | Points |
|---|---|---|
| Ngọc Tài | #72 3, #75 2, #77 2, #79 5 · #37 3 | **15** + lead work |
| Kiếm Minh | #71 1, #76 2, #81 2, #82 5, #83 2 · #38 2, #29 1 (only if needed) | **15** |
| Edward | #73 2, #84 3, #85 3, #86 3, #87 3 | **14** |
| Nhật Anh | #74 2, #78 1, #80 3, #88 3, #89 3 · #30 2 | **14** |

Board points count cards only. Tài's lead work (about 7 reviews, merges, Team 11, the contract files) and Minh's reviews
are not in the numbers, so their real load is higher. Reviews per person: Tài 7, Minh 6, Edward 6, Nhật Anh 3.
The seed matters most and is already late: check on it at each stand-up. Nhật Anh's seed loader (#30) comes first; if
he runs short, the search backend (#80) is the card to move back. If anyone runs late, the pull-forward rule works the
other way too: move the lowest card into the first days of Sprint 4 (admin events first, then the account pages) rather
than slipping the seed. Both are Simplex, so they move, never drop.

### Sprint 4 (22 – 31 Dec)

**Agreed 23 Dec** (`docs/meeting-minutes/sprint planning #4 (23-12).md`). **Goal:** CP and PP work together over
Kafka, and every Ultimo feature is built. **Done when:** a booking goes from CP search to a PP outcome and back on a local
broker with the fake PP, the joint test on Team 11's broker passes (by 31 Dec), and the M2 API contract is final for
**Fri 1 Jan, 18:00** (nothing in it changes after that). PRs open by **Mon 28 Dec**.

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #79 | Booking & payment core, part 2: Stripe payment, webhook, real `paySubscription`, the 5-minute sweep (carried; 2) (PR #150, merged 26 Dec) | Mon 28 Dec | **Do** ✓ 26 Dec | Review (BE) ✓ 26 Dec, approved | Review (FE) ✓ 26 Dec, approved | |
| #117 | Partner link over Kafka: partner client replacing the PP stub, with the booking command (#79 part 3) (3) (PR #141 setup, merged 26 Dec; PR #149 search, rooms and quotes, PR #151 paid bookings and PR #170, a small fix in the reader, merged 27 Dec; PR #176, orders without names in the quote, merged 28 Dec) | Mon 28 Dec | **Do** ✓ 28 Dec (#141 26 Dec; #149, #151, #170 27 Dec; #176 28 Dec) | Review (#141 ✓ 26 Dec; #149, #151, #170 ✓ 27 Dec) · comments on [#149](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/149#pullrequestreview-6508452805) and [#151](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/151#pullrequestreview-6508480368) (25 Dec), [#176](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/176#pullrequestreview-6520768742) (27 Dec, two points) · [28 Dec recheck](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/176#pullrequestreview-6526340547) (room on page six found), [approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/176#pullrequestreview-6526935596) ✓ 28 Dec | | |
| #118 | Fake PP responder, part 1: answers CP's requests (2) (PR #180, merged 27 Dec; PR #181, merged 28 Dec) | Mon 28 Dec | Review (PR #180 ✓ 27 Dec, approved; PR #181 ✓ 28 Dec, [approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/181#pullrequestreview-6522932108) after [six points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/181#pullrequestreview-6521092639)) | | **Do** ✓ 28 Dec | |
| #119 | Fake PP responder, part 2: PP's own messages to CP (2) (PR #182, merged 28 Dec) | Mon 28 Dec | Review ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/182#pullrequestreview-6522942959) after [four points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/182#pullrequestreview-6521136929)) | | **Do** ✓ 28 Dec | |
| #120 | Booking outcomes, cancellation and return payouts (2) (PR #152, merged 1 Jan; the page side in PR #172 by Edward, merged 27 Dec) | Mon 28 Dec | **Do** | Review ✓ 25 Dec (comments on [#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6508502186)), again 27 Dec ([three points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6520729664), then [three more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6522425329), fixed 28 Dec) · [28 Dec follow-up](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6526313130) (return payouts and conflicting refusals), fixed 28 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6527217502) (money returned by hand), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8144248494) 28 Dec · [pending transfer ID](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6527917287), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8145728931) 28 Dec · fix confirmed, [one new point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6529000837) (an empty transfer number), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8156283988) and confirmed 28 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6533375480) (a zero character in the message), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8160954206) and confirmed 29 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6539438548) (a cancellation answer without the money part), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8185147267) 29 Dec · [two more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6555194346) (a field of the money part left out, how characters are counted), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8215425561) and confirmed 30 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6558117083) (a failed payout without a reason), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8218017162) and confirmed 30 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6562524986) (an answer that looks like booking news), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8241230796) 31 Dec · approved [#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6570222299) at `a07ebef2` on 31 Dec | | |
| #121 | USD prices, Team 11's room and package IDs, four amenities: PP stub and contract (1) (PR #140) | Mon 28 Dec | **Do** ✓ 26 Dec | Review ✓ 26 Dec (approved) | | |
| #122 | USD prices and four amenities: seed and search pages (1) (PR #143) | Mon 28 Dec | Lead check ✓ 24 Dec | | Review ✓ 24 Dec (approved) | **Do** ✓ 24 Dec |
| #123 | USD prices: payment and Premium pages (1) (PR #148; follow-up PR #164, merged 26 Dec) | Mon 28 Dec | | | **Do** ✓ 25 Dec | Review ✓ 25 Dec (approved) |
| #124 | Premium-expiry job, every hour (1) (PR #179) | Mon 28 Dec | Review ✓ 27 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/179#pullrequestreview-6521233287)) | | **Do** ✓ 27 Dec | |
| #125 | Review module: write, edit, delete, my reviews, rating stats (3) (PR #99; follow-up PR #175, check of the booking number, approved by Tài, merged 27 Dec) | Mon 28 Dec | Review (BE) ✓ 27 Dec (approved) | **Do** ✓ 27 Dec | | Review (FE) ✓ 27 Dec (approved) |
| #126 | Rating requests over Kafka (1) | Mon 28 Dec | Review ✓ 27 Dec (approved; comments on [#155](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/155#pullrequestreview-6518851270)) | **Do** ✓ 27 Dec (PR #155) | | |
| #127 | Review ↔ My Bookings, backend, and the question "may this customer review?" to Team 11 (2) (PR #154, merged 1 Jan) | Mon 28 Dec | **Do** | Review ✓ 25 Dec (comments on [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6508669463)), again 27 Dec ([one point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6520754294), then [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6522445777), fixed 28 Dec) · [28 Dec follow-up](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6526329501) (eligibility date and time zone), fixed 28 Dec · [rechecked with #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6527248539) · [conflicting eligibility flags and #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6527962823), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8145729624) 28 Dec · [fix confirmed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6529081955) 28 Dec; the last fix of #152 is [merged in](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8160954868) (29 Dec) · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6539508436) (a field twice in a message), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8185147955) and confirmed 30 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6555211278) (a resend of a refused rating request), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8215426128) and confirmed 30 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6558138419) (a correction with other IDs), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8218017984) and confirmed 30 Dec · [one more](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6562548476) (a rating answer saved before the update), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8241231349) 31 Dec · approved [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6570310139) at `25fea3f8` on 31 Dec | | |
| #128 | Google sign-in, with the Google Cloud setup (3) (PR #100, merged 28 Dec) | Mon 28 Dec | Review (BE) ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/100#pullrequestreview-6527044600)); evidence read ✓ 29 Dec ([PR #211](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/211#pullrequestreview-6544820276)) | **Do** … code ✓ 28 Dec ([PR #100](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/100)); [local redirect and simulated cancellation](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8143571570) checked in Docker. [Real Google registration and returning sign-ins](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) verified in local Docker on 28 Dec | Review (FE) ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/100#pullrequestreview-6527139189), two small follow-ups) | |
| #129 | WebSocket live notices, backend (2) (PR #101, merged 28 Dec; tests and docs after the review in PR #190, merged 28 Dec) | Mon 28 Dec | | **Do** ✓ 28 Dec ([PR #101](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/101)); [Docker evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/129#issuecomment-8142677033) on 28 Dec | | Review ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/101#pullrequestreview-6525913172), three follow-ups; #190 approved) |
| #130 | WebSocket live notices, frontend (1) (PR #171; the 60-second Premium check in PR #185; both merged 1 Jan) | Mon 28 Dec | Lead check ✓ 27 Dec ([comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8120626863)), again 28 Dec ([#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8142224584)) | Review ([three points on #171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171), 27 Dec) · 28 Dec comments on [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6526254885) (refresh) and [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6526269035) (Premium check) · ✓ 28 Dec, approved [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6527469127) and [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6527471040) · after the conflict with #100 was solved, one more point each on [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6528257744) and [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6528295028), fixed 28 Dec ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8146048375), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8146049807)) · evening of 28 Dec: new points on #171 ([bell](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6529114349), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8147604925); [payment page](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6529243097), [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8213746785) 30 Dec) and [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6529262640) ([fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8213747397) 30 Dec) · 30 Dec: one more each on [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6557514275) and [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6557540737), fixed the same day ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8216396210), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8216397006)) · ✓ 30 Dec, approved [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6563190153) and [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6563193821). Minh approved [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6570345650) again at `d39ec615` after Tài’s fix ([31 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8241202542)) | | **Do** ✓ 1 Jan |
| #131 | M2 API contract final: contract lock 2 (PR #116) and clean-up (PR #163), merged 27 Dec; final version 1 Jan; the last answers of Team 11 are open (1) | Thu 31 Dec | **Do** ✓ 27 Dec (both PRs) | Review ✓ 27 Dec (approved; 26 Dec comments on [#116](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/116#pullrequestreview-6515748122) and [#163](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/163#pullrequestreview-6515742382)) | | |
| #132 | Event notices over Kafka (2) (PR #192, in review; #152 and #154 are on `dev` since 1 Jan) | Mon 28 Dec | Review … read and tested 28 Dec ([one point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/192#pullrequestreview-6528089220)) | | **Do** … (PR #192, 28 Dec) | |
| #133 | Booking payment pages on the real backend (1) (PR #178; the page after the back arrow in PR #183, merged 28 Dec) | Mon 28 Dec | Fixed the four points and approved the last version ✓ 27 Dec; [#183](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/183#pullrequestreview-6527688789) approved ✓ 28 Dec | | **Do** ✓ 28 Dec | Review ✓ 27 Dec (approved, four small points); [#183](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/183#pullrequestreview-6527399211) approved ✓ 28 Dec |
| #134 | Admin events page (1) (PR #194, merged 28 Dec) | Mon 28 Dec | Lead check ✓ 28 Dec ([comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/194#issuecomment-8146762639), with the [Docker results](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/134#issuecomment-8146779342)), #214 ✓ 30 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/214#pullrequestreview-6557676070), one small fix) | | **Do** ✓ 28 Dec (PR #194), follow-ups ✓ 30 Dec ([PR #214](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/214), also #145) | Review ✓ 28 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/194#pullrequestreview-6527659290), three small points), #214 ✓ 30 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/214#pullrequestreview-6553895861)) |
| #135 | Headless components, planned here only if time was left: moved to Sprint 5 | — | | | **Do** | Review |
| #144 | Homepage (1), added 24 Dec at Edward's request (PR #147, merged 26 Dec) | Mon 28 Dec | | | **Do** ✓ 26 Dec | Review ✓ 26 Dec (approved) |
| #145 | UI/UX polish and missing feature UI (2), added 24 Dec at Edward's request (PR #146 theme, merged 26 Dec; PR #165 provider page and PR #166 polish, merged 27 Dec; PR #174 events, notifications and reviews pages, merged 27 Dec; PR #184 My bookings in fixed columns, merged 28 Dec; PR #201 phone calling codes and PR #202 UI review, merged 28 Dec; PR #214 the last small points, merged 30 Dec; [Docker evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/145) 29 Dec) | Wed 30 Dec | Review ✓ 27 Dec (PR #166, approved), ✓ 28 Dec ([#201](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/201#pullrequestreview-6533414806) and [#202](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/202#pullrequestreview-6533391204), approved) | | **Do** ✓ 27 Dec | Review ✓ 28 Dec (PRs #146, #165, #174 and #184, approved) |
| #136 | 2-month reminder scheduler (2) (PR #177) | Mon 28 Dec | | | Review ✓ 27 Dec (approved) | **Do** ✓ 27 Dec |
| #137 | Reviews, events and notifications pages (3) (PR #162, merged 26 Dec) | Mon 28 Dec | | | Review ✓ 26 Dec (approved) | **Do** ✓ 26 Dec |
| #138 | Review seed on both shards; seed fixes from Sprint 3 (1) (PR #173) | Mon 28 Dec | Review ✓ 27 Dec (approved) | Second review ✓ 27 Dec (found the reload problem) | | **Do** ✓ 27 Dec |
| #102 | Automatic check of the module rules (ArchUnit) (2) (PR #142, merged 27 Dec) | Mon 28 Dec | | Review ✓ 26 Dec (approved [#142](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/142#pullrequestreview-6515740913) after sync) | | **Do** ✓ 27 Dec |
| #161 | "Everything on" Docker setup with test data, for the joint test; added 26 Dec (PR #169, merged 27 Dec; [first Docker check](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/161#issuecomment-8119363719), the full one after #152 and #154) | Mon 28 Dec | **Do** ✓ 27 Dec | Review ✓ 27 Dec | | |
| #139 | Joint test with Team 11 (no points) (PR #217, merged 1 Jan: first catalogue test, Team 11's 20 cities) | Thu 31 Dec | **Do** · Review of the checklist ✓ 28 Dec ([PR #189](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/189#pullrequestreview-6526989897), approved) | **Do** (checklist ✓ 28 Dec, PR #189) | Review ✓ 31 Dec ([#217](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/217#pullrequestreview-6577441498), approved, three small points) · Review of the results | |
| – | Release `dev` → `main`: Sprints 2 and 3 and the finished part of Sprint 4 (no points) ([PR #186](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/186), merged 28 Dec) | at sprint end | Wrote the text, tested it in Docker ✓, Review ✓ 28 Dec (approved) | | | Opened it ✓ 28 Dec |

**Load:** Tài 10 + lead work, Minh 9, Edward 13 (+ the stretch; 10 before #144 and #145), Nhật Anh 10: 42 points. M1 diagram updates moved to
Sprint 5. If someone is away over the holidays: Minh's WebSocket backend (#129) or Edward's admin events page (#134) can
go to Nhật Anh.

### Sprint 5 (1 – 6 Jan, ends at the code freeze)

**Goal:** no new features. Finish, fix, and prove it, so that the build at the code freeze is the demo. **Done when:**
the stack starts from `docker compose up` with the seed, every Simplex / Medium / Ultimo flow runs without a crash, and
every card on the board is Done with its Deployment evidence.

| Task | Who |
|---|---|
| Finish anything that slipped from Sprint 4; bug fixes from testing on `dev` | each owner |
| Deployment evidence: both portals in Docker calling each other; screenshots or a recording for each feature (on its card) | each owner; Tài collects |
| Retro session with the lecturer (whole squad, week of 4 Jan) | everyone |
| Final `dev` → `main` before the freeze | a teammate opens it, Tài approves |

**Cards** (plan agreed 29 Dec, `docs/meeting-minutes/sprint planning #5 (28-12).md`; points in brackets):

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #135 | Headless components: two common elements and two business components (2) | Sat 2 Jan | | | **Do** | Review |
| #203 | Backend check: every Simplex and Medium flow on the full setup, also with wrong input and a service down (2) (first part: PR #212, merged 29 Dec) | Mon 4 Jan | Review … first part ✓ 29 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/212#pullrequestreview-6544822810)) | **Do** … [5 account checks](../setup/203-account-checks.md) verified 29 Dec, full Docker pass pending | | |
| #204 | UX check 1: account, payment, Premium, homepage and admin pages; Nielsen heuristics (1) (the City field without its list: PR #223, merged 1 Jan; the first check: PR #222, in review) | Mon 4 Jan | | | Review | **Do** |
| #205 | UX check 2: search, provider, booking, My Bookings, reviews, events and notifications pages; Nielsen heuristics (1) (first list: PR #213, merged 29 Dec; fixes on the provider, booking and events pages: PR #216, merged 30 Dec; retest: PR #219, and the ratings in the fake Provider Portal: PR #220, both merged 1 Jan) | Mon 4 Jan | Lead check ✓ 29 Dec ([comments](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/213#pullrequestreview-6544825079)), #216 ✓ 30 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/216#pullrequestreview-6557677033), one small fix) | **Do** … [preliminary UX checks](../ui-ux/ux-checks.md) on 29 Dec, #216 reviewed ✓ 30 Dec ([approved](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/216#pullrequestreview-6556851898)), retest ✓ 31 Dec (PR #219), last pass after #135 | Ratings ✓ 1 Jan (PR #220) | Review, #219 ✓ 1 Jan (approved); fixes ✓ 30 Dec (PR #216) |
| #206 | Demo script, walked through on the test data (2) | Mon 4 Jan | | | Review | **Do** |
| #207 | Final design files, backend, data models and dictionary (1) | Mon 4 Jan | **Do** | Review | | |
| #208 | Final design files, frontend (1) | Mon 4 Jan | | | Review | **Do** |
| #209 | Submission files 1: contribution sheet, Project Charter, squad ZIP (1) | Mon 11 Jan, ZIP Wed 13 Jan | **Do** | | | Review |
| #210 | Submission files 2: GitHub proof of all four members, with full names (1) | Tue 12 Jan, after 18:00 | Review | | | **Do** |

Carried over, with their rows in the tables above: #87 (1) in Sprint 3; #128 (1 left), #131 (1), #132 (2, built), #134 (1), #139 (3) and #161 (1 left) in Sprint 4.

**Load:** Tài 5.5 + lead work, Minh 5.5, Edward 6 (2 of them built), Nhật Anh 5: 22 points.

### Every sprint

- At least 2 stand-ups a week with minutes (#2), a sprint review + retro at the end (#13).
- `dev` → `main` once at the end of the sprint: a teammate opens it, Tài approves.
- Cards move one stage at a time to Done, with Deployment evidence (or the N/A reason for docs).

### Buffer (7 – 13 Jan, no code)

- §3 copied into the Teamwork Contribution xlsx, with each member's GitHub proof and full name next to their username.
- Project Charter and the squad final ZIP (on GitHub and Canvas).
- Repos made public no earlier than 24 h before submission.
- Interview prep: each member walks through every task with their name on it (§4), and the demo is checked the day before.
- Peer review within 48 h after submission (by Fri 15 Jan, 18:00).

### GitHub contribution (TW-E01, P2)

Fill in at submission, after the repos go public: each member's commit link, the board filtered by assignee, and their PRs.

| Member | Commits | Cards | PRs |
|---|---|---|---|
| Ngọc Tài | `…/commits?author=Cecil-B-Liv` | | |
| Kiếm Minh | `…/commits?author=kiemminh000` | | |
| Edward | `…/commits?author=edward396` | | |
| Nhật Anh | `…/commits?author=NABlackFox` | | |

---

## 4. Interview prep: be ready to explain

Every card your name is on, as worker or reviewer, is fair game. Answer these **without notes**.

| Card | Be ready to explain |
|---|---|
| #25 | The monorepo folders; branch and commit names; why `dev` + `main` (main once per sprint, only Tài approves); board stages up to Deployment |
| #26 | Modular monolith; one package per module; controller → service → repository; modules talk only through interfaces + DTOs |
| #27 | Routes and guards; the shared HTTP client (token refresh, logout only on 400/401); MSW mocks; `apiPaths.js` |
| #28 | Core Postgres + 2 review shards, 2 Redis, RustFS (replaced MinIO); `.env` is never committed |
| #29 | How modules are built and tested before real login exists |
| #30 | Runs on a fresh database and is safe to re-run; one set per database; reviews on the right shard |
| #31 | Path filter (only the changed side runs); Node 22 lint/test/build; Java 25 `mvnw verify`; why "CI result" is required |
| #32 | Which records each feature needs (customer types, booking states, reviews on both shards, events, notifications); IDs shared with Team 11 |
| #33 | `BookingPaymentApi.paySubscription`; the result arrives later through the Stripe webhook, never as the return value |
| #34 | Premium is derived from the paid period, never a stored flag; checked server-side on every Premium-only call; `notify_at` (12 Apr → 11 Feb, month ends); expiry email; `GET /events/favorites` |
| #35 | Inbox endpoints; `NotificationApi` (booking, event, Premium notices); `NotificationPusher`; email via Mailtrap |
| #36 | Overall is independent; 3 star groups × 2 options per subcategory = 18 codes; percent formula; shard routing (bucket → map → shard → host); cache keyed by statistics version; comment cursor + limit, `COMMENTS_CHANGED` |
| #37 | The 7 topics and who writes/reads each; envelope fields; resends 1/3/9 s with the same messageId; the receiver replays its stored reply |
| #38 | Team 11 hosts one KRaft broker, used for the joint test and the demo; each team develops on a local one; connected over Tailscale; SCRAM-SHA-512 login, TLS planned but not on yet; a single broker is not highly available |
| #39 | Answers the agreed topics locally until the Sprint 4 end-to-end test; uses its own broker, never the shared one |
| #40 | Refresh token in an HttpOnly cookie; JWE access token; 5 wrong in 60 s → 15-min lock, `423` + Retry-After; logout revokes in Redis; masked passport, avatar rules (#58) |
| #41 | Code flow → one-time ticket → session; verified email only; no automatic account linking |
| #42 | Socket sign-in on `/ws/notifications`; save first, then push (`published_at`, one transaction); missed notices reloaded on reconnect |
| #43 | Checkout → result polling; the five result states; Premium plans/checkout/result; MSW mocks |
| #44 | Sign-up/login/activation/profile; header and navigation; mocks match #58 (masked passport, 15-min lock) |
| #45 | Search fields from squad meeting 2; provider/room pages; booking step → payment; `504 PARTNER_TIMEOUT` state; guests can search |
| #46 | Rating form (chips follow the star group, ticks clear on a group change); statistics display; Premium-only events; live notifications + unread badge |
| #2, #13 | What each meeting decided; what each sprint delivered, what carried over and why |
