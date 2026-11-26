# Team 12 — RoomScanner Customer Portal · Milestone 1 Tracker

_Working checklist for the CP team. Tick items as they land. Last reviewed: 2026-11-26 (15 cards on the board; Sprint Backlog column added; assignees + reviewers set)._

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
- [ ] 1 backend + 1 frontend **container diagram** (ARCH-D01) — #14 (BE), #15 (FE), in progress
- [ ] 2 backend **component diagrams** (ARCH-D02) — #16, in progress
- [ ] 2 frontend **component diagrams** (ARCH-D03) — #17, in progress
- [~] Complete **data model** (M1-P01) — drafted: 30 tables, ERD + data dictionary in `docs/data-model/` (#3); review + report pending
- [ ] **6 quality-attribute** justifications: maintainability, extensibility, resilience, scalability, security, performance (M1-P03)
- [ ] **Design report** assembled (M1-D01)
- [ ] **Project Charter** submitted (TW-E04 / M1-D02)
- [ ] Presentation materials ready (M1-P04)

## 3. GitHub Project board (teamwork) — project #2
- [x] Board created; columns = Product Backlog · **Sprint Backlog** · In Progress · Review · Staging · Deployment · Done · Documentation
  - _Product Backlog_ = not yet in a sprint · _Sprint Backlog_ = committed to the current iteration, not started
- [~] **Backlog populated** — 15 cards (design + Kafka + teamwork + docs); per-feature build cards (M2) still to come. #4/#5 split into BE/FE cards #14–#17 and closed as not planned
- [x] **Documentation column:** API-contract (#1), internal stand-up minutes (#2), sprint retro + squad↔lecturer (#13)
- [~] Every task (once in an Iteration): **assignee + target date + size/effort** (TW-S03) — assignee + Size on all 15 cards, all sprint cards in Iteration 1; **target dates still pending**
- [x] **Reviewer** named on every card (TW-M02) — in the `Owner · Reviewer` footer line (the project's Reviewers field only fills from PRs); reviewer ≠ doer
- [x] **Definition-of-Done** checklist on every task (TW-U01) — every issue has its own **Acceptance criteria** + the shared **team DoD** (defined in #9)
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
- **2026-11-26 — board reorganized.** Added **Sprint Backlog** status. Roles agreed: **Assignee** = who does the work · **Reviewer** = who checks it (not the doer) · **Owner** = who assigned it (Ngọc Tài on all cards). Split #4 → #14 (BE container) / #15 (FE container) and #5 → #16 (BE components) / #17 (FE components); BE pair Ngọc Tài ↔ Kiếm Minh, FE pair Edward ↔ Nhật Anh, each reviewing the other. Every issue now has Acceptance criteria + team DoD. Layout: Sprint Backlog #6 #7 #8 #10 · In Progress #3 #14–#17 · Review #9 #11 #12 · Documentation #1 #2 #13.
- **Open:** #12 is in Review with nothing ticked, but the lecturer date / contract Friday is still unconfirmed (see Key dates). `docs/data-model/CP-data-dictionary.md` header lists reviewers Kiếm Minh, Edward, Nhật Anh, but #3 says Ngọc Tài ↔ Kiếm Minh — align one of them. Ngọc Tài is the only assignee on #6, #7, #8, #10, #12, #13 — spread work for TW-S07 contribution evidence if possible.
