# Sprint Planning #5 — 28 Dec 2026 (Mon) · Sprint 5 (1 – 6 Jan 2027)

> **Agreed on 29 Dec** (written by Tài on 28 Dec). Minh and Nhật Anh agree with it, and Edward's three points on the cards are answered [below](#feedback). The new cards are on the board: #203 – #210.

**Type:** Sprint planning for Sprint 5, planned early (it was set for Thu 31 Dec)
**Team:** Huỳnh Ngọc Tài · Trương Kiếm Minh · Nguyen Vo Truong Toan (Edward) · Kim Nhật Anh
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_

## Sprint goal

**No new features after the two that are still open (#132, #135). Finish, fix and prove it: what is on `dev` at the code freeze is the demo.**

- **Done when:** the full setup starts with one command and the test data, every Simplex, Medium and Ultimo flow runs without a crash, and
  every card is Done with its Docker evidence.
- **Ends:** Wed 6 Jan, the code freeze.
- **Lab test on Fri 8 Jan:** our own work should be finished by **Mon 4 Jan**, so Tue and Wed are only for fixes and everyone has
  time to study.

### Dates

| Day | What |
|---|---|
| Tue 29 Dec 07:00 – Wed 30 Dec 07:00 | Tài loads the test data for the joint test |
| Thu 31 Dec | Joint test with Team 11 · all Sprint 4 PRs merged · Sprint 4 review and retro · `dev` → `main` |
| Fri 1 Jan, 18:00 | API contract final, nothing in it changes after that |
| Sat 2 Jan | Last PR with a feature in it is merged |
| Mon 4 Jan | Evidence, UX list, diagrams and small fixes done |
| Week of 4 Jan | Retro with the lecturer (whole squad, day still open) |
| Tue 5 Jan | Last fixes, then the final `dev` → `main` |
| **Wed 6 Jan** | **Code freeze** |
| Thu 7 Jan | Free for studying |
| **Fri 8 Jan** | **Lab test** |
| 9 – 13 Jan | Submission files and interview practice, no code |
| Tue 12 Jan, from 18:00 | The repos go public and we collect the GitHub proof (allowed only in the last 24 hours) |
| **Wed 13 Jan, 18:00** | **Submission and interview** |

### What changed since the Sprint 4 plan (23 Dec)

- **The lab test is on Fri 8 Jan,** so the work moves forward: planning today instead of Thu 31 Dec, and Mon 4 Jan as the day to be finished.
- **The admin events page (#134) is merged** (28 Dec, evening). Event notices over Kafka (#132) are built, in PR #192.
- **Headless components (#135)** come in: they were only planned "if time is left", now Edward does them.

## First: finish Sprint 4 (open PRs)

State of 29 Dec, 02:00. In this order; #152 and #154 are needed on `dev` for the joint test.

| Card | PR | Waiting for | Then |
|---|---|---|---|
| #120 outcomes, cancelling, payouts (Tài) | #152 | Minh: checks the last fix (a zero character in Team 11's message, 29 Dec) | merge before #154 |
| #127 reviews in My Bookings (Tài) | #154 | Minh: approves it again; the same fix is merged in, everything else is confirmed | merge after #152 |
| #132 event notices over Kafka (Edward) | #192 | Edward: one point from Tài's review, with `dev` merged in | merge after #154. #152 changes the same two classes (`BookingMessages`, `SavedRequests`) |
| #130 live notices, pages (Nhật Anh) | #171, then #185 | Nhật Anh: one new point from Minh on #171, two on #185 | merge in this order |
| #87 the button to send the activation email again (Edward) | #195 | Edward: two new points from Minh, and a small one | merge |
| #87 profile follow-ups (Edward) | #197 | Edward: two new points from Minh | merge |

**Merged on 28 Dec, among others:** #101 and #190 (live notices, backend), #100 (Google sign-in; the card stays open for a real Google login), #176 (orders without names),
#66 (Kafka topics), #183 (payment result page), #191 (phone login message), #194 (admin events page), #196 (payment follow-ups), #200 (look of the Google
sign-in messages), #187 (hotel name after signing in), and the docs PRs #188, #189, #193, #198 and #199. Also Edward's phone calling codes (#201) and UI review (#202), both for #145.

After these: one check of the whole stack in Docker (#161), then `dev` → `main` on Thu 31 Dec. #161 stays open for the same check on the final version.

## Sprint backlog

Roles: **Assignee** = who does it · **Reviewer** = who checks it (never the same person). Sizes: XS 1, S 2, M 3, L 5.
#203 – #210 are the new cards of this plan, created on 29 Dec.

| Card | Task | Assignee | Reviewer | Size | Finished by |
|---|---|---|---|---|---|
| #132 | Event notices over Kafka: a saved event goes to Team 11, their offers come back as a notice (carried; built, PR #192) | Edward | Tài | 2 | merged Wed 30 Dec |
| #134 | Admin events page: create, edit and cancel events (carried) | Edward | Nhật Anh | 1 | ✓ merged 28 Dec (#194); three small points by Mon 4 Jan |
| #135 | Headless components (frontend Ultimo, FE-U01 and FE-U02): the behaviour is shared, each page decides how it looks. At least two common elements and two business components | Edward | Nhật Anh | 2 | merged Sat 2 Jan |
| #87 | Login page: the button to send the activation email again (the message for a phone number without a country code is in #191) | Edward | Minh | 1 | Thu 31 Dec |
| #128 | Google sign-in with real keys: set up the Google client, then sign up and sign in on the full setup | Minh | Tài | 1 left | Sat 2 Jan |
| #139 | Joint test with Team 11: connection, then search and rooms, then one full booking; the results go on the card | Tài, Minh | Edward | 3 | Thu 31 Dec |
| #131 | Final API contract, and its copy in `SharedDocumentation` | Tài | Minh | 1 | Fri 1 Jan, 18:00 |
| #161 | Full Docker check with everything merged, and both portals calling each other | Tài | Minh | 1 left | Mon 4 Jan |
| #203 | Backend check: go through every Simplex and Medium flow on the full setup, also with wrong input and with a service down; fix what breaks; the five open points on the account tables | Minh | Tài | 2 | Mon 4 Jan |
| #204 | UX check 1: account, payment, Premium, homepage and admin pages, on mobile and desktop; the Nielsen heuristics they use | Nhật Anh | Edward | 1 | Mon 4 Jan |
| #205 | UX check 2: search, provider, booking, My Bookings, reviews, events and notifications pages, on mobile and desktop; the Nielsen heuristics they use | Minh | Nhật Anh | 1 | Mon 4 Jan |
| #206 | Demo: write the demo script, walk through it on the test data, fix the gaps; Stripe test cards included | Nhật Anh | Edward | 2 | Mon 4 Jan |
| #207 | Final design files, backend: container and component sheets, data models, traces and data dictionary match the code | Tài | Minh | 1 | Mon 4 Jan |
| #208 | Final design files, frontend: container, booking and payment sheets match the code, with the headless components (#135) | Nhật Anh | Edward | 1 | Mon 4 Jan |
| #209 | Submission files 1: contribution sheet, Project Charter, squad ZIP | Tài | Nhật Anh | 1 | Mon 11 Jan; the ZIP on Wed 13 Jan, with the GitHub proof in it |
| #210 | Submission files 2: GitHub proof of all four members, with full names | Nhật Anh | Tài | 1 | Tue 12 Jan, after 18:00 |
| #2 | Two stand-ups a week with minutes (28 Dec – 3 Jan, and 4 – 6 Jan) | Tài | — | — | each week |
| #13 | Sprint reviews and retros: the open one of Sprint 2, then Sprint 4 and Sprint 5 | Tài, Minh | — | — | Thu 31 Dec, Wed 6 Jan |

**Everyone:** finish your own cards in Staging by Mon 4 Jan. No Docker evidence yet: #117 (Tài), #136 (Nhật Anh, after #132) and #145 (Edward). The rest of it after #152 and #154: #125 (Minh),
#137 (Nhật Anh) and #161 (Tài). #87, #129 and #134 have theirs.

### Load

| Person | Cards | Before the freeze | After it | Total | Reviews |
|---|---|---|---|---|---|
| Ngọc Tài | #139 (with Minh), #131, #161, design files backend, submission files 1; also lead work, #2 and #13 (with Minh) | 4.5 | 1 | **5.5** | 4 |
| Kiếm Minh | #139 (with Tài), #128, backend check, UX check 2; the open reviews first | 5.5 | – | **5.5** | 4 |
| Edward | #132 (built), #134 (merged), then #87, #135 | 6 (3 still open) | – | **6** | 4 |
| Nhật Anh | Demo, UX check 1, design files frontend, submission files 2 | 4 | 1 | **5** | 4 |

- **UX checks:** nobody checks the pages they built: Nhật Anh checks Edward's, Minh checks Nhật Anh's. Whoever built a page fixes it. Together the list needs at least 7 heuristics.
- **"Reviews"** counts the cards in the table above, not the open PRs.

## Small follow-ups

Details are in `docs/team-notes.md`. None of them blocks a merge. All by Mon 4 Jan.

- **Minh:** the five points on the account tables (in the backend check).
- **Edward:** three points on the admin page (review of #194). In review: tests for the admin guard, and what the profile page does after a lost answer (#197).
  Done on 28 Dec: the two points on the Google sign-in messages (#200), and only a payment page that starts with `https:` is opened (#196).
- **Nhật Anh:** a negative page cursor in the stub; real lower-case ids in the notification tests.
- **Tài:** old plan paths in code comments; what to show when a card was declined and the page ran out; the labels on two diagram sheets.

## Risks

- **Team 11:** their address, login and network access are still missing. Without them by Thu 31 Dec the joint test moves into this sprint, and
  the demo runs on the fake Provider Portal.
- **Reviews wait on one person:** Minh reviews six of the seven open PRs (#152, #154, #171, #185, #195, #197). #152 and #154 are with Minh since 29 Dec and go first, because the joint test needs them; the other four are with their authors.
- **Holidays and the lab test:** say which days you're away, so we can move a card early. Nhật Anh is away on Tue 29 Dec and back on Wed 30 Dec, so #171 and #185 get their fixes from Wednesday on, one day before the joint test.
- **Headless components change shared pages:** they are merged by Sat 2 Jan, so the UX checks see the final pages. Not merged by then: they stay out, and the
  frontend is shown at Medium, as planned.
- **Google:** a real login needs keys. They work on `http://localhost:5173`, so this doesn't have to wait for an HTTPS address.

## Decided later

- The day for the retro with the lecturer.

## Feedback

| Who | Point | What we did |
|---|---|---|
| Kiếm Minh | None, agrees with the plan (told Tài, 29 Dec) | |
| Edward | 1. #194 (#134) adds `GET /admin/events` to the contract, so it should merge before the contract freeze on Fri 1 Jan, 18:00, not on Sat 2 Jan | Merged on 28 Dec, so `GET /admin/events` is in the contract |
| | 2. #192 (#132) will need `dev` merged in after #152 (conflicts in `BookingMessages` and `SavedRequests`); I fix it the same day #152 merges | Agreed. Please wait for #154 too: it merges right after #152, so `dev` only has to be merged in once |
| | 3. #135: does "two business components" mean two business components built the headless way, or two business components that use the two common headless elements? | Two business components that are headless themselves. FE-U01 asks for headless parts in "at least two common UI elements from FE-M01 and two business components from FE-M02 that share templates or actions", so four in total. This is also what the card #135 asks for. Example: the pop-up window and the "Load more" list as common elements, then the events list and My reviews, which share "Load more" |
| Nhật Anh | None, the plan is fine. Away on Tue 29 Dec, back on Wed 30 Dec | Noted under Risks |

## Next

Joint test and Sprint 4 review: **Thu 31 Dec**. Sprint 5 review and retro: **Wed 6 Jan**, after the freeze.
