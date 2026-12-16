# Team notes

Things everyone needs to know or act on that don't fit a single card: decisions that change someone's work, setup steps, and follow-ups from meetings.

**How to use this file**
- Newest notes go at the top of **Open notes**. Each note says **who** it's for, **what** to do, and **why** (with the card, PR or doc).
- When you've done your part, tick it `[x]`. When a note is fully done, move it to **Done** with the date.
- Anyone can add a note. If it needs real work, also make a card on the board.

---

## Open notes

### 16 Dec — Progress tracker by module
**For:** everyone
- [ ] **New file `docs/M2-progress-tracker.md`:** one table for the backend modules and one for the frontend modules, with each step (design, contract, tables, interface, code, tests, Docker / plan, mocks, pages, real backend, mobile + desktop, Docker), the card for each step, and what the rubric checks per feature. Tài updates it at each stand-up and when a card reaches Done; if your card moves and the file is behind, fix your own cells.

### 16 Dec — API contract: plain words before the 1 Jan deadline (PR #59 follow-ups)
**For:** Minh (contract owner), Tài (checks before it goes to the squad repo)
- [ ] **External contract:** it still cites our internal decision codes from `PP-agreement-notes.md` ("decision A9", "(B6)", "(A10)" and so on, 29 places). Team 11 doesn't know these codes. Replace each with the rule in words (or with the Agreement's own item number, e.g. E4, which Team 11 can see). These were already on `dev` before PR #59, so #59 merged without this.
- [ ] **CP–PP Agreement, line 3:** the "Updated" list stops at 11 Dec. Add the 13 Dec comment-paging agreement (`commentsCursor` + `commentsLimit`, `COMMENTS_CHANGED`) and, once Team 11 answers, the `event.notification` reply (E4) and the Kafka permissions.
- **Why:** the M2 API contract goes into the squad repo by **Fri 1 Jan, 18:00** (Sprint 4 row "M2 API contract final"), and anything written for Team 11 uses plain words.

### 15 Dec — Naming audit against M1: one name for each thing
**For:** everyone (each line names who)
**Why:** all open PRs were checked against the M1 design (BE/FE container and component diagrams, data dictionary) and the 15 Dec package rule. The merged code on `dev` matches. These are the places where two PRs, or a PR and M1, name the same thing differently. Tài's own docs are already fixed (`e0b24f6` #66, `9969665` #68, `c2c3896` #33/#36).

