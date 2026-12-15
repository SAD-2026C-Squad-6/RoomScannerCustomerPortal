# RoomScanner Customer Portal

The Customer Portal (CP) of RoomScanner, built by Team 12 (Squad 6). Customers use it to search rooms, book and pay, manage Premium, follow events, get notifications and write reviews. Room data comes from the Provider Portal (Team 11) over Kafka.

## Repository layout

```
RoomScannerCustomerPortal/
├─ frontend/   React + Vite (one folder per module, mirroring the FE component diagrams)
├─ backend/    Spring Boot modular monolith (Maven + Java 25), one package per module
├─ infra/      docker-compose for the data stores, seed-data scripts
├─ docs/       design documents, API contract, meeting minutes, viva notes
└─ .github/    CI workflows
```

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
