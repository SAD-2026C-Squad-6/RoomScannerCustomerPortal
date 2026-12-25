# Team 12 — Milestone 2 progress tracker (by module)

_What is built, module by module, for the backend and the frontend. The contribution tracker
(`docs/M2-contribution-tracker.md`) says **who** did each card; this file says **how far the product has got**.
Updated by Tài at each stand-up and whenever a card reaches Done. Last updated: Sat 26 Dec 2026 (Minh’s Docker evidence and open PRs). Fri 25 Dec 2026 (#80 search backend merged, PR #110; #123 USD payment and Premium pages merged, PR #148; 24 Dec: #83 profile backend, PR #97; #122 USD seed and search pages, PR #143; #85 events and favourites, PR #113; #38 Kafka hosting plan, PR #98; 23 Dec: #82 account + security, PR #96; #84 Premium, PR #112; #87 rate-limit follow-up, PR #115)._

**Legend:** ✓ done (PR merged) · … in progress (branch or open PR) · — not started · **S3** / **S4** / **S5** planned for
that sprint · n/a not needed (the cell says why). Each cell names its card, so a cell changes when its card moves on the board. A step only
gets ✓ when its PR is merged into `dev`; "Docker" only gets ✓ when the card has Docker evidence.

---

## 1. At a glance

| Area | Steps done | In progress | Not started |
|---|---|---|---|
| Backend (§2, 9 module rows × 7 steps; 2 not needed) | 47 of 61 | 8 | 6 |
| Frontend (§3, 13 module rows × 6 steps) | 37 of 78 | 0 | 41 |
| Infrastructure and integration (§4, 14 items) | 10 of 14 | 4 | 0 |

**Due (Sprint 4, 22 – 31 Dec):** PRs open by Mon 28 Dec, joint test with Team 11 by Thu 31 Dec, M2 API contract final
Fri 1 Jan, 18:00. Who does what: `docs/M2-contribution-tracker.md` §3 "Sprint 4".

**Where we are:** on `dev`, the backend has working endpoints for accounts and sessions (#82), profile and avatar (#83),
Premium (#84), events and favourites (#85), and search (#80); bookings, payment, notifications and reviews don't have theirs
yet. Orders and My Bookings (PR #114), Stripe (PR #150), booking outcomes (PR #152) and the notifications core (PR #111) are in
review, and so is the Kafka link to Team 11 (PRs #141, #149 and #151). The frontend has the account, search, booking, payment and Premium pages; the
reviews, events, notifications and admin pages are still to come. Prices are in USD in the seed and on every page; the
partner stub follows with PR #140.

---

## 2. Backend modules

Columns: **Design** (plan doc merged) · **Contract** (in the Internal / External contract) · **Tables** (Flyway
migrations) · **Interface** (`api` interface + dev stub other modules call) · **Code** (endpoints and service logic) ·
**Tests** · **Docker** (runs in the stack, evidence on the card).

| Module (package) | Design | Contract | Tables | Interface | Code | Tests | Docker | Cards |
|---|---|---|---|---|---|---|---|---|
| `account`: register, activate, login, logout, lockout | ✓ #40 | ✓ #59 | ✓ #76 (`country` from #63) | ✓ #71; real `emailOf` in #82 | ✓ #82 (PR #96) | ✓ #82 (199 tests) | ✓ [#82 sessions](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/82#issuecomment-7998383699) | S3 #71 #76 #82 · S4 Google sign-in #128 (draft PR #100), resend activation #82 / #88 (draft PR #159) |
| `account`: profile, avatar | ✓ #40 (addendum #58) | ✓ #59 | ✓ #76 | n/a (no other module calls it; reads go through `AccountApi`, #71) | ✓ #83 (PR #97) | ✓ #83 (234 tests with `dev`) | ✓ [#83 profile and avatar](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/83#issuecomment-8068349793) | S3 #83 · follow-up PR #153 |
| `search`: cities, search, provider rooms | ✓ contract §4 | ✓ #59 (C5, C7 open with Team 11) | ✓ #75 (`city`) | ✓ #72 (`SearchApi`, PP stub); real `timeZoneOf` in #80 | ✓ #80 (PR #110) | ✓ #80 (291 tests with `dev`) | — #80 (evidence to add) | S3 #72 #75 #80 · S4 Kafka client #117 (PR #149) |
| `bookingpayment`: quote, order, Stripe, booking command, My Bookings | ✓ #33 + contract §7 | ✓ #59 | ✓ #75 | ✓ #72 (`BookingPaymentApi`: dev payment stub, 502 fallback outside `dev`) | … #79 (PRs #114, #150), #120 (PR #152), #127 (PR #154) | … (same PRs) | — #79 | S3 #72 #75 #79 · S4 #79 part 2, #120 outcomes, cancel, payouts, #127 |
| `premium`: subscriptions, status | ✓ #34 | ✓ #59 | ✓ #77 | ✓ #73 (`PremiumApi`; dev stub removed in #84) | ✓ #84 (PR #112) | ✓ #84 (217 tests merged with `dev`) | — #84 (evidence to add) | S3 #73 #77 #84 · S4 expiry daily job |
| `eventnotification`: events, favourites, admin events | ✓ #34 | ✓ #59 | ✓ #77 | ✓ #73 (`EventApi`; dev stub removed in #85) | ✓ #85 (PR #113) | ✓ #85 (235 tests with `dev`) | — #85 (evidence to add) | S3 #85 · S4 2-month reminder, event notices over Kafka |
| `eventnotification`: notifications inbox, emails | ✓ #35 | ✓ #59 | ✓ #78 | ✓ #74 (logging stubs; #88 and #42 delete them) | … #88 (PR #111) | … #88 (PR #111) | — #88 | S3 #74 #78 #88 · S4 WebSocket #129 (draft PR #101) |
| `review`: write / edit / delete, my reviews, rating stats | ✓ #36 | ✓ #59 (rating proposals C1 – C3 open) | … #125 (shards) | … #125 | … #125 | … #125 | S4 #125 | S4 #125 review module (draft PR #99), #126 Kafka ratings (draft PR #155) |
| `shared`: errors, Redis, object storage, health, dev user | ✓ #26 | ✓ #59 (shared errors) | ✓ (`country`, #26) | n/a (support code, no `api` package) | ✓ #26 #29 | ✓ #26 | ✓ [#81 stack](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/81#issuecomment-7901091148) · [#29 default profile](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921) | ✓ #26 #29 #81 |

---

## 3. Frontend modules

Rows are the folders in `frontend/src/modules/`. Columns: **Plan** (page plan doc merged) · **Mocks** (MSW handlers) ·
**Pages** (built from the plan) · **Real backend** (calls the CP backend, not mocks) · **Mobile + desktop** ·
**Docker** (runs in the frontend container, evidence on the card).

| Module | Plan | Mocks | Pages | Real backend | Mobile + desktop | Docker | Cards |
|---|---|---|---|---|---|---|---|
| Layout and app shell | ✓ #44 | ✓ #27 (MSW set up) | ✓ #87 | — #87 | — #87 | — #87 (Dockerfile ✓ #81) | S3 #87 |
| `auth`: register, activate, login | ✓ #44 | ✓ #44 (every account flow, Google tickets) | ✓ #87 (cookie + CSRF sessions) | — #87 (#82 merged 23 Dec; `429 AUTH_RATE_LIMITED` handled in #115) | — #87 | — #87 | S3 #87 · S4 Google sign-in #128 (draft PR #100) |
| `profile` | ✓ #44 | ✓ #44 | ✓ #87 | — #87 (#83 merged 24 Dec) | — #87 | — #87 | S3 #87 |
| `search` | ✓ #45 | ✓ #45 | ✓ #89 (on mocks) | S4 #89 (#80 merged 25 Dec) | ✓ #89 | S4 #89 (after #80) | ✓ S3 #89 · S4 real backend |
| `provider`: provider page, room list | ✓ #45 | ✓ #45 | ✓ #89 (on mocks) | S4 #89 (#80 merged 25 Dec) | ✓ #89 | S4 #89 (after #80) | ✓ S3 #89 · S4 real backend, provider name after sign-in |
| `room`: room detail | ✓ #45 | ✓ #45 | ✓ #89 (on mocks) | S4 #89 (#80 merged 25 Dec) | ✓ #89 | S4 #89 (after #80) | ✓ S3 #89 · S4 real backend |
| `booking`: booking step, My Bookings | ✓ #45 | ✓ #45 | ✓ #89 (on mocks) | — #79 (S3 if #79 lands, else S4) | ✓ #89 | S4 #89 (after #79, #80) | ✓ S3 #89 · S4 cancel, outcomes, Write review passes the booking |
| `payment`: booking payment, result page | ✓ #43 | ✓ #43, USD in #123 | ✓ #86 (on mocks), USD in #123 | S4 (mocks until #79 joins; part 1 in PR #114) | — #86 | — #86 | S3 #86 · S4 #123 ✓ (PR #148), real backend #133 |
| `membership`: Premium purchase and status | ✓ #43 | ✓ #43 | ✓ #86, "$100 / year" in #123 | — #86 (#84 merged 23 Dec) | — #86 | — #86 | S3 #86 · S4 #123 ✓ (PR #148) |
| `event`: events list, favourites | ✓ #46 | ✓ #46 (ongoing events fixed, #106) | S4 | S4 (backend #85 in S3) | S4 | S4 | S4 #46 pages |
| `notification`: inbox, live notices | ✓ #46 | ✓ #46 (event notices hidden without Premium, #106) | S4 | S4 (backend #88 in S3) | S4 | S4 | S4 #46 pages, WebSocket |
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
| Dev profile with a fake signed-in user | ✓ | #29 | [Default Docker returned 401 without a session](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921). A separate loopback dev JAR verified the seeded A1 fixture. |
| Seed-data plan | ✓ | #32 | |
| Contracts synced (Internal, External, dictionary) | ✓ | PR #59 | |
| Contract lock 1 (consistency, plain words for Team 11) | … | PR #70 | Minh reviews; then copy to `SharedDocumentation` |
| Kafka topics and message rules with Team 11 | … | #37 (PR #66) | waits for Minh's approval and Team 11's answers |
| Kafka hosting, joint connection test | … | plan ✓ #38 (PR #98) · test #139 | Team 11's broker for the joint test and demo, over LAN; waits for their address, logins and test slot |
| Seed-data loader | ✓ | #30 (PR #107), #122 (PR #143) | USD prices, Team 11's room and package IDs; test data only in `dev`; countries, currencies and cities are a migration, so every profile has them |
| Backend and frontend Dockerfiles | ✓ | #81 (PR #95) | the stack runs the default profile |
| Partner (PP) stub inside the backend | ✓ | #72 (PR #93) | search and booking use it in Sprint 3; on in every profile |
| Partner link over Kafka + fake PP responder | … | #117 (PRs #141, #149, #151) · fake PP #118, #119 (plan ✓ #39) | #141 is the Kafka setup, #149 asks for cities, search, rooms and quotes, #151 sends paid bookings, #152 cancels and reads the outcomes. The stub stays the default |

---

## 5. Requirement coverage (what the rubric checks)

Simplex must work for a pass, Medium is needed for "Good", Ultimo earns the bonus. "BE" and "FE" show the step that
is still open, with its card.

| Feature (SRS) | Simplex | Medium | Ultimo |
|---|---|---|---|
| Registration (CP-REG) | ✓ BE #82, FE #87 · open: the activation email (#88) | ✓ validation in #82 / #87 | S4: Google sign-in (U01, U02) |
| Login and session (CP-LOGIN) | ✓ BE #82, FE #87 | ✓ lockout, logout in #82 | ✓ refresh cookie in #82 · S4: Google sign-in |
| Profile (CP-PROFILE) | ✓ BE #83, FE #87 | ✓ avatar in #83 / #87 | n/a (U01, U02 left out of our scope in M1) |
| Search (CP-SEARCH) | ✓ BE #80, FE #89 · open: the pages on the real backend (#89) | ✓ FE #89, filters and paging in #80 | S4: search over Kafka #117 (PR #149) |
| Booking (CP-BOOK) | ✓ FE #89 · open: BE #79 (PR #114) | n/a (the SRS has only S01, S02) | n/a |
| Payment and money (CP-MONEY) | S4: booking confirmed (S01, needs PP outcomes) | ✓ page #86 on mocks · S4: Stripe payment (M01) in #79 part 2 · S4: cancel and return payouts (M02, M03) | S4: with the partner link |
| Premium (CP-SUB) | ✓ BE #84, FE #86 · S4: Stripe in #79 part 2, expiry email | n/a (the SRS has only S01, S02) | n/a |
| Regional events (CP-EVENT) | ✓ admin events API #85 · S4: admin page | ✓ BE list and favourites #85 · S4: pages (#46), suggestions (M02, M03, need Kafka) | S4: event notices over Kafka, 2-month reminder |
| Reviews and ratings (CP-RATING) | S4: review module (S01 – S04) and pages | S4: subcategories, rating stats (M01 – M03) | S4: shards + rating cache (U01, U02) |
| Notifications (§9) | S4: inbox #88 (PR #111), inbox page #137 | S4: emails in #88 (PR #111) | S4: live notices over WebSocket |

---

## 6. Waiting on someone

- **Team 11** (questions file, `docs/team11-qna-questions-note.md`): answered 21 Dec, our replies written 22 Dec. Still needed: the broker
  address, logins and test slot (#139), three open answers for contract lock 2 (F1 – F3), and their contract draft before Fri 1 Jan.
- **Minh's reviews (25 Dec):** #110 (merged) and #140 approved. Fixes first, then Minh again: #111 and #142 (Nhật Anh), #114, #141, #149, #150 and
  #151 (Tài). Minh also left comments on [#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6508502186), [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6508669463) and [#70](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/70#pullrequestreview-6508745340).
- **Not planned yet:** the admin events page (#134, Sprint 4, no plan).
- **Sprint 4 on purpose:** reviews (Simplex), booking outcomes, cancellation and payouts, event suggestions, live
  notices, Google sign-in: see the contribution tracker §3 "Sprint 4".
