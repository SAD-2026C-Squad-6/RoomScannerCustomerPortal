# Team 12 — RoomScanner Customer Portal · Milestone 1 Tracker

_Working checklist for the CP team. Tick items as they land. Last reviewed: 2026-12-02 (22 cards on the board — every M1 requirement now has a card; assignees, reviewers and target dates set — see §3a)._

## Key dates
- **Milestone 1 submission:** 4 Dec 2026, 18:00
- **API-contract deadline:** 18:00 Friday, two weeks before submission (Common Req §4 / TW-S06). **Confirmed** with the lecturer (#12, Done 4 Dec); the contract was handed to Group 11 on time.
- **Peer review (TW-S08):** within 48h *after* the milestone deadline
- **Iterations configured:** Iter 1 = 22 Nov · Iter 2 = 6 Dec · Iter 3 = 20 Dec

## Locked scope (decided — don't re-litigate)
- **Frontend:** Medium (no headless / FE-U)
- **Backend:** Medium architecture **+ Ultimo Kafka integration** (all CP↔PP over Kafka: search, events, rating, booking, cancel)
- **In scope (Ultimo):** SSO Google (REG/LOGIN-U01/U02) · event 2-month timing (EVENT-U03) · rating shard read (RATING-U02, reviews sharded by `provider_id`)
- **Bonus for M1 (CP SRS v1.2):** EVENT-U03 and SEARCH-M01 (both in our design: extra marks); escrow MONEY-U04 (not designed: no deduction)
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
- [~] **Agree with Provider Portal** (PP half + shared IDs / auth / Kafka topic names) — shared decisions agreed with Group 11 on 27/11, summarised in `docs/api-contract/PP-Agreement/CP-PP-Agreement.md`; synced to `SharedDocumentation` 27/11, re-synced 28/11 (E7 returns the property `timeZone`; Stripe sandbox on both sides; event trigger day matches the SRS example, R8), re-synced 30/11 (internal booking endpoints added; no change for PP), re-synced 1/12 (internal endpoints aligned with the frontend diagrams: Stripe hosted checkout, `GET /orders/{orderId}`, Google code flow, refresh token, result pages; no change for PP), re-synced 2/12 (`GET /customers/me` without `membershipTier`, read from `GET /subscriptions/me`; the provider page reads the existing rating-stats endpoint; no change for PP)
- [~] **Committed & pushed** to the squad org repo — updated & committed **regularly**

## 2. Design deliverables (report + C4) — M1-D01/P01–P04
- [~] 1 backend + 1 frontend **container diagram** (ARCH-D01) — both drawn, in Review. #14 (BE): sheet "BE Container v2" in `docs/diagram/m1_diagram/CP-diagram.drawio`, reviewed and fixed 1 Dec, notes in `docs/diagram/m1_diagram/BE docs/CP-backend-container.md`. #15 (FE): sheet "FE Container", checked against the contract 1 Dec (`docs/archive/FE-diagram-conflicts.md`), write-up in `docs/diagram/m1_diagram/FE docs/CP-frontend-container.md` (2 Dec); Edward ↔ Nhật Anh review left. Image export for the report left
  - [ ] **Link later, once the BE container is final:** add the v1 image to `docs/diagram/` and link it from `CP-backend-container.md`; link the page + sheet in #14
- [~] 2 backend **component diagrams** (ARCH-D02) — #16, in Review: both drawn 1 Dec, "BE - Booking and Payment" (Ngọc Tài) and "BE-Noti & Event" (Kiếm Minh). Events & notifications reviewed and fixed; Kiếm Minh to review Booking & payment. Design and trade-offs in `docs/diagram/m1_diagram/BE docs/BE-component-diagrams.md` (rewritten 2 Dec; the drawing plan is in `docs/archive/BE-component-diagrams-plan.md`)
- [~] 2 frontend **component diagrams** (ARCH-D03) — #17, in Review: "FE Booking Component" and "FE Payment Component" drawn by Edward and Nhật Anh, checked against the contract 1 Dec; write-up in `docs/diagram/m1_diagram/FE docs/FE-component-diagrams.md` (2 Dec, for them to check); their review of each other left
- [~] Complete **data model** (M1-P01) — #3, in Review: 30 tables; data dictionary + walkthrough in `docs/diagram/m1_diagram/ERD docs/`. The copy to submit is the squad's sheet "Shared ERD v4" (v2 with our 23 fixes, approved by Group 11 on 30 Nov; on 2 Dec every line got a relationship name written as a sentence); review + report pending
- [ ] **6 quality-attribute** justifications: maintainability, extensibility, resilience, scalability, security, performance — **2 advantages + 2 limitations each**, with concrete examples (M1-P03) — #6
- [ ] **Design report** assembled (M1-D01) — #18, all four write sections, Ngọc Tài assembles
- [~] **Project Charter** (TW-E04 / M1-D02) — #7. Common Req v1.1: submitted **with** Milestone 1 inside the final ZIP on GitHub, not before. Draft filled 2 Dec: `docs/Team12_ProjectCharter.docx` (lecturer name, M2 date and “the team group chat” filled 3 Dec; members review and sign)
- [~] Presentation materials, incl. **2–3 feature workflow traces** through the container diagrams (M1-P02 / M1-P04) — #19. Decided 3 Dec: no separate slides (M1-P04 says “any slides”); the design report holds six traces (3 frontend, 3 backend). Team check left
- [ ] **UX/UI wireframes** for key CP pages (TW-S07 task 3) — #20, FE pair draws and reviews (frontend only, meeting #3)

## 3. GitHub Project board (teamwork) — project #2
- [x] Board created; columns = Product Backlog · **Sprint Backlog** · In Progress · Review · Staging · Deployment · Done · Documentation
  - _Product Backlog_ = not yet in a sprint · _Sprint Backlog_ = committed to the current iteration, not started
- [~] **Backlog populated** — 22 cards (design + Kafka + teamwork + docs, incl. report #18, presentation #19, UX/UI #20, submission #21, peer review #22, squad design with PP #23, viva prep #24); per-feature build cards (M2) still to come. #4/#5 split into BE/FE cards #14–#17 and closed as not planned
- [x] **Documentation column:** API-contract (#1), internal stand-up minutes (#2), sprint retro + squad↔lecturer (#13)
- [x] Every task (once in an Iteration): **assignee + target date + size/effort** (TW-S03) — assignee, Size, **Estimate** (story points: XS=1 · S=2 · M=3 · L=5 · XL=8) and **Target date** on all 22 cards, plus **Priority** (Urgent · High · Medium · Low) for backlog ordering (§4.1); sprint cards incl. Documentation cards #1, #2, #13 in Iteration 1, peer review #22 in Iteration 2 (deadlines in §3a)
- [x] **Reviewer** named on every card (TW-M02) — in the `Owner · Reviewer` footer line (the project's Reviewers field only fills from PRs); reviewer ≠ doer
- [x] **Definition-of-Done** checklist on every task (TW-U01) — every issue has its own **Acceptance criteria** + the shared **team DoD** (defined in #9), incl. recording how reviewer feedback was addressed (TW-M02)
- ⚠️ **Never skip a stage (TW-U02):** cards must go **Review → Staging → Done**; only *Deployment* is exempt in M1. A Done card that skipped Staging counts as invalid, and 10 % invalid fails TW-U02. For design work, Staging = merged into the report / synced with PP.
- [~] **≥2 stand-ups/week** (TW-S04) — internal meeting #1 (21-11) logged & linked in #2; cadence **Wed & Sat**. Every record must have the **Did / Do / Blocks** table for each member (now a required section in `_meeting-template.md`)
- [ ] Board kept frequently + accurately updated (TW-U03); invalid-Done < 10% (TW-U02)

## 3a. Sprint deadlines (Iteration 1: 22 Nov – 5 Dec)
All design and report work is due by **Thu 3 Dec**, so Fri 4 Dec (submission, 18:00) is left for assembling the report; only the meeting minutes (#2) and submission (#21) are due on 4 Dec, and peer review (#22) on Sun 6 Dec. Reviews fall on the internal meetings (**Sat 28 Nov**, **Wed 2 Dec**). Order follows dependencies: data model → container diagrams → component diagrams → quality attributes. Dates live in each issue's **Target date** field.

| # | Card | Status | Assignee(s) | Reviewer(s) | Target date |
|---|---|---|---|---|---|
| [#12](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/12) | Confirm lecturer date + contract deadline | Done | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | Fri 27 Nov |
| [#1](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/1) | API contract (Kafka topics with PP, sync) | Done | Ngọc Tài, Kiếm Minh | Kiếm Minh, Edward, Nhật Anh | Sat 28 Nov |
| [#3](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/3) | Complete data model | Done | Ngọc Tài, Kiếm Minh | each other | Sat 28 Nov |
| [#9](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/9) | Team Definition of Done | Done | all four | Kiếm Minh, Edward, Nhật Anh | Sat 28 Nov |
| [#11](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/11) | Team tooling (draw.io, task sheet, drive) | Done | Ngọc Tài, Nhật Anh | Kiếm Minh, Edward | Sat 28 Nov |
| [#14](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/14) | Backend container diagram | Done | Kiếm Minh | Ngọc Tài | Sun 29 Nov |
| [#15](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/15) | Frontend container diagram | Done | Edward, Nhật Anh | each other | Sun 29 Nov |
| [#7](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/7) | Project Charter | Staging | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | Mon 30 Nov |
| [#8](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/8) | Kafka integration design | Done | Ngọc Tài | Kiếm Minh | Mon 30 Nov |
| [#20](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/20) | UX/UI wireframes for key CP pages | Done | Edward | Nhật Anh | Mon 30 Nov |
| [#16](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/16) | Backend component diagrams ×2 | Done | Ngọc Tài, Kiếm Minh | each other | Tue 1 Dec |
| [#17](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/17) | Frontend component diagrams ×2 | Done | Edward, Nhật Anh | each other | Tue 1 Dec |
| [#6](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/6) | 6 quality-attribute justifications | Done | all four (3 qualities each) | pair partner | Wed 2 Dec |
| [#24](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/24) | Viva prep: cross-explain BE ↔ FE design | In Progress | all four | each other (BE pair ↔ FE pair) | Wed 2 Dec |
| [#10](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/10) | Contribution declaration | Staging | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | Thu 3 Dec |
| [#13](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/13) | Sprint retro + squad↔lecturer minutes | Documentation | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | Thu 3 Dec |
| [#18](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/18) | Design report | Staging | all four (by section) | each other | Thu 3 Dec |
| [#19](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/19) | Presentation + feature workflow traces | Done | all four | each other | Thu 3 Dec |
| [#23](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/23) | Squad system design + data model with PP (two-folder zip) | Done | Ngọc Tài, Kiếm Minh | Edward, Nhật Anh | Thu 3 Dec |
| [#2](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/2) | Internal meeting minutes (recurring) | Documentation | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | Fri 4 Dec |
| [#21](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/21) | Publish repos + submit M1 (repos public no earlier than Thu 3 Dec 18:00) | Staging | Ngọc Tài | Kiếm Minh, Edward, Nhật Anh | Fri 4 Dec |
| [#22](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/22) | Peer review (TW-S08), **Iteration 2** | Sprint Backlog | all four | Ngọc Tài (collects) | Sun 6 Dec, 18:00 |

_Status as of 2026-12-03. The board is the source of truth — update this table when a date moves._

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
- [ ] Each member contributes to all TW-S07 tasks (data model, architecture, UX/UI, report, dev) — UX/UI #20, report #18
- [~] **Contribution declaration** (TW-S09) — #10
- [ ] **Peer review** — 1 A4 page/member, within 48h after deadline (TW-S08) — #22, by Sun 6 Dec 18:00
- [ ] GitHub usernames mapped to full names (TW-E01) — in the contribution declaration, #10
- [ ] Repos set public ≤24h before submission for contribution evidence (TW-E02) — #21, not before Thu 3 Dec 18:00

## 📝 Notes / blockers
- _(add standup blockers, open questions for PP, lecturer clarifications here)_
- **2026-11-23 — board seeded.** 12 starter issues created on project #2 (design-only, M1). #3 (data model / DB schema) and #4 (container diagrams, wireframe) placed in **Iteration 1 / In Progress**; rest in Product Backlog; #1–2 in Documentation. Each issue has a DoD checklist.
- **From meeting 1 (21/11) — still to do:** create shared draw.io + task sheet + shared drive (#11); confirm lecturer meeting date + API-contract Friday deadline (#12); agree DoD criteria (#9); agree contribution format (#10).
- ~~**Later:** link `docs/api-contract/` in issue #1~~ — done 26-11. The repo auto-adds new issues to the board.
- **2026-11-24 — updates.** Added issue **#13** (sprint retro / squad↔lecturer, TW-S05) in Documentation. Logged **internal meeting #1 (21-11)** and linked it in **#2**. Generalized the meeting template → `_meeting-template.md`. API-contract **Owner = Ngọc Tài**, **Reviewers = rest of team**. PP agreement set for the **25/11 Wed squad meeting**.
- **2026-11-26 — board reorganized.** Added **Sprint Backlog** status. Roles agreed: **Assignee** = who does the work · **Reviewer** = who checks it (not the doer) · **Owner** = who assigned it (Ngọc Tài on all cards). Split #4 → #14 (BE container) / #15 (FE container) and #5 → #16 (BE components) / #17 (FE components); BE pair Ngọc Tài ↔ Kiếm Minh, FE pair Edward ↔ Nhật Anh, each reviewing the other. Every issue now has Acceptance criteria + team DoD. Layout: Sprint Backlog #6 #7 #8 #10 · In Progress #3 #14–#17 · Review #9 #11 #12 · Documentation #1 #2 #13.
- **2026-11-26 — M1 coverage check.** Added #18 design report, #19 presentation + feature traces, #20 UX/UI wireframes, #21 publish repos + submit, #22 peer review. Tightened acceptance criteria to the rubric wording (#2, #6, #10, #14–#17); team DoD now records how reviewer feedback was addressed and forbids skipping Staging. Board now: Product Backlog #22 · Sprint Backlog #6 #7 #8 #10 #18 #19 #20 #21 · In Progress #3 #14–#17 · Review #9 #11 #12 · Documentation #1 #2 #13. Synced the updated API contract to `SharedDocumentation`; data-dictionary reviewers aligned with #3.
- **2026-11-27 — PP agreement.** Shared decisions agreed with Group 11. Recorded in `PP-agreement-notes.md`; applied to the API contract (camelCase, Group 11 Kafka envelope + per-portal topics, `GET /cities` from PP, discount inside room details, `POST /bookings`, rating comments), the data dictionary (PP decisions, now §13) and the ERD (`kafka_request.operation`; hand-routed ERD is now official, coloured by feature). Summary for Group 11: `CP-PP-Agreement.md`. Still open: error format (B9), squad code, base URLs (Stripe payout setup closed 28/11: PP uses the Stripe sandbox too).
- **2026-11-28 — ERD Provider Portal side + time zone.** ERD now shows 8 PP boxes with the API's camelCase fields (`pp_city`, `pp_branch`, `pp_provider`, `pp_room`, `pp_discount_package`, `pp_quote`, `pp_booking`, `pp_return_payout`) and lines R49–R61, incl. our IDs PP keeps (R52–R54); data dictionary (D14) and walkthrough updated. Contract: the E7 quote also returns the property `timeZone` (CP needs it at order time). Re-sync to `SharedDocumentation` pending.
- **2026-11-30 — container merge, booking endpoints, component plan.** BE container v2 now has 6 modules: Booking + Payment → **Booking & payment**, Event + Notification → **Events & notifications** (BE-M01; each reaches PP and an external system for ARCH-D02). Internal contract §7g–7i: `POST /orders`, `POST /orders/{orderId}/cancel`, `POST /webhooks/stripe` (also in the Endpoints file; External points to them). Component-diagram plan for #16 in `docs/diagram/BE-component-diagrams.md` (moved to `docs/diagram/m1_diagram/BE docs/` on 1/12). Contract + agreement notes re-synced to `SharedDocumentation`.
- **2026-12-01/02 — diagrams reviewed, contract aligned with the frontend.** BE container v2 review fixes applied; both BE component diagrams drawn (Events & notifications reviewed and fixed); the FE sheets checked against the contract, with small text edits (`docs/archive/FE-diagram-conflicts.md`). Contract, internal endpoints only (no change for PP): Stripe hosted checkout with the webhook as the only result, `GET /orders/{orderId}`, Google code flow with a one-time ticket, refresh token in the sign-in responses, result pages and how often they ask again. Docs moved into `docs/diagram/m1_diagram/BE docs/`, `ERD docs/` and `FE docs/`. Shared ERD v3 (new sheet, 2 Dec): Group 11's Discount Package → Quote line is settled, our CP Redis note lists the Google sign-in keys, and every line has a relationship name (lecturer's request). Shared ERD v4 is v3 with each name written as a sentence (customer *places* booking_order), also used in the data dictionary's relationship index; v4 is the copy to submit. Group 11 needs the updated sheet and should check the names on their lines. Minutes of **squad meeting #2** (30/11, the shared ERD review with Group 11) added as a PDF in `docs/meeting-minutes/` and linked in #13; #3 and #23 note that v4 is now the copy to submit. Board: #3, #8, #16, #17 → Review; #23 → In Progress; progress comments on #1, #3, #8, #14–#17, #23.
- **2026-12-02 — study docs for the presentation.** New: `docs/diagram/m1_diagram/README.md` (reading order, walkthroughs first; which doc answers which question), `BE docs/CP-backend-walkthrough.md` and `FE docs/CP-frontend-walkthrough.md` (same story and sections as the data walkthrough), `FE docs/CP-frontend-container.md` and `FE docs/FE-component-diagrams.md` (for Edward and Nhật Anh to check). `BE docs/BE-component-diagrams.md` rewritten as design + trade-offs; the old drawing plan moved to `Archive/`. Open points found: (1) the FE Provider / Rating modules show "rating stats, reviews" (also on the wireframe) but no CP-frontend endpoint served them. Resolved: our frontend reuses `GET /providers/{providerId}/rating-stats` (6b) with the customer's JWE, which is our own data, so no Kafka and no change for PP (new internal entry in Internal + Endpoints, synced to SharedDocumentation; FE pair to check the wireframe's fields against it); (2) `GET /customers/me` returned the membership tier but the BE container has no Account → Premium line. Resolved: `membershipTier` removed from `GET /customers/me` (Internal + Endpoints, synced to SharedDocumentation; internal only, no change for PP); the frontend reads it from `GET /subscriptions/me`.
- **2026-12-02 — new SRS versions and templates.** Common Req v1.1, CP SRS v1.2 and PP SRS v1.3 added to `docs/milestone 1/` (PDF + Markdown copy with a "Changes since v1.0" note); v1.0 moved to `Old SRS/`; SRS references in `PP-agreement-notes.md` updated in both repos. Impact: the charter is submitted with Milestone 1 (in the ZIP); CP-EVENT-U03 and CP-SEARCH-M01 are bonus features we already design; PP SRS v1.3 no longer requires rating/comments in PP's search results for CP (ask Team 11 whether `overallRating` stays) and makes PP's event-notification publishing a bonus (risk for M2). Drafts from the lecturer's templates (kept in `docs/template/`): `docs/Team12_ProjectCharter.docx` and `docs/Team12_TeamworkContribution.xlsx` (#7, #10); completed dates follow the board (only cards in Done).
- **2026-12-03 — report, charter, board.** The design report (#18) is being assembled in Word in `docs/report/`; teammates are deleting the red bracketed old text. It holds the six feature workflow traces (3 frontend, 3 backend), so #19 needs no separate slides. Charter: lecturer (Trí Huỳnh), M2 date (13 Jan 2027, 18:00) and “the team group chat” filled in; signatures left. Contribution sheet: wireframe-review rows added for Ngọc Tài and Kiếm Minh (#20). Board: #11 and #14 → Staging (to be checked card by card); the Sprint Backlog cards with work started are In Progress.
- **2026-12-04 — new submission instruction from the lecturer.** One representative submits one zip with two folders: `Deliverable Document/`, holding the report, the contribution declaration and the project charter, and `Resources/`, holding the diagram images. A large data model goes in as an image in Resources and also appears in the report. URLs aren't allowed in references any more, so each reference now names its file in the zip. The text documents the report cites are exported as PDFs to `Resources/Documents/`. This reverses the earlier "each team submits separately, no zip" note on #21 and #23. Source: `docs/milestone1_submission/`.

- **Open:** #12 is Done (4 Dec): lecturer meeting held 25/11, contract deadline confirmed (see Key dates). Minutes written 29/11: internal stand-ups **#2 Wed 25/11** and **#3 Sat 28/11** (→ #2), **squad meeting #1 25/11** and **sprint planning #1** for Iteration 1 (→ #13); then update §1 "Agree with Provider Portal" and data dictionary §13 (Decisions with PP) with what was agreed. Ngọc Tài is the only assignee on #6, #7, #8, #10, #12, #13, #21 — spread work for TW-S07 contribution evidence if possible.
