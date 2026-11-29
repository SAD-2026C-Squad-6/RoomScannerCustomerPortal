# Internal Meeting #2 — 25 Nov 2026 (Wed)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài · Nguyen Vo Truong Toan (Edward) · Trương Kiếm Minh · Kim Nhật Anh _(all members)_
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** architecture review — feedback on the backend and frontend container diagrams

## Stand-up (Did / Do / Blocks — TW-S04)

_Each member confirms or corrects their row._

| Member | Did | Do | Blocks |
|---|---|---|---|
| Ngọc Tài | Finished setting up the GitHub board (cards with DoD, tracker); reviewed Kiếm Minh's backend container draft; drafted the ERD | Wait for the ERD consistency check and the PP team's expectations; keep agreeing the API contract and scope with PP | PP scope and API contract not confirmed |
| Kiếm Minh | Drafted the backend container diagram (Ngọc Tài reviews); worked on the ERD with Ngọc Tài | Fix the backend container diagram from the feedback | PP scope not confirmed |
| Edward | Wireframe draft first, then the frontend container diagram, then started the frontend component diagrams (with Nhật Anh) | Wait for both teammates' and the lecturer's feedback, then revise | — |
| Nhật Anh | Wireframe draft first, then the frontend container diagram, then started the frontend component diagrams (with Edward) | Wait for both teammates' and the lecturer's feedback, then revise | — |

## Topics discussed

- **Container diagrams (main item):** gave feedback on the backend and frontend container diagrams; both pairs keep fixing them.
- **GitHub board:** setup is finished.
- **Card split:** split the design cards into separate backend and frontend cards _(done on the board 26/11)_.
- **Reviewers:** a task can have more than 2 reviewers. For the API contract, Owner = Ngọc Tài, Reviewers = the rest of the team.
- **Booking/payment order:** CP takes the payment → CP sends the booking order → PP receives it, checks it, and replies accepted or rejected.
- **Open with PP:** the API contract and scope are not confirmed yet and need more talks with the other team. The ERD is only a brief design and has to be checked against PP's scope.

## Decisions

- Split the design cards by backend / frontend.
- More than 2 reviewers is allowed (API contract: Ngọc Tài owns it, everyone else reviews).
- Booking/payment order: pay first, then CP sends the booking order, then PP checks and replies.

## Task assignments

Roles — **Owner** = who assigned/delegated the task · **Assignee(s)** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).

| Task | Owner (assigned by) | Assignee(s) | Reviewer |
|---|---|---|---|
| Backend container diagram (ARCH-D01) | Ngọc Tài | Kiếm Minh | Ngọc Tài |
| Frontend container diagram (ARCH-D01) | Ngọc Tài | Edward, Nhật Anh | each other + lecturer feedback |
| Data model / ERD (M1-P01) | Ngọc Tài | Ngọc Tài, Kiếm Minh | each other |
| API contract + scope with PP | Ngọc Tài | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh |

## Action items (progress updated at the next meeting)

- [ ] Backend container: fix from feedback — Kiếm Minh (review: Ngọc Tài)
- [ ] Frontend container: revise after teammate + lecturer feedback — Edward, Nhật Anh
- [ ] Turn the brief ERD into the full data model — Ngọc Tài, Kiếm Minh
- [ ] Continue agreeing the API contract and scope with PP — Ngọc Tài
- [ ] Final container review at the Saturday meeting (28/11) — team
