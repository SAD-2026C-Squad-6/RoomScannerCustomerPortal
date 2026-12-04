# Internal Meeting #4 — 2 Dec 2026 (Wed)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài · Nguyen Vo Truong Toan (Edward) · Trương Kiếm Minh · Kim Nhật Anh _(all members)_
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** draft the 6 quality attributes; draft the design report; refine the ERD; keep viva prep going until presentation day

## Stand-up (Did / Do / Blocks — TW-S04)

_Each member confirms or corrects their row._

| Member | Did | Do | Blocks |
|---|---|---|---|
| Ngọc Tài | Backend component diagram: Booking & payment (#16); reviewed Kiếm Minh's backend container v2 (#14); API contract updates: Stripe hosted checkout, refresh token, `GET /customers/me` without `membershipTier` (#1); checked the frontend diagrams against the contract (#15, #17); shared ERD v2 → v4 with Group 10, every relationship named (#23) | Review Kiếm Minh's backend quality-attribute points and choose the ones for the report; write the backend report parts with Kiếm Minh; format the report; get Group 10's sign-off on the shared ERD and the Kafka design | Waiting for Group 10's sign-off on the shared ERD and the Kafka design |
| Kiếm Minh | Backend container diagram v2 (#14); backend component diagram: Events & notifications (#16); reviewed Ngọc Tài's Booking & payment component diagram; reviewed the 37-page wireframes against CP SRS v1.2 and the contract (#20) | Write the backend points for all 6 quality attributes; draft the report structure; review the whole shared ERD v4 | — |
| Edward | Frontend container diagram with Nhật Anh (#15); frontend component diagram: Payment (#17); wireframes for all 11 sections, with the review fixes from Nhật Anh, Kiếm Minh and Ngọc Tài applied (#20) | Write the frontend points for all 6 quality attributes; review the booking and payment tables of the shared ERD; write the frontend report parts with Nhật Anh | — |
| Nhật Anh | Frontend container diagram with Edward (#15); frontend component diagram: Booking (#17); reviewed all 11 wireframe sections against the frontend diagrams; reviewed Edward's Payment component diagram | Review Edward's frontend quality-attribute points and choose the ones for the report; check which tables sit behind the payment and review screens; write the frontend report parts with Edward | — |

## Topics discussed

- **Six quality attributes (#6):** maintainability, extensibility, resilience, scalability, security and performance. Each one needs 2 advantages and 2 limitations, tied to a real design decision in our diagrams.
- **Design report (#18):** the design docs now explain the choices and trade-offs behind every diagram, so report sections can be taken from them. The report needs:
  - the ERD;
  - the container and component diagrams;
  - the six quality attributes;
  - the feature traces;
  - the references.
- **Refine the ERD (#3, #23):**
  - The lecturer asked for named relationships. Shared ERD v4 names every line as a sentence (e.g. customer *places* booking_order).
  - Group 10's Discount Package → Quote line is settled.
  - The ERD still needs a review from the frontend side, so both pairs can explain it.
- **Feature traces (#19):** the box-by-box traces through the container diagrams are already written in the design docs. They go into the report as figures.
- **Viva prep (#24):** the lecturer may ask any member about any part, so each pair must be able to explain the other pair's design. This keeps going until presentation day.

## Decisions

- **Quality attributes:** Kiếm Minh writes the backend points and Edward writes the frontend points, for all 6 attributes (2 advantages + 2 limitations each). Then the other member of each side reviews them and chooses 1 advantage and 1 limitation per attribute for the report: Ngọc Tài for the backend, Nhật Anh for the frontend.
- **Report split:**
  - Kiếm Minh drafts the structure.
  - The backend pair (Ngọc Tài, Kiếm Minh) writes the backend parts, and the frontend pair (Edward, Nhật Anh) writes the frontend parts.
  - Ngọc Tài formats it: headings, contents, figure list, references.
  - The draft is ready for review on 3 Dec; submission is 4 Dec 18:00.
- **ERD review slices:**
  - Kiếm Minh reviews the whole shared ERD v4.
  - Edward reviews the booking and payment tables (booking_order, payment_attempt, booking_mirror, return_payout) and their links to PP's quote.
  - Nhật Anh checks which tables and fields sit behind the payment and review screens.
  - Feedback goes on card #3, and Ngọc Tài answers it there.
- **Feature traces:** three frontend traces and three backend traces go into the report as highlighted copies of the container diagrams.
- **Viva prep:** continues through to presentation day. The backend pair explains the data model and backend diagrams to the frontend pair, and the other way round.

## Task assignments

Roles — **Owner** = who assigned/delegated the task · **Assignee(s)** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).

| Task | Owner (assigned by) | Assignee(s) | Reviewer |
|---|---|---|---|
| Backend quality-attribute points, all 6 (#6) | Ngọc Tài | Kiếm Minh | Ngọc Tài (chooses for the report) |
| Frontend quality-attribute points, all 6 (#6) | Ngọc Tài | Edward | Nhật Anh (chooses for the report) |
| Report structure (#18) | Ngọc Tài | Kiếm Minh | Ngọc Tài |
| Backend report parts (#18) | Ngọc Tài | Ngọc Tài, Kiếm Minh | each other |
| Frontend report parts (#18) | Ngọc Tài | Edward, Nhật Anh | each other |
| Report formatting (#18) | Ngọc Tài | Ngọc Tài | Kiếm Minh |
| Shared ERD v4 review, whole ERD (#3) | Ngọc Tài | Kiếm Minh | — |
| Shared ERD review, booking and payment tables (#3) | Ngọc Tài | Edward | Ngọc Tài answers |
| Shared ERD review, payment and review screen tables (#3) | Ngọc Tài | Nhật Anh | Ngọc Tài answers |
| Shared ERD sign-off with Group 10 (#23) | Ngọc Tài | Ngọc Tài, Kiếm Minh | Group 10 |
| Feature workflow traces for the report (#19) | Ngọc Tài | all members | each pair checks the other's |
| Viva prep: cross-explain backend ↔ frontend (#24) | Ngọc Tài | all members | each other |

## Action items (progress updated at the next meeting)

- [ ] Backend quality-attribute points — Kiếm Minh (review and choose: Ngọc Tài)
- [ ] Frontend quality-attribute points — Edward (review and choose: Nhật Anh)
- [ ] Report structure — Kiếm Minh
- [ ] Backend report parts — Ngọc Tài, Kiếm Minh
- [ ] Frontend report parts — Edward, Nhật Anh
- [ ] Format the report and add the traces — Ngọc Tài
- [ ] ERD review feedback on #3 — Kiếm Minh, Edward, Nhật Anh; answers — Ngọc Tài
- [ ] Group 10 sign-off on the shared ERD and Kafka design — Ngọc Tài
- [ ] Report draft ready for review by 3 Dec; submit by 4 Dec 18:00 — team
- [ ] Keep viva prep going until presentation day — team
