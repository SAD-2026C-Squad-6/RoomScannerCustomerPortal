# Sprint Planning #3 — 17 Dec 2026 (Thu) · Sprint 3 (15 – 21 Dec 2026)

**Type:** Sprint planning for Sprint 3, held before [internal meeting #8](internal%20meeting%20%238%20(17-12).md), where each member confirms their cards
**Team:** Huỳnh Ngọc Tài · Trương Kiếm Minh · Nguyen Vo Truong Toan (Edward) · Kim Nhật Anh
**Logged by:** Huỳnh Ngọc Tài _(notes only — no recording)_
**Present:** all four members · **Held:** Discord call, 21:00 – 21:30
**Plan in the tracker:** `docs/M2-contribution-tracker.md` §3 "Sprint 3"; the cards are #71 – #89 on the board (created on
16 Dec and rebalanced the same day).

## Sprint goal

The **Simplex + Medium core and the seed data**, on the partner (PP) stub: register and log in, search, booking and
payment, Premium, events and notifications, with their pages. Everything runs in Docker (Deployment stage evidence on each
card).

- **Ends:** Mon 21 Dec.
- **Rule (Edward's point):** a build card's target date is the day its PR opens. Build PRs open by **Sun 20 Dec** at the
  latest and are reviewed and merged by Mon 21.
- **Dates:** interface stubs Thu 17 · migrations Fri 18 · Dockerfiles, Premium subscriptions and the seed loader Sat 19 ·
  every other build card opens its PR by Sun 20.

### Not in Sprint 3, on purpose (Sprint 4)

The review module, booking outcomes / cancellation / return payouts, event suggestions, the real Kafka link with the fake PP
responder, Google sign-in, the WebSocket, the 2-month reminder and the Premium-expiry job. Booking and search run on the PP
stub until the Kafka link exists.

## Sprint backlog

Roles — **Owner** = who assigned the task · **Assignee** = who does it · **Reviewer** = who checks it (≠ doer, TW-M02).
A card where a backend is used by a frontend page has a backend and a frontend reviewer.

| Card | Task | Target | Owner | Assignee | Reviewer | Points |
|---|---|---|---|---|---|---|
| #71 | `AccountApi` stub | Thu 17 Dec | Ngọc Tài | Kiếm Minh | Ngọc Tài | 1 |
| #72 | `BookingPaymentApi`, `SearchApi` and the PP stub | Thu 17 Dec | Ngọc Tài | Ngọc Tài | Edward | 3 |
| #73 | `PremiumApi` and `EventApi` stubs | Thu 17 Dec | Ngọc Tài | Edward | Ngọc Tài | 2 |
| #74 | `NotificationApi`, push and email stubs | Thu 17 Dec | Ngọc Tài | Nhật Anh | Kiếm Minh | 2 |
| #75 | Migrations: bookingpayment and shared (`city` first) | Fri 18 Dec | Ngọc Tài | Ngọc Tài | Kiếm Minh | 2 |
| #76 | Migrations: account and customer | Fri 18 Dec | Ngọc Tài | Kiếm Minh | Ngọc Tài | 2 |
| #77 | Migrations: premium and events | Fri 18 Dec | Ngọc Tài | Ngọc Tài | Nhật Anh | 2 |
| #78 | Migrations: notifications | Fri 18 Dec | Ngọc Tài | Nhật Anh | Kiếm Minh | 1 |
| #81 | Backend and frontend Dockerfiles in Compose | Sat 19 Dec | Ngọc Tài | Kiếm Minh | Edward | 2 |
| #84 | Premium subscriptions (part B) | Sat 19 Dec | Ngọc Tài | Edward | Ngọc Tài | 3 |
| #79 | Booking & payment core: quote, order, Stripe payment, My Bookings | Sun 20 Dec | Ngọc Tài | Ngọc Tài | Kiếm Minh (BE), Edward (FE) | 5 |
| #80 | Search backend | Sun 20 Dec | Ngọc Tài | Nhật Anh | Kiếm Minh | 3 |
| #82 | Account + security | Sun 20 Dec | Ngọc Tài | Kiếm Minh | Ngọc Tài (BE), Edward (FE) | 5 |
| #83 | Profile backend | Sun 20 Dec | Ngọc Tài | Kiếm Minh | Ngọc Tài (BE), Edward (FE) | 2 |
| #85 | Events, favourites, admin events (part C) | Sun 20 Dec | Ngọc Tài | Edward | Ngọc Tài | 3 |
| #86 | Payment and Premium pages | Sun 20 Dec | Ngọc Tài | Edward | Nhật Anh | 3 |
| #87 | Account pages + cookie and CSRF sessions | Sun 20 Dec | Ngọc Tài | Edward | Nhật Anh | 3 |
| #88 | Notifications core: inbox, mark as read, emails | Sun 20 Dec | Ngọc Tài | Nhật Anh | Kiếm Minh | 3 |
| #89 | Search, booking and My Bookings pages | Sun 20 Dec | Ngọc Tài | Nhật Anh | Edward | 3 |
| #30 | Seed loader (carried over) | Sat 19 Dec | Ngọc Tài | Nhật Anh | Ngọc Tài | 2 |
| #37, #38 | Kafka freeze with Team 11 (PR #66); Kafka hosting (carried over) | Mon 21 Dec | Ngọc Tài | Ngọc Tài (#37), Kiếm Minh (#38) | Kiếm Minh (#37), Ngọc Tài (#38) | 3 + 2 |

### Load (board estimates: XS 1, S 2, M 3, L 5)

| Person | Cards | Points |
|---|---|---|
| Ngọc Tài | #72, #75, #77, #79, #37 | 15, plus the lead work (reviews, merges, Team 11, contract files) |
| Kiếm Minh | #71, #76, #81, #82, #83, #38, #29 (only if needed) | 15 |
| Edward | #73, #84, #85, #86, #87 | 14 |
| Nhật Anh | #74, #78, #80, #88, #89, #30 | 14 |

On 16 Dec the load was rebalanced (Edward had 18): the search backend (#80) went to Nhật Anh, the profile backend (#83) to
Kiếm Minh, the premium and events migrations (#77) to Ngọc Tài, and two reviewers were swapped (#87, #81).

## Risks

- **Heaviest cards:** the booking & payment core (#79) and account + security (#82), 5 points each, both due Sun 20.
- **#79 grew:** the real Premium payment and the 5-minute clean-up of unopened payments were added on 16 Dec.
- **Order of work:** the seed loader (#30) needs the migrations (#75 – #78), and #72 needs Edward's `PremiumApi` (PR #92)
  merged first.
- **Migration order:** the tables point at each other across cards (`payment_attempt` needs `premium_subscription`, which
  needs `currency`; notifications need orders, subscriptions and events). One shared order by version slots avoids a
  foreign key to a table that doesn't exist yet.
- **Reviews pile up:** Ngọc Tài reviews seven cards plus the open PRs. Reviews are answered within a day.
- **Deployment evidence:** every build card needs the Docker stack, so the Dockerfiles (#81) must be ready on Sat 19.
- **Team 11:** they have no shared broker during development, so Sprint 3 stays on the PP stub. Our questions went to them
  on 16 Dec (answers asked by Mon 21); the broker date (Fri 18) and the connection test on Mon 21 are off, and a joint test
  date is still open.

## Decisions

- The Sprint 3 plan stands as in the tracker, with the load above.
- **If a card runs late:** admin events (the last part of #85) moves to the start of Sprint 4 first, then the account pages
  (#87). The seed (#30) and the migrations are not delayed. Both are Simplex, so they move and are never dropped.
- **One Flyway order** for #75 – #78 (table in `docs/team-rules.md` §2), and **`core_outbox` moves into #75** because
  Notifications (#88) needs it; `inbox_message` stays in Sprint 4 (Kiếm Minh's review, 17 Dec).
- The contract no longer says "SASL/SCRAM over TLS" as agreed: the variant and TLS are open with Team 11.
- Open PRs sit in the **PR Review** column of the board, merged ones in **Archive**; cards never go there.
- Build PRs open by Sun 20 Dec; reviewers answer within a day.

## Feedback

Kiếm Minh and Edward sent written feedback on the plan, and Nhật Anh is fine with it; the points and what we did with
them are in [internal meeting #8](internal%20meeting%20%238%20(17-12).md#feedback-on-the-plan-chat).

## Next

[Internal meeting #8](internal%20meeting%20%238%20(17-12).md): each member's stand-up and confirmation of their cards.
Next stand-up (internal meeting #9): **Sat 19 Dec**. Sprint 3 review and retro, and Sprint 4 planning: **Mon 21 Dec**.
