# Sprint Planning #2 — 5 Dec 2026 (Sat) · Iteration 2 (6 – 11 Dec 2026)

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
| 2 (this one) | Fri 11 Dec | Project setup, module interfaces, Kafka topics frozen with Team 11, design prep |
| 3 | Mon 21 Dec | Simplex + Medium core: register/login, search over Kafka, booking + Stripe payment, reviews, profile, with their screens and seed data |
| 4 | Thu 31 Dec | Ultimo: Google SSO, events + the 2-month reminder, review shards + rating cache, live notifications; end-to-end test with Team 11; decide on headless components |
| 5 | Wed 6 Jan | **Code freeze 6 Jan.** Fixes, final component diagrams, report, contribution declaration, presentation rehearsal |
| Buffer | 7 – 13 Jan | Fixes, the zip and rehearsal only; submit as early as possible |

**Pull-forward rule:** if a sprint's goal is done before its end date, the next sprint starts right away. Its cards move into the current iteration, and we don't wait for the calendar.

## Sprint goal

By **Fri 11 Dec**, anyone on the team can clone the repo and start the whole stack with one command (`docker compose up`), with seed data loaded. Every module has an empty, agreed shape (interfaces and DTOs). The Kafka topics are frozen with Team 11. So from Sprint 3 each member can build their own part without waiting for the others.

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

**New cards (Iteration 2):**

| Card | Task | Assignee | Reviewer | Est. | Target |
|---|---|---|---|---|---|
| #25 | [Setup] Repo layout, branch rules and README | Ngọc Tài | Kiếm Minh | 2 | Tue 8 Dec |
| #26 | [Setup] Backend skeleton: Spring Boot app with one package per module | Ngọc Tài | Kiếm Minh | 3 | Wed 9 Dec |
| #27 | [Setup] Frontend skeleton: React + Vite with routing and an API-client layer | Edward | Ngọc Tài | 3 | Wed 9 Dec |
| #28 | [Setup] docker-compose for the data stores | Ngọc Tài | Kiếm Minh | 2 | Thu 10 Dec |
| #29 | [Setup] Dev profile with a fake signed-in user | Ngọc Tài | Kiếm Minh | 1 | Thu 10 Dec |
| #30 | [Setup] Seed-data loader | Ngọc Tài | Nhật Anh | 2 | Thu 10 Dec |
| #31 | [Setup] CI: build and test the frontend and backend | Ngọc Tài | Edward | 2 | Thu 10 Dec |
| #32 | [Data] Seed-data plan: which records each feature needs | Nhật Anh | Ngọc Tài | 2 | Thu 10 Dec |
| #33 | [Design] Interface + DTOs: payment port used by Premium | Ngọc Tài | Edward | 1 | Fri 11 Dec |
| #34 | [Design] Interface + DTOs: Premium & events module | Edward | Ngọc Tài | 2 | Fri 11 Dec |
| #35 | [Design] Interface + DTOs: notifications | Nhật Anh | Kiếm Minh | 2 | Fri 11 Dec |
| #36 | [Design] Interface + DTOs: rating read for reviews | Kiếm Minh | Ngọc Tài | 1 | Fri 11 Dec |
| #37 | [Integration] Freeze the Kafka topics and message shapes with Team 11 | Ngọc Tài | Kiếm Minh | 3 | Fri 11 Dec |
| #38 | [Integration] Agree where Kafka runs for the squad | Kiếm Minh | Ngọc Tài | 2 | Fri 11 Dec |
| #39 | [Integration] Plan the fake Provider Portal responder | Ngọc Tài | Kiếm Minh | 2 | Fri 11 Dec |
| #40 | [Design] Security plan: JWE tokens and login lockout | Kiếm Minh | Ngọc Tài | 2 | Fri 11 Dec |
| #41 | [Design] Google SSO flow plan | Kiếm Minh | Ngọc Tài | 2 | Fri 11 Dec |
| #42 | [Design] WebSocket connection and auth plan | Kiếm Minh | Nhật Anh | 2 | Fri 11 Dec |
| #43 | [Design] Components + API calls: payment and Premium pages | Edward | Nhật Anh | 2 | Fri 11 Dec |
| #44 | [Design] Components + API calls: account pages and the shared layout | Edward | Nhật Anh | 2 | Fri 11 Dec |
| #45 | [Design] Components + API calls: search, booking and my bookings | Nhật Anh | Edward | 3 | Fri 11 Dec |
| #46 | [Design] Components + API calls: reviews, events and notifications | Nhật Anh | Edward | 2 | Fri 11 Dec |

**Carried over:**

| Card | Task | Assignee(s) | Reviewer(s) | Est. | Target |
|---|---|---|---|---|---|
| #22 | Peer review, Milestone 1 | all four | Ngọc Tài collects | 2 | Sun 6 Dec |
| #24 | Viva prep: cross-explain the backend and frontend design | all four | each other | 2 | presentation day |
| #13 | Sprint 1 review & retro minutes | Ngọc Tài | Kiếm Minh | 2 | Wed 9 Dec |
| #2 | Internal stand-up minutes (recurring) | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | 2 | each meeting |

**Total:** 22 new cards · 45 points, plus 4 carried over (8 points).

## Risks

- **Ngọc Tài is a bottleneck early on:** the setup blocks everyone's building. Mitigation: the others' Sprint 2 cards are prep work that doesn't need the skeleton, and the skeleton is merged in small PRs so people can start before it's complete.
- **Kafka depends on Team 11:** where it runs and the final topics need their agreement. Mitigation: freeze the topics this sprint and use the fake-PP responder until the Sprint 4 end-to-end test.
- **Holidays (late Dec – early Jan):** less time than the calendar suggests. That is why the sprints end early and the build freezes on 6 Jan.
- **Milestone 1 leftovers** (re-exporting the diagrams and PDFs with Team 11, and the review points in the design docs): done alongside Sprint 3, not before the setup.

## Next planning

Sprint Planning #3 when Sprint 2's goal is met, no later than **Sat 12 Dec**.
