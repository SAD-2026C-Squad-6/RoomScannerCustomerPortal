# RoomScanner Customer Portal

The Customer Portal (CP) of RoomScanner, built by Team 12 (Squad 6). Customers use it to search rooms, book and pay, manage Premium, follow events, get notifications and write reviews. Room data comes from the Provider Portal (Team 11) over Kafka.

## Repository layout

```
RoomScannerCustomerPortal/
├─ frontend/   React + Vite (one folder per module, mirroring the FE component diagrams)
├─ backend/    Spring Boot modular monolith (Maven + Java 25), one package per module
├─ infra/      Compose for the apps and data stores, seed-data scripts
├─ docs/       design documents, API contract, meeting minutes, viva notes
└─ .github/    CI workflows
```

## Run the local stack

In `infra/`, copy `.env.example` to `.env` once. Run `docker compose up -d --build --wait`.
Open http://localhost:5173 and check http://localhost:8080/actuator/health.
For port conflicts, rebuilds and resets see the [Docker guide](docs/setup/docker-guide.md).

## Local customer for backend development (#29)

To switch to host development, stop the application containers with `docker compose stop frontend backend` in `infra/`.

Use the backend skeleton (#26), PostgreSQL and the #30 development seed. A1 from #32 is
`liv.parker@example.com` with account and customer ID `10000000-0000-4000-8000-000000000001`.
With the data stores running, start the backend from `backend/` on your own machine.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev -Dspring-boot.run.arguments=--server.address=127.0.0.1
```

In PowerShell use `./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"`.
Only use this mode directly over loopback. Never expose it via a proxy (including local Vite), tunnel or deployment.

- Only an explicit, sole active `dev` profile enables the fixture. No profile, a default profile called dev,
  any mixed profile (including dev with prod) and `CP_DEV_CUSTOMER_ENABLED=false` all leave the
  filter, DevCustomerLookup and its fixture repository unregistered.
  Restart without `dev` or disable it before testing real login.
- Local customer routes in the #40 access matrix get A1 when the request has no identity or credentials.
  Try `curl -i http://127.0.0.1:8080/customers/me` without bearer or session cookies. Existing credentials follow the
  normal chain. The fixture never validates them or grants them a fallback identity. Public routes, admin,
  partner callbacks, Stripe and WebSockets are outside its scope.
- A controller can accept `java.security.Principal principal`. For a CUSTOMER, pass
  `UUID.fromString(principal.getName())` to the owning service. Require the principal and CUSTOMER role first.
  Ownership and active Premium checks still belong to the service. The fixture creates no token or session.
- The filter in `shared.security` calls `account.api.DevCustomerLookup` on each eligible request.
  Only Account queries the seed through its repository. A missing schema, unavailable database or
  missing/inactive A1 gives `503 DEV_CUSTOMER_UNAVAILABLE`. Check migrations and the #30 loader.
  The fixture never inserts seed rows. With A1 available but no profile controller yet, that request reaches
  the framework and returns 404. Once the controller lands, expect A1's profile.
- AccountApi.emailOf reads active customer addresses from PostgreSQL in every profile (#82).
  A missing customer has no address. Database failures propagate to the delivery worker for retry.
  Only the request fixture selects A1. Looking up an address never signs anyone in.
- This is a backend fixture only. The frontend still redirects signed-out users and sends a bearer when signed in.
  Before using Vite or nginx, restart the backend with `CP_DEV_CUSTOMER_ENABLED=false` and sign in
  with a real account. A same-host proxy can make every caller appear local. For Vite, set
  `VITE_USE_MOCKS=false` and `BACKEND_URL=http://127.0.0.1:8080` after disabling the fixture.
- Run `./mvnw verify` with Docker running. The fixture tests use temporary PostgreSQL tables and a
  test-only controller without the dev seed. Separate tests exercise the #30 seed and confirm that
  the default profile loads the reference lists without creating test accounts.

## Dev stub for Events (#73)

Until the real Events service lands (#85), the `dev` profile has a stand-in for `eventnotification.api.EventApi`, so
other modules can call it. It answers like the #32 seed and uses no database:

- `findNotifiable` knows A2's favourites F1 (E2, Ho Chi Minh City, in 20 days) and F2 (E3, Sydney, in 100 days), and
  returns empty when A2 is not Premium or for any other favourite. No reminder is due.
- Like the dev customer, it exists only when `dev` is the sole active profile. #85 deletes it.

## Notifications (#88)

The inbox (`GET /notifications`, `POST /notifications/{notificationId}/read`) and `eventnotification.api.NotificationApi`
are real. A notice is saved in the caller's transaction with one `core_outbox` row, and `deliverPending` sends it after
the commit: in-app through `NotificationPusher`, booking-confirmed and Premium-expired emails through Mailtrap. A failed
send is retried after 1, 5, 15 and 60 seconds, then marked `FAILED`; the inbox row always stays.

- **Mailtrap:** put the login of the Mailtrap Email Testing inbox in `infra/.env` (`MAIL_USERNAME`, `MAIL_PASSWORD`),
  never in Git. Without it the app still starts and `/actuator/health` stays UP; emails fail, are retried, then marked
  `FAILED`. Emails go to the Mailtrap inbox, never to a real address.
- **Registering needs that login too:** Account sends the activation email itself, through the same `EmailSender`.
  Without the login, `POST /auth/register` saves the account but answers `503 AUTH_DEPENDENCY_UNAVAILABLE`.
- **Delivery timer:** until the job runner exists, a timer calls `deliverPending(50)` every 5 seconds. Switch it off
  with `CP_NOTIFICATIONS_DELIVERY_TIMER=false`.
- **Still a stand-in:** `NotificationPusher` answers `OFFLINE` in every profile (no browser can be connected yet), so an
  in-app notice is marked `SENT` and the customer sees it in the inbox. The WebSocket adapter (#42) deletes it.
- **Other modules' interfaces** are taken only when they exist (outside `dev` they don't yet):
  no `PremiumApi` (#84) means nobody is Premium, so event notices are hidden from the inbox;
  no `EventApi` (#85) means an event notice can't be checked, so saving or sending it throws and is retried;
  no `AccountApi` (#96) or no address means the email is marked `FAILED` at once.
- Nothing is logged with an email address or a notice's text; a failed send keeps only the error type.

## Prerequisites

| Tool | Version | Used for |
|---|---|---|
| Git | any recent | cloning, branches |
| JDK | **25** (e.g. Eclipse Temurin 25) | the backend. Set `JAVA_HOME` to it and put its `bin` first on `PATH`; check with `java -version` |
| Node.js | **22**, version 22.22.2 or newer | the frontend. Install with `npm ci` (exact versions from the lockfile), run with `npm run dev` |
| Docker Desktop | any recent, with Compose v2 | the data stores (Postgres, Redis, RustFS); Kafka is hosted by Team 11. Install and use: [docs/setup/docker-guide.md](docs/setup/docker-guide.md) |

Maven does **not** need installing: the backend includes the Maven wrapper, so run `./mvnw` (Windows: `mvnw.cmd`).

Shared editor settings are in `.editorconfig` (2-space indent, 4 for Java and XML, LF line endings). Most editors pick it up automatically; VS Code needs the EditorConfig extension.

How to run the stack and how to add a module or a page are added here as #26 (backend), #27 (frontend) and #28 (docker-compose) are merged. Until then:

- **Frontend (#27, merged):** see [frontend/README.md](frontend/README.md). In short: `cd frontend`, `npm ci`, `npm run dev`.
- **Backend (#26):** see [backend/README.md](backend/README.md). In short: start the data stores in `infra/` (#28), then `cd backend` and `./mvnw spring-boot:run`.

## How we work

### Cards and reviews

- Every piece of work has a card on the board **RoomScanner Customer Portal**, with an assignee, a reviewer, a size and a target date.
- **One branch per card.** Work is merged into `dev` only through a pull request (see below).
- A PR is approved by a member who **did not write it**. Nobody reviews their own card.
- **The approval that counts is from the reviewer named on the card** (the "Reviewer" line at the bottom of the card). Don't merge until that person has approved, even if someone else approved first.
- Tài is requested automatically on every PR (`.github/CODEOWNERS`) for lead checks. That review is extra; it doesn't replace the named reviewer, except on cards where Tài *is* the named reviewer.
- Commit from your own GitHub account, small and often.

### Board stages

Cards move **one stage at a time**, without skipping any:

| Stage | A card is here when |
|---|---|
| In Progress | someone is working on it on a card branch |
| Review | its PR into `dev` is open and waiting for review |
| Staging | the PR is merged into `dev`, and the feature has been tested there together with the rest (frontend → backend → database) |
| Deployment | it runs in the Docker stack (`docker compose up`), with evidence on the card: a screenshot, a log or the steps checked |
| Done | everything in the card's Definition of Done is ticked |

Cards with nothing to run (documents, plans, editor settings) still pass through Deployment: write "Deployment check not applicable" and the reason on the card, then move it on. Anything runnable (code, Docker, infra) needs real Docker evidence, even if it is a setup card.

### `dev` and `main`

```
card branch ──PR, 1 teammate approves──▶ dev ──PR at the end of each sprint, Tài approves──▶ main
```

- **`dev` is the default branch.** Start every card branch from the latest `dev` and open its PR into `dev`.
- A PR into `dev` is merged when it has **one approval** from a member who did not write it, the **`CI result` check passes**, and there are no conflicts.
- Everyone tests on `dev`: features working together, frontend → backend → database.
- **At the end of each sprint**, once `dev` works end to end, a teammate opens one PR from `dev` into `main`, and Tài reviews and approves it. Only Tài can approve PRs into `main`, so Tài never opens this PR (nobody can approve their own PR). `main` always holds the last tested sprint.
- After that merge, `main` is merged back into `dev` so the two match.
- Always merge with **Create a merge commit**; squash and rebase are turned off. A merge commit keeps every original commit as it was and shows when each card was merged into `dev` and each sprint into `main`. It also keeps `dev` and `main` sharing the same history, which means fewer repeated-history problems at the next sprint merge.
- A bug found on `main` is fixed on a `fix/` branch into `dev`, and reaches `main` at the next sprint merge.
- Nobody pushes straight to `dev` or `main`.

### Branch names

```
<type>/<card number>-<member>-<short-name>
```

| Type | Use for | Example |
|---|---|---|
| `feature` | new code | `feature/26-tai-backend-skeleton` |
| `fix` | a bug fix | `fix/52-nhatanh-unread-count` |
| `docs` | documents only | `docs/13-minh-sprint2-retro` |
| `chore` | setup, config, CI, tooling | `chore/31-edward-ci` |

- **`<member>`** is the first name of whoever works on the branch: `tai`, `minh`, `edward` or `nhatanh`.
- When two people pair on a branch, put both: `feature/36-minh-nhatanh-rating-read`.
- Use lowercase and no accents, with words joined by `-`.

### Commit messages

```
<type>(<scope>): #<card number> <what changed, present tense>
```

| Type | Use for |
|---|---|
| `feat` | a new feature or page |
| `fix` | a bug fix |
| `docs` | documents only |
| `test` | adding or fixing tests |
| `refactor` | code changes that don't change behaviour |
| `chore` | setup, dependencies, config |
| `ci` | CI workflows |
| `build` | build files (Maven, Vite, Dockerfiles) |

The scope is `frontend`, `backend`, `infra` or `ci`. Leave it out for `docs`.

Examples:

```
feat(backend): #26 add one package per module
fix(frontend): #27 only lower unreadCount for unread items
build(infra): #28 add core Postgres and the two review shards
docs: #13 sprint 2 retro minutes
```

**Pair programming:** the partner is credited on the last line of the commit message, using their GitHub no-reply email (GitHub → Settings → Emails):

```
feat(backend): #36 add the rating read port

Co-authored-by: Partner Name <12345678+username@users.noreply.github.com>
```

### Pull requests

- **Title:** `#<card number> <card title>`, e.g. `#27 Frontend skeleton: React + Vite, routing, API-client layer`.
- **Body:** what changed, how to test it, and `Part of #<card number>`. The PR template (`.github/pull_request_template.md`) fills this in for you.
- Write **`Part of #27`**, not `Closes #27`. "Closes" shuts the card as soon as the PR merges, which skips the Staging stage.
- The reviewer leaves their feedback in the PR. The author replies to each point with how it was fixed.
