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

**Last updated:** 22 Dec 2026

---

## Who does what now

| Who | What | Details |
|---|---|---|
| **Ngọc Tài** | Follow up Team 11's answers to the questions file (sent 16 Dec, asked by Mon 21); record them and update the plans | [Team 11](#team-11-and-kafka) |
| | After PR #70 merges: copy the five contract and agreement files to `SharedDocumentation`; contract lock 2 once Team 11 answers (by Fri 1 Jan) | [Contracts](#api-contract-lock) |
| | Open the `dev` → `main` PR with a teammate (overdue since 14 Dec); you approve | [Sprint housekeeping](#sprint-housekeeping) |
| | Minutes: sprint review + retro (card #13), Sprint 3 planning, stand-ups (card #2) | [Sprint housekeeping](#sprint-housekeeping) |
| | Diagram updates (ERD, BE container, FE components, live notification path) | [Diagrams](#diagram-updates-tài) |
| | Local clean-up: remove the work folders `RSCP-33`, `-34`, `-35`, `-39`, `-43`, `-44`, `-56`, `-72`, `-90`, `-91`, `-94`, `-95` (merged); `-104`, `-105`, `-107`, `-108`, `-109` (merged or done); `-37`, `-70`, `-75`, `-96`, `-97` after their PRs merge; delete merged branches after the sprint | [Sprint housekeeping](#sprint-housekeeping) |
| | #79 PR 1 is PR #114 (orders and My Bookings): merge once approved, then PR 2 (Stripe) and PR 3 (booking command); 6 small follow-ups listed | [Code notes](#code-notes) |
| | Dictionary §8 subject sentence (PR #105 review) | [Code notes](#code-notes) |
| **Kiếm Minh** | Review PR #66 (Kafka freeze, #37) and PR #70 (contract lock 1) | [Team 11](#team-11-and-kafka), [Contracts](#api-contract-lock) |
| | #38: fill §8 of the hosting plan when Team 11 answers; agree a joint connection test date (the Mon 21 test is off) | [Team 11](#team-11-and-kafka) |
| | Real `AccountApi.emailOf` is in PR #96 (`IdentityQueries`); still remove the dev stub's `emailOf` so dev uses it too. #104 and #107 are merged: rebase #96 and #97 on `dev` (the `CpBackendApplicationTests` fix below), mark them ready | [Code notes](#code-notes) |
| | Review PR #114 (#79 orders and My Bookings, backend reviewer) | [Code notes](#code-notes) |
| | Review PR #110 (#80 search, card reviewer): question 1 is yours (`LoginSource` for the visitor's address), plus Tài's 4 code points to check and post | [Code notes](#code-notes) |
| | Sprint 4: the 5 small points from the PR #91 review (dictionary lines, renewal order, extra tests, named checks); pin the nginx image (PR #95 review) | [Code notes](#code-notes), [Open design PRs](#open-design-prs) |
| | #29 (Staging): Docker evidence (the seed and the dev user line up, so no follow-up PR) | [Seed and dev user](#seed-and-dev-user) |
| **Edward** | Review PR #114 (#79, frontend use: the 7f / 7g / 7j answers the booking pages read) | [Code notes](#code-notes) |
| | Code of the Premium & events module (#73, #84, #85): `BookingPaymentApi` is on `dev` now (#93), take it as a normal constructor parameter | [Code notes](#code-notes) |
| **Nhật Anh** | #30 merged (PR #107): update its PR description (still lists `R__seed_1_reference.sql`) and add Docker evidence. #80: PR #110 open. #88 in progress | [Seed and dev user](#seed-and-dev-user) |
| | #88: the points from Minh's PR #104 and #105 reviews | [Code notes](#code-notes) |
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

- [ ] **Nhật Anh (#30):** update the PR #107 description, the card's evidence: it still lists `R__seed_1_reference.sql`,
  says other profiles get empty tables and quotes 138 tests (asked in Tài's approval, 21 Dec).
- [ ] **Minh (#96, #97, #99 – #101), after #107:** `CpBackendApplicationTests.countriesComeFromTheDatabaseSortedByName`
  on these branches adds VN and AU and expects AU first; now all 249 countries come from the migration, so it fails and the
  file conflicts. When rebasing, take `dev`'s version and add back `defaultProfileHasTheRecipientLookupButNoDevIdentity`.
  The other country inserts already use `ON CONFLICT DO NOTHING` (heads-up posted on PR #96, 21 Dec).
- [ ] **Tài (#79, Sprint 4 partner link):** the resend job reads only `kafka_request`, never the order or command status;
  the seed leaves B2 – B4 unfinished on purpose (#32 plan, PR #107).
- [ ] **Everyone, before the demo and each `dev` run used as evidence:** `docker compose down -v`, then start
  again. Seed dates are set at loading time, and changing a seed file doesn't update rows that are already there.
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
- [x] **Tài:** reply to Nhật Anh on his module-boundary findings (posted on card #102, 21 Dec): #74 goes ahead unchanged, option A with card #102
  (can he take it?), repositories stay in `repository/`, no Java Modules.
- [ ] **Minh, before #88 merges (from the PR #90 review, 20 Dec; done in #96 at `4519ad8`, lands when #96 merges):** `AccountApi` exists only under the dev fixture, so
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
- [x] **Tài (#79, from Minh's PR #103 review):** the database accepts three wrong quote / order combinations on a
  STANDARD order: a changed currency, a discount with both package fields empty, and package fields on STANDARD. G4 and
  External §7a rule them out: reject all three when the quote comes in, add negative tests, and consider a named
  database check. **Done in PR #114** (all three refused with `502 PARTNER_UNAVAILABLE`, with tests); the named
  database check is not added (still optional).
- [ ] **PR #114 (#79 PR 1, Tài; Minh reviews backend, Edward the frontend use):** opened 22 Dec. `POST /orders`,
  `GET /orders/{orderId}`, `GET /bookings/me`; 243 tests pass, CI green. Design `docs/backend/79-orders-and-bookings.md`.
  **Heads-up:** #114 and #110 both edit `StubPartnerClient.java` and `StubPartnerClientTest.java`; whoever merges
  second merges `dev` in and keeps both changes.
  **Small follow-ups (Tài, PR 2 or Sprint 4), from the final review:**
  1. The quote's number of nights is not compared with the dates.
  2. `expiresAt` has nanoseconds in the `POST /orders` answer but microseconds when read back (PostgreSQL); cut it to
     microseconds before saving.
  3. The latest payment and latest payout have no tiebreaker when two rows share a timestamp (add the id to `ORDER BY`).
  4. Huge guest counts (adults + children past the int limit) give the wrong 400; add up as `long`.
  5. After #82, a sign-in name that isn't a customer id gives 500 (`CurrentCustomer.of`); make it 401.
  6. No partner timeout on `POST /orders` yet (the stub answers at once): the real partner client (Sprint 4) adds it
     and `504 PARTNER_TIMEOUT`.
- [ ] **Tài (data dictionary, from the PR #105 and #103 reviews):** §8, near line 374, still says some notices have no
  subject; since `ck_notification_subject` every notice has exactly one. Also decide whether an unpaid purchase may
  have `starts_at` without `ends_at` (the table and the dictionary both allow it today).
- [ ] **Edward (#85, from Nhật Anh's PR #103 review):** take `created_at` and `notify_at` of a favourite from the same
  clock value, or a notice that is due at once can break `ck_event_favorite_notify_after_created`.
- [ ] **Nhật Anh (#88, from Minh's PR #104 and #105 reviews):** use a real lower-case UUID for `providerId` in
  `NotificationViewJsonTest` and check the partner's values before saving suggestions; save the suggestions and the
  outbox row only when the notice was really inserted (not skipped by `dedupe_key`); check in the service that the notice
  belongs to the customer.
- [ ] **PR #110 (#80 search, Nhật Anh; Tài and Minh review):** opened 21 Dec, built on #107 (merged
  21 Dec), so it can merge once approved.
  `/cities`, `/search`, `/providers/{id}/rooms` on the PP stub; `504 PARTNER_TIMEOUT`, `502 PARTNER_UNAVAILABLE`; guests
  limited to 60 calls a minute (`429 SEARCH_RATE_LIMITED`). Questions: (1) Minh: use `LoginSource` (#96) for the real
  address behind nginx; (2) and (3) answered by Tài 21 Dec: yes to `SEARCH_RATE_LIMITED`, yes to both partner codes for
  #79 (all three go into contract lock 2). Tài's lead check 21 Dec: 197 tests pass merged with `dev`, no blockers.
  **Nhật Anh:** fix the description (`pageSize` is only 20; the limit counts every caller, not only guests) and merge
  `dev` into the branch (GitHub shows the same false conflict as #107).
  **Minh (card review), points from Tài's check to verify and post:** (1) the limit's path check uses the raw
  `getRequestURI()` (`GuestThrottleFilter.java:56`), so an encoded path such as `/%73earch` may skip the count: test it,
  `getServletPath()` would close it; (2) add one test that the limit runs in the full app (limit 1, the second call gets
  429 with `Retry-After`); (3) small tests for empty list values (`amenities=`, `providerTypes=,`) and the room-list
  parameters; (4) Sprint 4, real PP client: give it its own HTTP timeout, because `SearchService` stops waiting after 5 s
  but the call keeps running, and its executor is never shut down.
  **Partner stub, room list (card #72, Tài decided 21 Dec):** a city or provider type that doesn't match gives an empty
  list `{ "rooms": [] }`, not an error; `404 NOT_FOUND` stays for an unknown provider id. **Nhật Anh** adds the check
  and a mismatch test to `StubPartnerClient.providerRooms` in #110 (asked on card #72). Not asked to Team 11 yet:
  check it at contract lock 2.
- [ ] **Nhật Anh (#88, Sprint 4):** the unread count and "mark all read" will read `channel = 'IN_APP' AND read_at IS
  NULL` per customer; add a partial index for it in #88's own migration if the query plan needs it.
- [ ] **Nhật Anh (#88) and whoever builds #42:** the #74 stubs run in **every** profile with no switch, so the real
  classes must delete them in the same PR or the app finds two beans and won't start: #88 deletes `NotificationApiStub`
  and `LoggingEmailSender` (Mailtrap), #42 deletes `NotificationLoggingPusher`. `NotificationPushEligibility` has no bean
  yet: add it in #88 before anything injects it (Minh's note on card #74).
- [ ] **PR #96 (#82, Minh; Tài reviews backend + security, Edward the frontend side):** still a draft. #95 and #104 are
  merged (21 Dec), so Minh rebases #96 on `dev`, marks it ready → Tài re-reviews → merge. Minh's fixes (21 Dec,
  `4519ad8`): the database `AccountApi` gives A1 and A2 an email in `dev`, separate per-source limits on login,
  register, activate and refresh, key file and same-host proxy points. Tài's first review 20 Dec: 78 tests
  pass merged with `dev`; it also brings the real `AccountApi.emailOf` (`IdentityQueries`), which unblocks #88.
- [ ] **Tài (contract lock 2):** add the error codes #96 uses that the Internal contract doesn't list:
  `503 REFRESH_OUTCOME_UNKNOWN`, `403 FORBIDDEN`, `DEV_CUSTOMER_UNAVAILABLE` (dev only), `429 AUTH_RATE_LIMITED`
  (register, activate, refresh: refused before anything was written). From #110 once agreed: `429 SEARCH_RATE_LIMITED`,
  `504 PARTNER_TIMEOUT`. From #114: `502 PARTNER_UNAVAILABLE` on `POST /orders` (7g), and the partner's quote (External
  7a) also returns `providerName`, `roomName`, `roomType` and `images` (ask Team 11).
- [ ] **Edward (#108, from Minh's #96 follow-up):** `429 AUTH_RATE_LIMITED` on register, activate or refresh means
  nothing happened yet: keep what the customer was doing, show `Retry-After` and let them try again after it.
  `refreshOutcome` must not treat it as "unknown" (that ends the session), and `useActivate` needs a retry state.
- [ ] **Sprint 4 (Minh with #88, Nhật Anh):** "resend activation email". If the email fails after registration, the
  account stays pending and a new try gets `409 DUPLICATE_EMAIL`, so the customer is stuck for 24 h. Needs an endpoint
  (or retry in #88's delivery) and a line in the contract.
- [ ] **PR #97 (#83, Minh; Tài reviews backend, Edward the frontend side):** draft stacked on #96; merges right after
  it. Tài's first review 20 Dec: 88 tests pass merged with `dev`; every card #83 item is covered. Minh's fixes (21 Dec,
  `8497cf5`): the edit is saved before it is shown, at most 2 avatar decodes at once (`Retry-After` 1 s), `image/jpg`
  and bytes after the JPEG end accepted. For #87: on a 503 or a lost answer to the profile save, GET the profile
  before trying again.
- [ ] **Edward (#87):** the avatar upload must send a real file name ending in `.jpg`, `.jpeg` or `.png`
  (`formData.append('file', file, 'avatar.jpg')`). The backend checks that the name matches the bytes, so a cropped
  canvas blob sent as plain `blob` gets `415`.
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

- **21 Dec — #30 seed loader** merged (PR #107, Nhật Anh): Tài's review asked for one fix: countries, currencies and
  cities moved from the seed into the migration `V202612181500__reference_data.sql`, so every profile has them. Re-check:
  172 tests pass merged with `dev`; the password hashes and activation token match #96. GitHub showed a false conflict
  (the branch had copies of the #103 and #105 commits), so Tài merged `dev` into the branch and re-approved. The seed
  loads only in `dev`. Card #30 → Staging. **#29 closes too:** a #107 test proves the dev user is the seeded A1, so no
  follow-up PR is needed.
- **21 Dec — #75 and #77 migrations** merged (PR #103, Tài): Minh approved the #75 files (126 tests, the 18 tables
  compared with the dictionary on an empty PostgreSQL 17), Nhật Anh reviewed the #77 files (no blockers). Cards #75 and
  #77 → Staging. Follow-ups for #79, #85 and the dictionary are in Code notes.
- **21 Dec — #74 notification, push and email interfaces** merged (PR #104, Nhật Anh): Tài's lead check, Minh approved
  (88 tests). Card #74 → Staging. Unblocks #96 and #97.
- **21 Dec — #78 notification tables** merged (PR #105, Nhật Anh): Tài's lead check, Minh approved (150 tests; the same
  notice inserted twice leaves one row per channel). Card #78 → Staging. Sprint 3 migrations are complete.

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
