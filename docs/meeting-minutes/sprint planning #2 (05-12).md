# Sprint Planning #2 — 5 Dec 2026 (Sat) · Iteration 2 (6 – 14 Dec 2026)

> **Updated 10 Dec:** Sprint 2 was re-planned (see [Re-plan, 10 Dec](#re-plan-10-dec)). The sprint now ends **Mon 14 Dec**, and the backlog below shows the current assignees, reviewers and target dates.

**Type:** Sprint planning for Milestone 2, held right after [internal meeting #5](internal%20meeting%20%235%20(05-12).md)
**Team:** Huỳnh Ngọc Tài · Trương Kiếm Minh _(backend)_ · Nguyen Vo Truong Toan (Edward) · Kim Nhật Anh _(frontend)_
**Logged by:** Huỳnh Ngọc Tài
**Present:** all four members

## Milestone 2 at a glance

- **Due:** Wed 13 Jan 2027, 18:00. One squad zip with:
  - the source code, already loaded with initial data;
  - each team's GitHub contribution statistics, in the report;
  - one contribution declaration per team.
- **Scope (unchanged from Milestone 1):**
  - frontend Medium;
  - backend Medium, as a modular monolith in Spring Boot;
  - Ultimo for the Kafka integration with Team 11, Google SSO, the 2-month event timing and the sharded reviews.
  - **Stretch:** 2 headless components, decided in Sprint 4.
- **Stack:** React + Vite · Spring Boot · PostgreSQL (core + 2 review shards) · Redis × 2 · Kafka · Stripe sandbox · Mailtrap · MinIO, all in Docker.

### Release plan (the latest end date of each sprint)

| Sprint | Latest end | Goal |
|---|---|---|
| 2 (this one) | ~~Fri 11 Dec~~ **Mon 14 Dec** (moved 10 Dec) | Project setup, module interfaces, Kafka topics frozen with Team 11, design prep |
| 3 | Mon 21 Dec (starts Tue 15 Dec) | Simplex + Medium core: register/login, search over Kafka, booking + Stripe payment, reviews, profile, with their screens and seed data |
| 4 | Thu 31 Dec | Ultimo: Google SSO, events + the 2-month reminder, review shards + rating cache, live notifications; end-to-end test with Team 11; decide on headless components |
| 5 | Wed 6 Jan | **Code freeze 6 Jan.** Fixes, final component diagrams, report, contribution declaration, presentation rehearsal |
| Buffer | 7 – 13 Jan | Fixes, the zip and rehearsal only; submit as early as possible |

**Pull-forward rule:** if a sprint's goal is done before its end date, the next sprint starts right away. Its cards move into the current iteration, and we don't wait for the calendar.

## Sprint goal

By **Mon 14 Dec** (first planned for Fri 11 Dec), anyone on the team can clone the repo and start the whole stack with one command (`docker compose up`), with seed data loaded. Every module has an empty, agreed shape (interfaces and DTOs). The Kafka topics are frozen with Team 11. So from Sprint 3 each member can build their own part without waiting for the others.

## Decisions

- **One repo for frontend and backend:** `RoomScannerCustomerPortal`, with `frontend/`, `backend/`, `infra/`, `docs/` and `.github/`.
  - The board belongs to the organisation and could hold more repos, but one repo keeps the team's GitHub statistics in one place and gives one docker-compose for marking.
- **Ngọc Tài does the project setup first.** The others prepare their parts meanwhile (see the backlog) and start building once the skeleton is merged.
- **Who builds what.** The backend is the heavier side, so the frontend members also each own a simple backend module:

| Member | Backend | Frontend |
|---|---|---|
| Ngọc Tài | Booking & payment (Stripe checkout + webhook); the Kafka partner client; the 2-month event reminder job | reviews frontend PRs on booking/payment |
| Kiếm Minh | Account & security (JWE, lockout, Google SSO); review shards + rating cache; WebSocket channel setup | reviews frontend PRs on account/reviews |
| Edward | Premium & events, the simple part: Premium status, favourite events, regional event list | payment, Premium and account pages; shared layout and navigation |
| Nhật Anh | Notifications, the simple part: inbox, email via Mailtrap, push on the WebSocket channel | search, booking, my bookings, reviews, events, notifications pages |

- **Working in parallel:** modules talk only through interfaces and DTOs, agreed in a short PR before they are built. Until the real parts exist:
  - backend endpoints run with a dev profile that uses a fake signed-in user;
  - Premium calls a `PaymentPort` stub;
  - notifications push through a `NotificationPusher` that only logs;
  - the frontend uses mock responses (MSW) from the API contract;
  - Kafka is answered by a local fake-PP responder.
- **Reviews:**
  - Ngọc Tài reviews Edward's backend PRs, and Kiếm Minh reviews Nhật Anh's.
  - **Hand-off cards get two reviewers** (added 10 Dec): when a backend design is used by a frontend page, a backend member checks the backend half and the frontend member who builds that page checks that it fits. The card says what each reviewer checks.
  - Nobody reviews their own card.
  - The first PR of each of those modules is done in pairs.
  - If the backend still feels heavy after Sprint 3, Ngọc Tài or Kiếm Minh takes a frontend page.

## How we work in Milestone 2

- **GitHub:**
  - every member commits from their own account, small and often (the brief penalises infrequent GitHub use);
  - one branch per card, merged by PR and approved by someone who didn't write it;
  - for pair programming, the partner is added with a `Co-authored-by:` line.
- **Board flow:** unchanged from Milestone 1. Every card has an assignee, a reviewer, a size, a target date and the team Definition of Done.
- **Meetings:** stand-ups every Wednesday and Saturday; sprint planning at the start of each sprint; review and retro at the end.

## Sprint backlog

Estimates are story points (XS = 1 · S = 2 · M = 3 · L = 5). Live status is on the board. The work is split into small cards with one assignee each, so the workload is spread out and every member has their own visible tasks.

**New cards (Iteration 2), as re-planned on 10 Dec.** Cards not yet started have Start = Thu 10 Dec; #27, #31 and #34 kept their start of 6 Dec because Edward had already begun them.

| Card | Task | Assignee | Reviewer | Est. | Target |
|---|---|---|---|---|---|
| #25 | [Setup] Repo layout, branch rules and README | Ngọc Tài, Edward | Kiếm Minh, Nhật Anh | 2 | Fri 11 Dec |
| #26 | [Setup] Backend skeleton: Spring Boot app with one package per module | Ngọc Tài | Kiếm Minh | 3 | Sat 12 Dec |
| #27 | [Setup] Frontend skeleton: React + Vite with routing and an API-client layer | Edward | Nhật Anh | 3 | Fri 11 Dec |
| #28 | [Setup] docker-compose for the data stores | Ngọc Tài | Kiếm Minh | 2 | Sat 12 Dec |
| #29 | [Setup] Dev profile with a fake signed-in user | Kiếm Minh | Ngọc Tài | 1 | Sun 13 Dec |
| #30 | [Setup] Seed-data loader | Nhật Anh | Ngọc Tài | 2 | Mon 14 Dec |
| #31 | [Setup] CI: build and test the frontend and backend | Edward | Kiếm Minh | 2 | Sun 13 Dec |
| #32 | [Data] Seed-data plan: which records each feature needs | Nhật Anh | Ngọc Tài | 2 | Fri 11 Dec |
| #33 | [Design] Interface + DTOs: payment port used by Premium | Ngọc Tài | Edward | 1 | Sun 13 Dec |
| #34 | [Design] Interface + DTOs: Premium & events module | Edward | Ngọc Tài | 2 | Sun 13 Dec |
| #35 | [Design] Interface + DTOs: notifications | Nhật Anh | Kiếm Minh | 2 | Sun 13 Dec |
| #36 | [Design] Interface + DTOs: rating read for reviews | Kiếm Minh | Ngọc Tài (backend interface) · Nhật Anh (fits the reviews pages) | 1 | Sun 13 Dec |
| #37 | [Integration] Freeze the Kafka topics and message shapes with Team 11 | Ngọc Tài | Kiếm Minh | 3 | Mon 14 Dec |
| #38 | [Integration] Agree where Kafka runs for the squad | Kiếm Minh | Ngọc Tài | 2 | Sat 12 Dec |
| #39 | [Integration] Plan the fake Provider Portal responder | Ngọc Tài | Kiếm Minh | 2 | Mon 14 Dec |
| #40 | [Design] Security plan: JWE tokens and login lockout | Kiếm Minh | Ngọc Tài (backend) · Edward (tokens in the HTTP library, lockout message) | 2 | Sun 13 Dec |
| #41 | [Design] Google SSO flow plan | Kiếm Minh | Ngọc Tài (security, Auth Redis) · Edward (sign-in screens) | 2 | Sun 13 Dec |
| #42 | [Design] WebSocket connection and auth plan | Kiếm Minh | Ngọc Tài (backend) · Nhật Anh (socket client, notifications page) | 2 | Sun 13 Dec |
| #43 | [Design] Components + API calls: payment and Premium pages | Edward | Nhật Anh | 2 | Sun 13 Dec |
| #44 | [Design] Components + API calls: account pages and the shared layout | Edward | Nhật Anh | 2 | Sun 13 Dec |
| #45 | [Design] Components + API calls: search, booking and my bookings | Nhật Anh | Edward | 3 | Sun 13 Dec |
| #46 | [Design] Components + API calls: reviews, events and notifications | Nhật Anh | Edward | 2 | Sun 13 Dec |

**Carried over:**

| Card | Task | Assignee(s) | Reviewer(s) | Est. | Target |
|---|---|---|---|---|---|
| #22 | Peer review, Milestone 1 | all four | Ngọc Tài collects | 2 | Mon 7 Dec, 9:00 (moved by the lecturer) · **Done 9 Dec** |
| #24 | Viva prep: cross-explain the backend and frontend design | all four | each other | 2 | interview Wed 9 Dec · **Done 9 Dec** |
| #13 | Sprint review & retro minutes (stays in the Documentation column) | Ngọc Tài, Kiếm Minh | Edward, Nhật Anh | 2 | Sat 19 Dec |
| #2 | Internal stand-up minutes (recurring) | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | 2 | each meeting |

**Total:** 22 new cards · 45 points, plus 4 carried over (8 points).

**Load per member (new cards, plus the shared #13):**

| Member | Points | Cards | Reviews |
|---|---|---|---|
| Ngọc Tài | 15 | 7 | 9 |
| Kiếm Minh | 12 | 7 | 7 |
| Edward | 13 | 6 | 6 |
| Nhật Anh | 11 | 5 | 7 |

## Risks

- **Ngọc Tài is a bottleneck early on:** the setup blocks everyone's building. Mitigation: the others' Sprint 2 cards are prep work that doesn't need the skeleton, and the skeleton is merged in small PRs so people can start before it's complete. Since 10 Dec, four setup cards are shared out (#29 Kiếm Minh, #30 Nhật Anh, #31 Edward, #25 with Edward), and the backend skeleton (#26) and docker-compose (#28) come first because #29, #30 and #31 build on them.
- **Kafka depends on Team 11:** where it runs and the final topics need their agreement. Mitigation: freeze the topics this sprint and use the fake-PP responder until the Sprint 4 end-to-end test.
- **Holidays (late Dec – early Jan):** less time than the calendar suggests. That is why the sprints end early and the build freezes on 6 Jan.
- **Milestone 1 leftovers** (re-exporting the diagrams and PDFs with Team 11, and the review points in the design docs): done alongside Sprint 3, not before the setup.

## Re-plan, 10 Dec

Decided by Ngọc Tài as team lead on Thu 10 Dec; the board was updated the same day.

- **Workload evened out.** Ngọc Tài had 20 of the 45 points. Moved: #29 to Kiếm Minh (it sits next to his security plan), #30 to Nhật Anh (it follows her seed-data plan), #31 to Edward, and #25 is now shared with Edward. #13 is shared by Ngọc Tài and Kiếm Minh. Result: 15 / 12 / 13 / 11 points.
- **Reviewers fixed.** After the moves, #29, #30 and #31 would have been reviewed by their own assignee, so they got new reviewers. #27 (a frontend card) is now reviewed by Nhật Anh, and the four plans that hand off to a frontend page (#36, #40, #41, #42) have a backend and a frontend reviewer.
- **Dates moved.** The first targets (8 – 11 Dec) were too tight, and #25 – #27 were already past them. Sprint 2 now ends **Mon 14 Dec**, in dependency order: the repo layout, the seed-data plan and the frontend skeleton review by Fri 11; the backend skeleton, docker-compose and the Kafka location by Sat 12; the cards that build on them and the design cards by Sun 13; the seed loader, the Kafka freeze with Team 11 and the fake-PP plan by Mon 14.
- **Status on 10 Dec:**
  - #22 and #24 are Done (peer reviews in by Mon 7 Dec; all four members answered the lecturer at the interview on 9 Dec).
  - #27 is in Review as PR #47 (reviewer: Nhật Anh). Its tests, build and lint pass.
  - #25, #26, #28, #31 and #34 are In Progress.
- **Open points raised by PR #47:**
  - The frontend strips `/api` before calling the backend, so the backend serves the contract paths exactly as written (answer in #26).
  - Where the refresh token is kept across a page reload, including after the Stripe redirect: decided in #40.
  - `GET /search` and `GET /providers/{id}/rooms` are only in the external contract (CP → PP); the internal contract needs these two rows for the frontend.
  - Where the activation email link points: the frontend page `/activate?token=…`, which then calls `GET /auth/activate`.

## Next planning

Sprint Planning #3 when Sprint 2's goal is met, no later than **Tue 15 Dec** (first planned for Sat 12 Dec).
