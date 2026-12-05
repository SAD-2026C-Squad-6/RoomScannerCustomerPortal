# Internal Meeting #5 — 5 Dec 2026 (Sat)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài · Nguyen Vo Truong Toan (Edward) · Trương Kiếm Minh · Kim Nhật Anh _(all members)_
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** finalise the ERD and the report after the Milestone 1 submission; set out which parts each member reviewed and answers for

## Progress on meeting #4's action items

- [x] Backend quality-attribute points: written by Kiếm Minh, and Ngọc Tài chose the ones for the report (3 Dec).
- [x] Frontend quality-attribute points: written by Edward, and Nhật Anh chose the ones for the report (3 Dec).
- [x] Report structure, backend parts and frontend parts: drafted on 3 Dec. Kiếm Minh reviewed the draft (marked v3).
- [x] Report formatted and the six traces added (Figures 3–5 and 7–9).
- [x] ERD review feedback on #3 from Kiếm Minh, Edward and Nhật Anh, each answered by Ngọc Tài.
- [x] Group 11 signed off the shared ERD and approved the Kafka design (3 Dec).
- [x] Milestone 1 submitted on 4 Dec, before 18:00.
- [ ] Viva prep: ongoing until presentation day.

## Stand-up (Did / Do / Blocks — TW-S04)

_Each member confirms or corrects their row._

| Member | Did | Do | Blocks |
|---|---|---|---|
| Ngọc Tài | Formatted the report (48 pages, 13 figures). Rewrote the references to point to files in the submission zip, not URLs (the lecturer's new rule). Built the zip with `Deliverable Document/` and `Resources/` and submitted Milestone 1 (#21). Project Charter (#7); contribution declaration (#10). | Collect the peer reviews and write own (#22); write the viva Q&A list (#24); write up the retro (#13) | — |
| Kiếm Minh | Drafted the report structure and wrote the backend parts with Ngọc Tài. Wrote the backend quality-attribute points. Reviewed the report draft and the whole shared ERD v4. | Peer review (#22); be ready to explain the frontend diagrams and wireframes (#24) | — |
| Edward | Wrote the frontend report parts with Nhật Anh and the frontend quality-attribute points. Reviewed the ERD booking and payment tables. Reviewed the Project Charter. | Peer review (#22); be ready to explain the data model and backend diagrams (#24) | — |
| Nhật Anh | Wrote the frontend report parts with Edward. Reviewed Edward's quality-attribute points and chose the ones for the report. Checked the payment and review screens against the ERD. Reviewed the Project Charter. | Peer review (#22); be ready to explain the data model and backend diagrams (#24) | — |

## Topics discussed

- **Finalise the ERD:** the shared ERD submitted with Milestone 1 is the final copy for this milestone, with Group 11's sign-off. Points to tidy for Milestone 2:
  - The version label in the report must match the ERD image, and the table counts in the text must match the diagram (30 CP tables, 23 PP tables).
  - The relationship IDs are labels, not an exact index.
  - The report should say that dashed lines are logical references.
- **Finalise the report:** the submitted report is final for Milestone 1.
  - **Last-minute fix:** the frontend and backend trace pictures had been swapped. They were put back in place, and an extra figure caption was removed before the final upload.
  - **Points from an outside review,** kept for Milestone 2 and for viva answers, with no change to the submitted report:
    - If a payment arrives after the quote's `expiresAt`, PP returns QUOTE_EXPIRED. The booking is rejected and the money is paid back.
    - How the session is restored after the Stripe redirect: the refresh token is sent in the request body.
    - Where the Idempotency-Key is kept.
    - The event notification link opens CP Search with the event's city already selected, not the Provider module.
    - Avoid wording such as "exactly once" and "a crash cannot lose a booking".
- **Review responsibility:** the lecturer can ask anyone about what they reviewed, not only whether they approved it. So each member's review scope is written down below, matching the contribution declaration.

## Decisions

- **The ERD and report as submitted are final for Milestone 1.** The ERD and report points above go to Milestone 2.
- **Each member answers for these reviews:**
  - **Ngọc Tài:**
    - Kiếm Minh's backend container diagram v2 (#14);
    - Kiếm Minh's backend quality-attribute points, choosing the ones for the report (#6);
    - the wireframes, one review round (#20);
    - the feedback on the API contract and the ERD, as owner.
  - **Kiếm Minh:**
    - Ngọc Tài's backend component diagram, Booking & payment (#16);
    - the Kafka integration design (#8);
    - the whole shared ERD v4 (#3);
    - the 37-page wireframes against CP SRS v1.2 (#20);
    - the whole API contract against the backend diagrams (#1);
    - the report draft (#18);
    - the Project Charter (#7).
  - **Edward:**
    - Nhật Anh's frontend component diagram, Booking (#17);
    - the ERD booking and payment tables (#3);
    - API contract §7 Booking & payment (#1);
    - the Project Charter (#7).
  - **Nhật Anh:**
    - Edward's frontend component diagram, Payment (#17);
    - all 11 wireframe sections (#20);
    - Edward's frontend quality-attribute points, choosing the ones for the report (#6);
    - the tables behind the payment and review screens (#3);
    - API contract §5 Premium and events and §9 notifications (#1);
    - the Project Charter (#7).
- **Viva prep continues (#24):** every member must be able to walk through all six feature traces and the six quality attributes, not only their own side.
- **Peer review (#22):** each member submits theirs by Sun 6 Dec 18:00. At most one A4 page, rating every member 1–5 with a reason.

## Task assignments

Roles — **Owner** = who assigned/delegated the task · **Assignee(s)** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).

| Task | Owner (assigned by) | Assignee(s) | Reviewer |
|---|---|---|---|
| Peer review, due Sun 6 Dec 18:00 (#22) | Ngọc Tài | all members | Ngọc Tài collects |
| Viva Q&A list: likely lecturer questions and short answers (#24) | Ngọc Tài | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh |
| Cross-explain: backend pair → frontend pair (#24) | Ngọc Tài | Ngọc Tài, Kiếm Minh | Edward, Nhật Anh |
| Cross-explain: frontend pair → backend pair (#24) | Ngọc Tài | Edward, Nhật Anh | Ngọc Tài, Kiếm Minh |
| Sprint retro minutes (#13) | Ngọc Tài | Ngọc Tài | Kiếm Minh |
| ERD and report points for Milestone 2 | Ngọc Tài | Ngọc Tài, Kiếm Minh | Edward, Nhật Anh |

## Action items (progress updated at the next meeting)

- [ ] Peer review submitted by Sun 6 Dec 18:00 — all members
- [ ] Viva Q&A list saved in `docs/` — Ngọc Tài (review: team)
- [ ] Each member can explain the other side's diagrams, the six traces and the six quality attributes — all members
- [ ] Sprint retro minutes (#13) — Ngọc Tài
- [ ] Link meetings #4 and #5 on card #2 — Ngọc Tài
- [ ] Carry the ERD and report points above into Milestone 2 — Ngọc Tài, Kiếm Minh
