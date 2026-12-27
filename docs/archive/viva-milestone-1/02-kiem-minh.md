# Viva sheet: Trương Kiếm Minh

**Read the [core sheet](00-core-study-sheet.md) first.** This sheet covers only the rows with your name in the contribution sheet (column G). Your two big ones are **the backend container (Figure 6)** and **the Events & notifications component (Figure 13)**: expect him to open them and ask you to walk through them.

**Your rows at a glance:**

| Row | Task (card) | You were | Point at |
|---|---|---|---|
| G8 | Backend container diagram v2 (#14) | worker | Figure 6, §3.2 |
| G9 | BE component: Events & notifications (#16) | worker | Figure 13, §5.2 |
| G6–G7 | Data model with Ngọc Tài; review of Shared ERD v4; squad ERD sign-off (#3, #23) | worker + reviewer | Figure 1 |
| G10 | Review Ngọc Tài's Booking & payment sheet (#16) | reviewer | Figure 12 |
| G11 | Review the Kafka design (#8) | reviewer | §6.1, reference [2] |
| G15 | API contract with Ngọc Tài; review it against the BE diagrams (#1) | worker + reviewer | reference [8] |
| G17 | Write the backend quality-attribute points (#6) | worker | §6.4 Backend |
| G18, G19 | Report structure, BE parts, traces (#18, #19) | worker | §3.2, §5, §6.1, Figures 7–9 |
| G14 | Review the wireframes against SRS v1.2 and the contract (#20) | reviewer | reference [9] |
| G22–G24, G29 | Charter review, DoD, shared report file, peer review | reviewer / worker | charter, board |

---

## 1. Your container diagram (G8, Figure 6, report §3.2)

**What's on it, top to bottom:**
1. **Request handling** (Spring Web MVC + WebSocket) and **Security** (Spring Security). Every request passes them first.
2. **Business modules:** Account, Premium, Search, Booking & payment, Review, Events & notifications. Each has Controller → Service → Repository, and they talk only through external interfaces.
3. **Shared support (purple):**
   - the **Partner client** (Spring Kafka, the only Kafka code);
   - **Background jobs** (`@Scheduled` workers);
   - **Email & file clients** (Mailtrap, MinIO).
4. **Data stores:** Core database, two review shards, Auth Redis, Cache Redis, MinIO.
5. **Outside:** the frontend, Provider Portal (via the message broker), Stripe, Google Identity, Mailtrap.

**What changed from v1 to v2** (he may ask "what did you improve?"):

| v1 | v2 | Why |
|---|---|---|
| Node.js / JavaScript | Spring Boot / Java, with each support box naming its Spring part | the team's stack; ARCH-D05 wants the technology on every box |
| Kafka **plus** a REST "discount policy" line to PP | **Kafka only** | the Premium discount now comes inside the room details; Common Requirements §7 says use Kafka *instead of* duplicate REST |
| one two-way line to the frontend | **two one-way arrows**: REST down, "Live notifications · WebSocket" up | lecturer's feedback at squad meeting #1; it also shows who starts each conversation |
| separate Booking and Payment modules | one **Booking & payment** module | a payment only exists for a booking or the Premium fee; it's one data group |
| vendors "TBD" | Stripe, Mailtrap, MinIO named | ARCH-D05 |
| generic store names | Auth Redis, Cache Redis, review shards, core database | the names now match the data dictionary |

**The review fixes Ngọc Tài asked for, which you applied on 1 Dec.** Know why each one was made:
- **Stripe is one-way, plus "Stripe → Request handling: signed webhook".** Stripe calls our `POST /webhooks/stripe`, which lives in Request handling.
- **"Events & notifications → Search: City time zone".** The reminder is at midnight city time, and the component sheet has this call, so the container must show it too.
- **Partner client and Email & file clients are purple.** They're shared support, not business modules.
- **"Background jobs → modules: Run due jobs" (one-way).** Arrows show the direction of the call. Modules schedule work by **saving rows**; the jobs call the modules' external interfaces.
- **"Security → Account: Load account".** At sign-in, Security needs the account's status, role and `auth_version` to check a password or a token.
- **"Check entitlement / Activate Premium".** Premium is activated only after the webhook confirms the payment.

**Likely questions:**
- **"Why a modular monolith?"** See the core sheet §4. Then add: our Ultimo scope is Kafka, Google SSO, event timing and review shards, not microservices.
- **"Why are the Partner client and Background jobs not modules?"** They aren't business features. They're shared plumbing that every module uses, so they sit in their own boundary and call modules only through external interfaces.
- **"Shared support reads the core database (outbox rows), but there's no line. Why?"** A line would cross three others. It's described in the hover text of "Owned tables", the Partner client and Background jobs. Modules write outbox and Kafka-request rows in their own transaction; the support boxes then read and update those rows.
- **"Some arrows are two-way. Why?"** "Partner operations" and "Eligibility / review status" are real calls in **both** directions, e.g. Booking asks Review which bookings have a review, and Review asks Booking whether a booking may be reviewed. All other arrows are one-way, in the direction of the call.
- **"Why is there no Account → Premium line?"** `GET /customers/me` stopped returning the tier on 2 Dec. The frontend reads it from `GET /subscriptions/me`, so Account never asks Premium.
- **"Where does each protocol appear?"** REST (frontend, Stripe), WebSocket (push), Kafka (PP), OIDC (Google), SMTP/TLS (Mailtrap), S3 API (MinIO), JDBC (databases). Module-to-module arrows are in-process calls, so they show only a purpose.
- **"Walk me through sign-in on your diagram"** (workflow 3.1 in your write-up):
  1. Frontend → Request handling: `POST /auth/login`.
  2. Request handling → Security, which reads the failed-login counter in Auth Redis (5 failures in 60 s lock the account).
  3. Security → Account: "Load account", then the password check.
  4. Account issues the JWE (15 min) and the refresh token (7 days).
  5. Later requests: Security rejects tokens on the revoked list in Auth Redis.
  6. **Google:** Account → Google Identity swaps the code and verifies the ID token. Security keeps a one-time ticket in Auth Redis for 10 minutes, and the frontend exchanges it for our session.

Deep dive: [BE container write-up](../../diagram/m1_diagram/BE%20docs/CP-backend-container.md) (Parts 1–3)

---

## 2. Your component diagram: Events & notifications (G9, Figure 13, report §5.2)

**The boxes:**

| Band | Events | Notifications |
|---|---|---|
| Presentation | Admin event controller (`POST/PUT /admin/events`) · Event controller (`GET /events`, favourite / unfavourite) | Notification controller (`GET /notifications`, mark read) · Event suggestion handler (receives `event.notification` from the Partner client) |
| Business | Event internal API · Event service · **Reminder scheduler** | Notification internal API · **Notification service** · Push sender · Email composer |
| Data access | Event repository (`regional_event`, `event_favorite`) | Notification repository (`notification`, `notification_suggestion`, + `core_outbox` in the same transaction) |
| Module entry | **Notification API** (external): for Booking & payment, Premium and Background jobs | |

**The decisions, and the reason for each** (E1–E8 in the write-up):
- **E1, one module for events and notices.** The SRS puts the live notification under the Event feature, and booking outcomes and Premium expiry need the same inbox. *Cost:* Booking & payment and Premium depend on this module.
- **E2, `notify_at` is stored on the favourite and worked out in the city's time zone.**
  - The time zone comes from Search.
  - `scheduled_event_version` records which event version the time came from.
  - *Cost:* the time has to be worked out again when an admin moves the date.
- **E3, check everything again at the due time:** still Premium, still a favourite, the event still PUBLISHED and not over, and the version unchanged. Up to two months pass in between.
- **E4, Background jobs come in through the Notification API**, never straight into a service. It's the same rule as on the container.
- **E5, a dedicated consumer for `cp.events`.** Suggestions are publications, not replies, so a slow reply stream can't hold them up. PP's SRS says CP creates this topic.
- **E6, save first, deliver after the commit.**
  - The notice, its suggestions and the delivery work go in **one transaction**.
  - The push and the email go out after the commit, through the outbox, with retries.
  - A key per channel stops double notices.
- **E7, event suggestions are in-app only.** Email is only for "booking confirmed" and "Premium expiring", following the email policy in the internal contract §9.
- **E8, suggestions are saved as snapshots** (name, logo, rating, nightly price). The inbox shows what the customer was told and needs no call to PP. The price may be old later, but the real price always comes from the quote.

**Questions he is most likely to ask you:**
- **"Work out the reminder for an event on 12 April."** 12 April − 2 calendar months = 12 February; − 1 day = **11 February, 00:00 in the event city's time zone**. If that moment has already passed when the customer favourites the event, the reminder goes **now**.
- **"What about month ends?"** Java's `minusMonths` clamps the day: 30 April → 28 February → **27 February**.
- **"Show me the reminder on your sheet."**
  - Background jobs → Notification API → Reminder scheduler (lines 30 → 32).
  - The scheduler re-checks (line 11) and queues `event.favorited` through the Partner client (lines 12–14).
  - PP's top 2 come back on `cp.events` → Event suggestion handler → Notification service (lines 15–21).
  - Saved, then Push sender → Request handling → browser (lines 22–24).
- **"Why doesn't your module push on the WebSocket itself?"** Request handling owns `/ws/notifications` and the socket sessions. Your module only hands over committed notices. If the customer is offline, the inbox is how they recover them.
- **"The admin moves the event."** `PUT /admin/events/{id}` with the current `version` (a stale one gets 409). A new start date gives unsent favourites a new `notify_at`. A cancelled event sends no reminder, and events are never hard-deleted.
- **"Why is the Email composer separate from email sending?"** The composer only builds the two kinds of email. Sending goes through the Email & file clients, so the module has no SMTP code and Mailtrap can be swapped in one place.
- **"What if PP never sends `event.notification`?"** The Partner client resends `event.favorited` after 1 s, 3 s and 9 s, then alerts and retries later. `notified_at` is set only once the notice is sent, so a reminder is never lost or sent twice.

Deep dive: [BE component write-up](../../diagram/m1_diagram/BE%20docs/BE-component-diagrams.md) §4 (and §6 for ready answers)

---

## 3. Your data-model work (G6–G7, cards #3, #23)

**You reviewed Shared ERD v4** (all 84 drawn relationships, and all of them named). Your points, and how each was resolved in the dictionary:

| Your point | Resolution (now in the data dictionary) |
|---|---|
| R05: refresh-token replacement is drawn 0..1 at both ends, but nothing enforces it | `replaced_by_id` is now **unique**, so a token replaces at most one old token. Reuse of an old token revokes the whole family |
| R63: can several messages share one correlation id? | A resend **reuses the same `request_id`**, so PP sees one correlation id per request; the 1 → 0..1 holds |
| R64: is the inbox keyed by `messageId` or `outcomeId`? | `inbox_message.source_event_id` holds the **outcome id** for booking outcomes and the **envelope `messageId`** otherwise. The same id with a different payload is QUARANTINED |
| R61 / R51: what PP's `policyId` really points at, and whether `payoutRef` is unique | R61 is a logical reference **inside PP**. `payoutRef` is PP's key for a return payout, and it's unique on our side too |
| How `payment_attempt` keeps its Stripe page | **`checkout_session_id` + `checkout_expires_at`** were added: the same page for a retry, closed at expiry, matched to the webhook |
| Smaller points | the dashed `event_favorite` → `notification` line is in one database (kept dashed so the history survives an unfavourite); notification de-duplication is per channel; the composite keys on the review tables |

> Your review comment on card #3 says it was prepared with an AI tool. **Make sure you can explain every point above in your own words**: why it mattered, and what the fix does. He may pick one.

**Sign-off (#23).** Both teams agreed the shared ERD on 3 Dec. Know the history (v2 with 23 fixes → v3 with Team 11's real tables → v4 with every line named → v6 re-laid out by Team 11) from Ngọc Tài's sheet §2.

---

## 4. Your reviews of Ngọc Tài's work (G10, G11, G15)

- **Booking & payment sheet (G10).** You checked the booking, payment and webhook controllers, the two services, the outcome handler and the outbox to Kafka, against your container and contract §7, and approved it. Be able to answer the top three questions in Ngọc Tài's sheet §5:
  - why the webhook controller is separate;
  - why the outcome handler isn't a Kafka consumer;
  - why Premium pays through this module.
- **Kafka design (G11).** You checked the channels, the envelope (`operation`, `correlationId`) and the 1 s / 3 s / 9 s resend, and Team 11 approved it on 3 Dec. Be able to name every topic and its direction (core sheet §6).
- **API contract (G15).** You worked on the Kafka topics with Ngọc Tài, then checked the whole contract against the backend diagrams: every endpoint has a controller, and every Kafka operation has a handler or a Partner-client call.
  - Why that check matters: the controllers on the sheets need matching endpoints. For example, the webhook `POST /webhooks/stripe` (7i) and `GET /orders/{orderId}` (7j) were added to the contract (30 Nov and 1 Dec) so the Booking & payment sheet's controllers have something to serve.

---

## 5. Backend quality attributes (G17, report §6.4 Backend)

You wrote **2 advantages and 2 limitations** for each of the 6 attributes. Ngọc Tài chose one of each for the report. **Re-read your own full draft before Wednesday:** he may ask "what else did you consider?"

The six that went in, in one line each:
- **Maintainability:** module ownership keeps changes inside one module / a shared contract (the city time zone) must be checked in every module that uses it.
- **Extensibility:** one Notification API makes a new notice cheap ("payout failed") / every schema change must reach both review shards.
- **Resilience:** the outbox survives a crash / one app fails as a whole (a leak in Notification stops Booking).
- **Scalability:** shards spread the review load / the app scales as one unit.
- **Security:** DTOs and hashed tokens limit exposure / revocation depends on Auth Redis. If it's down, we either accept signed-out tokens or lock everyone out.
- **Performance:** the versioned cache saves recalculation / Kafka round trips add waiting time.

---

## 6. Report, wireframes and teamwork (G14, G18, G19, G22–G24)

- **Report structure (G18):** you drafted the outline (§1 Introduction → §7 Conclusion, §8 Appendix) and wrote the backend parts with Ngọc Tài.
- **Traces:** know **BE Trace 2 (event reminder)** box by box; it is your module. Also be able to do BE Trace 3 (review and ratings).
- **Wireframes (G14):** you checked the 37 screens against SRS v1.2 and the contract, and asked for:
  - the Stripe redirect, and a "checking payment" state;
  - **"request sent" instead of "confirmed"** after payment, because the receptionist confirms later. The success screen says "Payment received. Booking request sent to the hotel";
  - the preset review feedback options.
- **Charter and contribution rows (G22):** you reviewed the charter and checked your own rows.
- **Definition of Done (G23):** six checks on every card (see Ngọc Tài's sheet §8).
- **Shared report file (G24):** you set up the shared report document that everyone wrote into.

---

## 7. Self-test (answer out loud, no notes)

1. Point at every box on Figure 6, and say what it does and which technology it uses.
2. Why are there two arrows between the frontend and the backend instead of one?
3. Why is "Run due jobs" one-way? What does a module do instead of calling Background jobs?
4. Work out the reminder for events starting 12 April and 30 April.
5. A favourite is made, then Premium lapses before the reminder. What happens?
6. Why save first and push after the commit? What does the customer lose if the socket is down?
7. Explain your R63 / R64 point and its fix in your own words.
8. Give one backend quality attribute, with the point that went in and the one that didn't.
