# Sprint Planning #5 — 28 Dec 2026 (Mon) · Sprint 5 (1 – 6 Jan 2027)

> **Draft by Tài, 28 Dec. Not agreed yet:** each member writes their feedback below. New cards are created after that.

**Type:** Sprint planning for Sprint 5, planned early (it was set for Thu 31 Dec)
**Team:** Huỳnh Ngọc Tài · Trương Kiếm Minh · Nguyen Vo Truong Toan (Edward) · Kim Nhật Anh
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_

## Sprint goal

**No new features. Finish, fix and prove it: what is on `dev` at the code freeze is the demo.**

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
| 9 – 13 Jan | Submission files and interview practice, no code. **Submission and interview: Wed 13 Jan, 18:00** |

### What changed since the Sprint 4 plan (23 Dec)

- **The lab test is on Fri 8 Jan,** so the work moves forward: planning today instead of Thu 31 Dec, and Mon 4 Jan as the day to be finished.
- **Two Sprint 4 cards have no branch yet** (28 Dec): event notices over Kafka (#132) and the admin events page (#134). They come first.
- **Two headless components (#135)** stay out, unless everything else is done by Mon 4 Jan.

## First: finish Sprint 4 (open PRs)

In this order. They were put together on `dev` on 28 Dec and don't conflict. Merged on 28 Dec already: #101 (live notices, backend), #187 (hotel
name after signing in), #188 (tracker) and #189 (checklist for the joint test).

| Card | PR | Waiting for | Then |
|---|---|---|---|
| #117 orders without names (Tài) | #176 | nothing, Minh approved it | merge first |
| #37 Kafka topics (Tài) | #66 | nothing, Minh approved it | merge |
| #129 tests and notes after the review (Minh) | #190 (draft) | Minh marks it as ready, then Nhật Anh | merge |
| #128 Google sign-in (Minh) | #100 | Edward (account pages); the backend is approved | merge; the card stays open for a real Google login |
| #120 outcomes, cancelling, payouts (Tài) | #152 | Minh, for the last four fixes | merge before #154 |
| #127 reviews in My Bookings (Tài) | #154 | Minh, for the last two fixes | merge after #152 |
| #130 live notices, pages (Nhật Anh) | #171, then #185 | Nhật Anh, for Minh's four points | merge in this order. Not done by Wed 30 Dec: merge first, fix after |
| #133 payment result page (Edward) | #183 | Nhật Anh and Tài, for the last look | merge |
| #87 phone login message (Edward) | #191 | Nhật Anh | merge |

After these: one check of the whole stack in Docker (#161), then `dev` → `main`.

## Sprint backlog

Roles: **Assignee** = who does it · **Reviewer** = who checks it (never the same person). Sizes: XS 1, S 2, M 3, L 5.
**New** = no card yet, created once this plan is agreed.

| Card | Task | Assignee | Reviewer | Size | Finished by |
|---|---|---|---|---|---|
| #132 | Event notices over Kafka: a saved event goes to Team 11, their offers come back as a notice (carried) | Edward | Tài | 2 | PR Wed 30 Dec, merged Sat 2 Jan |
| #134 | Admin events page: create, edit and cancel events (carried) | Edward | Nhật Anh | 1 | PR Wed 30 Dec, merged Sat 2 Jan |
| #87 | Login page: the button to send the activation email again (the message for a phone number without a country code is in #191) | Edward | Minh | 1 | Thu 31 Dec |
| #128 | Google sign-in with real keys: set up the Google client, then sign up and sign in on the full setup | Minh | Tài | 1 left | Sat 2 Jan |
| #139 | Joint test with Team 11: connection, then search and rooms, then one full booking | Tài, Minh | — | 3 | Thu 31 Dec |
| #131 | Final API contract, and its copy in `SharedDocumentation` | Tài | Minh | 1 | Fri 1 Jan, 18:00 |
| #161 | Full Docker check with everything merged, and both portals calling each other | Tài | Minh | 1 left | Mon 4 Jan |
| New | Backend check: go through every Simplex and Medium flow on the full setup, also with wrong input and with a service down; fix what breaks; the five open points on the account tables | Minh | Tài | 2 | Mon 4 Jan |
| New | UX check: every page on mobile and desktop; a list of at least 7 Nielsen heuristics with the page for each; the small open points of the sign-in, admin and payment pages | Edward | Nhật Anh | 2 | Mon 4 Jan |
| New | Demo: write the demo script, walk through it on the test data, fix the gaps; Stripe test cards included | Nhật Anh | Tài | 2 | Mon 4 Jan |
| New | Final design files: component diagrams, container diagrams and data dictionary match the code | Tài | Minh | 2 | Mon 4 Jan |
| New | Submission files: contribution sheet, GitHub proof with full names, Project Charter, squad ZIP | Tài | Edward | 2 | Mon 11 Jan |
| #2 | Two stand-ups a week with minutes (28 Dec – 3 Jan, and 4 – 6 Jan) | Tài | — | — | each week |
| #13 | Sprint reviews and retros: the open one of Sprint 2, then Sprint 4 and Sprint 5 | Tài | — | — | Thu 31 Dec, Wed 6 Jan |

**Everyone:** Docker evidence on your own cards in Staging (#87, #125, #129, #136, #137, #145, #161) by Mon 4 Jan.

### Load

| Person | Cards | Points |
|---|---|---|
| Ngọc Tài | #139 (with Minh), #131, #161, final design files, submission files | 7.5 |
| Kiếm Minh | #139 (with Tài), #128, backend check; the open reviews first | 4.5 |
| Edward | #132, #134, #87, UX check | 6 |
| Nhật Anh | Demo; Minh's four points in #171 and #185 first | 2 |

Tài's submission files (2) are after the code freeze.

## Small follow-ups

Details are in `docs/team-notes.md`. None of them blocks a merge. All by Mon 4 Jan.

- **Minh:** the five points on the account tables (in the backend check).
- **Edward:** tests for the admin guard; only open a payment page that starts with `https:`; what the profile page does after a lost answer.
- **Nhật Anh:** a negative page cursor in the stub; real lower-case ids in the notification tests.
- **Tài:** old plan paths in code comments; what to show when a card was declined and the page ran out; the labels on two diagram sheets.

## Risks

- **Team 11:** their address, login and network access are still missing. Without them by Thu 31 Dec the joint test moves into this sprint, and
  the demo runs on the fake Provider Portal.
- **Reviews wait on one person:** four open PRs need Minh (#152, #154, #171, #185). Everything after them waits too.
- **Holidays and the lab test:** say which days you're away, so we can move a card early.
- **Google:** a real login needs keys. They work on `http://localhost:5173`, so this doesn't have to wait for an HTTPS address.

## Decided later

- Whether Mon 4 Jan works for everyone, with the holidays. Until then it is our aim.
- The day for the retro with the lecturer.

## Feedback

| Who | Point | What we did |
|---|---|---|
| Kiếm Minh | _open_ | |
| Edward | _open_ | |
| Nhật Anh | _open_ | |

## Next

Joint test and Sprint 4 review: **Thu 31 Dec**. Sprint 5 review and retro: **Wed 6 Jan**, after the freeze.
