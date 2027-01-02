# Internal Meeting #11 — 31 Dec 2026 (Thu)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài, Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (all four members)
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** the first stand-up of 28 Dec – 3 Jan: what each member finished since [internal meeting #10](internal%20meeting%20%2310%20(27-12).md), and
what is left of Sprint 4 before Sprint 5 starts tomorrow ([sprint planning #5](sprint%20planning%20%235%20(28-12).md))

## Stand-up — required (TW-S04)

_"Did" and "Do" are checked against the board and the PRs: 28 Dec up to the evening of 31 Dec._

| Member | Did | Do | Blocks |
|--------|-----|----|--------|
| Ngọc Tài | Sprint planning #5 and its new cards (#203 – #210). Orders work when the quote has no names (#117, PR #176). Last review points on booking outcomes (#120, PR #152) and reviews in My Bookings (#127, PR #154), both approved today. Loaded the test data for the joint test (29 Dec). Opened the connection and catalogue test (#139, PR #217). Reviewed #192 (#132), #211 (#128) and #212 (#203); lead checks before each merge | Merge #152, #154 and the live notices. Final API contract (#131) by Fri 1 Jan, 18:00. Joint test (#139) when Team 11 is ready | Waits for Team 11: their code for the joint test isn't finished, and their broker address and our login are still missing |
| Kiếm Minh | Google sign-in (#128, PR #100) and the check with a real Google account (PR #211). Live notices, backend (#129, PRs #101 and #190). Send the activation email again (#82, PR #159). Checklist for the joint test (#139, PR #189). Account table checks (#203, PR #212). First UX check 2 and the retest today (#205, PRs #213 and #219). Reviews of #152, #154, #171, #185, #195, #197, #215 and #216 | Backend check on the full Docker setup (#203). Rest of UX check 2 (#205). Joint test with Tài (#139) | None |
| Edward | Fake Provider Portal finished (#118 and #119, PRs #181 and #182). Admin events page (#134, PRs #194 and #214). Event notices over Kafka are built (#132, PR #192). Payment pages (#133 and #86, PRs #183 and #196). Login messages (#87, PRs #191 and #200). Look of the pages (#145, PRs #184, #201 and #202), with Docker evidence | Minh's points on #195 and #197 (#87). Last point on #192 (#132). Headless components (#135), merged by Sat 2 Jan | None |
| Nhật Anh | Live notices in the browser (#130, PRs #171 and #185), both approved. Minh's UX findings (#205, PR #216). Negative cursor in the partner stub (#80, PR #215). Hotel name stays after signing in (#89, PR #187). Opened the release `dev` → `main` (PR #186). Reviews of #101, #183, #184, #191, #194 and #196 | UX check 1 (#204), demo script (#206), design files of the frontend (#208) | #136 needs #192 on `dev` for its Docker evidence |

## Topics discussed

- **Progress this week:** 28 PRs were merged into `dev` from Mon 28 to Wed 30 Dec, and the release with Sprints 2 and 3 is on `main` (PR #186).
- **New Year:** it is a holiday week, so everyone works at an easier pace. Most of the work was done by Wed 30 Dec, and nothing was merged today.
- **Left of Sprint 4:** booking outcomes (#152), reviews in My Bookings (#154) and the live notices (#171, #185) are approved and go into `dev` next. Still in
  review: event notices (#192), and the two login follow-ups (#195, #197).
- **Joint test with Team 11 (#139):** it was planned for today and hasn't taken place. Team 11's code isn't finished, they are busy with another course, and
  they ask to do it after the exams. There is no new day yet. The test data stays loaded.

## Decisions

**Already decided in writing since the last meeting**
- Sprint planning #5 is agreed by all four (29 Dec), with the code freeze on Wed 6 Jan and the lab test on Fri 8 Jan.
- Team 11 confirmed on 30 Dec that booking outcomes and payouts come only over Kafka, and sent their list of 20 cities.

**In this meeting:** everyone goes on with the open work and refines the code. No other decisions.

## Task assignments

The tasks of Sprint 5 are in [sprint planning #5](sprint%20planning%20%235%20(28-12).md#sprint-backlog). Left from Sprint 4:

| Task | Owner (assigned by) | Assignee(s) | Reviewer |
|---|---|---|---|
| Merge #152, then #154; #171, then #185 | Ngọc Tài | Ngọc Tài | Kiếm Minh (approved) |
| Event notices (#132, PR #192) | Ngọc Tài | Edward | Ngọc Tài |
| Login follow-ups (#87, PRs #195 and #197) | Ngọc Tài | Edward | Kiếm Minh |

## Action items (progress updated at the next meeting)

**From [internal meeting #10](internal%20meeting%20%2310%20(27-12).md)**
- [x] Fix the last review points on #152, #154 and #176 — Ngọc Tài (#176 merged, the other two approved)
- [x] Review #176, #152, #154 and #171 — Kiếm Minh
- [x] Fix the points on #181 and #182, then start #132 — Edward (both merged, #132 is PR #192)
- [x] Fix the two points on #171, open the PR for the Premium check — Nhật Anh (PR #185)
- [x] Sprint planning and the rest of what is left, Mon 28 Dec — Ngọc Tài
- [x] Load the test data on Tue 29 Dec — Ngọc Tài
- [x] Open `dev` → `main` — PR #186, merged 28 Dec
- [ ] Docker evidence on every card in Staging — each owner (not all yet; #136 needs #192 first)

**New**
- [ ] Merge #152, #154, #171 and #185 — Ngọc Tài
- [ ] Final API contract (#131), Fri 1 Jan, 18:00 — Ngọc Tài
- [ ] Agree a new day for the joint test with Team 11, who ask for a day after the exams — Ngọc Tài
- [ ] Backend check on the full Docker setup (#203) — Kiếm Minh
- [ ] Finish #192, #195 and #197, then the headless components (#135) by Sat 2 Jan — Edward
- [ ] UX check 1 (#204) — Nhật Anh

## Next meeting

Second stand-up of this week: **Sun 3 Jan**.
