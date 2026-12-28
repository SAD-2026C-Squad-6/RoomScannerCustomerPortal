# Viva sheet: Huỳnh Ngọc Tài

**Read the [core sheet](00-core-study-sheet.md) first.** This sheet covers only the rows with your name in the contribution sheet (column D). You have the most rows, so the sections are ordered by how likely he is to ask.

**Your rows at a glance:**

| Row | Task (card) | You were | Point at |
|---|---|---|---|
| D6 | Data model: 30 tables, dictionary, walkthrough (#3) | worker | Figure 1, §2.1–2.2, §6.3 |
| D7 | Shared ERD with Team 11: fixes, names (v3/v4), sign-off (#23) | worker | Figure 1 |
| D8 | Kafka integration design (#8) | worker | §6.1 "Kafka only", reference [2] |
| D15–D16 | API contract, internal + external, and its updates (#1) | worker | references [2], [8] |
| D9 | BE component: Booking & payment (#16) | worker | Figure 12, §5.1 |
| D10–D11 | Review Minh's BE container and Events & notifications sheet (#14, #16) | reviewer | Figures 6, 13 |
| D17 | Choose the backend quality-attribute points (#6) | reviewer | §6.4 Backend |
| D14 | Review the wireframes, 3 rounds (#20) | reviewer | reference [9] |
| D12, D18, D19, D21 | Write-ups, BE report parts, traces, report formatting (#18, #19) | worker | §3.2, §5, §6.1, Figures 7–9 |
| D22–D29 | Charter, contribution declaration, minutes, DoD, board, presentation date, submission, peer reviews | worker | charter, xlsx, board |

---

## 1. Data model (D6, card #3)

**The numbers:** 30 CP tables. 22 are in the core PostgreSQL database, and 8 are on each review shard, with the same schema on both. Count the shard tables once.
- The 22 core tables by group: identity 5, reference data 3, Premium 1, events 2, notifications 2, booking & payment 5, `review_locator` 1, integration 3.
- Redis keys and MinIO objects are not tables.

**Likely questions:**

- **"Walk me through a booking in the tables."**
  1. PP's quote becomes a `booking_order` in DRAFT.
  2. A `payment_attempt` reaches SUCCEEDED, so the order becomes PAID.
  3. A `booking_command` CREATE is saved with a `kafka_request` (the correlation and resend record).
  4. PP's reply creates the `booking_mirror` in PENDING_APPROVAL.
  5. Later outcomes arrive through `inbox_message` and update `booking_mirror` / `return_payout`, but only when their version is newer.
  6. Each outcome creates a `notification`.
- **"Why is `booking_command` its own table and not a status on the order?"**
  - A command to PP can time out. It then becomes UNKNOWN and is retried with the same identity, never duplicated.
  - It keeps PP's reply and error code (e.g. `INSUFFICIENT_AVAILABILITY`, `CANCELLATION_CLOSED`).
  - Indexes allow one CREATE per order and at most one open CANCEL.
  - The order is the customer's view; the command is our conversation with PP.
- **"Why does one `payment_attempt` table serve both bookings and Premium?"**
  - There's one Stripe flow, so there's one table.
  - Each row has exactly one of `order_id` or `subscription_id`; a check makes that rule.
  - A partial unique index allows only **one open or successful attempt** per order.
  - The amount is copied on the server from the order (or USD 100), never taken from the browser.
- **"How do you find the Stripe page again after a restart?"** `payment_attempt.checkout_session_id` and `checkout_expires_at`. They let a retry get the same page back, let the job close the page at expiry, and match Stripe's webhook to the attempt. Minh asked for this in his review, and it's in the dictionary now.
- **"Why `booking_mirror`?"**
  - It's our copy of PP's booking state, so "My bookings" doesn't ask PP every time.
  - `partner_version` stops an old message undoing a newer one.
- **"Why can `return_payout.booking_ref` be empty?"**
  - When PP rejects a paid order, no booking exists, but the money still goes back.
  - The payout is matched by our order id (`cpOrderId`) instead.
- **"How do you stop two Premium periods overlapping?"**
  - An exclusion constraint on PAID periods per customer.
  - A renewal is a new row that starts at the latest `ends_at`.
  - Only one PENDING_PAYMENT purchase is allowed at a time.
- **"Why is `notify_at` stored on the favourite?"**
  - The scheduler only scans an index of due rows (`notify_at` where `notified_at` is empty), and this survives restarts.
  - `scheduled_event_version` shows when a stored time is stale because the admin moved the event.
- **"The line from `event_favorite` to `notification` is dashed, but both are in the core database. Why?"**
  - It's deliberately not a foreign key, so the notice stays in the history after the customer removes the favourite.
  - (Minh pointed out that the legend shouldn't say every dashed line crosses a database. Be ready to admit that.)
- **"What does ★ mean in the dictionary?"** A table we added for our locked scope: `sso_identity`, `refresh_token`, `currency`, `kafka_request`.
- **"Your key decisions?"** Know these from the decision log by heart:
  - no shared database with PP (D2);
  - review shards (D3);
  - quote → pay → book (D6);
  - return payout, not a refund (D7);
  - derived membership (D8);
  - outbox/inbox/`kafka_request` (D10);
  - camelCase on the wire and snake_case in the database (D13).

**Review feedback you got as the owner** (it proves the review happened):

| Reviewer | Their point | What you did |
|---|---|---|
| Kiếm Minh | `refresh_token` replacement should be one-to-one | `replaced_by_id` is now unique |
| | Can one Kafka request have several correlation ids? | A resend reuses the same `request_id`, so there's one correlation id per request |
| | The inbox key: `messageId` or `outcomeId`? | `inbox_message.source_event_id` is the outcome id for booking outcomes and the envelope `messageId` otherwise |
| | PP's discount link and the `payoutRef` uniqueness | Marked as a logical reference inside PP; `payoutRef` is PP's key for a payout |
| | How `payment_attempt` keeps its Stripe page | Added `checkout_session_id` + `checkout_expires_at` |
| Edward | Lines are crowded around the booking tables | Noted for the next version. Team 11's re-layout (v6) ends every line on its key row |
| Nhật Anh | Which tables are behind the payment and review screens? | You answered with a screen-to-table table, and the FE container needed no change |

Deep dive: [data dictionary](../../diagram/m1_diagram/ERD%20docs/CP-data-dictionary.md) · [data walkthrough](../../diagram/m1_diagram/ERD%20docs/CP-walkthrough.md)

---

## 2. The shared ERD with Team 11 (D7, card #23)

**How it got there:**
1. **Our ERD v2**, kept in the drawio file as proof.
2. **Shared ERD v2:** 23 fixes, approved by Team 11 on 30 Nov.
3. **v3:** Team 11's real tables replace our 8 reference boxes, so every cross-portal line ends on a real table.
4. **v4 (2 Dec):** every line is named as a sentence, at the lecturer's request (e.g. customer *places* booking_order). It has 84 drawn relationships, and this is the version Minh reviewed and both teams signed off.
5. **v6 (3 Dec):** Team 11's re-layout of the same model after their 3 Dec reply, with every line ending on its key row. The report's Figure 1 is this one.

**Likely questions:**
- **"Why are Team 11's tables in your diagram?"**
  - Each team still owns its own tables.
  - We draw their real tables so every line between the portals points at something real. Section 12 of the dictionary keeps only the fields that cross the API.
- **"Who decided the shared parts?"**
  - The CP-PP agreement of 27 Nov, updated on 3 Dec.
  - Cities belong to PP and we keep a copy.
  - `quoteId` and `bookingRef` are PP's text ids (up to 64 characters, carrying PP's booking shard), and we send them back unchanged.
- **"Why does the text say 22 PP tables and v6, when the picture says v5?"** See the core sheet's weak spots. **Before Wednesday, count the PP boxes on Figure 1 yourself** so you can say the exact number.

---

## 3. Kafka integration design (D8, card #8)

**The design in one breath:**
- There's one request topic and one response topic per portal. `operation` says what is asked.
- PP's booking outcomes and payout updates each have their own topic.
- `cp.events` (which CP creates) carries event suggestions.
- Every message has the envelope.
- Unanswered requests are resent after 1 s, 3 s and 9 s with the same ids.
- The receiver de-duplicates and sends the same reply again.

**Likely questions:**
- **"Why one topic pair per portal instead of one topic per operation?"** It's Team 11's convention, and we agreed to it. `kafka_request.operation` records what was asked. It's fewer topics to create and secure. The cost is that every consumer has to look at `operation` to route a message.
- **"Why is `cp.events` separate?"**
  - Suggestions are publications, not replies to a waiting request, so slow replies on another topic can't hold them up.
  - PP's SRS says CP creates the event topic.
- **"Why are outcomes split into `booking.outcome` and `payout.status`?"**
  - A booking change and a payout change happen at different times.
  - Each message has its own `outcomeId`, which we use to ignore repeats.
  - One `version` counter per order covers both, and each message takes the next number. We keep the last number separately for the booking and for the payout, and ignore older ones.
- **"What if PP never answers?"**
  - After the third resend, we raise an alert, keep the message and try again later (`kafka_request` → FAILED + alert).
  - A booking command becomes UNKNOWN and is retried with the same `cpOrderId`, which PP treats as the same booking.
- **"Some requests need an answer for the customer. How does a REST call wait for Kafka?"**
  - Quote, eligibility and search wait for the correlated reply, with a time limit, because the customer is waiting.
  - `booking.create` and `booking.cancel` go through the outbox and don't make the customer wait.
- **"How is Kafka secured?"** The shared squad secret travels as the `X-Service-Auth` Kafka header, plus partner topic access. Both sides reject a message without it.
- **"Who reviewed it?"** Kiếm Minh. Team 11 approved it on 3 Dec, after confirming the channel names and the resend and repeat rules.

---

## 4. API contract and its updates (D15–D16, card #1)

- **Two files, on purpose:**
  - **External:** everything that crosses to PP (search, events, ratings, booking). This is the graded partner part.
  - **Internal:** CP-only endpoints (auth, profile, Premium purchase, reviews, orders, notifications).
  - The agreement file is the short version both teams signed.
- **Agreed 27 Nov, updated 28 Nov and 3 Dec.** The 3 Dec update covered:
  - Team 11's channel names;
  - the outcome split into two messages;
  - their booking-shard ids sent back unchanged;
  - error codes;
  - the cancel request carrying `cpOrderId` and `customerId`.
- **Your updates (D16), 1–3 Dec, made so the contract matches the frontend diagrams:**
  - Stripe's hosted page: `POST /payments` and `POST /subscriptions` return `checkoutUrl`, and the webhook `POST /webhooks/stripe` settles the payment;
  - a new `GET /orders/{orderId}` for the result page and the booking details modal;
  - Google's code flow, with three new endpoints and a one-time ticket;
  - `POST /auth/refresh`;
  - the profile endpoints;
  - `GET /providers/{providerId}/rating-stats` for our own provider page.
- **"Why is the Premium discount not its own call?"** PP returns it inside the room details for display only. The charged price always comes from the quote. That removed the old REST line from the container (v1 → v2).
- **"What's SharedDocumentation?"** It's the squad's shared repo. Changes go into our repo first, then SharedDocumentation, then to Team 11. That is a rule in the charter.

Deep dive: [CP-PP agreement](../../api-contract/PP-Agreement/CP-PP-Agreement.md) · [external](../../api-contract/Team12_API_Contract_External.md) · [internal](../../api-contract/Team12_API_Contract_Internal.md) · [frontend alignment record](../FE-diagram-conflicts.md)

---

## 5. Your component diagram: Booking & payment (D9, Figure 12, report §5.1)

**Know the sheet box by box: 13 components in two groups.**

| Group | Presentation | Business | Data access |
|---|---|---|---|
| Payment | Payment controller (`POST /payments`) · Stripe webhook controller (`POST /webhooks/stripe`) | Payment internal API · Payment service · Stripe adapter | Payment repository |
| Booking | Booking controller (`POST /orders`, `GET /orders/{id}`, cancel, `GET /bookings/me`) · Booking outcome handler | Booking internal API · Booking service · Outcome service | Order repository |
| Module entry | **Booking & payment API** (external): the only door for Premium ("Pay subscription") and Review ("Check eligibility") | | |

**Questions he is most likely to ask you** (each answer is "choice → reason → cost"):
- **"Why is the webhook controller separate from the Payment controller?"** Its caller is Stripe, not a customer. It has no JWE token; the Stripe signature is checked instead, and Stripe retries on its own schedule. Keeping it separate keeps the two kinds of security apart.
- **"Why a Stripe adapter?"** It's the only class that calls Stripe. Changing the gateway means changing one class, and tests can fake Stripe.
- **"Why is the outcome handler not a Kafka consumer?"** The Partner client is the only Kafka adapter: it handles correlation, resends and repeats. The handler receives a clean, checked DTO, so the module has no Kafka code.
- **"Why two internal APIs and one external API?"** One internal API per group, so each group's controllers see only what they need. The single external API is the one door for other modules.
- **"Premium and Booking & payment call each other. Isn't that a loop?"**
  - These are separate calls through external interfaces: "Pay subscription" goes one way; "Check entitlement" and "Activate Premium" go the other.
  - There's no loop between services, because Premium is activated only when the webhook confirms the payment.
- **"Why does the Booking controller call the Payment internal API (line 20)?"** `GET /orders/{orderId}` shows the payment status and the exact failure cause, which live in the Payment group. The controller still goes through an interface, never a repository.
- **"Review and Booking also depend on each other."**
  - They ask two separate questions: "may this booking be reviewed?" (which goes to PP) and "which bookings already have a review?".
  - The code must keep them as independent queries, so neither call triggers the other.
- **"How can a customer not read someone else's order?"** The customer comes from the token, never from the request. Another customer's order gives 404.
- **"A card is declined. What happens?"**
  - Stripe's page shows it, and the customer can try another card on the same page; the attempt stays PENDING.
  - If the page closes unpaid, the webhook marks the attempt FAILED with the exact cause. No booking is sent.
- **Trace a flow by line number:** practise flow 1 ("pay, book, confirmed") from §3.5 of the [BE component write-up](../../diagram/m1_diagram/BE%20docs/BE-component-diagrams.md) with the PNG open.

---

## 6. Your reviews (D10, D11, D17, D14)

**Minh's backend container v2 (D10).** You found these, and Minh fixed them on 1 Dec:
1. The Stripe line is now one-way (Booking & payment → Stripe), plus a new **Stripe → Request handling "Signed webhook"** line.
2. A new **Events & notifications → Search "City time zone"** line, to match the component sheet.
3. The Partner client and Email & file clients are coloured purple (shared support).
4. "Schedule / execute" became **Background jobs → modules "Run due jobs"**: modules schedule work by saving rows, not by calling the jobs.
5. A new **Security → Account "Load account"** line.
6. The line now reads "Check entitlement / Activate Premium".
7. The key wording was fixed.

**Minh's Events & notifications sheet (D11).** You checked:
- the event controllers and service;
- the Reminder scheduler (city time);
- the suggestion handler on `cp.events`;
- the Notification service, push sender and email composer;

against the container and contract §5 and §9. The fixes were applied on 1 Dec. Be ready to explain the sheet in Minh's absence: the core sheet §8 plus E1–E8 in the write-up.

**Backend quality attributes (D17).** Minh wrote 2 advantages and 2 limitations for each of the 6 attributes. You chose **one of each** for the report.
- **Your rule:** keep the point with the most concrete example tied to a diagram or decision.
- If he asks "why this one and not the other?", answer with that rule and the example in §6.4.

**Wireframes (D14), 3 rounds on 2 Dec.** You asked for:
- the hosted checkout with a 5-state result page;
- Google sign-in;
- ratings without reviewer names;
- the city dropdown and the 4 agreed services;
- "return payout" instead of "refund";
- the 15-minute price hold.

---

## 7. Report writing and formatting (D12, D18, D19, D21)

- **You and Minh wrote the backend parts:** §3.2 container, §5 components, §6.1 rationale.
- **You also wrote the design write-ups and walkthroughs**, which the report sections are built from.
- **The traces:** know **BE Trace 1 (booking)** box by box. You drew the booking design, so it will come to you.
- **Formatting was yours:** heading styles, contents, the figure list, references and citations.
  - **"Why does the table of figures say 11–14?"** It wasn't refreshed after the last caption fix. The captions (Figures 10–13) are right. Own it: "my mistake, a field update."
  - **"Why no web links in the references?"** It's the lecturer's rule. Every reference points at a file in the `Resources/` folder of the zip, or names the document and version, e.g. [1] SRS v1.2, [3] Common Requirements v1.1, [12] Stripe's "Fulfill orders" page.

---

## 8. Teamwork records (D22–D29)

- **Charter (#7):**
  - It covers the vision, success metrics, risks, two-week sprints, pairs, and rules (2 stand-ups a week, reviewer ≠ doer, one draw.io editor at a time, replies within 3 hours, a 48-hour catch-up task after a missed deadline).
  - **"The charter says Sprint 2 runs 6–19 Dec, but your board says 11 Dec."** The charter says sprint contents are refined at each planning. At Sprint Planning #2 (5 Dec) we shortened the sprints so the build finishes by 6 Jan, with a pull-forward rule.
- **Definition of Done (#9):** the same six checks on every card:
  - acceptance criteria met;
  - reviewed by someone who didn't do the work;
  - the feedback recorded in a comment;
  - the output saved and linked;
  - added to the report;
  - the board moved Review → Staging → Done with no skipped stage, and the assignee, size and date set.
- **Board (#11):** an org-level GitHub project with Status, Size, Estimate, Iteration, Priority and Start/Target dates.
- **Minutes (#2, #13):** each member's Did / Do / Blocks, uploaded within 24 hours.
- **Contribution declaration (#10):** each member checked their own rows before signing.
- **Submission (#21):** the repos were published and one zip was submitted with `Deliverable Document/` and `Resources/`.
- **Peer reviews (#22):** due Sun 6 Dec. You collect them.

---

## 9. Weak spots that land on you

Besides the core sheet's list, these are yours, because you wrote or formatted them:
- the table of figures;
- the ERD version and table count in §2.1;
- "Group 10" in the report, charter, agreement title and reference [2];
- "exactly once" in §6.1. Say "effectively once": at-least-once delivery plus idempotent processing.

---

## 10. Self-test (answer out loud, no notes)

1. Walk a paid booking through the tables, naming every status change.
2. Why does `booking_command` exist? What does UNKNOWN mean?
3. What changed from Shared ERD v2 → v4 → v6?
4. Name every Kafka topic, and say who writes and who reads each one.
5. PP sends the same outcome twice, then an older one. What happens, and in which table?
6. On Figure 12, show the lines for "Premium pays USD 100 and gets activated".
7. Give two fixes you asked Minh to make on the container, and why.
8. Pick one backend quality attribute and say why you chose that advantage over Minh's other one.