**Frontend**
- [x] **Shared error box is `ErrorBox`** (`shared/ui`, already in #61). **Edward (#55):** rename the planned `Alert`. Done by Tài in #55 (`1c14b36`).
- [ ] **One shared `RatingLabel`** (`shared/ui`): "4.6 / 5", or "No ratings yet" for `null`, as planned in #46. **Nhật Anh (#61):** use it in `ProviderHeader` and `ProviderCard` instead of inline text.
- [ ] **Store names end in `Store`**, as the files do: `authStore`, `bookingDraftStore`, `membershipStore`, `notificationStore`. **Edward (#55)** and the #46 plan write them this way. #55 done (`1c14b36`); the #46 plan on `dev` still says `notifications` / `membership`.
- [x] **`profileStore` (#56)** is a fifth global store; M1 says "only four things are global". Keep it (the header needs the avatar on every page) and add it to the FE diagram update below. Noted in #56 (`674a226`).
- [ ] **Folders:** `shared/hooks/` (#55) is allowed; inside a module, `constants/` and `utils/` are allowed next to `ui/`, `hooks/`, `services/`. **Edward:** list them in the frontend README (done by Tài in #55, `1c14b36`). **Nhật Anh (#61):** `ui/my-booking` → `ui/my-bookings` (M1 "My Bookings").
- [x] **`shared/ui` is only for parts two or more modules use.** **Edward (#56):** `GoogleButton` moves into the Auth module; `PhoneInput`, `CountrySelect` (register and profile) and `BackLink` (layout) stay shared. Done by Tài in #56 (`674a226`).

**Backend**
- [x] **Two read-only interfaces join the agreed list:** `search.api.SearchApi.timeZoneOf(cityId)` (**Edward, #57**: call it instead of a stub that reads Search's `city` table) and `account.api.AccountApi.emailOf(customerId)` (**Nhật Anh, #62**). Written into #57 (`ece4cc7`) and #62 (`97f6c5c`) by Tài.
- [x] **Reminder scheduler** (M1 Events component): **Edward (#57)**, name the class `ReminderScheduler` and say which calls go through `EventApi` (`claimDueFavorites`, `findNotifiable`). Done by Tài in #57 (`ece4cc7`).
- [ ] **Push eligibility: decided 15 Dec, keep `eventnotification.api.NotificationPushEligibility.mayPush(customerId, notificationId)`** (Minh on #62). Why: a check only in the worker misses a favourite removed while the notice waits in the queue; the socket adapter checks once more right before an EVENT frame goes out. Notification keeps the rules (it compares with `EventApi.findNotifiable`); a separate query service implements it, so there is no Spring dependency cycle. **Nhật Anh (#62):** confirm and cover the queued-unfavourite and lookup-outage cases.
- [x] **`dedupe_key`** follows the #59 dictionary text (customer + channel + stable event identity). **Nhật Anh (#62):** align §5 and the index. Done by Tài in #62 (`97f6c5c`); #62 also now uses `eventnotification` and `Notification…` class names.
- [x] **Premium payment fields:** `premium_subscription` gets nullable `payment_ref` and `failure_reason` (#33 §10), so Premium never reads `payment_attempt`. **Edward (#57):** refer to these columns. Done by Tài in #57 (`ece4cc7`).

**Diagrams (Tài, with "Diagram updates waiting")**
- [ ] FE: `PaymentCheckout` (UI) vs `PaymentPage` (route page), `profileStore`, `shared/hooks`, `RatingLabel`, `ErrorBox`. BE: `SearchApi`, `AccountApi`, `EventApi` on the component diagram.

### 15 Dec — Backend package rule: follow the M1 design (PR #63, #26)
**For:** everyone writing backend code; Edward (#34, PR #57) and Nhật Anh (#35, PR #62) have a rename to do
**Why:** card #26 had split the modules by person (`premiumevents`, `notification`) and dropped the internal API layer. Our graded M1 backend design (`docs/diagram/BE docs/CP-backend-container.md` §2.2, `BE-component-diagrams.md` §2.2) has Premium on its own, Events & notifications as one module, and controllers calling an internal API interface. We follow M1, so the code matches the diagrams and nothing needs redrawing. Card #26's text is updated to match.

- **Modules (fixed; don't add or rename without changing card #26 first):** `account`, `search`, `bookingpayment`, `premium`, `eventnotification`, `review`, `shared`.
- **5 folders in every business module:** `api/` (external interface + external DTOs, the only thing other modules may import), `controller/`, `service/` (internal API interface + the services that implement it), `repository/` (entities + repositories), `dto/` (request/response DTOs). No `web/`, `internal/`, `impl/` or `util/`.
- **Layers:** controller → `XxxInternalApi` (interface in `service/`) → `XxxService` → repository. A service usually implements two interfaces: the internal one and the `api/` one. Example: `CountryController` → `CountryInternalApi` ← `CountryService`.
- **Shared module:** `eventnotification` has two owners. Edward's classes start with `Event…`, Nhật Anh's with `Notification…`.
- **Where the interfaces live:** `bookingpayment.api` → `BookingPaymentApi` (#33) · `premium.api` → `PremiumApi` (#34) · `eventnotification.api` → `EventApi` (#34), `NotificationApi`, `NotificationPusher` (#35), `NotificationPushEligibility` (#42/#35, decided 15 Dec) · `review.api` → `RatingReadApi`, `BookingReviewReadApi` (#36) · `search.api` → `SearchApi` · `account.api` → `AccountApi` (naming audit, 15 Dec).
- [ ] **Edward (PR #57 §2.1):** Events moves into `eventnotification`; `web/` → `controller/` (DTOs → `dto/`); `internal/` interfaces → `service/`. Asked on #57.
- [ ] **Nhật Anh (PR #62 §2):** `notification` → `eventnotification`; keep `NotificationInternalApi` in `service/`. Asked on #62.
- [x] **Tài:** PR #63 skeleton renamed and given `api/` + `CountryInternalApi` (`5d0b205`); card #26 text updated; #33 doc moved `BookingPaymentApi` + its DTOs to `bookingpayment/api/` (PR #65).

### 14 Dec — Sprint 2 wrap-up: what's still open
**For:** everyone (each line names who)
**Why:** Sprint 2 ends today. This is the single list of what's left, so nothing depends on anyone's memory. Tick lines as they're done; anything not done by the sprint review moves to Sprint 3 as carry-over.

**Reviews waiting**
- [ ] **Minh:** review **PR #60** (#28 docker-compose + `docs/setup/docker-guide.md`), then re-review **PR #63** (#26 backend skeleton): both review rounds are answered in `5d0b205`, including the M1 package names (note "Backend package rule" above). Merge #60 first: the #26 guides link to the Docker guide.
- [ ] **Tài:** re-review **PR #49, #50, #51** (Minh pushed fixes after the first review; approvals on #50/#51 were dismissed). Edward still to review #49 and #50, Nhật Anh #51.
- [ ] **Tài:** review **PR #59** (Minh's contract sync). Before merging: drop `Contract-Sync-Review.md` and the AI-review mention; Team 11 must see the External contract and agreement changes.
- [ ] **Nhật Anh:** second reviews on **PR #52** (#36 rating read) and **PR #57** (#34 Premium & events). #52 is far behind `dev`: press "Update branch" before merging.
- [ ] **Tài + Nhật Anh:** approve **PR #57** again: both approvals were reset by Edward's `866421f` (checked, fine) and Tài's rename `0a72584` (`PaymentPort` → `BookingPaymentApi.paySubscription`, to match the M1 diagram).
- [ ] **Edward:** retarget **PR #55** from `feature/27-frontend-skeleton` to `dev` (#56 is stacked on it).
- [ ] **Tài:** card #31 names Minh as reviewer, but Nhật Anh reviewed PR #54. Settle which counts (contribution tracker ⚠).

**After #26 (PR #63) merges: the backend skeleton**
Read `docs/setup/backend-skeleton-guide.md` before adding backend code. The short version:
- [ ] **Everyone:** install Docker Desktop (`docs/setup/docker-guide.md`) and JDK 25; check that `./mvnw verify` passes in `backend/` and `/actuator/health` shows UP.
- [ ] **Everyone:** one package per module, each with `api` / `controller` / `service` / `repository` / `dto` (note "Backend package rule" above); copy `GET /countries`. Call other modules only through their `api` interface, never their services or repositories.
- [ ] **Everyone:** errors: throw `ApiException(status, CODE, message)`; never write your own exception handler.
- [ ] **Everyone:** tables only by Flyway files in `backend/src/main/resources/db/migration/core/`, named `V<yyyyMMddHHmm>__<module>_<what>.sql`. Never edit a migration once it's on `dev`.
- [ ] **Everyone:** Redis: inject by name, `@Qualifier(RedisConfig.AUTH)` (tokens, lockout) or `RedisConfig.CACHE` (rating stats).
- [ ] **Minh:** #29 (dev profile with a fake signed-in user): PR #67 approved by Tài on 15 Dec, waiting to merge. **For #40's code:** the dev filter only wraps the request (`getUserPrincipal`), because Spring Security isn't on the classpath yet. When #40 adds Security, replace or adapt this filter so it fills the security context; otherwise the fake customer stops working. Also: confirm the hard-coded A1 id and email match the #32 seed. **PR #67 is merged (15 Dec, `10a0282`), but card #29 stays open:** when the seed loader (#30) lands, if the two sides don't line up (A1 id/email, the active and activated conditions, the route lists), #29 gets a small follow-up PR before it moves from Staging to Deployment; the seed only changes if the #32 plan is wrong.
- [ ] **Nhật Anh:** #30 (seed loader) can start: the migration tool is **Flyway**. Seed rows are not schema migrations; say in the #32 plan how they load (e.g. a separate Flyway location used only in the dev profile).
- [ ] **Minh (contract sync):** add the shared error codes to the Internal contract's error section: `VALIDATION_FAILED` (400, with `details`), `MALFORMED_REQUEST` (400), `NOT_FOUND` (404), `METHOD_NOT_ALLOWED` (405), `INTERNAL_ERROR` (500).
- [ ] **Minh (review module):** the review shards are not in `application.yml`; the review module opens them from the `review_shard` table (BE-M07).

**Tài's own cards and follow-ups**
- [x] **#33** `BookingPaymentApi.paySubscription` (card renamed from "payment port" on 16 Dec): Premium pays through `bookingpayment.api.BookingPaymentApi.paySubscription` (named after the M1 diagram), designed in `docs/backend/33-payment-port.md`. PR #65 merged 15 Dec (Edward approved). Code (interface, DTOs, dev stub) is the Sprint 3 "Interface stubs" card.
- [ ] **Minh (contract sync):** add `502 PAYMENT_GATEWAY_UNAVAILABLE` to 5a `POST /subscriptions` and 7b `POST /payments` (#33 §4.4).
- [ ] **Edward (#34 code):** the Payment side takes `PremiumApi` through `ObjectProvider` to avoid a startup loop; Premium takes `BookingPaymentApi` normally (#33 §5.1).
- [ ] **#37** Kafka with Team 11: `docs/infra/37-kafka-topics-freeze.md` covers hosting (where/how), the timeline (broker up Fri 18 Dec, connection test Mon 21 Dec, real messages 22–31 Dec) and the topic rules. PR #66: Minh's review answered in `c151c16` (keys, event answer, replay, retry every 60 s for up to 1 hour, ordering); waiting for his approval.
- [ ] **#39** fake PP: plan in `docs/infra/39-fake-pp-responder-plan.md`; Minh's review answered in `2444413` (PR #68), waiting for his approval. Built in Sprint 3 (its §9 has the card and "Done when" list).
- **All our questions for Team 11** are collected in `docs/team11-qna-questions-note.md` (Kafka setup, test data, contract details, older items), with their status and answers. Add new ones there first.
- [ ] **Send** the Kafka message to Team 11 **as soon as Minh approves PR #66**: #37 §11 (15 points, plain words) with `docs/infra/37-kafka-topics-freeze.md` attached, in the squad chat. It includes the hosting questions from the note "Ask Team 11 to confirm the Kafka setup" below, so one message covers both. It asks for their answer by **Wed 16 Dec**; if it goes out later than the 15th, move that date to two days after sending, and the broker date (Fri 18 Dec) stays. Their reply in the chat is the written confirmation: then merge #66 and do #37 §12.
- [ ] **Tài + Nhật Anh:** agree the fake PP's test data with the #32 seed plan (#39 §8): which orders the fake knows, their `bookingRef`s, owners and version numbers. Before the fake PP is built in Sprint 3.
- [ ] **Later (Sprint 3):** the Premium-expiry daily job and `timeZoneOf(cityId)` (note "Premium and events decisions"); the diagram updates (note "Diagram updates waiting").
- [ ] **After #60 and #63 merge:** remove the local work folders `RSCP-26` and `RSCP-28` (`git worktree remove`).

**End of sprint (Tài)**
- [ ] Move merged cards one stage at a time: Review → Staging → Deployment → Done (Deployment N/A for docs cards, with the reason). **15 Dec:** #25, #27, #31, #36 moved to Done, each with its Deployment N/A reason on the card. The rest follow as their PRs merge.
- [x] **15 Dec:** Sprint 2 table in `docs/M2-contribution-tracker.md` updated from the PRs (reviews, merges, what's still open).
- [ ] **`dev` → `main`** (was due Mon 14 Dec): once #60 and #63 are merged, so the skeleton reaches `main` this sprint. A teammate opens it; Tài approves; merge; then merge `main` back into `dev`.
- [ ] **Ping Minh by tonight (15 Dec)** if PR #66 isn't approved yet: the Team 11 message asks for their answer by Wed 16 Dec and the broker is due Fri 18 Dec.
- [ ] **Sprint review + retro minutes (Tài):** draft before the meeting, fill in during it. Review: what was merged in Sprint 2, what wasn't and why (late PRs, two review rounds on most plans, approvals reset by pushes). Retro: what to keep (PR reviews together, team notes, the package rule), what to change (open PRs earlier, approve instead of only commenting when there's no blocker, small PRs). Save in `docs/meeting-minutes/`.
- [ ] **Sprint 3 planning draft for Wed 16 Dec (Tài):** prepare the list so the meeting only confirms it, then fill the Sprint 3 table in the contribution tracker. **15 Dec:** draft written in `docs/M2-contribution-tracker.md` §3 "Sprint 3" (carry-over, 13 build cards with owner, reviewers and target, load check, Sprint 4 list); the meeting confirms it and creates the "new" cards.
  - **Carry-over** (new target dates): #32 seed-data plan (Nhật Anh, PR still to open), #30 seed-data loader (Nhật Anh), #29 dev fake user (Minh, draft PR #67), #38 Kafka hosting (Minh, waiting for Team 11), #37 (Tài, Done only after Team 11 confirms), and any Sprint 2 PR not merged by then.
  - **New build cards:** fake PP responder (#39 §9), the Partner client (Kafka settings, profile check, resends, inbox/outbox), each person's module code on the skeleton (Account + Security, Booking & payment, Premium, Events & notifications, Review), and the frontend pages from #43 – #46 against MSW mocks.
  - **Fixed dates to plan around:** Team 11 broker Fri 18 Dec, connection test Mon 21 Dec (Sprint 3 ends), real messages 22 – 31 Dec.
- [ ] After the sprint: delete merged branches, including `Tai-review-docs`.

### 13 Dec — Premium and events decisions (PR #57, #34)
**For:** Tài (#26 jobs, city sync, diagrams), Minh (contract-sync PR), Edward (#34, #43), Nhật Anh (#35)
**Why:** decided in the review of Edward's Premium & events interface (`docs/backend/34-premium-events-interface.md`), including internal meeting #6 insight 3 (Premium eligibility, §4.6).

- [ ] **Premium is checked server-side on every Premium-only call.** The token has no Premium claim. The frontend re-reads `GET /subscriptions/me` after Stripe, on reload, and after any `403 PREMIUM_REQUIRED`.
- [ ] **Edward** builds the admin event endpoints (`POST/PUT /admin/events`) as well.
- [ ] **Tài:** a daily job sends the **Premium expired** email on the day Premium ends (required by the CP-SUB-S02 evidence "sends configured emails"). It uses `PremiumApi.claimExpiredPeriods` → `NotificationApi.notifyPremiumExpired` (Nhật Anh, #35) → `markExpiryNotified`. A renewal is not an expiry. No earlier reminder.
- [ ] **Tài:** provide `timeZoneOf(cityId) → ZoneId` with the city sync; Edward uses a stub reading the `city` table until then.
- [ ] **Data dictionary + ERD (Tài):** add `premium_subscription.expiry_notified_at timestamptz null` (so a restart never sends the expiry email twice).
- [ ] **Minh (contract-sync PR), Internal contract:** add `GET /events/favorites` (same page of `Event`, active Premium only); add `404 EVENT_NOT_FOUND` for favouriting an unknown or cancelled event; `GET /subscriptions/me` keeps the last period's `activeFrom`/`activeTo` with `STANDARD` after expiry ("null when never Premium").

### 13 Dec — Ask Team 11 to confirm the Kafka setup (#38, PR #53)
**For:** Tài (send), Minh (fill the agreement table)
**Why:** PR #53 (merged) records our side: **Team 11 hosts the broker**, both teams connect on a public address over TLS with a SASL/SCRAM username and password, a firewall allows only the two teams' addresses, no VPN. Card #38 stays open until Team 11 confirms, see `docs/infra/38-kafka-hosting-plan.md` §8.

- [ ] **Tài:** message Team 11 in the squad chat to confirm: they host the broker; the address and port (9092) we connect to; who runs it (main + backup contact) and that it stays up until submission and the interview; the SCRAM mechanism (`SCRAM-SHA-256` or `-512`) and how they send us the login and the TLS certificate; which of our addresses to allow; the Kafka image version; a short test session from both backend containers.
- [ ] **Tài (#37):** in the same chat, fix the permission wording ("write only own request topics, read only own reply topics" would stop either side answering): agree a table of who writes to and reads from each of the 7 topics.
- [ ] **Minh:** once Team 11 answers, fill §8 of the hosting plan (docs commit to `dev`), then card #38 can move on.

### 13 Dec — Rating form and rating statistics (PR #52, #36 → #46)
**For:** Nhật Anh (#46 review pages), Minh (#36 backend, contract-sync PR)
**Why:** how the SRS rating rules ("two preset feedback options for each rating group: 1–2, 3 and 4–5 stars") turn into the review form, plus the paging agreed with Team 11 for PR #52.

- [ ] **Review form, one row per subcategory** (Service, Friendliness, Room): stars, then two optional tick-chips underneath. **Overall** is its own 1–5 score with no chips, never the average of the three.
- [ ] **Chips follow the star group:** no stars → no chips; 1–2★ → the two LOW options, 3★ → the two MID options, 4–5★ → the two HIGH options. The customer ticks 0, 1 or 2.
- [ ] **Changing stars inside the same group** (4★ → 5★) keeps the ticks; **changing to another group** (5★ → 2★) swaps the chips and clears the ticks (the backend rejects a code from the wrong group). Worth a small test.
- [ ] **Submit** sends stars + ticked codes per subcategory, e.g. `service: { stars: 3, feedback: ["SERVICE_MID_2"] }`. Codes and labels: External contract, the 18-code table.
- [ ] **Hotel page statistics:** average + count per subcategory and per option count + percent (e.g. "Service could be more consistent — 12 (40%)"). Percent = reviews that chose the option ÷ reviews with that subcategory, so options can add up past 100%. No ratings yet → average `null`, count 0 — show "No ratings yet", not 0★.
- [ ] **Comment paging** (agreed with Team 11 in chat, 13 Dec): optional `commentsCursor` + `commentsLimit` (1–20, default 20), same on Kafka and REST. If any review changes between two pages, the answer is `COMMENTS_CHANGED` (409 on REST) → load again from page one. **Minh:** add both fields to the External contract and the CP–PP agreement in the contract-sync PR.
- [ ] **Re-review after deletion is allowed** (Tài, PR #52): the "one review per booking" rule counts active reviews only.

### 13 Dec — Diagram updates waiting (ERD, BE container, FE components)
**For:** Tài
**Why:** design changes agreed in docs and PR reviews that the drawings don't show yet. Do them together, then re-export the PNGs.

- [ ] **ERD (draw.io):** add `review_shard` and `review_bucket_map` with their FK lines (review locator port fix, internal meeting #6; already in the data dictionary).
- [ ] **ERD:** add `notification.published_at` (accepted in PR #51, #42), once Minh adds it to the data dictionary.
- [ ] **ERD + data dictionary §6:** add `premium_subscription.expiry_notified_at` (PR #57, expiry email job).
- [ ] **BE container PNG:** re-export; the label still says MinIO (now RustFS).
- [ ] **FE component diagrams:** component labels `[React (JSX), CSS]` → `[React (JSX), Tailwind CSS]`.
- [ ] **BE diagrams:** show the live booking notification path (PP outcome → notification → WebSocket → browser), from internal meeting #6 insight 1 and PR #51.

### 13 Dec — Account, login and profile decisions (PRs #49, #58)
**For:** Edward (#44, #56), Minh (#40), Nhật Anh (FE pages that show the profile), Tài (#26)
**Why:** decided in the reviews of the security plan (#49) and the account/profile addendum (#58, merged, `docs/api-contract/Account-Profile-Addendum-Proposed.md`).

- [ ] **Refresh token in an HttpOnly cookie** (#49, S1): the session survives a reload and the return from Stripe. Single tab only for Sprint 3; cross-tab coordination is later. CSRF uses Spring's cookie repository.
- [ ] **Lockout:** 5 wrong passwords in 60 s lock the account for **15 minutes**. The answer is `423` with `Retry-After` (seconds); the frontend shows a countdown from it.
- [ ] **Passport:** never shown in full. The profile returns `passportNumberMasked` (last 4 characters, e.g. `•••••1234`), read-only.
- [ ] **Avatar:** JPEG and PNG only in Sprint 3, max 5 MiB, stored as a 256×256 JPEG in RustFS; WebP later.
- [ ] **Activation page:** an "Activate account" button, not an automatic call when the page opens (differs from wireframe §01 frame 2). Links last 24 h and work once.
- [ ] **Edward (#44/#56):** update the mocks: `passportNumberMasked`, JPEG/PNG only, `422 INVALID_IMAGE`, a 15-minute lock. Sign out must clear profile, membership, notifications and the booking draft (`useLogout`).
- [ ] **Minh (#40):** after #49 is agreed, one PR that puts #49 (cookie, `role` in the refresh reply, `GET /auth/csrf`) and the #58 addendum into the Internal contract. Recovery when a refresh answer is lost after rotation also stays in #40.
- [ ] **Partner logins:** the Kafka username and password from Team 11 and the `X-Service-Auth` secret live only in `.env` / environment variables: never in Git, never in logs.
- [ ] **Tài (#26):** browsers hide the `Retry-After` header on cross-site calls. Our setup is same-site (Vite proxy / nginx), so it works as is; if the backend is ever called cross-site, send `Access-Control-Expose-Headers: Retry-After`.

### 13 Dec — Working rules from the PR reviews
**For:** everyone

- [ ] **CI is required:** `CI result` must pass before anything merges into `dev` or `main`. Docs-only PRs pass straight away. A PR opened before 12 Dec has no run yet: press **Update branch** to start one.
- [ ] **Small fixes:** for a small change (a line or two), Tài pushes the fix to the PR branch, comments what changed, and merges. Bigger changes go back to the author as review comments.
- [ ] **Branches stay until the sprint ends.** Don't delete merged branches; they are cleaned up after the sprint.
- [ ] **After a merge:** `git checkout dev && git pull`. If `frontend/` changed, run `npm ci` in `frontend/` again.
- [ ] **Deployment "not applicable"** is only for docs or editor-only cards. Anything runnable (Docker, infra, code) needs real Docker evidence on the card; for example, #28 shows `docker compose up` working.

### 12 Dec — New branch flow: `dev` and `main`
**For:** everyone
**Why:** the team agreed (12 Dec) to test everything together on `dev` and keep `main` for tested sprints only. Full rules are in the README (PR #48).

```
card branch ──PR, 1 teammate approves──▶ dev ──PR at the end of each sprint, Tài approves──▶ main
```

- [ ] **`dev` is now the default branch.** Start new card branches from the latest `dev` (`git checkout dev && git pull`, then `git checkout -b <branch>`) and open PRs into `dev`. All open PRs were already moved to `dev`.
- [ ] A PR into `dev` needs **one approval from a teammate** who didn't write it, and the **`CI result` check** must pass (CI is live since 12 Dec). If you push again after the approval, it is removed and needs a new one.
- [ ] **Merge commits only.** Squash and rebase are turned off, so every original commit stays as it was and the history shows when each card was merged.
- [ ] Nobody can push straight to `dev` or `main`. Test features together on `dev` (frontend → backend → database).
- [ ] **End of each sprint** (first one Mon 14 Dec): **a teammate** opens one PR `dev` → `main`, and Tài reviews and approves it (nobody can approve their own PR, and only Tài approves into `main`). Then `main` is merged back into `dev`.
- [ ] **Board stages:** In Progress → Review → Staging → Deployment → Done, one at a time. Staging = merged into `dev` and tested there; Deployment = runs in the Docker stack, with evidence on the card. Docs/setup cards still pass through Deployment, with "Deployment check not applicable" and the reason on the card. The card DoD now says "Merged to `dev`".
- [ ] **Stacked PRs #55 and #56:** #47 is merged, so point #55 at `dev` now (Edward); after #55 merges, point #56 at `dev`.

### 12 Dec — Frontend styling: Tailwind CSS
**For:** Edward (PR #47, #43, #44), Nhật Anh (#45, #46)
**Why:** the frontend members confirmed Tailwind CSS for the whole frontend (12 Dec), so every page is styled the same way.

- [x] **Edward (PR #47):** set up Tailwind CSS v4 with the Vite plugin (`tailwindcss` + `@tailwindcss/vite`). `src/styles/global.css` keeps only `@import "tailwindcss";` plus the shared theme (colours, fonts from the wireframes) in `@theme`.
- [x] **Edward (PR #47):** replace the per-component `.css` files (`AppLayout.css`, `LoginForm.css`, `TwoColumnPage.css`, `Button.css`, `Label.css`) with Tailwind classes in the JSX. Done in `b834197` (12 Dec); styling rules are in the frontend README (Styling section). The colour tokens are placeholders until the real pages match the wireframes (#43–#46).
- [ ] **Everyone on the frontend:** put repeated class lists in the shared UI components (`Button`, `Label`, …), not copied across pages. Use the `sm:` / `md:` / `lg:` prefixes so every page works on mobile and desktop (a UX/UI rubric point).
- [ ] **FE component diagrams (next update):** the component labels say `[React (JSX), CSS]`; change them to `[React (JSX), Tailwind CSS]`.

### 12 Dec — Avatar storage is now RustFS, not MinIO
**For:** everyone (especially whoever builds avatar upload, Account module)
**Why:** MinIO stopped publishing free Docker images and removed `minio/minio` from Docker Hub in September 2026, so `docker compose up` failed. RustFS is an S3-compatible replacement (card #28).

- [ ] Nothing changes in Java: talk to it with the normal AWS S3 SDK, using **path-style** addressing (`forcePathStyle(true)`), endpoint `http://localhost:9000`, the keys `S3_ACCESS_KEY` / `S3_SECRET_KEY` from `infra/.env`, bucket `avatars`.
- [ ] Web console to see uploaded files: http://localhost:9001/rustfs/console/

### 12 Dec — Search fields and codes changed (Squad Meeting 2 with Team 11)
**For:** Nhật Anh (search, booking, reviews, events and notifications pages, #45/#46; seed data #30/#32), Edward (PR #47)
**Why:** the contract was updated on 11 Dec to match what we agreed with Team 11 ([External §4](api-contract/Team12_API_Contract_External.md#ep-search), commit `5ad7c63`).

- [x] **Edward (PR #47):** nothing to rename. The skeleton only has the paths (`/search`, `/providers/{providerId}/rooms`), no search fields or mocks yet (Edward, 12 Dec).
- [ ] **Nhật Anh (#45, search page):** use the new field names from the start:
  - `term` → `keyword`
  - `services` → `amenities`
  - `roomType` → `roomTypes` (a list) · `providerType` → `providerTypes` (a list)
  - remove `guests` from search and the room list; add `pageSize` (20)
  - the room list (`GET /providers/{providerId}/rooms`) now takes the same fields as search, with `cityId` required
- [ ] **Everyone building pages or seed data:** use the codes, not display text. The frontend shows its own labels.
  - Room types: `BUNK`, `SINGLE_TWIN`, `DOUBLE`
  - Amenities (7): `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`, `PRIVATE_BATHROOM`, `AIR_CONDITIONING`, `DISABLED_FACILITIES`
  - Provider types: `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` (not "Hotel" or "Motel/Hostel")
- [ ] **Search page:** show providers in the order PP returns them. Never re-sort, or paging repeats or skips providers.
- [ ] **Search → booking:** search sends no room or guest count. The customer picks a room first, then enters the number of rooms, adults and children, which go into the quote.
- [ ] **Event notifications:** a suggested provider can have `overallRating: null`. Show "no ratings yet". The list can also be empty.
- [ ] **Waiting for PP:** search and the room list give up after 5 seconds with `504 PARTNER_TIMEOUT`, so show a "partner unavailable, try again" message.

### 12 Dec — Kafka, resends and ratings (Squad Meeting 2)
**For:** Kiếm Minh (#36, #38, #40), Ngọc Tài (#37, #39)

- [ ] **#38 / #40:** PP creates our Kafka username and password (SASL/SCRAM over TLS) and sends them to us. We don't create Kafka users ourselves. Each team can write only to its own request topics and read only its own reply topics.
- [ ] **#40 (written in the security plan, PR #49), repeated in #37 / #38:** resend rule for all partner calls, as agreed with Team 11 (squad meeting #3): wait 5 s for a reply, then resend up to 3 times after 1, 3 and 9 s, with the same `messageId` and `correlationId`. After the last resend, report the partner unavailable and ignore late replies. Event requests are kept and retried later. **CP's own addition:** when a customer is waiting on screen (search, room list), CP stops after the first 5 s and shows `504 PARTNER_TIMEOUT`; this doesn't change what PP does.
- [ ] **#36:** a rating request names one `providerId` only, with no branch. All branches of a provider share one rating.
- [ ] **Still open (next squad meeting):** how PP and CP prove who they are on REST calls (a token or an API key). Until then, REST calls keep the `X-Service-Auth` header.

### 11 Dec — Backend build: Maven, Java 25
**For:** everyone
**Why:** decided on #26.

- [ ] Install **JDK 25** (e.g. Eclipse Temurin 25), set `JAVA_HOME` to it, and put its `bin` first on `PATH`. Check with `java -version`: it must say 25, not 1.8.
- [ ] You don't need to install Maven. The backend includes the wrapper: run `./mvnw` (Windows: `mvnw.cmd`).
- [ ] **Edward (#31):** the CI backend job runs `./mvnw -B verify` on Java 25 (`actions/setup-java`, `temurin`, `cache: maven`).

### 11 Dec — Branch and commit names
**For:** everyone
**Why:** written in the README (PR #48, card #25).

- [ ] Branches: `<type>/<card number>-<member>-<short-name>`, e.g. `feature/26-tai-backend-skeleton`. Use your first name (`tai`, `minh`, `edward`, `nhatanh`); a pair puts both names. Applies to new branches; existing ones keep their names.
- [ ] Commits: `<type>(<scope>): #<card number> <what changed>`, e.g. `feat(frontend): #27 add the login page`.
- [ ] PRs: write `Part of #<card>`, not `Closes #<card>`, so the card doesn't skip Staging. PRs go into `dev` (see the branch flow note above).

### Open questions

---

## Done

- **13 Dec — Guests can search without signing in:** `/cities`, `/search` and `/providers/{id}/rooms` are public (with throttling). Signing in is needed from the quote onwards: quote, booking, payment, reviews. Decided in the review of the security plan (PR #49, #40).
- **11 Dec — "File name too long" when pulling:** the long diagram and trace file names were shortened (commit `54d9303`). Just `git pull`; no Git setting needed.
