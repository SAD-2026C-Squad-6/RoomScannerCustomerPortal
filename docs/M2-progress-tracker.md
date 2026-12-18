# Team 12 — Milestone 2 progress tracker (by module)

_What is built, module by module, for the backend and the frontend. The contribution tracker
(`docs/M2-contribution-tracker.md`) says **who** did each card; this file says **how far the product has got**.
Updated by Tài at each stand-up and whenever a card reaches Done. Last updated: Wed 16 Dec 2026 (start of Sprint 3)._

**Legend:** ✓ done (PR merged) · … in progress (branch or open PR) · — not started · **S3** / **S4** / **S5** planned for
that sprint · n/a not needed (the cell says why). Each cell names its card, so a cell changes when its card moves on the board. A step only
gets ✓ when its PR is merged into `dev`; "Docker" only gets ✓ when the card has Docker evidence.

---

## 1. At a glance

| Area | Steps done | In progress | Not started (this sprint) | Later sprints |
|---|---|---|---|---|
| Backend (§2, 9 module rows × 7 steps; 2 not needed) | 21 of 61 | 2 | 33 | 5 |
| Frontend (§3, 13 module rows × 6 steps) | 19 of 78 | 9 | 33 | 17 |
| Infrastructure and integration (§4, 14 items) | 7 of 14 | 4 | 2 | 1 |

Most of the backend's ✓ are design and contract; no module has working endpoints yet apart from `GET /countries`.

**Due this week (Sprint 3):** interface stubs #71 – #74 (Thu 17) · migrations #75 – #78 (Fri 18) · Dockerfiles #81 and
Premium #84 (Sat 19) · seed loader #30 (Sat 19) · every other build card (#79, #80, #82, #83, #85 – #89) opens its PR by
Sun 20, merged by Mon 21.

**Where we are:** the design is done for every Sprint 3 module, and the contracts are synced. The backend is still the
skeleton (packages, errors, Redis, object storage, `GET /countries`, the dev user); the frontend is the skeleton plus
mocks for events, notifications, reviews, payment and Premium. Sprint 3 turns both into working code on the partner (PP) stub.

---

## 2. Backend modules

Columns: **Design** (plan doc merged) · **Contract** (in the Internal / External contract) · **Tables** (Flyway
migrations) · **Interface** (`api` interface + dev stub other modules call) · **Code** (endpoints and service logic) ·
**Tests** · **Docker** (runs in the stack, evidence on the card).

| Module (package) | Design | Contract | Tables | Interface | Code | Tests | Docker | Cards |
|---|---|---|---|---|---|---|---|---|
| `account`: register, activate, login, logout, lockout | ✓ #40 | ✓ #59 | … `country` ✓; rest — #76 | — #71 | — #82 | — #82 | — #82 | S3 #71 #76 #82 · S4 Google sign-in (#41 plan ✓) |
| `account`: profile, avatar | ✓ #40 (addendum #58) | ✓ #59 | — #76 | n/a (no other module calls it; reads go through `AccountApi`, #71) | — #83 | — #83 | — #83 | S3 #83 |
| `search`: cities, search, provider rooms | ✓ contract §4 | ✓ #59 (C5, C7 open with Team 11) | — #75 (`city`) | — #72 (`SearchApi`, PP stub) | — #80 | — #80 | — #80 | S3 #72 #75 #80 · S4 Kafka client |
| `bookingpayment`: quote, order, Stripe, booking command, My Bookings | ✓ #33 + contract §7 | ✓ #59 | — #75 | — #72 (`BookingPaymentApi`) | — #79 | — #79 | — #79 | S3 #72 #75 #79 · S4 outcomes, cancel, payouts |
| `premium`: subscriptions, status | ✓ #34 | ✓ #59 | — #77 | — #73 (`PremiumApi`) | — #84 | — #84 | — #84 | S3 #73 #77 #84 · S4 expiry daily job |
| `eventnotification`: events, favourites, admin events | ✓ #34 | ✓ #59 | — #77 | — #73 (`EventApi`) | — #85 | — #85 | — #85 | S3 #85 · S4 2-month reminder, event notices over Kafka |
| `eventnotification`: notifications inbox, emails | ✓ #35 | ✓ #59 | — #78 | — #74 | — #88 | — #88 | — #88 | S3 #74 #78 #88 · S4 WebSocket (#42 plan ✓) |
| `review`: write / edit / delete, my reviews, rating stats | ✓ #36 | ✓ #59 (rating proposals C1 – C3 open) | S4 (optional in #76) | S4 | S4 | S4 | S4 | S4 review module, shards + cache |
| `shared`: errors, Redis, object storage, health, dev user | ✓ #26 | ✓ #59 (shared errors) | ✓ (`country`, #26) | n/a (support code, no `api` package) | ✓ #26 #29 | ✓ #26 | … #81 | ✓ #26 #29 · S3 #81 |

