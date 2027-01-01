# Team rules and decisions

_The rules and decisions that stay true until we change them. Things to **do** are in `docs/team-notes.md`; this file
is what to **follow**. Moved here from the team notes on 16 Dec 2026 (each rule keeps its original date). To change a
rule, edit it here and tell the team in a note._

**Contents:** [1. Git and pull requests](#1-git-and-pull-requests) · [2. Backend](#2-backend) ·
[3. Frontend](#3-frontend) · [4. Decisions: account and login](#4-decisions-account-and-login) ·
[5. Decisions: Premium, events and notifications](#5-decisions-premium-events-and-notifications) ·
[6. Decisions: search and booking](#6-decisions-search-and-booking) · [7. Decisions: reviews](#7-decisions-reviews) ·
[8. Kafka and Team 11](#8-kafka-and-team-11)

---

## 1. Git and pull requests

**Branch flow (12 Dec).** The team agreed to test everything together on `dev` and keep `main` for tested sprints only.
Full rules are in the README (PR #48).

```
card branch ──PR, 1 teammate approves──▶ dev ──PR at the end of each sprint, Tài approves──▶ main
```

- **`dev` is the default branch.** Start card branches from the latest `dev` (`git checkout dev && git pull`, then
  `git checkout -b <branch>`) and open PRs into `dev`.
- A PR into `dev` needs **one approval from a teammate** who didn't write it, and the **`CI result` check** must pass.
  If you push again after the approval, it is removed and needs a new one.
- **CI is required** (13 Dec): `CI result` must pass before anything merges into `dev` or `main`. Docs-only PRs pass
  straight away. A PR opened before 12 Dec has no run yet: press **Update branch** to start one.
- **Merge commits only.** Squash and rebase are turned off, so every original commit stays and the history shows when
  each card was merged.
- Nobody can push straight to `dev` or `main` (Tài's docs-only edits to `dev` are the one exception). Test features
  together on `dev` (frontend → backend → database).
- **End of each sprint:** **a teammate** opens one PR `dev` → `main`, and Tài reviews and approves it (nobody approves
  their own PR, and only Tài approves into `main`). Then `main` is merged back into `dev`.
- **Small fixes** (13 Dec): for a change of a line or two, Tài pushes the fix to the PR branch, comments what changed,
  and merges. The author runs `git pull` afterwards. Bigger changes go back to the author as review comments.
- **Approvals that GitHub drops (26 Dec).** A push removes the approval, and so does the merge of another PR that yours is built on. Look at the
  approval right before you merge. Tài may merge such a PR with admin rights when its reviewers had approved it and since then nothing changed, or
  only something small did, like a small conflict with `dev`. The checks must be green, and a comment on the PR gives the reason. Not when the
  code changed after the approval, and not while a reviewer's point is open.
- **Branches stay until the sprint ends** (13 Dec). Don't delete merged branches; they are cleaned up after the sprint.
- **After a merge:** `git checkout dev && git pull`. If `frontend/` changed, run `npm ci` in `frontend/` again.

**Names (11 Dec, README, PR #48).**
- Branches: `<type>/<card number>-<member>-<short-name>`, e.g. `feature/26-tai-backend-skeleton`. Use your first name
  (`tai`, `minh`, `edward`, `nhatanh`); a pair puts both names. Existing branches keep their names.
- Commits: `<type>(<scope>): #<card number> <what changed>`, e.g. `feat(frontend): #27 add the login page`.
- PRs: write `Part of #<card>`, not `Closes #<card>`, so the card doesn't skip Staging. PRs go into `dev`.

**Board stages (12 Dec, 13 Dec).** In Progress → Review → Staging → Deployment → Done, one at a time.
- Staging = merged into `dev` and tested there. Deployment = runs in the Docker stack, with evidence on the card.
- Docs and setup cards still pass through Deployment, with "Deployment check not applicable" and the reason on the card.
  That is only for docs or editor-only cards. Anything runnable (Docker, infra, code) needs real Docker evidence; for
  example, #28 shows `docker compose up` working.
- **What Docker evidence shows (20 Dec, #81; updated 28 Dec).** The full stack runs the default profile, so the dev
  customer and the pretend payment are off in Docker. Since #82 (real login, 23 Dec) the evidence also shows signed-in flows,
  with a real sign-in. For the test accounts, use [the full setup](setup/full-stack.md). Don't switch the stack to the `dev`
  profile or fake a login.
- The card's Definition of Done says "Merged to `dev`".
- **Pull requests on the board (16 Dec)** have two columns of their own: **PR Review** (open) and **Archive** (merged).
  Cards never go into these two, and PRs never go into the card columns.

**Tracking docs (16 Dec).** After a PR merges, update `docs/M2-progress-tracker.md`, `docs/M2-contribution-tracker.md`
and the matching item in `docs/team-notes.md`. If your card moves and a file is behind, fix your own cells.
- New plans go into `docs/plans/<area>/` (28 Dec): `backend`, `frontend`, `data`, `infra`, `review` or `security`.
- When a PR changes a table, the dictionary to edit is `docs/diagram/m2_diagram/ERD docs/CP-data-dictionary.md`, never the copy in `m1_diagram/`.

---

## 2. Backend

**Setup (11 Dec, 14 Dec).**
- Install **JDK 25** (e.g. Eclipse Temurin 25), set `JAVA_HOME` to it, and put its `bin` first on `PATH`. Check with
  `java -version`: it must say 25, not 1.8. You don't need to install Maven: run `./mvnw` (Windows: `mvnw.cmd`).
- Install Docker Desktop (`docs/setup/docker-guide.md`). Check that `./mvnw verify` passes in `backend/` and
  `/actuator/health` shows UP. Read `docs/setup/backend-skeleton-guide.md` before adding backend code.
- CI runs `./mvnw -B verify` on Java 25 (`actions/setup-java`, `temurin`, `cache: maven`).

**Package rule: follow the M1 design (15 Dec, PR #63, #26).** Our graded M1 backend design
(`docs/diagram/m1_diagram/BE docs/CP-backend-container.md` §2.2, `BE-component-diagrams.md` §2.2) has Premium on its own, Events
and notifications as one module, and controllers calling an internal API interface. We follow M1, so the code matches
the diagrams.
- **Modules (fixed; don't add or rename without changing card #26 first):** `account`, `search`, `bookingpayment`,
  `premium`, `eventnotification`, `review`, `shared`.
- **5 folders in every business module:** `api/` (external interface + external DTOs, the only thing other modules may
  import), `controller/`, `service/` (internal API interface + the services that implement it), `repository/`
  (entities + repositories), `dto/` (request/response DTOs). No `web/`, `internal/`, `impl/` or `util/`.
- **Layers:** controller → `XxxInternalApi` (interface in `service/`) → `XxxService` → repository. A service usually
  implements two interfaces: the internal one and the `api/` one. Example: `CountryController` → `CountryInternalApi`
  ← `CountryService`. Call other modules only through their `api` interface, never their services or repositories.
- **These rules are checked by a test, not only by the reviewer (20 Dec; card #102, on `dev` since 27 Dec).** Common Requirements
  §5.2 asks us to _enforce_ layer access. `ModuleRulesTest` (ArchUnit) makes `./mvnw verify` and CI fail when:
  1. a class uses another business module except through its `api` package. This is also true for classes in `shared`; `shared`
     itself may be used by everyone;
  2. a controller uses anything but its module's `XxxInternalApi`, its `dto/` and `shared` (no repositories, entities or service
     classes, and no `api/`). A record declared inside the `XxxInternalApi` counts as part of it;
  3. a `repository/` class is used by anything but the `service/` and `repository/` classes of the same module;
  4. an `api/` class uses its own module's `repository/`, `dto/`, `service/` or `controller/` (entities and internal DTOs
     never leave the module; `api/` has its own DTOs);
  5. a business module has a package other than the five folders.
  A failing check is fixed in the code, never by loosening the rule;
  a real need for an exception is raised with Tài first.
- **Repositories stay in `repository/` (20 Dec).** We don't move them next to the services and make them non-public, as
  the Week 5 example does; rule 3 above gives the same protection without moving files in every open PR.
- **Two-way calls between modules are allowed through `api/` only,** with `ObjectProvider` where Spring would otherwise
  loop at start-up (#33 §5.1). We don't use Java Modules (`module-info.java`), because they refuse two-way imports
  and the test above already enforces the rules (decided 20 Dec).
- **Shared module:** `eventnotification` has two owners. Edward's classes start with `Event…`, Nhật Anh's with
  `Notification…`.
- **Where the interfaces live:** `bookingpayment.api` → `BookingPaymentApi` (#33) · `premium.api` → `PremiumApi` (#34)
  · `eventnotification.api` → `EventApi` (#34), `NotificationApi`, `NotificationPusher` (#35),
  `NotificationPushEligibility` (decided 15 Dec) · `review.api` → `RatingReadApi`, `BookingReviewReadApi` (#36) ·
  `search.api` → `SearchApi` (with `timeZoneOf(cityId)`) · `account.api` → `AccountApi` (with `emailOf(customerId)`).

**Code rules (14 Dec).**
- Errors: throw `ApiException(status, CODE, message)`; never write your own exception handler.
- Tables only by Flyway files in `backend/src/main/resources/db/migration/core/`, named
  `V<yyyyMMddHHmm>__<module>_<what>.sql`. Never edit a migration once it is on `dev`, not even a comment in it: Flyway then refuses to start.
- Don't edit the seed files (`db/seed/`) for small corrections either: a changed file loads again and moves all dates, which count from the day of loading.
- **Migration order (17 Dec, Minh's review of the Sprint 3 plan):** a migration's version must be later than every
  migration that creates a table it points to, whichever PR merges first. Sprint 3 uses these slots:

  | Version | Tables | Card | Needs |
  |---|---|---|---|
  | `V202612140100` | `country` (merged) | #26 | |
  | `V202612171612` | `account`, `customer`, `sso_identity`, `activation_token`, `refresh_token` | #76 | `country` |
  | `V202612180900__shared_reference` | `currency`, `city` | #75 | `country` |
  | `V202612181000__premium_subscription` | `premium_subscription` | #77 | `customer`, `currency` |
  | `V202612181100__bookingpayment_orders` | `booking_order`, `kafka_request`, `core_outbox` | #75 | `customer`, `currency` |
  | `V202612181200__bookingpayment_payments` | `payment_attempt`, `booking_command`, `booking_mirror`, `return_payout` | #75 | `booking_order`, `premium_subscription`, `kafka_request` |
  | `V202612181300__eventnotification_events` | `regional_event`, `event_favorite` | #77 | `city`, `account`, `customer` |
  | `V202612181400__eventnotification_notifications` | `notification`, `notification_suggestion` | #78 | `booking_order`, `premium_subscription`, `regional_event` |

  A card may use more files than shown, but each version stays inside its slot. A local database that already ran a
  later version refuses an earlier one: run `docker compose down -v` after pulling. `inbox_message` came with the Kafka
  link (`V202612251200`), the review tables with the review module.
- Redis: inject by name, `@Qualifier(RedisConfig.AUTH)` (tokens, lockout) or `RedisConfig.CACHE` (rating stats).
- The review shards are not in `application.yml`; the review module opens them from the `review_shard` table (BE-M07).
- The payment side takes `PremiumApi` through `ObjectProvider` to avoid a startup loop; Premium takes
  `BookingPaymentApi` normally (#33 §5.1).
- Push eligibility (15 Dec): keep `NotificationPushEligibility.mayPush(customerId, notificationId)`. A check only in the
  worker misses a favourite removed while the notice waits in the queue, so the socket adapter checks once more right
  before an EVENT frame goes out.
- `dedupe_key` = `{customerId}:{channel}:` + the event part, as in the data dictionary.
- `premium_subscription` has nullable `payment_ref` and `failure_reason` (#33 §10), so Premium never reads
  `payment_attempt`.

**Avatar storage is RustFS, not MinIO (12 Dec, #28).** MinIO removed its free Docker images in September 2026. Nothing
changes in Java: use the normal AWS S3 SDK with **path-style** addressing (`forcePathStyle(true)`), endpoint
`http://localhost:9000`, keys `S3_ACCESS_KEY` / `S3_SECRET_KEY` from `infra/.env`, bucket `avatars`. Web console:
http://localhost:9001/rustfs/console/.

**Secrets (13 Dec).** The Kafka username and password from Team 11, the Stripe keys and the Mailtrap login live only in
`.env` or environment variables: never in Git, never in logs.

**Cross-site calls (13 Dec).** Browsers hide the `Retry-After` header on cross-site calls. Our setup is same-site (Vite
proxy / nginx), so it works as is; if the backend is ever called cross-site, send
`Access-Control-Expose-Headers: Retry-After`.

---

## 3. Frontend

**Styling (12 Dec): Tailwind CSS v4** with the Vite plugin. `src/styles/global.css` keeps `@import "tailwindcss";` plus
the shared theme in `@theme`; styling rules are in the frontend README. Put repeated class lists in the shared UI
components (`Button`, `Label`, …), not copied across pages. Use `sm:` / `md:` / `lg:` so every page works on mobile and
desktop (a UX/UI rubric point).

**Naming (15 Dec, naming audit against M1).**
- The shared error box is `ErrorBox` (`shared/ui`). One shared `RatingLabel` (`shared/ui`): "4.6 / 5", or "No ratings
  yet" for `null`.
- Store names end in `Store`: `authStore`, `bookingDraftStore`, `membershipStore`, `notificationStore`.
  `profileStore` is a fifth global store (the header needs the avatar on every page).
  `premiumPurchaseStore` is a sixth (21 Dec, PR #109): the Premium purchase started in this tab, written only by
  Payment and read by Membership on `/premium/result`; it empties on a session change like the other customer stores.
- Folders: `shared/hooks/` is allowed; inside a module `constants/` and `utils/` are allowed next to `ui/`, `hooks/`,
  `services/`. `ui/my-bookings` (M1 "My Bookings").
- `shared/ui` is only for parts two or more modules use (`PhoneInput`, `CountrySelect`, `BackLink` stay shared;
  `GoogleButton` lives in the Auth module).

**Codes, not display text (12 Dec).** The frontend shows its own labels.
- Room types: `BUNK`, `SINGLE_TWIN`, `DOUBLE`.
- Amenities (4): `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`.
- Provider types: `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` (not "Hotel" or "Motel/Hostel").

**Wording (30 Dec).** "Favourites" everywhere, the Australian spelling. Without Premium, the events page says "Regional events are available with
Premium." The titles in My bookings stay as in the SRS: "Pending and Active", "Not Reviewed".

**Pages.**
- Search: show providers in the order PP returns them; never re-sort, or paging repeats or skips providers.
- Search → booking: search sends no room or guest count. The customer picks a room first, then enters rooms, adults and
  children, which go into the quote.
- Waiting for PP: search and the room list give up after 5 seconds with `504 PARTNER_TIMEOUT`; show a "partner
  unavailable, try again" message.
- Event notifications: a suggested provider can have `overallRating: null` (show "no ratings yet"), and the list can be
  empty.
- Activation page (13 Dec): an "Activate account" button, not an automatic call when the page opens. Links last 24 h and
  work once.
- Sign out must clear profile, membership, notifications and the booking draft (`useLogout`).
- Frontend mocks follow the contract: `passportNumberMasked`, JPEG/PNG only, `422 INVALID_IMAGE`, a 15-minute lock.

---

## 4. Decisions: account and login

Decided in the reviews of the security plan (#49) and the account/profile addendum (#58), 13 Dec.
- **Refresh token in an HttpOnly cookie:** the session survives a reload and the return from Stripe. Single tab only for
  Sprint 3; cross-tab coordination is later. CSRF uses Spring's cookie repository.
- **Lockout:** 5 wrong passwords in 60 s lock the account for **15 minutes**. The answer is `423` with `Retry-After`
  (seconds); the frontend shows a countdown from it.
- **Passport** is never shown in full. The profile returns `passportNumberMasked` (last 4 characters), read-only.
- **Avatar:** JPEG and PNG only in Sprint 3, max 5 MiB, stored as a 256×256 JPEG in RustFS; WebP later.
- **Guests can search without signing in** (13 Dec): `/cities`, `/search` and `/providers/{id}/rooms` are public (with
  throttling). Signing in is needed from the quote onwards: quote, booking, payment, reviews.

## 5. Decisions: Premium, events and notifications

Decided in the review of the Premium & events interface (PR #57, #34), 13 Dec.
- **Premium is checked on the server on every Premium-only call.** The token has no Premium claim. The frontend re-reads
  `GET /subscriptions/me` after Stripe, on reload, and after any `403 PREMIUM_REQUIRED`.
- Edward builds the admin event endpoints (`POST/PUT /admin/events`) as well.
- An hourly job sends the **Premium expired** notice and email on the day Premium ends (CP-SUB-S02): `PremiumApi.claimExpiredPeriods`
  → `NotificationApi.notifyPremiumExpired` → `markExpiryNotified`. A renewal is not an expiry. No earlier reminder.

## 6. Decisions: search and booking

Changed at Squad Meeting 2 with Team 11 (12 Dec); see [External §4](api-contract/Team12_API_Contract_External.md#ep-search).
- Field names: `term` → `keyword`, `services` → `amenities`, `roomType` → `roomTypes` (a list), `providerType` →
  `providerTypes` (a list); `guests` is removed from search and the room list; `pageSize` is 20.
- The room list (`GET /providers/{providerId}/rooms`) takes the same fields as search, with `cityId` required.

## 7. Decisions: reviews

How the SRS rating rules ("two preset feedback options for each rating group") become the form (13 Dec, PR #52).
- **Form, one row per subcategory** (Service, Friendliness, Room): stars, then two optional tick-chips. **Overall** is its
  own 1–5 score with no chips, never the average of the three.
- **Chips follow the star group:** no stars → no chips; 1–2★ → the two LOW options, 3★ → MID, 4–5★ → HIGH. The customer
  ticks 0, 1 or 2. Changing stars inside a group keeps the ticks; changing to another group swaps the chips and clears
  the ticks (the backend rejects a code from the wrong group).
- **Submit** sends stars + ticked codes per subcategory, e.g. `service: { stars: 3, feedback: ["SERVICE_MID_2"] }`.
- **Hotel page statistics:** average + count per subcategory, and per option count + percent (percent = reviews that
  chose the option ÷ reviews with that subcategory, so options can add up past 100%). No ratings yet → average `null`,
  count 0: show "No ratings yet", not 0★.
- **Comment paging** (agreed with Team 11, 13 Dec): optional `commentsCursor` + `commentsLimit` (1–20, default 20), same on
  Kafka and REST. If any review changes between two pages the answer is `COMMENTS_CHANGED` (409 on REST): load again from
  page one.
- **Re-review after deletion is allowed:** "one review per booking" counts active reviews only.
- A rating request names one `providerId`, or up to 50 `providerIds` for the overall rating only (agreed 28 Dec), with no branch; all branches of a provider share one rating (#36).

## 8. Kafka and Team 11

From Squad Meeting 2 (11 / 12 Dec), the Kafka plans (#37, #38) and Team 11's answers of 21 Dec.
- **Each team develops on its own broker.** Ours runs in Docker, with the fake Provider Portal next to it (#39). For the **joint
  test and the demo** we connect to Team 11's broker over Tailscale (their answer of 28 Dec).
- Team 11 creates our Kafka username and password; we don't create Kafka users ourselves. The login, and who writes and
  reads each topic, are agreed: see `docs/team11-agreements.md`, parts 1 and 2.
- **Resend rule for all partner calls:** wait 5 s for an answer, then send the same message again up to 3 times, after 1, 3
  and 9 s, with the same `messageId` and `correlationId`. After the last resend:
  - **Questions** (cities, search, rooms, quote, review check, ratings) are dropped. Report the partner as unavailable and
    ignore a late answer.
  - **Changes** (booking, cancel, outcome, payout, event request) are kept and sent again every 60 s for up to an hour. After
    that, a person from each team settles it. A late answer still counts.
  - **`event.notification` is accepted even after the hour,** because Team 11 may still be waiting for our ratings.
  - **CP's own addition:** when a customer is waiting on screen (search, rooms, quote, review check), CP stops waiting after the first
    5 s and shows `504 PARTNER_TIMEOUT` (the resends still go out). This doesn't change what Team 11 does.
- **No REST between the portals** (22 Dec): every call goes over Kafka, so there is no `X-Service-Auth` header. Team 11's
  Catalogue side agreed on 28 Dec, and their Booking side on 30 Dec (booking outcomes and payouts).
- **What we agreed with Team 11 is in `docs/team11-agreements.md`.** New questions and reminders for them go into its part 10, the one list we send them; an answered one
  moves to part 11. When they send
  us a new document, we answer it in its own short file. Answered files move to `docs/archive/team11/`.
