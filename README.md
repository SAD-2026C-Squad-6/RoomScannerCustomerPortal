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
| Node.js | **22 LTS** | the frontend (`npm install`, `npm run dev`) |
| Docker Desktop | any recent, with Compose v2 | the data stores (Postgres, Redis, RustFS) and Kafka |

Maven does **not** need installing: the backend includes the Maven wrapper, so run `./mvnw` (Windows: `mvnw.cmd`).

Shared editor settings are in `.editorconfig` (2-space indent, 4 for Java and XML, LF line endings). Most editors pick it up automatically; VS Code needs the EditorConfig extension.

How to run the stack and how to add a module or a page are added here as #26 (backend), #27 (frontend) and #28 (docker-compose) are merged.

## How we work

### Cards and reviews

- Every piece of work has a card on the board **RoomScanner Customer Portal**, with an assignee, a reviewer, a size and a target date.
- **One branch per card.** Work is merged into `dev` only through a pull request (see below).
- A PR is approved by a member who **did not write it**. Nobody reviews their own card.
- Cards move **one stage at a time**: In Progress → Review → Staging → Done.
- Commit from your own GitHub account, small and often.

### `dev` and `main`

```
card branch ──PR, 1 teammate approves──▶ dev ──PR at the end of each sprint, Tài approves──▶ main
```

- **`dev` is the default branch.** Start every card branch from the latest `dev` and open its PR into `dev`.
- A PR into `dev` needs one approval from a member who did not write it, and no conflicts. Then it is merged.
- Everyone tests on `dev`: features working together, frontend → backend → database.
- **At the end of each sprint**, once `dev` works end to end, Tài opens one PR from `dev` into `main`. Only Tài can approve it. `main` always holds the last tested sprint.
- After that merge, `main` is merged back into `dev` so the two match.
- Always merge with **Create a merge commit**. Squash and rebase are turned off: they would hide who wrote each commit and make `dev` and `main` drift apart.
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
