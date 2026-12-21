# Team notes

Things to **do** that don't fit a single card: follow-ups from reviews and meetings, and who is waiting on whom.
The rules and decisions that stay true are in **`docs/team-rules.md`**; this file only holds what still has to happen.
Reorganised on 16 Dec 2026: the old dated notes were sorted into the rules file, the lists below and **Done**.

**How to use this file**
- **Start at "Who does what now".** Each line says who, what, and the section with the details.
- Add a new item under its topic, and add a line for the person in the table. Each item says **who**, **what** and **why**
  (card, PR or doc). If it needs real work, also make a card on the board.
- When you've done your part, tick it `[x]`. When a whole topic is finished, move it to **Done** with the date.
- A new rule or decision goes into `docs/team-rules.md`, not here.

**Last updated:** 16 Dec 2026

---

## Who does what now

| Who | What | Details |
|---|---|---|
| **Ngọc Tài** | Follow up Team 11's answers to the questions file (sent 16 Dec, asked by Mon 21); record them and update the plans | [Team 11](#team-11-and-kafka) |
| | After PR #70 merges: copy the five contract and agreement files to `SharedDocumentation`; contract lock 2 once Team 11 answers (by Fri 1 Jan) | [Contracts](#api-contract-lock) |
| | Open the `dev` → `main` PR with a teammate (overdue since 14 Dec); you approve | [Sprint housekeeping](#sprint-housekeeping) |
| | Minutes: sprint review + retro (card #13), Sprint 3 planning, stand-ups (card #2) | [Sprint housekeeping](#sprint-housekeeping) |
| | Diagram updates (ERD, BE container, FE components, live notification path) | [Diagrams](#diagram-updates-tài) |
| | Local clean-up: remove the work folders `RSCP-33`, `-34`, `-35`, `-39`, `-43`, `-44`, `-56`, `-72`, `-90`, `-91`, `-94`, `-95` (merged); `-37`, `-70`, `-75`, `-96`, `-97`, `-104`, `-105` after their PRs merge; delete merged branches after the sprint | [Sprint housekeeping](#sprint-housekeeping) |
| | Reply to Nhật Anh on his module-boundary findings (#74 goes ahead, #102, no Java Modules) | [Code notes](#code-notes) |
| | Review PR #107 (#30 seed loader) and answer its 4 questions | [Seed and dev user](#seed-and-dev-user) |
| **Kiếm Minh** | Review PR #66 (Kafka freeze, #37) and PR #70 (contract lock 1) | [Team 11](#team-11-and-kafka), [Contracts](#api-contract-lock) |
| | #38: fill §8 of the hosting plan when Team 11 answers; agree a joint connection test date (the Mon 21 test is off) | [Team 11](#team-11-and-kafka) |
| | Real `AccountApi.emailOf` is in PR #96 (`IdentityQueries`); still remove the dev stub's `emailOf` so dev uses it too. Then: rebase #96 after #74 (PR #104) merges (#95 is in), mark it ready | [Code notes](#code-notes) |
| | Review PR #103 (#75 files: `shared_reference`, `bookingpayment_orders`, `bookingpayment_payments`); Nhật Anh reviews the #77 files | [Seed and dev user](#seed-and-dev-user) |
| | Sprint 4: the 5 small points from the PR #91 review (dictionary lines, renewal order, extra tests, named checks); pin the nginx image (PR #95 review) | [Code notes](#code-notes), [Open design PRs](#open-design-prs) |
| | #29 (Staging): Docker evidence; small follow-up PR only if the seed and the dev user don't line up | [Seed and dev user](#seed-and-dev-user) |
| **Edward** | Code of the Premium & events module (#73, #84, #85): `BookingPaymentApi` is on `dev` now (#93), take it as a normal constructor parameter | [Code notes](#code-notes) |
| **Nhật Anh** | #30 seed loader: PR #107 open, merges after #103 and #105; Tài answers its 4 questions | [Seed and dev user](#seed-and-dev-user) |
| | #88: merge only after Minh's real `AccountApi.emailOf` is on `dev` (or take it through `ObjectProvider`) | [Code notes](#code-notes) |
| | Sprint 4, from the PR #94 review: the provider name after signing in (§7 Q3); **Write review** must say which booking (#46); reset `hasChanged` when All reviews closes | [Open design PRs](#open-design-prs) |
| **Everyone** | Backend reviews: check the five module rules in `docs/team-rules.md` §2 by hand until #102 merges | [Code notes](#code-notes) |
| | Read `docs/team-rules.md` once; keep your own cells in `docs/M2-progress-tracker.md` up to date when your card moves | [rules](team-rules.md) |

---

## Team 11 and Kafka

**Why:** Team 11 told us in chat (13 – 15 Dec) that there is **no shared broker during development**: each team runs its own
Kafka in Docker, and we connect to theirs only at the demo. So the broker date (Fri 18) and the Mon 21 connection test are
off. Sprint 3 is not affected (it uses the PP stub); the Kafka link from 22 Dec is built on a local broker with the fake PP.
Everything we ask Team 11 is in `docs/team11-qna-questions-note.md`; that one file is what we send.

- [x] **Tài:** questions file and a short chat message sent (16 Dec), answers asked by **Mon 21 Dec**.
- [ ] **Tài:** record Team 11's answers in the file; then finish PR #66 (#37 §12) and the hosting record (#38 §8).
  A1 is answered: we connect over LAN. Most urgent now: a joint test date (A4) and the login method (A2).
- [ ] **Minh:** approve PR #66 (his review comments were answered in `c151c16` and the commits after it).
- [ ] **Minh (#38):** once Team 11 answers, fill §8 of `docs/infra/38-kafka-hosting-plan.md` (docs commit to `dev`), then
  card #38 can move on.
- Still open with Team 11, tracked in the questions file: who writes and reads each of the 7 topics (A6), message keys (A7),
  the reply to `event.favorited` (A9), repeats and resends (A10, A11), the REST credential (C4), base URLs (D1).

## API contract lock

**Why:** the M2 API contract goes into the squad repo by **Fri 1 Jan, 18:00** (Sprint 4 row "M2 API contract final"), and
anything written for Team 11 uses plain words. **Lock 1** is PR #70: consistency fixes, the internal decision codes
(29 places in the External contract) replaced by the rule in words, open items marked, and the Agreement's "Updated"
line extended (13 Dec paging, the open list).

- [ ] **Minh:** review PR #70 (checks the three new names: `502 PARTNER_UNAVAILABLE`, `403 FORBIDDEN`, `cancellationStatus`).
- [ ] **Tài:** after #70 merges, copy `Team12_API_Contract_External.md`, `…_Internal.md`, `…_Endpoints.md`,
  `CP-PP-Agreement.md` and `PP-agreement-notes.md` into `SharedDocumentation/API Contract/Team12/`.
- [ ] **Lock 2 (Tài + Minh):** when Team 11 answers, add their answers (the `event.notification` reply, topic permissions,
  duplicate and retry rules from #37, rating proposals, base URLs), then freeze. Nothing new after that except a Team 11
  answer.

## Open design PRs

- [ ] **Nhật Anh (Sprint 4, from the PR #94 review):** (1) after signing in from a provider page the title says
  "Accommodation provider": carry the name through the login (§7 Q3); (2) **Write review** on My Bookings opens
  `/reviews` without saying which booking: pass the booking (with the #46 reviews page); (3) "The reviews have changed"
  stays visible after All reviews is closed and reopened: reset `hasChanged` on close (Edward's PR #94 review).
- [ ] **Card #89 (Staging):** Deployment moves to Sprint 4, after #80 (Docker runs without mocks; search, rooms and
  booking need #79 and #80).
- [ ] **Minh (Sprint 4, from the PR #95 review):** pin the nginx image (`nginx:stable-alpine` floats; `resolve` in
  `nginx.conf` needs ≥ 1.27.3). Edward suggests `nginx:1.30-alpine`.
- [ ] **Everyone with a card in Staging:** #81 is merged, so Docker evidence can be added now, following the 20 Dec rule
  in `docs/team-rules.md` (stack healthy, the card's migrations applied, what works without signing in).

## Seed and dev user

- [ ] **PR #103 (#75 + #77 migrations, opened 20 Dec):** one PR because `payment_attempt` points at
  `premium_subscription`. Minh reviews the #75 files, Nhật Anh the #77 files (`premium_subscription`, `events`). Once
  merged, #105 (#78) and #107 (#30) follow; Docker evidence can be added then (#81 is merged).
- [ ] **PR #107 (#30 seed loader, Nhật Anh; Tài reviews):** opened 20 Dec, built on #105, so it merges after #103 and
  #105. Loads the #32 seed in the `dev` profile only (138 tests pass). **Tài answers 4 questions:** (1) is a local `dev`
  run on an empty Docker database enough as evidence (the 20 Dec team rule says yes); (2) should countries, currencies
  and cities move to a normal migration later; (3) `room_snapshot` field names `providerName`, `roomName`, `roomType`,
  `images` for #79; (4) seed bookings B2 – B4 are unfinished on purpose, so the resend job must work from
  `kafka_request`.
  Tài's first review 21 Dec: 163 tests pass merged with `dev`; the seed matches the #32 plan and the #39 fake PP data.
  **Fix before merge:** countries, currencies and cities load only in `dev`, so in Docker and every other profile the
  lists are empty and registration (#82) can't work: move them into a normal `V…` migration.
- [ ] **Tài (#79, Sprint 4 partner link):** the resend job reads only `kafka_request`, never the order or command status;
  the seed leaves B2 – B4 unfinished on purpose (#32 plan, PR #107).
- [ ] **Everyone, before the demo and each `dev` run used as evidence:** `docker compose down -v`, then start
  again. Seed dates are set at loading time, and changing a seed file doesn't update rows that are already there.
- [ ] **Minh (#29):** PR #67 is merged but the card stays in Staging. When the seed loader lands, if the two sides don't
  line up (A1 id and email, the active and activated conditions, the route lists), #29 gets a small follow-up PR before it
  moves to Deployment; the seed only changes if the #32 plan is wrong. The dev filter only wraps the request
  (`getUserPrincipal`), because Spring Security isn't on the classpath yet: card #82 replaces it when Security arrives.
- [ ] **Minh:** Docker evidence on card #29 (#81 is merged, so it can be added now).

## Code notes

- [ ] **Edward (#84):** Premium takes `BookingPaymentApi` normally (#33 §5.1); it is on `dev` since PR #93 (dev payment
  stub, `502 PAYMENT_GATEWAY_UNAVAILABLE` fallback in other profiles), and the payment side takes `PremiumApi` through
  `ObjectProvider`. Delete `DevPremiumStub` and `DevEventStub` in the same PR (or there are
  two beans), test the `starts_at` / `ends_at` boundary, and pick up the 4 small points from the PR #92 review (a comment
  that the stubs ignore `cp.dev-customer.enabled` on purpose, a README line, `at` ignored, a parameterized profile test).
- [ ] **Tài (Sprint 4):** the daily Premium-expiry job (`claimExpiredPeriods` → `notifyPremiumExpired` →
  `markExpiryNotified`).
- [ ] **Module rules check (#102, Sprint 4 day 1):** Nhật Anh's findings (19 Dec) showed the module rules were checked
  only by reviewers. Decided 20 Dec: an ArchUnit test (option A), repositories stay in `repository/`; rules in
  `docs/team-rules.md` §2. Proposed for Nhật Anh, confirm at Sprint 4 planning. PRs #90, #91 and #93 are merged, so it can start.
  Until it merges, **every backend reviewer checks the five rules by hand.**
  **No Java Modules (decided by Tài, 20 Dec):** the automatic check is enough for Common Requirements §5.2, which asks
  for enforcement but names no tool; we don't add `module-info.java` or split the backend into Maven modules.
- [ ] **Tài:** reply to Nhật Anh on his module-boundary findings: #74 goes ahead unchanged, option A with card #102
  (can he take it?), repositories stay in `repository/`, no Java Modules.
- [ ] **Minh, before #88 merges (from the PR #90 review, 20 Dec):** `AccountApi` exists only under the dev fixture, so
  once notifications (#88) injects it the app won't start in any other profile, including the default context test in
  CI. Add the real `emailOf` (reads `account.email_normalized` for the customer, every profile) in a small follow-up or
  in #96, and remove `emailOf` from `SeededCustomerLookup` in the same change (or dev gets two beans). This also gives
  A2 (the seeded Premium customer with the event favourites) an email in dev.
- [ ] **Nhật Anh (#88):** don't merge #88 before that real `emailOf` is on `dev`; if it's late, take `AccountApi`
  through `ObjectProvider` and treat a missing bean as "no address".
- [ ] **Minh (Sprint 4, from the PR #91 review, 20 Dec):** five small points on the account tables; none blocked the
  merge, so they must not get lost:
  1. Data dictionary §4: one line saying no foreign key has `ON DELETE`, so an account is deleted only after its
     customer, tokens and Google link (the Sprint 4 cleanup of unfinished registrations deletes children first).
  2. Token renewal order: revoke the old refresh token, then insert the new one, then link them (inserting first hits
     `uq_refresh_token_live_family`, error 23505). A comment next to the rotation columns, and a test in #82.
  3. Tests to add (in #82 or a follow-up): `replaced_by_id` set while `revoked_at` is NULL, a token replacing itself, a
     second `sso_identity` for one account, a non-GOOGLE provider, a wrong-length refresh digest.
  4. Data dictionary §4: list the stricter checks and the `uq_refresh_token_live_family` index under `refresh_token`.
  5. Small: name the CHECK constraints, so #82 can map 23514 errors to error codes.
- [ ] **PR #104 (#74, Nhật Anh; Minh reviews):** opened 20 Dec, the #74 commits on their own. Tài's lead check: 63
  tests pass merged with `dev`, the interfaces match #35 §4 – §6, no conflict with #93, #95 or #103. Waiting for
  Minh's approval (#95 is merged). Then #96 and #97 follow.
- [ ] **PR #105 (#78, Nhật Anh; Minh reviews):** opened 20 Dec, built on PR #103, so it merges right after #103.
  Tài's lead check: 125 tests pass merged with `dev` (24 for these tables), columns, values and rules match dictionary
  §8, slot `V202612181400` is the last one as planned. Docker evidence (empty database, second start changes nothing)
  once #103 is in (#95 is merged).
- [ ] **Nhật Anh (#88, Sprint 4):** the unread count and "mark all read" will read `channel = 'IN_APP' AND read_at IS
  NULL` per customer; add a partial index for it in #88's own migration if the query plan needs it.
- [ ] **Nhật Anh (#88) and whoever builds #42:** the #74 stubs run in **every** profile with no switch, so the real
  classes must delete them in the same PR or the app finds two beans and won't start: #88 deletes `NotificationApiStub`
  and `LoggingEmailSender` (Mailtrap), #42 deletes `NotificationLoggingPusher`. `NotificationPushEligibility` has no bean
  yet: add it in #88 before anything injects it (Minh's note on card #74).
- [ ] **PR #96 (#82, Minh; Tài reviews backend + security, Edward the frontend side):** still a draft that carries
  Nhật Anh's unmerged #74 commits (#95 is on `dev` now). Merge order: #95 ✓ (21 Dec) → the #74 PR (#104, waits for Minh's
  approval) → Minh rebases #96 on `dev`, marks it ready → review → merge. Tài's first review 20 Dec: 78 tests
  pass merged with `dev`; it also brings the real `AccountApi.emailOf` (`IdentityQueries`), which unblocks #88.
- [ ] **Tài (contract lock 2):** add the three error codes #96 uses that the Internal contract doesn't list:
  `503 REFRESH_OUTCOME_UNKNOWN`, `403 FORBIDDEN`, `DEV_CUSTOMER_UNAVAILABLE` (dev only).
- [ ] **Sprint 4 (Minh with #88, Nhật Anh):** "resend activation email". If the email fails after registration, the
  account stays pending and a new try gets `409 DUPLICATE_EMAIL`, so the customer is stuck for 24 h. Needs an endpoint
  (or retry in #88's delivery) and a line in the contract.
- [ ] **Sprint 4 (Minh), if not fixed in #96:** a per-source limit on `/auth/register`, `/auth/activate` and
  `/auth/refresh` (only login is limited; each register runs Argon2 and sends an email).
- [ ] **PR #97 (#83, Minh; Tài reviews backend, Edward the frontend side):** draft stacked on #96; merges right after
  it. Tài's first review 20 Dec: 88 tests pass merged with `dev`; every card #83 item is covered.
- [ ] **Edward (#87):** the avatar upload must send a real file name ending in `.jpg`, `.jpeg` or `.png`
  (`formData.append('file', file, 'avatar.jpg')`). The backend checks that the name matches the bytes, so a cropped
  canvas blob sent as plain `blob` gets `415`.
- [ ] **Sprint 4 (Minh), if not fixed in #97:** limit how many avatars are decoded at once (one 16-megapixel image is
  about 64 MB in memory; a few at the same moment can exhaust the heap), or lower the pixel limit with a contract note.
- [ ] **PR #108 (#87, Edward; Nhật Anh reviews, Tài lead check):** opened 20 Dec, merges before #109 (both edit
  `shared/ui/index.js`: whoever merges second keeps both lines). Tài's lead check 21 Dec: 248 tests, lint and build pass
  merged with `dev`; session handling matches #96 (token only in memory, one shared refresh, `REFRESH_OUTCOME_UNKNOWN`
  ends the session, sign-out clears every customer store). **Fix before merge (Nhật Anh raises it, Edward fixes it):** `refreshNow`
  (`session.js`) and the sign-out refresh call bare `axios`, so a refresh refused with `403 CSRF_INVALID` signs the
  customer out instead of loading a fresh CSRF cookie and trying once more, as `httpClient.js` does.
- [ ] **Edward (Sprint 4, from the PR #108 review):** tests for `RequireAdmin` and the restoring / failed states of
  `RequireSignedIn`, a refresh refused with `CSRF_INVALID`, `useAvatarUpload` and the file-name fallback, `useRegister`,
  and the reset of the real stores on a session change; a signed-in customer opening `/login`; a comment that cookies
  and CSRF only work while `VITE_API_BASE_URL` is the same-origin `/api`.
- [ ] **PR #109 (#86, Edward; Nhật Anh reviews, Tài lead check):** merges after #108. Tài's lead check 21 Dec: 234
  tests, lint and build pass merged with `dev`; it follows #33 and the #43 plan (polling with a limit, same
  Idempotency-Key on retries, the Stripe return is never proof). `premiumPurchaseStore` accepted as the sixth global
  store (in `docs/team-rules.md`). **Edward:** add it and the "unknown" result state to §2.4 of
  `payment-premium-pages.md`. **Fix after #108 merges (Nhật Anh raises it, Edward fixes it):** the store and the
  `payment.attempt.*` keys are not cleared on a session change, so a second customer on the same tab inherits the
  first one's Premium purchase and key; use #108's `resetOnSessionChange`.
- [ ] **Edward (Sprint 4, from the PR #109 review):** check the Stripe address starts with `https:` before going there;
  keep polling on `408` / `429`; `premiumPages.test.jsx` imports a payment file directly instead of through `index.js`;
  tests for a second customer on the same tab and for key reuse after a `5xx`.
- **Decided 21 Dec (PR #109, CP-MONEY-M01):** lost, stolen and fraud declines show only `card_declined`, as Stripe
  advises; every other decline shows its exact cause. Already written in `docs/frontend/payment-premium-pages.md` row 3.
- [ ] **Tài (#79):** add the Stripe test cards to the backend README ("try a payment") and the demo script:
  `4242 4242 4242 4242` succeeds, `4000 0000 0000 9995` insufficient funds (the demo's "exact cause" example),
  `4000 0000 0000 0069` expired card, `4000 0000 0000 0127` wrong CVC. Check them against Stripe's "Testing" page.
  Test mode only, no real money; the card is typed on Stripe's page, never on ours.
- **Note for #87 and the demo (CP-REG-M02, from the SRS):** emails may only use letters, digits, `-` and `_` before
  the `@`, so `john.doe@…` is refused at registration. Use underscores in demo accounts; the #87 form must use the same
  pattern.
- [ ] **Minh (Sprint 4, review module):** the review shards are opened from the `review_shard` table, not
  `application.yml` (BE-M07).

## Diagram updates (Tài)

**Why:** design changes agreed in docs and PR reviews that the drawings don't show yet. Do them together, then re-export
the PNGs.

- [ ] **ERD (draw.io):** add `review_shard` and `review_bucket_map` with their FK lines (already in the data dictionary).
- [ ] **ERD:** add `notification.published_at` (accepted in PR #51, #42) and `premium_subscription.expiry_notified_at`,
  `payment_ref`, `failure_reason` (now in the data dictionary, PR #59).
- [ ] **BE container PNG:** re-export; the label still says MinIO (now RustFS).
- [ ] **FE component diagrams:** labels `[React (JSX), CSS]` → `[React (JSX), Tailwind CSS]`; `PaymentCheckout` (UI) vs
  `PaymentPage` (route page); `profileStore`, `shared/hooks`, `RatingLabel`, `ErrorBox`.
- [ ] **BE diagrams:** `SearchApi`, `AccountApi`, `EventApi` on the component diagram; the live booking notification path
  (PP outcome → notification → WebSocket → browser), from internal meeting #6 and PR #51.

## Sprint housekeeping

- [ ] **`dev` → `main`** (was due Mon 14 Dec): a teammate opens it, Tài approves, merge, then merge `main` back into
  `dev`. Repeat at the end of each sprint (Mon 21 Dec).
- [ ] **Tài:** sprint review + retro minutes (card #13): Review: what was merged in Sprint 2, what wasn't and why (late
  PRs, two review rounds on most plans, approvals reset by pushes). Retro: keep (PR reviews together, team notes, the
  package rule); change (open PRs earlier, approve instead of only commenting when there is no blocker, small PRs). Also
  the Sprint 3 planning meeting. Stand-up minutes go on card #2. Save in `docs/meeting-minutes/`.
- [ ] **Tài:** after the PRs behind them merge, remove the local work folders: `RSCP-33`, `RSCP-34`, `RSCP-35`,
  `RSCP-39`, `RSCP-43` now; `RSCP-44`, `RSCP-56` (#56 merged 19 Dec) now; `RSCP-37` (PR #66), `RSCP-70` (#70), `RSCP-72` (#93 merged),
  `RSCP-90`, `RSCP-91`, `RSCP-94`, `RSCP-95` (review copies) now (`git worktree remove`).
- [ ] **After the sprint:** delete merged branches, including `Tai-review-docs`.

---

## Done

_Newest first. Full wording of the old notes is in the git history before 16 Dec._

- **21 Dec — #81 backend and frontend Dockerfiles** merged (PR #95, Minh): Tài's lead check and Edward's review both ran
  the whole stack in Compose. Card #81 → Staging. The nginx pin moves to Sprint 4 (Open design PRs).
- **21 Dec — #72 `BookingPaymentApi`, `SearchApi` and the partner (PP) stub** merged (PR #93, Tài): Edward's 4 points
  fixed, then approved (80 tests pass). Card #72 → Staging. Unblocks #79, #80 and #84.
- **21 Dec — #89 search, booking and My Bookings pages** merged (PR #94, Nhật Anh): Tài's lead check and Edward's review
  (208 tests, lint, build). Card #89 → Staging; Deployment in Sprint 4 after #80.
- **21 Dec — #46 mock fixes** merged (PR #106, Nhật Anh; Edward approved): ongoing events show again, event notices are
  hidden without Premium, and the #46 plan uses `notificationStore` / `membershipStore`.

- **20 Dec — #71 `AccountApi` with the dev email stub** merged (PR #90): Tài reviewed and approved (55 tests pass with
  `dev`); the real `emailOf` must land before #88 (Code notes).
- **20 Dec — #76 account and customer tables** merged (PR #91, `V202612171612__account_identity`): Tài reviewed and
  approved (columns match the dictionary §4, seed A1 – A8 fit, 53 tests pass); 5 small points moved to Sprint 4 (Code
  notes). Unblocks #75, #77, #78, #30, #82 and #83.
- **20 Dec — Module rules are enforced by a test** (Nhật Anh's findings, 19 Dec): ArchUnit check, card #102 for
  Sprint 4; repositories stay in `repository/`; rules in `docs/team-rules.md` §2.
- **19 Dec — #44 account pages and layout plan** merged (PR #56): Tài's lead review (7 points, all answered), Nhật Anh
  approved. Tài merged `dev` in to fix one conflict in `mocks/handlers.js`. **For everyone using mocks:** only the fake
  accounts work now, password `Str0ng!pass` (`liv.parker@example.com`, `locked@…`, …; list in
  `docs/frontend/account-pages-layout.md` §6). Card #44 waits in Staging for Deployment evidence (Docker, #81).
- **18 Dec — #73 `PremiumApi` and `EventApi` with dev stubs** merged (PR #92): Tài reviewed and approved; the 4 small
  points go to #84. PR #93 (#72) now targets `dev`. Card #73 waits in Staging for Deployment evidence (Docker, #81).
- **18 Dec — #45 search, booking and My Bookings plan** merged (PR #61): Edward re-reviewed and approved on 16 Dec; the plan,
  the mocks and the first version of the pages are on `dev`. The §8 changes are card #89. Card #45 waits in Staging for
  Deployment evidence (Docker, #81).
- **16 Dec — #43 payment and Premium pages plan** merged (PR #55): Nhật Anh reviewed, fixed three points and approved; card
  moved to Done. Its pages are card #86. **Edward:** `git pull` if you go back to that branch.
- **16 Dec — Progress tracker by module** created (`docs/M2-progress-tracker.md`); rules moved to `docs/team-rules.md`.
- **16 Dec — Sprint 3 plan adopted:** cards #71 – #89 created, load rebalanced (15 / 15 / 14 / 14 points), gap check done.
- **15 – 16 Dec — Sprint 2 reviews and merges:** #49, #50, #51, #52, #57, #59, #60, #62, #63, #64, #65, #67, #68 and #69
  merged; the planned renames in #57 and #62 (module `eventnotification`, `web/` → `controller/`) and the push-eligibility
  question on #62 are done; card #31's reviewer mismatch is recorded in the contribution tracker (⚠ note).
- **15 Dec — Naming audit against M1:** `ErrorBox`, `profileStore` as the fifth store, `shared/ui` only for shared parts,
  `GoogleButton` in Auth, `SearchApi` and `AccountApi` on the interface list, `ReminderScheduler`, `dedupe_key`,
  `premium_subscription` payment fields: all written into the PRs and now in the rules file.
- **15 Dec — Backend package rule:** #63 skeleton renamed and given `api/` + `CountryInternalApi`; card #26 updated.
- **15 Dec — #33** payment API designed and merged (PR #65); card renamed to `BookingPaymentApi.paySubscription` on 16 Dec.
- **15 Dec — #39** fake PP plan merged (PR #68); its test data agrees with the #32 seed plan (B1 – B13 checked). The
  responder itself is built in Sprint 4.
- **14 – 15 Dec — Contract sync (PR #59, Minh):** shared error codes, `502 PAYMENT_GATEWAY_UNAVAILABLE`,
  `GET /events/favorites`, `404 EVENT_NOT_FOUND`, last paid period kept after expiry, comment paging fields, refresh cookie
  and CSRF, the three Premium columns in the data dictionary.
- **15 Dec — Sprint 2 table** in `docs/M2-contribution-tracker.md` updated from the PRs; #25, #27, #31, #36 moved to Done.
- **13 Dec — Guests can search without signing in** (now in the rules file, §4).
- **12 Dec — Tailwind CSS** set up in the frontend (PR #47, Edward); styling rules in the frontend README.
- **11 Dec — "File name too long" when pulling:** the long diagram and trace file names were shortened (commit
  `54d9303`). Just `git pull`; no Git setting needed.
- **Earlier — local clean-up:** work folders `RSCP-26`, `-28`, `-29` removed after their PRs merged.
