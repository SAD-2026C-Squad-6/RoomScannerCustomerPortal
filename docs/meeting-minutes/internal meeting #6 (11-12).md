# Internal Meeting #6 — 11 Dec 2026 (Fri)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài, Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (all members)
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** what we learned from the lecturer interview (Milestone 1 viva, 9 Dec) and what it changes in our Sprint 2 design work

## Stand-up (Did / Do / Blocks — TW-S04)

_Rows checked against the board and the PRs on 16 Dec._

| Member | Did | Do | Blocks |
|---|---|---|---|
| Ngọc Tài | Repo layout and README with branch and commit rules (#25, PR #48); docker-compose for the data stores (#28); contracts updated after the squad meeting with Team 11 | Backend skeleton (#26); payment port DTOs (#33); Kafka freeze (#37); fake PP responder plan (#39); review Minh's and Edward's PRs | — |
| Kiếm Minh | Opened PRs for the security plan (#40), Google SSO (#41), WebSocket plan (#42), rating read (#36) and Kafka hosting (#38) | Dev profile with a fake signed-in user (#29); answer review comments | — |
| Edward | Frontend skeleton (#27, PR #47); opened PRs for CI (#31), Premium & events DTOs (#34), payment/Premium pages (#43), account pages and layout (#44) | Rename the search fields in PR #47 to the new contract; answer review comments | — |
| Nhật Anh | Reviewing Edward's frontend skeleton (#27, PR #47; review posted 12 Dec) | Seed-data plan (#32); notifications DTOs (#35); search/booking pages (#45); reviews/events/notifications pages (#46); review PR #47 | Less time this week: busy with the family business at home |

## Insights from the lecturer interview

### 1. Live booking notifications
When the receptionist accepts or cancels a booking, the customer's screen must update. The backend cannot push an update through an ordinary frontend-initiated REST request once that request has finished, so we need WebSocket, Server-Sent Events (SSE), or polling if that is enough for our requirements.

We could not identify this delivery flow in our component diagram. We need to show the full path: the booking outcome received from PP → CP notification processing → the customer's UI, **including how missed notifications are retrieved after reconnecting**.

### 2. Access token handling
The ERD has activation and refresh tokens, but not how access tokens are handled. That does not necessarily mean an access-token table: stateless JWT/JWE access tokens can be validated without storing each token.

We need to state how access tokens are **issued, validated, expired and handled on logout**, then check whether our approach needs extra persistence or only clearer authentication documentation.

### 3. Premium eligibility checks
The frontend stores the token and subscription status, while the backend checks Premium eligibility through the Premium module. These serve different purposes: the frontend status drives the UI; the backend must enforce eligibility using trusted, current information.

We need to state **when the Premium module is called** and **how subscription changes reach the frontend**, avoiding unnecessary repeated checks while making sure stale frontend state or token claims can never grant access after a subscription expires.

### 4. Review locator is missing a port (ERD)
In the ERD, `review_locator` records which shard holds each review (`shard_no`), but nothing says how a shard number leads to an actual database: no host or port is recorded anywhere, and the "versioned bucket map" in the sharding rule has no table. We need to show where the shard addresses live and how the code uses them.

## Decisions

- These four points are handled inside the Sprint 2 design cards that already cover them (below), not as new cards. Each card's PR must answer its point before it is approved.
- Reviewers check these points when reviewing the matching PRs.

## Task assignments

Roles — **Owner** = who assigned the task · **Assignee(s)** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).

| Task | Card / PR | Owner | Assignee(s) | Reviewer |
|---|---|---|---|---|
| Live notification path: PP booking outcome → notification processing → WebSocket → UI, plus catch-up after reconnecting | #42 (PR #51), #35 | Ngọc Tài | Kiếm Minh (socket), Nhật Anh (notifications) | Ngọc Tài, Nhật Anh / Kiếm Minh |
| Access tokens: issue, validate, expire, logout (revocation in Auth Redis); decide if anything else must be stored | #40 (PR #49) | Ngọc Tài | Kiếm Minh | Ngọc Tài, Edward |
| Premium eligibility: when the Premium module is called; how subscription changes reach the frontend; expiry can't be bypassed | #34 (PR #57), #33, #44 (PR #56) | Ngọc Tài | Edward, Ngọc Tài | Ngọc Tài, Nhật Anh |
| Review locator port | #36 (PR #52) | Ngọc Tài | Kiếm Minh | Ngọc Tài, Nhật Anh |
| Update the BE component diagrams to show the notification path and the review locator port | design docs | Ngọc Tài | Ngọc Tài | Kiếm Minh |

## Next meeting

Stand-up on Sat 12 Dec; sprint review, retro and Sprint 3 planning no later than Tue 15 Dec.
