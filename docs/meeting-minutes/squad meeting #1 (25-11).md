# Squad Meeting #1 — 25 Nov 2026 (Wed)

**Type:** Squad meeting with the lecturer (TW-S05) — Team 12 (Customer Portal) + Group 10 (Provider Portal)
**Present:** Team 12: Huỳnh Ngọc Tài · Nguyen Vo Truong Toan (Edward) · Trương Kiếm Minh · Kim Nhật Anh _(all members)_ · Group 10 (Provider Portal) members · Lecturer
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
_Held right after [internal meeting #2](internal%20meeting%20%232%20(25-11).md)._
_The squad meeting with the lecturer happens **only once per assignment, one week before its submission** (TW-S05). This is the Milestone 1 session (submission Fri 4 Dec)._

## Lecturer feedback

**Design**
- Recheck the ERD.
- The connection between both teams must be aligned: what CP sends and receives has to match what PP expects.
- Container diagram: add the arrow from the backend to the frontend.

**GitHub board**
- Add a **Sprint Backlog** stage and recheck the reviewer on every card.
- Every card needs an **assignee** and a **deadline**.

**Meetings and records**
- Make a **sprint planning**. Its content is decided by the team.
- Hold **stand-up meetings twice a week**.
- Planning = what the team will do in the sprint. Each meeting record sums up the meeting.
- Stand-up records use **Did / Do / Blocks** for every member.
- Keep three kinds of meeting record: **1) sprint planning · 2) internal stand-up · 3) squad meeting**.

## Follow-up (what Team 12 did after the meeting)

| Feedback | What we did | When |
|---|---|---|
| Recheck the ERD | ERD rechecked against the SRS and the API contract; Provider Portal side added | 26–28 Nov |
| Align both teams | CP–PP agreement recorded (`docs/api-contract/PP-Agreement/CP-PP-Agreement.md`) and synced to SharedDocumentation; suggested ERD adjustments prepared for Group 10 (`PP-Agreement/PP-ERD-adjustments.md`) | 27–29 Nov |
| Backend → frontend arrow | To do on the container diagrams (#14, #15) | open |
| Sprint Backlog stage, reviewers | Sprint Backlog stage added; roles fixed as Owner (assigns) · Assignee (does) · Reviewer (checks, never the doer); reviewers rechecked on every card | 26 Nov, rechecked 29 Nov |
| Assignee + deadline | Every card has an assignee, target date and estimate (TW-S03) | 26 Nov |
| Sprint planning | Held right after this meeting: [sprint planning #1](sprint%20planning%20%231%20(25-11).md); a planning record opens each sprint from now on | 25 Nov |
| Stand-ups twice a week | Wednesday & Saturday (agreed in internal meeting #1); records #1–#3 written with Did / Do / Blocks | ongoing |

## Decisions

- Keep the three record types in `docs/meeting-minutes/`: `sprint planning #N`, `internal meeting #N`, `squad meeting #N`.
- Squad meetings with the lecturer happen once per assignment, one week before its submission. The next one is the week before Milestone 2.
- Stand-ups stay on **Wednesday & Saturday**; every record has a Did / Do / Blocks row for each member.
- A sprint planning record is written at the start of every sprint (next: Iteration 2, 6 Dec).

## Action items

- [ ] Add the backend → frontend arrow to the container diagrams — Kiếm Minh (#14), Edward + Nhật Anh (#15)
- [ ] Keep aligning the CP ↔ PP exchanges with Group 10 — Ngọc Tài
- [ ] Write the sprint planning record for Iteration 2 at its start (6 Dec) — Ngọc Tài, team decides the content
