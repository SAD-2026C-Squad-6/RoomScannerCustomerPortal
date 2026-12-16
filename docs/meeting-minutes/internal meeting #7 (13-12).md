# Internal Meeting #7 — 13 Dec 2026 (Sun)

**Type:** Internal CP team meeting (TW-S04)
**Present:** Huỳnh Ngọc Tài, Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh (all members)
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Focus:** share out the roles again so the two frontend members also take backend work, split what's left of Sprint 2, review PRs together, and speed up so Sprint 2 is finished before Sprint 3 planning on Wed 16 Dec

## Stand-up (Did / Do / Blocks — TW-S04)

_Rows checked against the board, the PRs and the contribution tracker on 16 Dec._

| Member | Did | Do | Blocks |
|---|---|---|---|
| Ngọc Tài | Reviewed PRs #49, #50, #51, #52, #57; approved and merged #53 (Kafka hosting) and #58 (account/profile addendum) | Backend skeleton (#26); docker-compose (#28); `BookingPaymentApi.paySubscription` for Premium (#33, first titled "payment port"); Kafka freeze (#37); fake PP plan (#39) | — |
| Kiếm Minh | Kafka hosting plan merged (#38, PR #53); account/profile addendum merged (PR #58); fixes pushed on #49, #50, #51 | Answer review comments on #49 – #52; dev profile with a fake signed-in user (#29, needs #26) | #29 waits for the backend skeleton (#26) |
| Edward | Reviewed #49 and #50 | Premium & events interface (#34, PR #57); payment/Premium pages (#43, PR #55, retarget to `dev`); account pages (#44) | — |
| Nhật Anh | Search results and my-bookings pages started on the #45 branch | Seed-data plan (#32) then loader (#30); notifications interface (#35); #45 and #46 page docs; second reviews on #52 and #57 | #30 (seed loader) waits for his #32 plan and for the backend skeleton (#26), which picks the migration tool |

## Topics discussed

- **Roles shared out again.** The backend is the heavier side, so the two frontend members (Edward, Nhật Anh) also take backend work, each owning a simple backend module. This was first planned at Sprint planning #2 (5 Dec); we went through it again and made it firm, starting from the module design cards they already hold (#34, #35).
- **Splitting what's left.** Went through the open Sprint 2 cards and who finishes each one (table below).
- **PR reviews together.** Went through the open PRs as a team: the security plan (#49), Google SSO (#50), WebSocket (#51), rating read (#52) and Premium & events (#57). Changes requested on #49; fixes asked for on the others.
- **Pace of Sprint 2.** Several cards are past their target dates (#32 was due 11 Dec). Agreed to hurry and finish Sprint 2 before Sprint 3 planning.

## Decisions

- Edward and Nhật Anh each own a backend module alongside their frontend pages (as in Sprint planning #2):
  - **Edward:** Premium & events, the simple part: Premium status, favourite events, regional event list. Design in #34 (PR #57) now, code in Sprint 3.
  - **Nhật Anh:** Notifications, the simple part: inbox, email via Mailtrap, push on the WebSocket channel. Design in #35 now, code in Sprint 3. Nhật Anh also keeps the seed data (#32, then #30).
- Backend reviews: Ngọc Tài reviews Edward's backend PRs, Kiếm Minh reviews Nhật Anh's. The first PR of each of these modules is done in pairs.
- If the backend still feels heavy after Sprint 3, Ngọc Tài or Kiếm Minh takes a frontend page.
- All open Sprint 2 cards get a PR into `dev` by **Mon 14 Dec**. Reviews follow within a day, so everything is merged or closed before Sprint 3 planning on **Wed 16 Dec**.
- Reviewers answer review requests within a day. Small fixes on a PR are pushed by the merger with a comment, then merged right away (agreed working rule).
- Decisions from the reviews go into `docs/team-notes.md` the same day (team-notes entries of 13 Dec).

## Task assignments

Roles — **Owner** = who assigned the task · **Assignee(s)** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).

| Task | Card / PR | Owner | Assignee(s) | Reviewer |
|---|---|---|---|---|
| Backend skeleton, docker-compose, `BookingPaymentApi.paySubscription` (first titled "payment port"), Kafka freeze, fake PP plan | #26, #28, #33, #37, #39 | Ngọc Tài | Ngọc Tài | Kiếm Minh (#33: Edward) |
| Answer review comments; dev profile with a fake signed-in user | #49 – #52, #29 | Ngọc Tài | Kiếm Minh | Ngọc Tài |
| Premium & events interface (backend) | #34, PR #57 | Ngọc Tài | Edward | Ngọc Tài (second review: Nhật Anh, Premium eligibility) |
| Payment/Premium and account pages | #43, #44 | Ngọc Tài | Edward | Nhật Anh |
| Seed-data plan, then loader | #32, #30 | Ngọc Tài | Nhật Anh | Ngọc Tài |
| Notifications interface (backend) | #35 | Ngọc Tài | Nhật Anh | Kiếm Minh |
| Search/booking and reviews/events/notifications page docs | #45, #46 | Ngọc Tài | Nhật Anh | Edward |

## Action items (progress updated at the next meeting)

- [ ] Open a PR for every remaining Sprint 2 card by Mon 14 Dec — everyone
- [ ] Review each assigned PR within a day — every named reviewer
- [ ] Second reviews on PR #52 and #57 — Nhật Anh
- [ ] Retarget PR #55 to `dev` — Edward
- [ ] Bring each member's backend module ideas to Sprint 3 planning — Edward, Nhật Anh

## Next meeting

Sprint 2 review and retro, then Sprint 3 planning, on **Wed 16 Dec**.
