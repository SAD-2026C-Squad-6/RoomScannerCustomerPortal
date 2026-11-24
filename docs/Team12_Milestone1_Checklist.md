# Team 12 — RoomScanner Customer Portal · Milestone 1 Tracker

_Working checklist for the CP team. Tick items as they land. Last reviewed: 2026-11-24 (13 issues on the board; meeting #1 logged)._

## Key dates
- **Milestone 1 submission:** 4 Dec 2026, 18:00
- **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06) — **️ confirm the exact Friday with the lecturer**
- **Peer review (TW-S08):** within 48h *after* the milestone deadline
- **Iterations configured:** Iter 1 = 22 Nov · Iter 2 = 6 Dec · Iter 3 = 20 Dec

## Locked scope (decided — don't re-litigate)
- **Frontend:** Medium (no headless / FE-U)
- **Backend:** Medium architecture **+ Ultimo Kafka integration** (all CP↔PP over Kafka: search, events, rating, booking, cancel)
- **In scope (Ultimo):** SSO Google (REG/LOGIN-U01/U02) · event 2-month timing (EVENT-U03) · rating shard read (RATING-U02, reviews sharded by `provider_id`)
- **Out of scope:** escrow (MONEY-U04) · account sharding (REG-U03, LOGIN-U03/U04, PROFILE-U01/U02) · circuit breaker (LOGIN-U06) · PMS (BE-U09)

---

## 1. API Contract
- [x] Content complete vs SRS (all §3 exchanges incl. Premium discount)
- [x] Typed schema + example per endpoint (TW-M01 / TW-U04)
- [x] Ultimo scope locked; skips documented
- [x] Split into Internal + External (+ full Endpoints view)
- [x] Canonical copy in `SharedDocumentation` (squad org) + reference copy in `RoomScannerCustomerPortal/docs`
- [x] **Owner & Reviewer assigned** (TW-M02) — Owner: **Ngọc Tài** · Reviewers: **the rest of the team** (Kiếm Minh, Edward, Nhật Anh)
- [x] **Repo decided** — `SharedDocumentation` is the **official squad copy**; `RoomScannerCustomerPortal/docs` is **our team's working copy**. We update ours first, then contact PP and sync changes to `SharedDocumentation` if they persist.
- [ ] **Agree with Provider Portal** (PP half + shared IDs / auth / Kafka topic names) — **on the Wed squad meeting, 25/11**
- [~] **Committed & pushed** to the squad org repo — updated & committed **regularly**

## 2. Design deliverables (report + C4) — M1-D01/P01–P04
- [ ] 1 backend + 1 frontend **container diagram** (ARCH-D01)
- [ ] 2 backend **component diagrams** (ARCH-D02)
- [ ] 2 frontend **component diagrams** (ARCH-D03)
- [ ] Complete **data model** (M1-P01)
- [ ] **6 quality-attribute** justifications: maintainability, extensibility, resilience, scalability, security, performance (M1-P03)
- [ ] **Design report** assembled (M1-D01)
- [ ] **Project Charter** submitted (TW-E04 / M1-D02)
- [ ] Presentation materials ready (M1-P04)

## 3. GitHub Project board (teamwork) — project #2
- [x] Board created; columns = Product Backlog · In Progress · Review · Staging · Deployment · Done · Documentation
- [~] **Backlog populated** — 13 starter issues seeded (design + Kafka + teamwork, incl. #13 sprint retro/squad); per-feature build cards still to come
- [x] **Documentation column:** API-contract (#1), internal stand-up minutes (#2), sprint retro + squad↔lecturer (#13)
- [~] Every task (once in an Iteration): **assignee + target date + size/effort** (TW-S03) — Size set on seeded issues; assignee + target date still pending
- [ ] **Reviewer** assigned on Review-stage tasks (TW-M02) — nothing in Review yet
- [x] **Definition-of-Done** checklist on every task (TW-U01) — in every issue body
- [~] **≥2 stand-ups/week** (TW-S04) — internal meeting #1 (21-11) logged & linked in #2; cadence **Wed & Sat**
- [ ] Board kept frequently + accurately updated (TW-U03); invalid-Done < 10% (TW-U02)

## 4. CP feature build status
| Feature | Area | Status |
|---|---|---|
| Registration + activation + Google SSO | BE + FE | ☐ Not started |
| Login & session (JWE, lockout, refresh) | BE + FE | ☐ Not started |
| Profile + avatar | BE + FE | ☐ Not started |
| Room search & room details (→ PP) | BE + FE | ☐ Not started |
| Premium membership & events (+ discount, event Kafka) | BE + FE | ☐ Not started |
| Reviews & rating stats (→ PP, Kafka) | BE + FE | ☐ Not started |
| Booking, payment & cancellation (→ PP, Kafka) | BE + FE | ☐ Not started |
| Kafka integration (INT-U01/U02/U03) | BE | ☐ Not started |
_(Design-only for M1 — implementation is M2; use this to track what's modelled/diagrammed now.)_

## 5. Contribution & records (teamwork)
- [ ] Each member contributes to all TW-S07 tasks (data model, architecture, UX/UI, report, dev)
- [ ] **Contribution declaration** (TW-S09)
- [ ] **Peer review** — 1 A4 page/member, within 48h after deadline (TW-S08)
- [ ] GitHub usernames mapped to full names (TW-E01)
- [ ] Repos set public ≤24h before submission for contribution evidence (TW-E02)

## 📝 Notes / blockers
- _(add standup blockers, open questions for PP, lecturer clarifications here)_
- **2026-11-23 — board seeded.** 12 starter issues created on project #2 (design-only, M1). #3 (data model / DB schema) and #4 (container diagrams, wireframe) placed in **Iteration 1 / In Progress**; rest in Product Backlog; #1–2 in Documentation. Each issue has a DoD checklist.
- **From meeting 1 (21/11) — still to do:** create shared draw.io + task sheet + shared drive (#11); confirm lecturer meeting date + API-contract Friday deadline (#12); agree DoD criteria (#9); agree contribution format (#10).
- **Later:** link `docs/api-contract/` in issue #1. The repo auto-adds new issues to the board.
- **2026-11-24 — updates.** Added issue **#13** (sprint retro / squad↔lecturer, TW-S05) in Documentation. Logged **internal meeting #1 (21-11)** and linked it in **#2**. Generalized the meeting template → `_meeting-template.md`. API-contract **Owner = Ngọc Tài**, **Reviewers = rest of team**. PP agreement set for the **25/11 Wed squad meeting**.
