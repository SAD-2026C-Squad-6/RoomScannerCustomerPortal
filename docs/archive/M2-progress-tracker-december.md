# Milestone 2 progress tracker until 31 Dec 2026 (archive)

_The tracker as it was on 1 Jan 2027, before it was shortened. Nothing was changed except the links. The current file is
[`M2-progress-tracker.md`](../M2-progress-tracker.md)._

---

_What is built, module by module, for the backend and the frontend. The contribution tracker
(`docs/M2-contribution-tracker.md`) says **who** did each card; this file says **how far the product has got**.
Updated by Tài at each stand-up and whenever a card reaches Done. Last updated: Fri 1 Jan 2027 (1 Jan: #117, #120, #125, #127, #129, #130, #137 and #161 Done after the full Docker check; #120 booking outcomes, cancelling and money back, PR #152; #127 reviewed stays and the review check, PR #154; #130 live notices in the browser, PRs #171 and #185; #139 Team 11's 20 cities, PR #217; #87 the resend button, PR #195; small ones #218, #219, #220, #221 and #223; 30 Dec: #134 and #145 Done after the small points in PR #214; #205 UX findings on the provider, booking and events pages, PR #216; small leftovers of #80 and #88, PR #215; 29 Dec: #128 evidence for the Google sign-in, PR #211; #203 account table checks, PR #212; #205 first UX findings, PR #213; 28 Dec: #145 phone calling codes, PR #201, and UI review, PR #202; #134 admin events page, PR #194; payment follow-ups, PR #196; look of the Google sign-in messages, PR #200; #133 booking payment pages, Done after PR #183; #128 Google sign-in, PR #100; #117 orders without names in the quote, PR #176; #37 Kafka topics, PR #66; the message after a phone login without a country code, PR #191; #129 live notices, backend, PRs #101 and #190; hotel name after signing in, PR #187; checklist for the joint test, PR #189; release to `main`, PR #186; #145 My bookings in fixed columns, PR #184; #118 and #119, the fake Provider Portal is complete, PRs #181 and #182; resend the activation email, PR #159; 27 Dec: #118 fake Provider Portal part A, PR #180; #136 event reminders, PR #177; #133 payment pages checked on the real backend, PR #178; #145 last pages, PR #174; #125 reviews backend, PR #99; names for the account checks, PR #156; follow-ups #167 and #168; #102 module rules test, PR #142; #145 provider page and page effects, PRs #165 and #166; contract lock 1, PR #70; 26 Dec: #137 reviews, events and notifications pages, PR #162; #144 homepage, PR #147; #145 theme, PR #146; follow-ups #153, #157, #158, #164; #79 part 2, Stripe payments, PR #150; #79 part 1, orders and My Bookings, PR #114; #117 part 1, the Kafka setup, PR #141; #121 USD prices in the partner stub, PR #140; 25 Dec: #80 search backend merged, PR #110; #123 USD payment and Premium pages merged, PR #148; 24 Dec: #83 profile backend, PR #97; #122 USD seed and search pages, PR #143; #85 events and favourites, PR #113; #38 Kafka hosting plan, PR #98; 23 Dec: #82 account + security, PR #96; #84 Premium, PR #112; #87 rate-limit follow-up, PR #115)._

**Legend:** ✓ done (PR merged) · … in progress (branch or open PR) · — not started · **S3** / **S4** / **S5** planned for
that sprint · n/a not needed (the cell says why). Each cell names its card, so a cell changes when its card moves on the board. A step only
gets ✓ when its PR is merged into `dev`; "Docker" only gets ✓ when the card has Docker evidence.

---

## 1. At a glance

| Area | Steps done | In progress | Not started |
|---|---|---|---|
| Backend (§2, 9 module rows × 7 steps; 2 not needed) | 57 of 61 | 4 | 0 |
| Frontend (§3, 13 module rows × 6 steps) | 66 of 78 | 5 | 7 |
| Infrastructure and integration (§4, 15 items) | 12 of 15 | 3 | 0 |

**Due (Sprint 5, 1 – 6 Jan):** own work finished by Mon 4 Jan, code freeze Wed 6 Jan, lab test Fri 8 Jan. The M2 API contract is final (1 Jan). Left from
Sprint 4: #132, #87 and the joint test with Team 11 (#139). Who does what: `docs/M2-contribution-tracker.md` §3 "Sprint 5".

**Where we are:** on `dev`, and since 28 Dec also on `main` (PR #186), the backend has working endpoints for accounts and sessions (#82), profile and avatar (#83),
Premium (#84), events and favourites (#85), search (#80), orders and My Bookings (#79 part 1), Stripe payments (#79 part 2),
notifications and emails (#88) and reviews (#125, only with the `reviews` profile). Booking outcomes, cancelling and money back (#120) and live notices in the browser (#130)
are in since 1 Jan. Search, quotes and paid bookings can go to Team 11 over Kafka (#117, off by default). The frontend has the homepage (#144) and the account, search, booking, payment and Premium pages, all in
the new ivory and gold theme (#145), and the reviews, events and notifications pages (#137). All of them run on the real backend in Docker (27 Dec; writing a new review since 1 Jan). The admin page is on `dev` too (PRs #194 and #214). Prices are in USD in the seed, on every page
and in the partner stub (#121).

---

## 2. Backend modules

Columns: **Design** (plan doc merged) · **Contract** (in the Internal / External contract) · **Tables** (Flyway
migrations) · **Interface** (`api` interface + dev stub other modules call) · **Code** (endpoints and service logic) ·
**Tests** · **Docker** (runs in the stack, evidence on the card).

| Module (package) | Design | Contract | Tables | Interface | Code | Tests | Docker | Cards |
|---|---|---|---|---|---|---|---|---|
| `account`: register, activate, login, logout, lockout | ✓ #40 | ✓ #59 | ✓ #76 (`country` from #63) | ✓ #71; real `emailOf` in #82 | ✓ #82 (PR #96) | ✓ #82 (199 tests) | ✓ [#82 sessions](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/82#issuecomment-7998383699) | S3 #71 #76 #82 · S4 Google sign-in #128 (code ✓ [PR #100](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/100) merged 28 Dec, [local redirect and simulated cancellation](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8143571570) checked. [Real Google registration and returning sign-ins](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) passed in local Docker on 28 Dec), resend activation #82 / #88 ✓ (PR #159; off by default, the button ✓ PR #195, 1 Jan) |
| `account`: profile, avatar | ✓ #40 (addendum #58) | ✓ #59 | ✓ #76 | n/a (no other module calls it; reads go through `AccountApi`, #71) | ✓ #83 (PR #97) | ✓ #83 (234 tests with `dev`) | ✓ [#83 profile and avatar](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/83#issuecomment-8068349793) | S3 #83 · PR #153 merged 26 Dec, PR #167 merged 27 Dec |
| `search`: cities, search, provider rooms | ✓ contract §4 | ✓ #59 | ✓ #75 (`city`) | ✓ #72 (`SearchApi`, PP stub); real `timeZoneOf` in #80 | ✓ #80 (PR #110) | ✓ #80 (291 tests with `dev`) | ✓ [#80](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/80#issuecomment-8115318304) · [#80 partner silent](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/80#issuecomment-8119275693) | S3 #72 #75 #80 · S4 Kafka client #117 (PR #149) |
| `bookingpayment`: quote, order, Stripe, booking command, My Bookings | ✓ #33 + contract §7 | ✓ #59 | ✓ #75 | ✓ #72 (`BookingPaymentApi`: dev payment stub, 502 fallback outside `dev`) | ✓ #79 (PRs #114 ✓, #150 ✓), #120 (PR #152 ✓), #127 (PR #154 ✓) | ✓ (1,331 tests on `dev`, 1 Jan) | ✓ [#79 orders and Stripe](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/79#issuecomment-8119275556) · outcomes and cancelling [#120](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/120#issuecomment-8278506396), reviewed stays [#127](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/127#issuecomment-8278503790) (1 Jan) | S3 #72 #75 #79 · S4 #79 part 2, #120 outcomes, cancel, payouts, #127 |
| `premium`: subscriptions, status | ✓ #34 | ✓ #59 | ✓ #77 | ✓ #73 (`PremiumApi`; dev stub removed in #84) | ✓ #84 (PR #112) | ✓ #84 (217 tests merged with `dev`) | ✓ [#84](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/84#issuecomment-8119277803) | S3 #73 #77 #84 · S4 #124 ended-membership notice, every hour ✓ (PR #179) |
| `eventnotification`: events, favourites, admin events | ✓ #34 | ✓ #59 | ✓ #77 | ✓ #73 (`EventApi`; dev stub removed in #85) | ✓ #85 (PR #113) | ✓ #85 (235 tests with `dev`) | ✓ [#85](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/85#issuecomment-8119277887) | S3 #85 · S4 2-month reminder #136 ✓ (PR #177), event notices over Kafka |
| `eventnotification`: notifications inbox, emails | ✓ #35 | ✓ #59 | ✓ #78 | ✓ #74 (stubs replaced in #88) | ✓ #88 (PR #111) | ✓ #88 (601 tests with `dev`) | ✓ [#88 inbox and two real emails](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/88#issuecomment-8117520803) | S3 #74 #78 #88 · S4 WebSocket #129 ✓ ([PR #101](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/101), merged 28 Dec; [Docker login and logout on dev](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/129#issuecomment-8142677033), booking to browser with #152 and #185, follow-up tests in PR #190) |
| `review`: write / edit / delete, my reviews, rating stats | ✓ #36 | ✓ #59 (rating rules agreed with Team 11, 28 Dec) | ✓ #125 (two shards) | ✓ #125 (`BookingReviewReadApi`, `RatingReadApi`) | ✓ #125 (PR #99) | ✓ #125 (578 tests with `dev`) | ✓ [#125 both shards, cache, edits and archive](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8115588160) · a new review [#125](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8278506552) and My Bookings [#127](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/127#issuecomment-8278503790) (1 Jan) | S4 #125 (PR #99, follow-up #175) · #126 Kafka ratings ✓ (PR #155) |
| `shared`: errors, Redis, object storage, health, dev user | ✓ #26 | ✓ #59 (shared errors) | ✓ (`country`, #26) | n/a (support code, no `api` package) | ✓ #26 #29 | ✓ #26 | ✓ [#81 stack](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/81#issuecomment-7901091148) · [#29 default profile](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921) | ✓ #26 #29 #81 |

---

## 3. Frontend modules

Rows are the folders in `frontend/src/modules/`. Columns: **Plan** (page plan doc merged) · **Mocks** (MSW handlers) ·
**Pages** (built from the plan) · **Real backend** (calls the CP backend, not mocks) · **Mobile + desktop** ·
**Docker** (runs in the frontend container, evidence on the card).

| Module | Plan | Mocks | Pages | Real backend | Mobile + desktop | Docker | Cards |
|---|---|---|---|---|---|---|---|
| Layout and app shell | ✓ #44 | ✓ #27 (MSW set up) | ✓ #87 | ✓ #87 | ✓ #87 | … [#87](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/87#issuecomment-8119363088); the phone login message is fixed (PR #191) | S3 #87 · S4 theme and polish #145 ✓ (PRs #146, #165, #166, #174, #184, #201, #202, #214), homepage #144 ✓ (PR #147) |
| `auth`: register, activate, login | ✓ #44 | ✓ #44 (every account flow, Google tickets) | ✓ #87 (cookie + CSRF sessions) | ✓ #87 (register, activate, sign in, lock; phone login message ✓ PR #191) | ✓ #87 | … [#87](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/87#issuecomment-8119363088); [Google registration and returning sign-ins](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) passed in local Docker on 28 Dec. Resend button ✓ (PR #195, 1 Jan) | S3 #87 · S4 Google sign-in #128 (code ✓ [PR #100](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/100) merged 28 Dec, Docker evidence read by Tài 29 Dec) |
| `profile` | ✓ #44 | ✓ #44 | ✓ #87 | ✓ #87 | ✓ #87 | ✓ [#87](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/87#issuecomment-8119363088) | S3 #87 |
| `search` | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) | ✓ S3 #89 |
| `provider`: provider page, room list | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) | ✓ S3 #89 · S4 provider name after sign-in |
| `room`: room detail | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) | ✓ S3 #89 |
| `booking`: booking step, My Bookings | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 (cancelling ✓ 1 Jan) | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) (cancelling [#120](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/120#issuecomment-8278506396), 1 Jan) | ✓ S3 #89 · S4 cancellation status ✓ (PR #172), Write review passes the booking ✓ (PR #162), outcomes ✓ (PR #152) |
| `payment`: booking payment, result page | ✓ #43 | ✓ #43, USD in #123 | ✓ #86 (on mocks), USD in #123 | ✓ #133 (PR #178), also on Stripe's real test page | — #86 | ✓ [#133](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/133#issuecomment-8126751765) (paid, declined, expired) | S3 #86 · S4 #123 ✓ (PR #148), real backend #133 ✓; the page after the back arrow on Stripe ✓ (PR #183, 28 Dec) |
| `membership`: Premium purchase and status | ✓ #43 | ✓ #43 | ✓ #86, "$100 / year" in #123 | ✓ #86 | ✓ #86 | ✓ [#86](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/86#issuecomment-8119278001) | S3 #86 · S4 #123 ✓ (PR #148) |
| `event`: events list, favourites | ✓ #46 | ✓ #46 (ongoing events fixed, #106) | ✓ #137 (PR #162) | ✓ #137 | ✓ #137 | ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8117521208) | S4 #137 ✓ (PR #162) |
| `notification`: inbox, live notices | ✓ #46 | ✓ #46 (event notices hidden without Premium, #106) | ✓ #137 (PR #162) | ✓ #137, live notices ✓ #130 | ✓ #137 | ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8117521208) | S4 #137 ✓ (PR #162) · WebSocket #130 ✓ (PRs #171 and #185, merged 1 Jan; Docker [#130](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/130#issuecomment-8278508617)) |
| `rating`: write review, my reviews, hotel ratings | ✓ #46 | ✓ #46 | ✓ #137 (PR #162) | ✓ #137 (a new review too, 1 Jan) | ✓ #137 | ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8119363608) (a new review [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8278508630), 1 Jan) | S4 #137 ✓ (PR #162) |
| `admin`: admin events page | — (no plan) | ✓ #134 | ✓ #134 (PR #194) | ✓ #134 (backend #85) | ✓ #134 | ✓ [#134](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/134#issuecomment-8146779342) | S4 #134 ✓ ([PR #194](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/194), 28 Dec; its small points in [PR #214](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/214), 30 Dec) |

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
| Contract lock 1 (consistency, plain words for Team 11) | ✓ | PR #70 | merged 27 Dec, and so are lock 2 (#116) and the clean-up (#163); copied to `SharedDocumentation` on 29 Dec, 30 Dec and 1 Jan |
| Module rules checked by a test in every build | ✓ | #102 (PR #142) | five rules of `docs/team-rules.md` §2, seven tests; Docker check ✓ [#102](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/102#issuecomment-8106115770) |
| Kafka topics and message rules with Team 11 | ✓ | #37 (PR #66) | merged 28 Dec, with Team 11's answers: `docs/plans/infra/37-kafka-topics-freeze.md` |
| Kafka hosting, joint connection test | … | plan ✓ #38 (PR #98) · test #139, checklist ✓ (PR #189) | Team 11's broker for the joint test and demo, over Tailscale; waits for their address, logins and test slot |
| Seed-data loader | ✓ | #30 (PR #107), #122 (PR #143), #138 reviews (PR #173) | USD prices, Team 11's room and package IDs; test data only in `dev` and `test-data`; 35 test reviews on both shards with the `reviews` profile; countries, currencies and cities are a migration, so every profile has them |
| Backend and frontend Dockerfiles | ✓ | #81 (PR #95) | the stack runs the default profile |
| One command for the full stack, with test data | ✓ | #161 (PR #169) | for the joint test and the demo; merged 27 Dec, first check ✓ [#161](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/161#issuecomment-8119363719), the full one ✓ [#161](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/161#issuecomment-8278510529) (1 Jan). Guide: `docs/setup/full-stack.md` |
| Partner (PP) stub inside the backend | ✓ | #72 (PR #93), #121 (PR #140) | search and booking use it in Sprint 3; on in every profile |
| Partner link over Kafka + fake PP responder | … | #117 (PRs #141, #149, #151, #170, #176) · fake PP ✓ #118 (PRs #180, #181), #119 (PR #182) (plan ✓ #39) | #141 is the Kafka setup (✓ on `dev`, 26 Dec), #149 asks for cities, search, rooms and quotes, #151 sends paid bookings, #170 is a small fix in the reader (all ✓ on `dev`, 27 Dec). The fake PP answers every request and sends its own messages (✓ 28 Dec, Docker evidence on [#118](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/118#issuecomment-8128489336) and [#119](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/119#issuecomment-8128489809)). #176 lets an order work when the quote has no names (✓ 28 Dec). #152 cancels and reads the outcomes (✓ 1 Jan). Docker evidence of the whole link with the fake PP: [#117](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/117#issuecomment-8278506383) (1 Jan). In review: #192 sends the event requests (#132). The stub stays the default |

---

## 5. Requirement coverage (what the rubric checks)

Simplex must work for a pass, Medium is needed for "Good", Ultimo earns the bonus. "BE" and "FE" show the step that
is still open, with its card.

| Feature (SRS) | Simplex | Medium | Ultimo |
|---|---|---|---|
| Registration (CP-REG) | ✓ BE #82, FE #87, new activation email ✓ (PR #159), its button ✓ (PR #195) · open: one real activation email in Mailtrap | ✓ validation in #82 / #87 | ✓ Google sign-in #128 (U01, U02; PR #100) |
| Login and session (CP-LOGIN) | ✓ BE #82, FE #87 | ✓ lockout, logout in #82 | ✓ refresh cookie in #82, Google sign-in #128 |
| Profile (CP-PROFILE) | ✓ BE #83, FE #87 | ✓ avatar in #83 / #87 | n/a (U01, U02 left out of our scope in M1) |
| Search (CP-SEARCH) | ✓ BE #80, FE #89 | ✓ FE #89, filters and paging in #80 | ✓ search over Kafka #117 (PR #149); with Team 11 itself: #139 |
| Booking (CP-BOOK) | ✓ FE #89, BE #79 (PR #114) | n/a (the SRS has only S01, S02) | n/a |
| Payment and money (CP-MONEY) | ✓ booking confirmed (S01) #120 (PR #152) | ✓ Stripe payment (M01): BE PR #150, page #133 (PR #178) · ✓ cancel and return payouts (M02, M03) #120 (PR #152) | ✓ over Kafka with the fake PP (1 Jan); with Team 11 itself: #139 |
| Premium (CP-SUB) | ✓ BE #84, FE #86 · Stripe: BE ✓ (PR #150) · notice and email when it ends ✓ #124 (PR #179) | n/a (the SRS has only S01, S02) | n/a |
| Regional events (CP-EVENT) | ✓ admin events API #85 · admin page ✓ #134 (PR #194) | ✓ BE list and favourites #85, FE #137 · open: suggestions (M02, M03) #132 | 2-month reminder ✓ #136 (PR #177; sends once #132 is there) · S4: event notices over Kafka #132 (PR #192, in review) |
| Reviews and ratings (CP-RATING) | ✓ BE #125, FE #137 · a new review ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8278508630) (1 Jan) | ✓ BE #125: subcategories, rating stats (M01 – M03); over Kafka: ✓ #126 (PR #155) | ✓ #125: shards + rating cache (U01, U02) |
| Notifications (§9) | FE ✓ #137 · inbox ✓ #88 (PR #111) | emails ✓ #88 (PR #111), two real ones arrived in Mailtrap | ✓ live notices over WebSocket #129, #130 (1 Jan) |

---

## 6. Waiting on someone

- **Team 11** (everything agreed: `docs/team11-agreements.md`; open points in its part 10): answered 21 Dec and, for their Catalogue side, 28 Dec; their Booking side agreed to "no REST" on 30 Dec. **Everything we still
  need from them is in one list:** [part 10](../team11-agreements.md#10-still-open). Most urgent: access to their Tailscale network, the broker address and our login (#139), and their current contract.
- **Minh (27 Dec):** approved #111, #116, #163, #149, #151, #169 and #170, all merged. **28 Dec: Minh checked #176, #152, #154, #66, #171 and #185 again.** #176 and #66 are merged. **In the evening Minh looked at all six open PRs,** and Tài fixed the one point on #152 the same evening. Minh confirmed it and found one more case, a zero character in the message, which Tài fixed on 29 Dec. **29 Dec:** Minh confirmed that too and found one new point in each PR, both fixed by Tài. **30 Dec:** two more small points in #152 and one in #154, fixed by Tài the same day and confirmed by Minh, with one new point in each PR, fixed the same evening and confirmed that night. **31 Dec:** Tài fixed one more rare case in each. Minh verified both fixes and approved #152 and #154. Minh agrees with the Sprint 5 plan, and Minh's PRs #211 (Google sign-in evidence), #212 (account table checks) and #213 (first UX findings) are merged. Minh also approved #215 and #216 (merged 30 Dec). Minh approved #171 and #185 on 30 Dec and approved #171 again after Tài’s fix on 31 Dec. All four are merged since 1 Jan, and so are Minh's #218 and #219. Minh approved #195 (merged 1 Jan); #197 is with Edward.
- **Tài's lead check (27 Dec):** #142, #160, #165 and #166 are merged too, and so are #167, #168, #99, #156, #155, #173, #174, #175, #177, #178, #179, #180 and #172. #159, #181, #182, #184, #187, #188, #189, #101, #193, #66, #176, #100, #191, #183, #190, #198, #194, #196, #200, #199, #202 and #201 followed on 28 Dec, and #214, #215 and #216 on 30 Dec.
- **Edward (1 Jan):** approved #217 (merged), and #220 (ratings) and #221 (payment key) are merged. Next: #197 with `dev` merged in, Tài's one point on #192 (event notices), the findings of #204 and #135.
- **Left from Sprint 4:** event suggestions (#132, PR #192) and the joint test (#139): see the contribution tracker §3 "Sprint 4".
