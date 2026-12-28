# Internal Meeting #10 — 27 Dec 2026 (Sun)

**Type:** Internal CP team meeting (TW-S04)
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** the second stand-up of 21 – 27 Dec: what each member finished since [sprint planning #4](sprint%20planning%20%234%20(23-12).md), what is
next, and what is needed for the joint test with Team 11 (by Thu 31 Dec)

## Stand-up — required (TW-S04)

_"Did" and "Do" are checked against the board and the PRs: 23 Dec up to the evening of 27 Dec._

| Member | Did | Do | Blocks |
|--------|-----|----|--------|
| Ngọc Tài | #79 finished: orders and My Bookings (PR #114), Stripe payments (PR #150), paid bookings to Team 11 (PR #151). Partner link over Kafka (#117: PRs #141, #149, #170), USD prices and Team 11's ids in the stub (#121, PR #140), contract lock 1 and 2 and the clean-up (PRs #70, #116, #163), full Docker setup (#161, PR #169). Opened PR #152 (#120), #154 (#127) and #176 (#117). Lead checks and reviews on 22 PRs. Sent Team 11 the agreements, the payment replies and the booking list | Kiếm Minh's points on #152, #154 and #176; final contract (#131); `dev` → `main`; load the test data and run the joint test (#139) | Waits for Kiếm Minh's reviews (#176, #152, #154), and for Team 11's answers and broker access |
| Kiếm Minh | Login and sessions (#82, PR #96), profile and avatar (#83, PRs #97, #153, #167), reviews on two databases (#125, PRs #99, #175), ratings over Kafka (#126, PR #155), Kafka hosting plan (#38, PR #98), follow-ups (PRs #156, #157, #158, #160, #168). Opened PR #159 (send the activation email again). Reviews on 19 PRs | Google sign-in (#128, draft PR #100), live notices backend (#129, draft PR #101), finish #159; reviews of #176, #152, #154 and #171; joint test with Tài (#139) | None |
| Edward | Premium (#84, PR #112), events and favourites (#85, PR #113), USD on the payment pages (#123, PRs #148, #164), homepage (#144, PR #147), new look (#145, PRs #146, #165, #166, #174), payment pages on the real backend (#133, PR #178), notice when Premium ends (#124, PR #179), cancellation status in My Bookings (PR #172), fake Provider Portal part A (#118, PR #180). Opened PR #181 (#118) and #182 (#119). Reviews on 8 PRs | Tài's points on #181 and #182; sender for event notices (#132); admin events page (#134); phone login without a country code (#87); Docker evidence on the cards | None |
| Nhật Anh | Search backend (#80, PR #110), notifications and emails (#88, PR #111), USD and amenities in the seed and search pages (#122, PR #143), reviews, events and notifications pages (#137, PR #162), module rules check (#102, PR #142), test reviews (#138, PR #173), event reminders (#136, PR #177). Opened PR #171 (#130, live notices in the browser). Reviews on 12 PRs | Kiếm Minh's two points on #171; the 60-second Premium check as a second PR (#130); Docker evidence | #136 sends no reminders until Edward's sender (#132) is ready |

## Topics discussed

_Checked against the board and the PRs._

- **Sprint 4 so far:** 45 PRs merged from 23 to 27 Dec. All Sprint 3 cards are merged; only #87 still has an open point.
- **Still open in Sprint 4:** booking outcomes, cancelling and money back (PR #152), reviews in My Bookings (PR #154), orders without
  names in the quote (PR #176), live notices (PRs #101, #171), Google sign-in (PR #100), event notices (#132), admin events page (#134).
- **Joint test with Team 11 (#139):** the test data is loaded between Tue 29 Dec, 07:00 and Wed 30 Dec, 07:00. It needs #176, #152 and
  #154 on `dev`. Team 11 hasn't sent the broker address, our login or their booking numbers yet.
- **Reviews:** most open PRs wait for Kiếm Minh.

## Decisions

**Already decided in writing since the planning**
- The 60-second Premium check comes as a second PR on #130, so PR #171 doesn't wait for it ([card #130](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/130#issuecomment-8120622229), 27 Dec).
- The notice when Premium ends is sent every hour, not once a day ([PR #179](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/179#pullrequestreview-6521233287), 27 Dec).
- Contract lock 2 is on `dev` (PR #116, 27 Dec): every call between the two portals goes over Kafka.

**Decided in this meeting**
- **We speed up,** to have more time for the lab test on **Fri 8 Jan**.
- **Tài does the sprint planning and the rest of what is left on Mon 28 Dec,** so there is more time to review.

## Task assignments

| Task | Owner (assigned by) | Assignee(s) | Reviewer |
|---|---|---|---|
| Finish #176, #152 and #154, merge in this order | Ngọc Tài | Ngọc Tài | Kiếm Minh |
| Live notices: backend (#129), page and Premium check (#130) | Ngọc Tài | Kiếm Minh, Nhật Anh | Ngọc Tài, Kiếm Minh |
| Fake Provider Portal, last points on #181 and #182 | Ngọc Tài | Edward | Ngọc Tài |
| Event notices (#132), admin events page (#134) | Ngọc Tài | Edward | see the sprint planning |
| Joint test (#139) | Ngọc Tài | Ngọc Tài, Kiếm Minh | — |

## Action items (progress updated at the next meeting)

**From [internal meeting #9](internal%20meeting%20%239%20(22-12).md)**
- [x] Re-review PR #96 — Ngọc Tài (merged 23 Dec)
- [x] Approve PR #110, review PR #111 and PR #114 (backend) — Kiếm Minh
- [x] Review PR #114 (frontend use) — Edward
- [x] A teammate reviewer on PR #111, #112 and #113 — Nhật Anh, Edward (all merged)
- [x] Docker evidence on the Sprint 3 cards in Staging — each owner (all except #87)
- [ ] Open `dev` → `main` — Ngọc Tài (after the meeting: done on 28 Dec, PR #186)
- [x] Sprint 4 cards and dates — everyone (planning, 23 Dec)

**New**
- [ ] Fix the last review points on #152, #154 and #176 — Ngọc Tài
- [ ] Review #176, #152, #154 and #171 — Kiếm Minh
- [ ] Fix the points on #181 and #182, then start #132 — Edward
- [ ] Fix the two points on #171, open the PR for the Premium check — Nhật Anh
- [ ] Sprint planning and the rest of what is left, Mon 28 Dec — Ngọc Tài
- [ ] Load the test data on Tue 29 Dec — Ngọc Tài
- [ ] Docker evidence on every card in Staging — each owner

## Next meeting

Sprint planning: **Mon 28 Dec**. Two stand-ups are needed between 28 Dec and 3 Jan.