---

## 3. Frontend modules

Rows are the folders in `frontend/src/modules/`. Columns: **Plan** (page plan doc merged) · **Mocks** (MSW handlers) ·
**Pages** (built from the plan) · **Real backend** (calls the CP backend, not mocks) · **Mobile + desktop** ·
**Docker** (runs in the frontend container, evidence on the card).

| Module | Plan | Mocks | Pages | Real backend | Mobile + desktop | Docker | Cards |
|---|---|---|---|---|---|---|---|
| Layout and app shell | … #44 (PR #56) | ✓ #27 (MSW set up) | … #27 skeleton; — #87 | — #87 | — #87 | — #81 #87 | S3 #87 |
| `auth`: register, activate, login | … #44 (PR #56) | … #27 (login, refresh, logout only) | — #87 | — #87 (needs #82) | — #87 | — #87 | S3 #87 · S4 Google sign-in |
| `profile` | … #44 (PR #56) | — #87 | — #87 | — #87 (needs #83) | — #87 | — #87 | S3 #87 |
| `search` | ✓ #45 | ✓ #45 | … first version merged (#45); §8 changes in #89 | — #89 (needs #80) | — #89 | — #89 | S3 #89 |
| `provider`: provider page, room list | ✓ #45 | ✓ #45 | … first version merged (#45); §8 changes in #89 | — #89 (needs #80) | — #89 | — #89 | S3 #89 |
| `room`: room detail | ✓ #45 | ✓ #45 | … first version merged (#45); #89 | — #89 | — #89 | — #89 | S3 #89 |
| `booking`: booking step, My Bookings | ✓ #45 | ✓ #45 | … first version merged (#45); #89 | — #89 (needs #79) | — #89 | — #89 | S3 #89 · S4 cancel, outcomes |
| `payment`: booking payment, result page | ✓ #43 | ✓ #43 | — #86 | S4 (mocks until #79 joins) | — #86 | — #86 | S3 #86 · S4 real backend |
| `membership`: Premium purchase and status | ✓ #43 | ✓ #43 | — #86 | — #86 (needs #84) | — #86 | — #86 | S3 #86 |
| `event`: events list, favourites | ✓ #46 | ✓ #46 | S4 | S4 (backend #85 in S3) | S4 | S4 | S4 #46 pages |
| `notification`: inbox, live notices | ✓ #46 | ✓ #46 | S4 | S4 (backend #88 in S3) | S4 | S4 | S4 #46 pages, WebSocket |
| `rating`: write review, my reviews, hotel ratings | ✓ #46 | ✓ #46 | S4 | S4 | S4 | S4 | S4 #46 pages, review module |
| `admin`: admin events page | — (no plan yet) | — | S4 | S4 (backend #85 in S3) | S4 | S4 | S4 (gap found 16 Dec) |

---

## 4. Infrastructure and integration

| Item | Status | Card | Note |
|---|---|---|---|
| Backend skeleton (Spring Boot, one package per module) | ✓ | #26 | M1 package rule |
| Frontend skeleton (React + Vite, routing, API client, MSW) | ✓ | #27 | |
| CI (build and test, `CI result` required) | ✓ | #31 | |
| Docker data stores (core Postgres, 2 review shards, 2 Redis, RustFS) | ✓ | #28 | |
| Dev profile with a fake signed-in user | ✓ | #29 | Docker evidence still to add (card in Staging) |
| Seed-data plan | ✓ | #32 | |
| Contracts synced (Internal, External, dictionary) | ✓ | PR #59 | |
| Contract lock 1 (consistency, plain words for Team 11) | … | PR #70 | Minh reviews; then copy to `SharedDocumentation` |
| Kafka topics and message rules with Team 11 | … | #37 (PR #66) | waits for Minh's approval and Team 11's answers |
| Kafka hosting, joint connection test | … | #38 | Team 11's broker only at the demo, over LAN; test date to agree |
| Seed-data loader | … | #30 | after migrations #75 – #78 |
| Backend and frontend Dockerfiles | — | #81 | every build card needs it for Deployment |
| Partner (PP) stub inside the backend | — | #72 | search and booking use it in Sprint 3 |
| Partner link over Kafka + fake PP responder | S4 | plan ✓ #39 | replaces the PP stub |

---

## 5. Requirement coverage (what the rubric checks)

Simplex must work for a pass, Medium is needed for "Good", Ultimo earns the bonus. "BE" and "FE" show the step that
is still open, with its card.

| Feature (SRS) | Simplex | Medium | Ultimo |
|---|---|---|---|
| Registration (CP-REG) | S3: BE #82, FE #87 | S3: validation in #82 / #87 | S4: Google sign-in (U01, U02) |
| Login and session (CP-LOGIN) | S3: BE #82, FE #87 | S3: lockout, logout in #82 | S3: refresh cookie in #82 · S4: Google sign-in |
| Profile (CP-PROFILE) | S3: BE #83, FE #87 | S3: avatar in #83 / #87 | n/a (U01, U02 left out of our scope in M1) |
| Search (CP-SEARCH) | S3: BE #80, FE #89 | S3: filters, paging in #80 / #89 | S4: search over Kafka |
| Booking (CP-BOOK) | S3: BE #79, FE #89 | n/a (the SRS has only S01, S02) | n/a |
| Payment and money (CP-MONEY) | S4: booking confirmed (S01, needs PP outcomes) | S3: Stripe payment (M01) in #79, page #86 on mocks · S4: cancel and return payouts (M02, M03) | S4: with the partner link |
| Premium (CP-SUB) | S3: BE #84 (+ #79 Stripe), FE #86 · S4: expiry email | n/a (the SRS has only S01, S02) | n/a |
| Regional events (CP-EVENT) | S3: admin events API #85 · S4: admin page | S3: list and favourites #85 · S4: pages (#46), suggestions (M02, M03, need Kafka) | S4: event notices over Kafka, 2-month reminder |
| Reviews and ratings (CP-RATING) | S4: review module (S01 – S04) and pages | S4: subcategories, rating stats (M01 – M03) | S4: shards + rating cache (U01, U02) |
| Notifications (§9) | S3: inbox #88 · S4: inbox page (#46) | S3: emails in #88 | S4: live notices over WebSocket |

---

## 6. Waiting on someone

- **Team 11** (questions file, `docs/team11-qna-questions-note.md`): questions sent 16 Dec, answers asked by Mon 21. Kafka setup (group A) blocks #37, #38 and the
  Sprint 4 partner link; contract details (group C) touch #79, #80 and the rating module.
- **Design PR still open:** #56 (#44). Its build card (#87) can start from the branch, but the plan should be merged
  first.
- **Not planned yet:** the admin events page (Sprint 4, no plan).
- **Sprint 4 on purpose:** reviews (Simplex), booking outcomes, cancellation and payouts, event suggestions, live
  notices, Google sign-in: see the contribution tracker §3 "Sprint 4".
