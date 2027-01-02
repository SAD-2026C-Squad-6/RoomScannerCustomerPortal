# Team 12 — Milestone 2 checklist and contribution tracker

_Working file for the CP team. Updated by Tài at each sprint review and whenever a PR merges; anyone can fix their own row. Last updated: Sat 2 Jan 2027._

**Why this file exists**
- **Checklist (§2):** everything M2 is marked on, so nothing is missed before 13 Jan.
- **Contribution table (§3):** the same information as the marker's Teamwork Contribution sheet (members side by side, task, target date, date completed), kept up to date as we go. At submission it is copied into `docs/template/TeamworkContribution.xlsx`.
- **Progress by module:** how far each backend and frontend module has got is in `docs/M2-progress-tracker.md`; this file tracks people, that one tracks the product.
- **Interview prep (§4):** in the M2 interview the lecturer asks each member about **every task their name is on**, as worker or reviewer (M2-P01 to P04). A member who can't explain their own task is treated as not having taken part.

**Rule:** the worker and the reviewers are those of the sprint planning (`docs/meeting-minutes/`), and the cards on the board should name the same people. Anyone who reviewed besides them is an *Extra review*, and someone who did part of the work is marked ⚠. This way the sheet, the planning and the cards never disagree (that mismatch confused the M1 interview).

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
- [~] **Deployment evidence:** the whole stack runs in Docker (`docker compose up`), with screenshots or a recording per feature (every Sprint 3 card has it except #87; the full check on 1 Jan closed eight more cards, 6 are in Staging)
- [x] **Seed data** loads on a fresh start (up to 2 points lost per team without it): #32 plan, #30 loader, #138 reviews; checked in Docker on empty databases (27 Dec)
- [x] **API contract** up to date in `SharedDocumentation` and our `docs/api-contract/` (final on 1 Jan, 17:15: `3c3851a3` here, `40f9a56` there; no field is open any more since 2 Jan, and that version is on PR #227)
- [~] **Updated design materials:** the final component diagrams match the code (frontend ✓ 2 Jan without the headless components, PR #228; backend in review, PR #230)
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
- [~] **Backend (6):** no crashes in the Simplex/Medium flows; SOLID; clean code (backend check #203 ✓ 2 Jan)
- [~] **API (2):** expose only the fields Team 11 uses; consistent names; contract kept in sync
- [~] **Deployment (2), aiming for "Sufficient":** everything in Docker on 1–2 machines (ours ✓ 1 Jan); both portals call each other (open, #139)
- [~] **Kafka integration (Ultimo):**
  - broker: Team 11 hosts it, connected only for the joint test and the demo; each team develops on its own local broker (#38, plan merged 24 Dec);
  - topics frozen (#37);
  - fake PP responder: plan #39, built in #118 and #119 (28 Dec);
  - end-to-end test with Team 11: open (#139), planned for 31 Dec, needs a new day.
- [~] **Ultimo features:** Google SSO ✓ (#128, its joint browser check is open), sharded reviews + rating cache ✓ (#125), live notifications ✓ (#129, #130), the 2-month event reminder ✓ (#136 and #132, their Docker evidence is open)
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

Laid out like the marker's sheet: one column per member. **Read across a row to see who did what on that card.** Each card has one row, so a card that moved
to a later sprint stays where it started, with both target dates.

**Legend:**
- **Do** = worker · Review = the reviewer in the [sprint planning](meeting-minutes/), (BE) backend side, (FE) frontend side.
- Extra review = anyone else who reviewed: Tài's lead checks, reviewers who were only added on GitHub, and work without a card. It isn't part of the planned work, so it
  stays out of the contribution sheet (#209).
- ✓ date = completed: PR merged for workers, review finished for reviewers. Dates are in Vietnam time.
- "follow-up ✓" = smaller PRs after the main one, with the date of the last one.
- … = in progress · — = not started.
- ⚠ = someone besides the worker did part of the work, see the note under the table.

**Keep the cells this short.** What a review found stays on its PR. The long version until 31 Dec, with a link to every review (useful for the interview), is in the
[archive](archive/M2-contribution-tracker-december.md). Points per card are on the board (Estimate).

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
| #28 | docker-compose for the data stores (PR #60) | 12 Dec | **Do** ✓ 15 Dec | Review ✓ 15 Dec | | |
| #30 | Seed-data loader (PR #107) | 14 → 19 Dec | Review ✓ 21 Dec | | | **Do** ✓ 21 Dec |
| #31 | CI: build and test frontend and backend (PR #54) | 13 Dec | | Review ✓ 13 Dec | **Do** ✓ 12 Dec | Extra review ✓ 12 Dec |
| #32 | Seed-data plan (PR #69) | 11 Dec | Review ✓ 16 Dec | | | **Do** ✓ 16 Dec |
| #37 | Freeze Kafka topics and message shapes with Team 11 (PR #66) | 14 → 16 Dec | **Do** ✓ 28 Dec | Review ✓ 28 Dec | | |
| #38 | Agree where Kafka runs (PR #53), then Team 11's answers (PR #98) | 12 → 21 Dec | Review ✓ 13 Dec · part 2 ✓ 24 Dec | **Do** ✓ 13 Dec · part 2 ✓ 24 Dec | | |
| #39 | Plan the fake Provider Portal responder (PR #68) | 14 Dec | **Do** ✓ 15 Dec | Review ✓ 15 Dec | | |

#### Back-end development (skeleton and module design)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #26 | Backend skeleton: Spring Boot, one package per module (PR #63) | 12 Dec | **Do** ✓ 15 Dec | Review ✓ 15 Dec | | |
| #29 | Dev profile with a fake signed-in user (PR #67) | 13 Dec | Review ✓ 15 Dec | **Do** ✓ 15 Dec | | |
| #33 | Interface + DTOs: `BookingPaymentApi.paySubscription` used by Premium (PR #65) | 13 Dec | **Do** ✓ 15 Dec | | Review ✓ 15 Dec | |
| #34 | Interface + DTOs: Premium & events (PR #57) | 13 Dec | Review ✓ 15 Dec | | **Do** ✓ 16 Dec | Extra review ✓ 15 Dec |
| #35 | Interface + DTOs: notifications (PR #62) | 13 Dec | Extra review ✓ 16 Dec | Review ✓ 15 Dec | | **Do** ✓ 16 Dec |
| #36 | Interface + DTOs: rating read (PR #52) | 13 Dec | Review ✓ 13 Dec | **Do** ✓ 15 Dec | | Review ✓ 14 Dec |
| #40 | Security plan: JWE tokens and lockout (PR #49) | 13 Dec | Review ✓ 15 Dec | **Do** ✓ 15 Dec | Review ✓ 15 Dec | |
| #40 | Account/profile contract addendum (PR #58) | 13 Dec | Review ✓ 13 Dec | **Do** ✓ 13 Dec | Review ✓ 12 Dec | |
| #41 | Google SSO plan (PR #50) | 13 Dec | Review ✓ 15 Dec | **Do** ✓ 15 Dec | Review ✓ 15 Dec | |
| #42 | WebSocket connection and auth plan (PR #51) | 13 Dec | Review ✓ 15 Dec | **Do** ✓ 16 Dec | | Review ✓ 15 Dec |
| – | Contract sync: sign-in, notifications and ratings (PR #59, no card) | – | Extra review ✓ 16 Dec | **Do** ✓ 16 Dec | | |

#### Front-end development (skeleton and page design)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #27 | Frontend skeleton: React + Vite, routing, API client (PR #47) | 11 Dec | | Extra review ✓ 12 Dec | **Do** ✓ 12 Dec | Review ✓ 12 Dec |
| #43 | Components + API calls: payment and Premium pages (PR #55) | 13 Dec | Extra review ✓ 15 Dec | | **Do** ✓ 16 Dec | Review ✓ 16 Dec |
| #44 | Components + API calls: account pages and layout (PR #56) | 13 → 17 Dec | Extra review ✓ 18 Dec | | **Do** ✓ 19 Dec | Review ✓ 18 Dec |
| #45 | Components + API calls: search, booking, my bookings (PR #61) | 13 Dec | | | Review ✓ 16 Dec | **Do** ✓ 18 Dec |
| #46 | Components + API calls: reviews, events, notifications (PR #64; mock fix PR #106) | 13 Dec | | Extra review ✓ 15 Dec | Review ✓ 15 Dec · follow-up ✓ 20 Dec | **Do** ✓ 15 Dec · follow-up ✓ 21 Dec |

#### Reporting, teamwork and records

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #22 | Peer review, Milestone 1 (carried over) | 7 Dec | **Do** ✓ 9 Dec (collected) | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec |
| #24 | Viva prep: cross-explain the design (carried over) | 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec |
| #2 | Internal stand-up minutes, every sprint (Edward's feedback on the Sprint 5 plan: PR #199) | each meeting | **Do** … | Review … | Review … | Review … |
| #13 | Sprint review and retro minutes, every sprint | each sprint | **Do** … | **Do** … | Review — | Review — |
| – | PR merges, branch rules, `dev` / `main` flow, team notes, questions for Team 11 | ongoing | **Do** … | | | |

**Note:** Nhật Anh's approvals on #25 and #31 were reset when the PRs moved to `dev` (12 Dec), so keep the screenshot as evidence.

### Sprint 3 (15 – 21 Dec): Simplex and Medium core

Goal, owners and load: [sprint planning #3](meeting-minutes/sprint%20planning%20%233%20%2817-12%29.md). The target of a build card is the day its PR opens. Cards carried over from
Sprint 2 (#29, #30, #37, #38, #44) keep their rows above.

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #71 | Interface stub: `AccountApi` (PR #90) | 17 Dec | Review ✓ 20 Dec | **Do** ✓ 20 Dec | | |
| #72 | Interface stubs: `BookingPaymentApi`, `SearchApi` and the partner (PP) stub (PR #93) | 17 Dec | **Do** ✓ 21 Dec | | Review ✓ 20 Dec | |
| #73 | Interface stubs: `PremiumApi`, `EventApi` (PR #92) | 17 Dec | Review ✓ 18 Dec | | **Do** ✓ 18 Dec | |
| #74 | Interface stubs: `NotificationApi`, push and email (PR #104) | 17 Dec | Extra review ✓ 20 Dec | Review ✓ 21 Dec | | **Do** ✓ 21 Dec |
| #75 | Migrations: booking, payment and shared tables (PR #103, with #77) | 18 Dec | **Do** ✓ 21 Dec | Review ✓ 21 Dec | | |
| #76 | Migrations: account and customer tables (PR #91; follow-up PR #156) | 18 Dec | Review ✓ 20 Dec · follow-up ✓ 27 Dec | **Do** ✓ 20 Dec · follow-up ✓ 27 Dec | | |
| #77 | Migrations: Premium and events tables (PR #103, with #75) | 18 Dec | **Do** ✓ 21 Dec | | | Review ✓ 21 Dec |
| #78 | Migrations: notification tables (PR #105) | 18 Dec | Extra review ✓ 21 Dec | Review ✓ 21 Dec | | **Do** ✓ 21 Dec |
| #79 | Booking & payment core, part 1: quote, order, My Bookings (PR #114). Part 2 is in Sprint 4, part 3 is #117 | 20 Dec | **Do** ✓ 26 Dec | Review (BE) ✓ 26 Dec | Review (FE) ✓ 26 Dec | |
| #80 | Search backend: cities, search, provider rooms (PR #110; follow-up PR #215) | 20 Dec | Extra review ✓ 21 Dec · follow-up ✓ 30 Dec | Review ✓ 25 Dec · follow-up ✓ 30 Dec | | **Do** ✓ 25 Dec · follow-up ✓ 30 Dec |
| #81 | Backend and frontend Dockerfiles in Compose (PR #95; follow-ups PRs #157, #168) | 19 Dec | Extra review ✓ 20 Dec · follow-up ✓ 27 Dec | **Do** ✓ 21 Dec · follow-up ✓ 27 Dec | Review ✓ 20 Dec · follow-up ✓ 26 Dec | |
| #82 | Account + security: register, activate, login, logout, refresh cookie, lockout (PR #96; follow-ups PRs #158, #159 resend activation, #160 evidence) | 20 Dec | Review (BE) ✓ 22 Dec · follow-up ✓ 28 Dec | **Do** ✓ 23 Dec · follow-up ✓ 28 Dec | Review (FE) ✓ 22 Dec | Extra review ✓ 27 Dec |
| #83 | Profile backend: view, edit, avatar (PR #97; follow-ups PRs #153, #167) | 20 Dec | Review (BE) ✓ 24 Dec · follow-up ✓ 27 Dec | **Do** ✓ 24 Dec · follow-up ✓ 27 Dec | Review (FE) ✓ 24 Dec · follow-up ✓ 26 Dec | |
| #84 | Premium subscriptions (PR #112) | 19 Dec | Review ✓ 23 Dec | | **Do** ✓ 23 Dec | |
| #85 | Events, favourites and admin events (PR #113) | 20 Dec | Review ✓ 24 Dec | | **Do** ✓ 24 Dec | Extra review ✓ 24 Dec |
| #86 | Payment and Premium pages (PR #109; follow-ups PRs #196, #221) | 20 Dec | Extra review ✓ 22 Dec · follow-up ✓ 28 Dec | | **Do** ✓ 22 Dec · follow-up ✓ 1 Jan | Review ✓ 21 Dec · follow-up ✓ 1 Jan |
| #87 | Account pages, layout and cookie sessions (PR #108; follow-ups PRs #115, #191, #200, #195 resend button, #197 profile) | 20 Dec | Extra review ✓ 21 Dec · follow-up ✓ 1 Jan | Review ✓ 2 Jan | **Do** ✓ 22 Dec · follow-up ✓ 2 Jan | Review ✓ 21 Dec · follow-up ✓ 28 Dec |
| #88 | Notifications core: inbox, mark as read, Mailtrap emails (PR #111) | 20 Dec | Extra review ✓ 24 Dec | Review ✓ 27 Dec | | **Do** ✓ 27 Dec |
| #89 | Search, booking and My Bookings pages (PR #94; follow-up PR #187) | 20 Dec | Extra review ✓ 20 Dec · follow-up ✓ 28 Dec | | Review ✓ 20 Dec | **Do** ✓ 21 Dec · follow-up ✓ 28 Dec |
| – | Contract lock 1: consistent contract files, questions for Team 11 (PR #70, no card) | 17 Dec | **Do** ✓ 27 Dec | Extra review ✓ 26 Dec | | |

**Note:** #87 has two reviewers: Nhật Anh in sprint planning #3, and Kiếm Minh in sprint planning #5 for the last two follow-ups (PRs #195 and #197).

### Sprint 4 (22 – 31 Dec): Kafka with Team 11, and Ultimo

Goal, owners and load: [sprint planning #4](meeting-minutes/sprint%20planning%20%234%20%2823-12%29.md).

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #79 | Booking & payment core, part 2: Stripe payment, webhook, the 5-minute sweep (PR #150) | 28 Dec | **Do** ✓ 26 Dec | Review (BE) ✓ 26 Dec | Review (FE) ✓ 26 Dec | |
| #102 | Automatic check of the module rules, ArchUnit (PR #142) | 28 Dec | Extra review ✓ 24 Dec | Review ✓ 26 Dec | | **Do** ✓ 27 Dec |
| #117 | Partner link over Kafka: setup, search, rooms, quotes, paid bookings (PRs #141, #149, #151, #170, #176) | 28 Dec | **Do** ✓ 28 Dec | Review ✓ 28 Dec | | |
| #118 | Fake Provider Portal, part 1: answers our requests (PRs #180, #181) | 28 Dec | Review ✓ 28 Dec | | **Do** ✓ 28 Dec | |
| #119 | Fake Provider Portal, part 2: sends its own messages (PR #182) | 28 Dec | Review ✓ 28 Dec | | **Do** ✓ 28 Dec | |
| #120 | Booking outcomes, cancellation and return payouts (PR #152; page side PR #172; records PR #218) | 28 Dec | **Do** ✓ 1 Jan | Review ✓ 31 Dec | Page side ✓ 27 Dec ⚠ | Extra review ✓ 27 Dec |
| #121 | USD prices, Team 11's room and package IDs, four amenities: PP stub and contract (PR #140) | 28 Dec | **Do** ✓ 26 Dec | Review ✓ 26 Dec | | |
| #122 | USD prices and four amenities: seed and search pages (PR #143) | 28 Dec | Extra review ✓ 24 Dec | | Review ✓ 24 Dec | **Do** ✓ 24 Dec |
| #123 | USD prices: payment and Premium pages (PR #148; follow-up PR #164) | 28 Dec | | | **Do** ✓ 25 Dec · follow-up ✓ 26 Dec | Review ✓ 25 Dec · follow-up ✓ 26 Dec |
| #124 | Premium-expiry job (PR #179) | 28 Dec | Review ✓ 27 Dec | | **Do** ✓ 27 Dec | |
| #125 | Review module: write, edit, delete, my reviews, rating stats (PR #99; follow-up PR #175) | 28 Dec | Review (BE) ✓ 27 Dec | **Do** ✓ 27 Dec | | Review (FE) ✓ 27 Dec |
| #126 | Rating requests over Kafka (PR #155) | 28 Dec | Review ✓ 27 Dec | **Do** ✓ 27 Dec | | |
| #127 | Reviewed stays in My Bookings, and "may this customer review?" to Team 11 (PR #154) | 28 Dec | **Do** ✓ 1 Jan | Review ✓ 31 Dec | | |
| #128 | Google sign-in, with the Google Cloud setup (PR #100; evidence PRs #188, #198, #211) | 28 Dec | Review (BE) ✓ 28 Dec · evidence ✓ 29 Dec | **Do** … code ✓ 28 Dec, evidence ✓ 29 Dec | Review (FE) ✓ 28 Dec | |
| #129 | WebSocket live notices, backend (PR #101; tests PR #190; evidence PR #193) | 28 Dec | | **Do** ✓ 28 Dec | | Review ✓ 28 Dec |
| #130 | WebSocket live notices, frontend (PRs #171, #185) | 28 Dec | Extra review ✓ 28 Dec | Review ✓ 31 Dec | | **Do** ✓ 1 Jan |
| #131 | M2 API contract final: contract lock 2 (PR #116), clean-up (PR #163), final version on 1 Jan; Team 11's last answers are open | 31 Dec | **Do** … PRs ✓ 27 Dec, final version ✓ 1 Jan | Review … PRs ✓ 27 Dec | | |
| #132 | Event notices over Kafka (PR #192) | 28 Dec | Review ✓ 1 Jan | | **Do** ✓ 1 Jan | |
| #133 | Booking payment pages on the real backend (PRs #178, #183) | 28 Dec | Extra review ✓ 28 Dec | | **Do** ✓ 28 Dec | Review ✓ 28 Dec |
| #134 | Admin events page (PR #194; follow-up PR #214, with #145) | 28 Dec | Extra review ✓ 28 Dec · follow-up ✓ 30 Dec | | **Do** ✓ 28 Dec · follow-up ✓ 30 Dec | Review ✓ 28 Dec · follow-up ✓ 30 Dec |
| #136 | 2-month reminder scheduler (PR #177) | 28 Dec | | | Review ✓ 27 Dec | **Do** ✓ 27 Dec |
| #137 | Reviews, events and notifications pages (PR #162) | 28 Dec | | | Review ✓ 26 Dec | **Do** ✓ 26 Dec |
| #138 | Review test data on both shards (PR #173) | 28 Dec | Review ✓ 27 Dec | Extra review ✓ 27 Dec | | **Do** ✓ 27 Dec |
| #139 | Joint test with Team 11: checklist (PR #189), catalogue test and Team 11's 20 cities (PR #217) | 31 Dec | **Do** … cities ✓ 1 Jan | **Do** … checklist ✓ 28 Dec | Review … #217 ✓ 1 Jan | |
| #144 | Homepage (PR #147), added 24 Dec | 28 Dec | | | **Do** ✓ 26 Dec | Review ✓ 26 Dec |
| #145 | UI/UX polish and missing feature UI (PRs #146, #165, #166, #174, #184, #201, #202, #214), added 24 Dec | 30 Dec | Extra review ✓ 30 Dec | | **Do** ✓ 30 Dec | Review ✓ 30 Dec |
| #161 | "Everything on" Docker setup with test data (PR #169), added 26 Dec | 28 Dec | **Do** ✓ 27 Dec | Review ✓ 27 Dec | | |
| – | Release `dev` → `main`: Sprints 2, 3 and the finished part of Sprint 4 (PR #186) | at sprint end | Extra review ✓ 28 Dec | | | **Do** ✓ 28 Dec (opened it) |

**Notes:**
- **#120 (⚠):** Edward wrote the page side (My Bookings shows the state of a cancellation).
- **#144, #145:** added on 24 Dec, after the planning, so the reviewer is the one on the card.

### Sprint 5 (1 – 6 Jan, ends at the code freeze): finish and prove it

Goal, owners and load: [sprint planning #5](meeting-minutes/sprint%20planning%20%235%20%2828-12%29.md). No new features. **Done when** the stack starts from `docker compose up` with the seed, every flow runs without a
crash, and every card is Done with its Deployment evidence. Still open from earlier sprints, with their rows above: #37, #87, #128, #131, #132, #136 and #139.

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #135 | Headless components: two common elements and two business components (moved from Sprint 4; PR #226) | 2 Jan | Extra review ✓ 1 Jan | | **Do** ✓ 2 Jan | Review ✓ 2 Jan |
| #203 | Backend check: every Simplex and Medium flow, also with wrong input and a service down (first part PR #212) | 4 Jan | Review ✓ 2 Jan | **Do** ✓ 2 Jan | | |
| #204 | UX check 1: account, payment, Premium, homepage and admin pages (PR #222, in review; City field PR #223) | 4 Jan | Extra review ✓ 1 Jan | | Review — | **Do** … City field ✓ 1 Jan |
| #205 | UX check 2: search, booking, reviews, events and notifications pages (PRs #213, #219; fixes PRs #216, #220) | 4 Jan | Extra review ✓ 1 Jan | **Do** … retest ✓ 1 Jan | Fix ✓ 1 Jan ⚠ | Review … retest ✓ 1 Jan · fixes ✓ 30 Dec ⚠ |
| #206 | Demo script, walked through on the test data | 4 Jan | | | Review — | **Do** — |
| #207 | Final design files: backend, data models and dictionary (PR #230, in review) | 4 Jan | **Do** … | Review … | | |
| #208 | Final design files: frontend (PR #228; the headless components follow) | 4 Jan | Extra review ✓ 2 Jan | | Review — | **Do** … first part ✓ 2 Jan |
| #209 | Submission files 1: contribution sheet, Project Charter, squad ZIP | 11 Jan, ZIP 13 Jan | **Do** — | | | Review — |
| #210 | Submission files 2: GitHub proof of all four members, with full names | 12 Jan, after 18:00 | Review — | | | **Do** — |

**Note:**
- **#205 (⚠):** Nhật Anh also fixed the findings on the provider, booking and events pages (PR #216), and Edward the ratings in
  the fake Provider Portal (PR #220).

### Every sprint

- At least 2 stand-ups a week with minutes (#2), a sprint review + retro at the end (#13).
- `dev` → `main` once at the end of the sprint: a teammate opens it, Tài approves.
- Cards move one stage at a time to Done, with Deployment evidence (or the N/A reason for docs).

### Buffer (7 – 13 Jan, no code)

- §3 copied into the Teamwork Contribution xlsx, without the extra reviews, with each member's GitHub proof and full name next to their username.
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
