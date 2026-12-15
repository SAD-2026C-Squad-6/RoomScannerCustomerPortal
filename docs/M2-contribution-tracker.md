# Team 12 — Milestone 2 checklist and contribution tracker

_Working file for the CP team. Updated by Tài at each sprint review and whenever a PR merges; anyone can fix their own row. Last updated: Tue 15 Dec 2026 (Sprint 2 closing)._

**Why this file exists**
- **Checklist (§2):** everything M2 is marked on, so nothing is missed before 13 Jan.
- **Contribution table (§3):** the same information as the marker's Teamwork Contribution sheet (members side by side, task, target date, date completed), kept up to date as we go. At submission it is copied into `docs/template/TeamworkContribution.xlsx`.
- **Interview prep (§4):** in the M2 interview the lecturer asks each member about **every task their name is on**, as worker or reviewer (M2-P01 to P04). A member who can't explain their own task is treated as not having taken part.

**Rule:** this file must match the board. The worker and reviewers are the card's Owner · Assignee · Reviewer line. If someone else reviewed or helped, write it down and mark it ⚠, so the sheet and the cards never disagree (that mismatch confused the M1 interview).

---

## 1. Key dates

| What | When |
|---|---|
| Sprint 2 ends (setup and design) | Mon 14 Dec |
| Sprint review, retro, Sprint 3 planning | by Tue 15 Dec |
| Sprint 3 ends (Simplex + Medium core, seed data) | Mon 21 Dec |
| Sprint 4 ends (Ultimo + end-to-end test with Team 11) | Thu 31 Dec |
| **M2 API contract in the squad repo** (Friday of week N−2) | **Fri 1 Jan 2027, 18:00**, a public holiday, so confirm with the lecturer |
| Retro session with the lecturer (whole squad) | the week before submission (week of 4 Jan) |
| Code freeze | Wed 6 Jan |
| Make the repos public (for GitHub statistics) | no earlier than 24 h before submission |
| **M2 submission + interview** | **Wed 13 Jan 2027, 18:00** |
| Peer review (each member, max 1 A4 page) | within 48 h after submission: by Fri 15 Jan, 18:00 |

---

## 2. Milestone 2 checklist

`[x]` done · `[~]` in progress · `[ ]` not started

### 2.1 Deliverables (M2-D01, M2-D02, TW-E01 to E03, penalties P1 to P3)
- [~] **Implementation** in GitHub: frontend + backend in one repo (`frontend/`, `backend/`, `infra/`)
- [ ] **Deployment evidence:** the whole stack runs in Docker (`docker compose up`), with screenshots or a recording per feature
- [ ] **Seed data** loads on a fresh start (up to 2 points lost per team without it): #32 plan, #30 loader
- [~] **API contract** up to date in `SharedDocumentation` and our `docs/api-contract/` (Minh's contract-sync PR pending)
- [ ] **Updated design materials:** the final component diagrams match the code (team notes, "Diagram updates waiting")
- [~] **Teamwork records:** stand-up minutes, sprint review/retro minutes, the board
- [ ] **Contribution declaration** (§3 copied into the xlsx), with **GitHub contribution proof** and each member's full name next to their GitHub username (missing it: 3 points)
- [ ] **Project Charter** included again in the final ZIP
- [ ] **Squad final ZIP on GitHub** and submitted to Canvas (missing it: 3 points)
- [~] **Use GitHub frequently:** everyone commits from their own account, small and often (up to 10 points penalty if not)

### 2.2 Implementation, by marking area (from the M2 rubric)
- [ ] **UX/UI (6):** responsive on mobile and desktop; at least 7 Nielsen heuristics, listed for the interview; components keep presentation, events and API calls apart
- [~] **Architecture (7), "Good" band for Medium:**
  - each module has controller → service → repository;
  - presentation never touches another module's data;
  - modules call each other only through interfaces + DTOs (Sprint 2 design cards #33 to #36, #40 to #42); consider an ArchUnit test.
- [ ] **Backend (6):** no crashes in the Simplex/Medium flows; SOLID; clean code
- [~] **API (2):** expose only the fields Team 11 uses; consistent names; contract kept in sync
- [ ] **Deployment (2), aiming for "Sufficient":** everything in Docker on 1–2 machines; both portals call each other
- [~] **Kafka integration (Ultimo):**
  - broker host: decided on our side, waiting for Team 11 (#38);
  - topics frozen (#37);
  - fake PP responder (#39);
  - end-to-end test with Team 11 in Sprint 4.
- [ ] **Ultimo features:** Google SSO, the 2-month event reminder, sharded reviews + rating cache, live notifications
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
| #28 | docker-compose for the data stores (PR #60) | 12 Dec | **Do** … (PR #60; both review rounds answered in `3fe7f27`, waiting for approval) | Review ✓ 14 Dec (2 rounds; no blocker left, approval pending) | | |
| #30 | Seed-data loader | 14 Dec | Review — | | | **Do** — (not started; needs #32 and #26: carry over) |
| #31 | CI: build and test frontend and backend (PR #54) | 13 Dec | | Review ✓ 13 Dec (comment review) | **Do** ✓ 12 Dec | Review ✓ 12 Dec ⚠ |
| #32 | Seed-data plan | 11 Dec | Review … (fake PP mapping proposed on the card, 15 Dec) | | | **Do** … (plan on branch `docs/32-nhatanh-seed-data-plan`, no PR yet; overdue, carry over) |
| #37 | Freeze Kafka topics and message shapes with Team 11 (PR #66) | 14 Dec | **Do** … (PR #66; review answered in `c151c16`; then the Team 11 message) | Review ✓ 14 Dec | | |
| #38 | Agree where Kafka runs (PR #53) | 12 Dec | Review ✓ 13 Dec | **Do** ✓ 13 Dec (plan; card open until Team 11 confirms) | | |
| #39 | Plan the fake Provider Portal responder (PR #68) | 14 Dec | **Do** … (PR #68; review answered in `2444413`) | Review ✓ 14 Dec | | |

#### Back-end development (skeleton and module design)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #26 | Backend skeleton: Spring Boot, one package per module (PR #63) | 12 Dec | **Do** … (PR #63; both review rounds answered in `5d0b205`, M1 package rule) | Review ✓ 14 Dec (2 rounds; re-review pending) | | |
| #29 | Dev profile with a fake signed-in user (PR #67) | 13 Dec | Review — | **Do** … (draft PR #67) | | |
| #33 | Interface + DTOs: payment port used by Premium (PR #65) | 13 Dec | **Do** … (PR #65) | | Review — | |
| #34 | Interface + DTOs: Premium & events (PR #57) | 13 Dec | Review ✓ 13 Dec (approval reset by later commits; package rule 14 Dec) | | **Do** … (PR #57; package rename asked 14 Dec) | Review ✓ 14 Dec (Premium eligibility; approval reset) |
| #35 | Interface + DTOs: notifications (PR #62) | 13 Dec | | Review ✓ 14 Dec (comment review) | | **Do** … (PR #62; module rename asked 14 Dec) |
| #36 | Interface + DTOs: rating read (PR #52) | 13 Dec | Review ✓ 13 Dec | **Do** ✓ 14 Dec | | Review ✓ 14 Dec |
| #40 | Security plan: JWE tokens and lockout (PR #49) | 13 Dec | Review ✓ 14 Dec (approved; changes requested 13 Dec) | **Do** … (in PR) | Review ✓ 13 Dec (changes requested; re-review pending) | |
| #40 | Account/profile contract addendum (PR #58) | 13 Dec | Review ✓ 13 Dec | **Do** ✓ 13 Dec | Review ✓ 12 Dec | |
| #41 | Google SSO plan (PR #50) | 13 Dec | Review ✓ 14 Dec (approved again after Minh's fixes) | **Do** … (in PR) | Review ✓ 13 Dec (approval reset by new commits; re-review pending) | |
| #42 | WebSocket connection and auth plan (PR #51) | 13 Dec | Review ✓ 14 Dec (approved again after Minh's fixes) | **Do** … (in PR) | | Review … (frontend points answered 14 Dec; approval pending) |

#### Front-end development (skeleton and page design)

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #27 | Frontend skeleton: React + Vite, routing, API client (PR #47) | 11 Dec | | Review ✓ 12 Dec ⚠ | **Do** ✓ 12 Dec | Review ✓ 12 Dec (changes requested) |
| #43 | Components + API calls: payment and Premium pages (PR #55) | 13 Dec | | | **Do** … (in PR) | Review — |
| #44 | Components + API calls: account pages and layout (PR #56) | 13 Dec | | | **Do** … (in PR, stacked on #55) | Review — |
| #45 | Components + API calls: search, booking, my bookings (PR #61) | 13 Dec | | | Review — | **Do** … (in PR) |
| #46 | Components + API calls: reviews, events, notifications (PR #64) | 13 Dec | | | Review — | **Do** … (in PR) |

#### Reporting, teamwork and records

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #22 | Peer review, Milestone 1 (carried over) | 7 Dec | **Do** ✓ 9 Dec (collected) | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec |
| #24 | Viva prep: cross-explain the design (carried over) | 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec | **Do** ✓ 9 Dec |
| #2 | Internal stand-up minutes (recurring) | each meeting | **Do** … | Review … | Review … | Review … |
| #13 | Sprint review and retro minutes | 19 Dec | **Do** … | **Do** … | Review — | Review — |
| — | PR reviews and merges, rulesets, `dev`/`main` flow, team notes | ongoing | **Do** … (merged #47, #48, #52, #53, #54, #58; small fixes on #49–#53, #57, #58; M1 package rule for all modules, 14 Dec; questions for Team 11 collected in `docs/team11-qna-questions-note.md`) | | | |

**Notes (⚠):**
- **#31:** the card names Kiếm Minh as reviewer. Nhật Anh reviewed and approved PR #54 first (approval reset when the PR moved to `dev`), and Minh then reviewed it too (comment review, 13 Dec). Count Nhật Anh's as an extra review.
- **#27:** Kiếm Minh wasn't the card's reviewer, but he reviewed PR #47 as well and found 4 issues, all fixed before merge. Count it as an extra review.
- **#25, #31:** Nhật Anh's approvals were reset when the PRs were retargeted to `dev` (12 Dec), so keep the screenshot as evidence.

### Sprint 3 (15 – 21 Dec)

**DRAFT for the Sprint 3 planning meeting (Wed 16 Dec), not agreed yet.** Goal (§1): Simplex + Medium core, seed data.
"new" = a card to create at the meeting. Hand-off cards (backend used by a frontend page) have a backend and a frontend
reviewer. Ultimo work (Google sign-in, WebSocket, review shards + cache, 2-month reminder, event notices over Kafka,
end-to-end test with Team 11) is Sprint 4.

#### Carried over from Sprint 2

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| #32 | Seed-data plan (incl. the fake PP mapping) | Thu 17 Dec | Review | | | **Do** |
| #30 | Seed-data loader (Flyway dev location) | Sat 19 Dec | Review | | | **Do** |
| #29 | Dev fake user: follow-up if A1 and the seed don't line up (PR #67 merged) | Sat 19 Dec | Review | **Do** | | |
| #37 | Kafka freeze: Team 11's written answer, then merge PR #66 | Wed 16 Dec | **Do** | Review | | |
| #38 | Kafka hosting: fill §8 with Team 11's answers; connection test | Mon 21 Dec | Review | **Do** | | |
| #33 – #36, #40 – #46 | Sprint 2 design PRs still open (#51, #55, #56, #57, #61, #62, #68): merge as approved | Thu 17 Dec | per card | per card | per card | per card |

#### New build cards

| Card | Task | Target | Ngọc Tài | Kiếm Minh | Edward | Nhật Anh |
|---|---|---|---|---|---|---|
| new | Interface stubs so everyone codes in parallel: interface, DTOs and a dev stub for each module others call (Minh's point 5, 15 Dec). Tài: `BookingPaymentApi` (#33 §8) + `BookingReviewReadApi`; Minh: `AccountApi`; Edward: `PremiumApi` / `EventApi`; Nhật Anh: `NotificationApi` + `EmailSender` | Thu 17 Dec | **Do** | **Do** | **Do** | **Do** |
| new | Database migrations for each module from the data dictionary, so the seed has tables (Minh's point 1, 15 Dec). Tài: bookingpayment + shared; Minh: account + the review schema on both shards with the bucket map; Edward: premium / events; Nhật Anh: notifications | Fri 18 Dec | **Do** | **Do** | **Do** | **Do** |
| new | Booking & payment core: quote → order → Stripe sandbox payment → booking command (hand-off to #43 / #45 pages) | Mon 21 Dec | **Do** | Review (BE) | Review (FE) | |
| new | Partner client: Kafka settings, profile check (#39 §7), resends, outbox / inbox (#37 §7) | Mon 21 Dec | **Do** | Review | | |
| new | Search backend: cities, search, provider rooms through the partner client (Minh's point 3, 15 Dec: this card was missing) | Mon 21 Dec | **Do** | Review | | |
| new | Backend Dockerfile, added to Compose, so the Kafka connection test (#38) runs from the backend container (Minh's point 4, 15 Dec) | Sat 19 Dec | **Do** | Review | | |
| new | Fake PP responder (#39 §9; plan merged in PR #68). Minh's build note: the seed date D stays the **original** CP seed date, also after a broker-only reset (seeded 15 Dec, B7 stays 29 Jan – 1 Feb after a restart on 16 Dec); pass the same D to both loaders, and test that next-day case | Sun 20 Dec | **Do** | Review | | |
| new | Account + security: register, activate, login, refresh cookie, lockout (#40; hand-off to #44 pages) | Mon 21 Dec | Review (BE) | **Do** | Review (FE) | |
| #59 | Contract sync: Internal / External contracts, dictionary (PR #59) | Thu 17 Dec | Review | **Do** | | |
| new | Premium & events module (#34): subscriptions, events list, favourites, admin events | Mon 21 Dec | Review | | **Do** | |
| new | Payment and Premium pages (#43) on MSW mocks, then the real backend | Mon 21 Dec | | | **Do** | Review |
| new | Account pages and layout (#44) on MSW mocks | Mon 21 Dec | | Review | **Do** | |
| new | Notifications core (#35): inbox, mark as read, Mailtrap emails | Mon 21 Dec | | Review | | **Do** |
| new | Search, booking and My Bookings pages (#45): the code already in PR #61 plus the code changes listed in `docs/frontend/search-booking-pages.md` §8 (no `rating-stats` call for guests, `roomLink` in the draft, `RatingLabel`, the `bookingDraftStore.js` comment, `ui/my-bookings`) | Mon 21 Dec | | | Review | **Do** |
| #13, #2 | Sprint review / retro minutes, stand-up minutes | each meeting | **Do** | **Do** | | |

**Load check (to discuss):** Tài has 5 build cards besides the shared stubs and migrations (Booking & payment core
is the heaviest), Edward 3, Minh 1 (Account + security, the heaviest of his) + the contract sync and the connection
test, Nhật Anh 2 + the seed. Minh puts auth first, so the review module's code moves to Sprint 4; only its schema
(both shards + bucket map) stays here because the seed needs reviews on both shards. If Tài runs late, Search backend
or the Dockerfile can move to Edward. If one runs late, the pull-forward rule works the other way too: drop the
lowest card (account pages) into Sprint 4 rather than slipping the seed.

**Sprint 4 (to 31 Dec):** Google sign-in (#41), WebSocket live notices (#42), the review module (#36: write / edit /
delete, my reviews, rating stats, shard routing) + rating cache, the
2-month Reminder scheduler, event notices over Kafka, Premium-expiry daily job + `timeZoneOf`, reviews / events /
notifications pages (#46), the M1 diagram updates, and the end-to-end test with Team 11.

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
| #33 | `openPremiumCheckout`; the result arrives later through the Stripe webhook, never as the return value |
| #34 | Premium is derived from the paid period, never a stored flag; checked server-side on every Premium-only call; `notify_at` (12 Apr → 11 Feb, month ends); expiry email; `GET /events/favorites` |
| #35 | Inbox endpoints; `NotificationApi` (booking, event, Premium notices); `NotificationPusher`; email via Mailtrap |
| #36 | Overall is independent; 3 star groups × 2 options per subcategory = 18 codes; percent formula; shard routing (bucket → map → shard → host); cache keyed by statistics version; comment cursor + limit, `COMMENTS_CHANGED` |
| #37 | The 7 topics and who writes/reads each; envelope fields; resends 1/3/9 s with the same messageId; the receiver replays its stored reply |
| #38 | Team 11 hosts one KRaft broker; public address + TLS + SASL/SCRAM + firewall allow-list, no VPN; a single broker is not highly available |
| #39 | Answers the agreed topics locally until the Sprint 4 end-to-end test; uses its own broker, never the shared one |
| #40 | Refresh token in an HttpOnly cookie; JWE access token; 5 wrong in 60 s → 15-min lock, `423` + Retry-After; logout revokes in Redis; masked passport, avatar rules (#58) |
| #41 | Code flow → one-time ticket → session; verified email only; no automatic account linking |
| #42 | Socket sign-in on `/ws/notifications`; save first, then push (`published_at`, one transaction); missed notices reloaded on reconnect |
| #43 | Checkout → result polling; the five result states; Premium plans/checkout/result; MSW mocks |
| #44 | Sign-up/login/activation/profile; header and navigation; mocks match #58 (masked passport, 15-min lock) |
| #45 | Search fields from squad meeting 2; provider/room pages; booking step → payment; `504 PARTNER_TIMEOUT` state; guests can search |
| #46 | Rating form (chips follow the star group, ticks clear on a group change); statistics display; Premium-only events; live notifications + unread badge |
| #2, #13 | What each meeting decided; what each sprint delivered, what carried over and why |
