# Customer Portal — Backend Container Diagram (v2)

**Team 12 · Milestone 1 (ARCH-D01, ARCH-D05, ARCH-D06, M1-P02)** · Last updated: 2026-12-02
**Diagram:** [`CP-diagram.drawio`](../CP-diagram.drawio), sheet **"BE Container v2"** · **Related:** [backend walkthrough](CP-backend-walkthrough.md) · [component diagrams](BE-component-diagrams.md) · [data dictionary](../ERD%20docs/CP-data-dictionary.md) · [data walkthrough](../ERD%20docs/CP-walkthrough.md) · [API contract](../../../api-contract/Team12_API_Contract_External.md) · [CP–PP agreement](../../../api-contract/PP-Agreement/CP-PP-Agreement.md)

This page does two things:
1. **What changed from v1** (the first backend container draft) and why.
2. **How v2 was designed**: the choices behind each part, then the main feature workflows traced box by box.

---

## Contents

- [Part 1 — Changes from v1](#part-1--changes-from-v1)
- [Part 2 — Design choices](#part-2--design-choices)
- [Part 3 — Workflows through the diagram](#part-3--workflows-through-the-diagram)
- [Open points](#open-points)

---

## Part 1 — Changes from v1

v1 already had the right overall shape: one modular-monolith application, business modules separated from shared support, data stores and external systems around it, and a purpose and protocol on every line. v2 keeps that shape and brings the content in line with what the team agreed after v1 was drawn: the stack, the CP–PP agreement (27/11), the data model and the lecturer's feedback (squad meeting 25/11).

### What changed

| # | Area | v1 | v2 | Why |
|---|---|---|---|---|
| 1 | **Backend stack** | Node.js / JavaScript; modules "[JavaScript module]" | **Spring Boot / Java**, one deployable application in a Docker container; modules "[Spring Boot module]"; each support box names its Spring part (Spring Security, Spring Web MVC + WebSocket, Spring Kafka, Spring Mail, `@Scheduled` workers) | The team's chosen stack. ARCH-D05 asks for the applied technology on every box |
| 2 | **Provider Portal connection** | Kafka **plus** a separate REST line "Discount policy · HTTPS / REST" | **Kafka only** — the REST line is removed | The Premium discount comes inside the room details (agreement item E5, `premiumDiscount`), so there is no separate discount call. Common Requirements §7: Ultimo integration uses Kafka *instead of* duplicate REST interactions |
| 3 | **Frontend ↔ backend** | One double-headed line "REST + live notifications · HTTPS / WSS" | **Two one-way arrows:** frontend → backend "REST / JSON · HTTPS (JWE access token)" and **backend → frontend "Live notifications · WebSocket (WSS)"** | Lecturer feedback (squad meeting #1): show the arrow from the backend to the frontend. Separate arrows also show who starts each conversation |
| 4 | **Events and notifications** | Event module "Admin events, favorites and notices" | **Events & notifications module**: admin events, favourites, 2-month reminders, in-app inbox, live push, emails | Same grouping as v1, with a wider job: booking outcomes (CP-MONEY-S01/M02) and Premium expiry (CP-SUB-S02) notify customers too, and Booking & payment and Premium reach it only through its external service interface (BE-M03). Kept as one module because the SRS defines the real-time notification under the Event feature (CP-EVENT-M03/U02), and because ARCH-D02 needs a module that reaches both the Provider Portal (event suggestions) and an external system (Mailtrap) |
| 4b | **Booking and payment** | Separate Booking and Payment modules | One **Booking & payment module** | Payment only exists for a booking (and for the Premium fee, which Premium requests through this module's external interface). The data dictionary already groups them (§9 Booking and payment), so they are one bounded context (BE-M01: "a related feature group"). It also gives one module that talks to both the Provider Portal (Kafka) and Stripe, as ARCH-D02 asks |
| 5 | **External vendors** | Payment gateway, Email service, File storage all "vendor TBD" | **Stripe** (payment sandbox, decision B10) · **Mailtrap** (SMTP sandbox) · **RustFS** (S3-compatible object storage; MinIO until 12 Dec) | ARCH-D05 needs the technology named. Stripe was already agreed with Group 11; Mailtrap and RustFS are sandbox defaults that run free in development and can be swapped later |
| 6 | **Message broker** | "CP–PP request and response topics" | "Request / response topic pair per portal + CP events topic" (topic names in the hover text) | Matches agreement item K1 (Group 11's names, 3 Dec): `pp.requests/responses`, `booking.outcome`, `payout.status`, `cp.requests/responses`, `cp.events` |
| 7 | **Data stores** | Security store · Rating cache · Review databases · Core database | **Auth Redis** (revoked JWE, failed-login counters) · **Cache Redis** (rating statistics, 60 s TTL, versioned keys) · **Review shards** (PostgreSQL × 2, routed by `provider_id`) · **Core database** (now also lists payments, notifications, review index, outbox / inbox) | Names now match the data dictionary, so the diagram and the ERD can be explained together |
| 8 | **Module rules** | Small note "Controller → Service → Repository" | In the Business Modules header: Controller → Service → Repository · other modules call only the external service interface · internal vs external DTOs | Shows BE-M02 – BE-M06 directly on the diagram |
| 9 | **Module descriptions** | Short generic texts | Each text says what the module owns (e.g. Search keeps the city list copy; Booking handles quotes, paid orders, cancellations and outcomes; Event sends the 2-month reminders) | Makes the workflows in Part 3 traceable |
| 10 | **Hover texts (tooltips)** | Three were out of date: an "ERD extension" for sessions (that change was rejected), a reference to an `architecture-notes.md` that doesn't exist, and "discount lookup remains REST" | Rewritten to match the contract and data model | Avoids contradicting our own documents during the presentation |

### What moved on the sheet

- **Row 1:** Events & notifications (left) · Premium · Search. Events & notifications sits on the left, below the start of Request handling, so its "Push to browser" line does not run through the right-aligned header text.
- **Row 2:** Account · Booking & payment · Review. Account's line to Google Identity runs around the outside of the backend box.
- **Booking & payment** is twice as tall (rows 2 and 3), so its Stripe line runs straight out of its lower half, under the Review module.
- "Pay subscription" now runs straight down from Premium into Booking & payment, beside "Check entitlement".
- Everything below row 1 moved down 40 px (in the first v2 layout) so a line can run above the modules without touching the header text; "Check Premium" uses that lane.
- No lines cross on the sheet.

### Review fixes (1 Dec 2026)

Made after checking v2 against the component diagrams and the Common Requirements:

| # | Change | Why |
|---|---|---|
| 1 | The Stripe line is now one-way, **Booking & payment → Stripe "Create / confirm payment · HTTPS / REST"**, plus a new line **Stripe → Request handling "Signed webhook · HTTPS"** | Stripe's webhook calls our `POST /webhooks/stripe` endpoint, which lives in Request handling, as the Booking & payment component diagram shows |
| 2 | New line **Events & notifications → Search "City time zone"** | The reminder time is 00:00 in the event city's time zone; the Events & notifications component diagram already has this call, so the container shows it too (ARCH-D06) |
| 3 | **Partner client** and **Email & file clients** are purple, like Background jobs | They are shared support, not business modules; the key now reads "Blue = request handling and business modules · Purple = security and shared support" |
| 4 | Shared support's use of the core database is in the hover text of the "Owned tables" line, the Partner client and Background jobs | Modules write outbox and Kafka request rows in their own transaction; the Partner client and Background jobs then read and update those rows. A separate line would cross three others, so it is described rather than drawn |
| 5 | "Dispatch to module" is one-way, and "Schedule / execute" became **Background jobs → modules "Run due jobs"** | The key says the arrow is the direction of the call. Background jobs call the modules' external interfaces; modules schedule work by saving rows, not by calling Background jobs. "Partner operations" and "Eligibility / review status" stay two-way because both directions are real calls |
| 6 | New line **Security → Account "Load account"** | Security needs the account (status, role, `auth_version`) to check a password at sign-in and that a token is still valid; workflow 3.1 step 3 uses this line |
| 7 | The Booking & payment → Premium line reads **"Check entitlement / Activate Premium"** | When Stripe confirms a Premium payment only later, by webhook (7i), Booking & payment tells Premium to activate, so Premium activates only after a confirmed success. The Booking & payment component diagram draws this as Payment service → Premium "Activate Premium" |
| 8 | The key reads **"Grey = the frontend, external systems and the partner"** | The frontend box is grey, but the key only listed external systems and the partner. Both component diagrams' keys say the same |

### Frontend alignment (1 Dec 2026, later)

The frontend diagrams use Stripe's hosted checkout page and Google's authorization-code flow, so the API contract and this sheet were changed to match them (details in [FE-diagram-conflicts.md](../../../archive/FE-diagram-conflicts.md)). Text only; no box or line moved.

| # | Change | Why |
|---|---|---|
| 1 | Booking & payment → Stripe reads **"Create checkout session · HTTPS / REST"** (it was "Create / confirm payment", review fix 1) | The customer pays on Stripe's hosted page; the backend only creates the session and closes it when the quote expires. The result still comes only from the signed webhook |
| 2 | Account → Google Identity reads **"Exchange code, verify ID token · HTTPS (OIDC)"** | Google sends the browser back with a one-time code; the backend swaps it for Google's tokens and verifies the ID token, so the browser never holds Google's tokens |
| 3 | The frontend box reads **"[React · Vite]"** | The frontend diagrams name React and Vite |
| 4 | The Booking & payment module says "Stripe checkout"; the hover text of "Check entitlement / Activate Premium" no longer says "only later" | With the hosted page, every Premium payment is confirmed by the webhook, so Premium is always activated that way (review fix 7) |
| 5 | Auth Redis also lists "Google sign-in tickets", and Security → Auth Redis reads **"Revocation, lockout, sign-in tickets · Redis"** (2 Dec) | The Google sign-in keeps its state and the one-time ticket in Auth Redis for 10 minutes, as the contract says; Security already owns the line to that store |

### What stayed the same

Layout style and colours, the backend / business modules / shared support boundaries, Security and Request handling, Partner client, Background jobs, Email & file clients, the Review → shards / cache lines, Booking ↔ Review eligibility, the Premium entitlement checks from Events and Booking, and Premium paying through the payment part.

---

## Part 2 — Design choices

### 2.1 One modular monolith (BE-M01 – BE-M06)

- **Choice:** one Spring Boot application, deployed as one container, split into modules by business feature.
- **Why:** our backend level is **Medium**, whose required style is a *modular monolith* (Common Requirements §5.2). Microservices (Ultimo backend) were not chosen; our Ultimo scope is Kafka integration, Google SSO, the event timing and the review shards.
- **How the rules show on the diagram:**
  - Every module is a box inside **Business Modules**, with its own Controller → Service → Repository layers (BE-M02).
  - Modules talk only through each other's **external service interface** (BE-M03 / BE-M04), e.g. "Check entitlement", "Pay subscription", "Booking outcomes".
  - Frontend responses use DTOs; internal DTOs stay inside their module (BE-M05 / BE-M06).
  - Each module reads and writes only its **own tables** in the core database ("Owned tables · SQL (JDBC)").

### 2.2 The modules (bounded contexts)

The modules follow the SRS feature groups and the data dictionary groups, so one idea has one name everywhere.

| Module | Owns | SRS | Data dictionary group |
|---|---|---|---|
| Account | Registration + activation, local login, Google SSO, profile, avatar | CP-REG, CP-LOGIN, CP-PROFILE | §4 Identity |
| Premium | USD 100 annual subscription, entitlement, expiry | CP-SUB | §6 Premium |
| Events & notifications | Admin events, Premium favourites, 2-month reminder timing; inbox, live push, notification emails | CP-EVENT; CP-MONEY-S01/M02, CP-SUB-S02 (notices) | §7 Events + §8 Notifications |
| Search | Room search, provider details, city list copy | CP-SEARCH | §5 Reference data |
| Booking & payment | Quote → order, Stripe checkout, booking after payment, cancellation, PP outcomes; the Premium payment | CP-BOOK, CP-MONEY, CP-SUB-S01 (payment) | §9 Booking and payment |
| Review | Reviews (Primary Resource), archive, rating statistics | CP-RATING | §10 Reviews |

**Why two of the modules combine two features.** BE-M01 allows a module per "business feature or related feature group".

- **Booking & payment:** a payment exists only for a booking or the Premium fee, and both live in the same data group (§9).
- **Events & notifications:** the SRS defines the real-time notification as part of the Event feature (CP-EVENT-M03/U02).
- Other modules still reach them only through their external service interfaces (BE-M03), for example Premium → "Pay subscription" and Booking & payment → "Booking outcomes".
- These two are also the modules zoomed into by the two backend component diagrams (ARCH-D02): each reaches the Provider Portal (Kafka) **and** an external system (Stripe; Mailtrap).

**Shared support** is not a business feature, so it sits in its own boundary:
- **Partner client:** the only place that talks to Kafka.
- **Background jobs:** scheduled work and retries.
- **Email & file clients:** adapters to Mailtrap and RustFS (S3 API).

**Request handling** and **Security** sit above the modules because every request passes through them first.

### 2.3 Data stores

| Store | Technology | Why |
|---|---|---|
| Core database | PostgreSQL | All non-review data; one transaction can change an order and write its outbox message together, so nothing is lost if the app crashes |
| Review shards | PostgreSQL × 2 | Reviews are our Primary Resource and must be sharded (BE-M07). The shard key is `provider_id`, so one provider's reviews, scores, archive and statistics stay on one shard and rating queries touch only one shard |
| Auth Redis | Redis, dedicated instance | CP-LOGIN-M04 requires a *dedicated* Redis for JWE revocation; it also holds the 5-failures-in-60-s lockout counters (CP-LOGIN-M02) and, for Google sign-in, the sign-in state and one-time tickets (10 minutes each) |
| Cache Redis | Redis | BE-M08 caching: rating statistics are cached for 60 s under a key that includes `statistics_version`, so a new or edited review makes the old entry unused immediately |
| RustFS | S3-compatible object storage | Avatars are files, not table data; the database keeps only the object key (`customer.avatar_object_key`) |

### 2.4 Integration with the Provider Portal

- **Choice:** every CP ↔ PP interaction goes through **Kafka** via the Partner client. No direct REST calls between the portals.
- **Why:** our integration level is Ultimo (INT-U01). Common Requirements §7 says Ultimo uses Kafka request/response *instead of* duplicating the same interactions over REST.
- **How:**
  - each request carries a `correlationId` and has its own send and receive topic (INT-U02);
  - a request with no reply is resent (INT-U03);
  - a repeated `messageId` is ignored, using the inbox table.
- PP also **sends to CP** through Kafka: rating-statistics requests, and booking outcomes and payout updates on their own channels. That is why the Kafka lines are two-way ("Publish / consume").

### 2.5 External systems

| System | Used for | Protocol on the diagram |
|---|---|---|
| Google Identity | Google sign-in with the authorization-code flow (CP-REG-U01, CP-LOGIN-U01) | Exchange code, verify ID token · HTTPS (OIDC) |
| Stripe | Booking and Premium payments on Stripe's hosted checkout page; sandbox mode only (B10) | Create checkout session · HTTPS / REST; Stripe → Request handling: signed webhook · HTTPS |
| Mailtrap | Activation, booking and Premium emails | Send email · SMTP / TLS |
| RustFS | Resized avatar images | Read / write avatars · S3 API (HTTPS) |

### 2.6 Protocols and reading the arrows

- ARCH-D05 allows REST, Socket and Kafka. All three appear:
  - **REST** between the frontend and backend, and to Stripe;
  - **WebSocket** for the live push to the browser;
  - **Kafka** to the Provider Portal.
- Every arrow points in the **direction of the call** and is labelled **purpose · protocol**. Inside the application, module-to-module arrows are in-process method calls through interfaces, so they show only the purpose.

---

## Part 3 — Workflows through the diagram

Each step names the box it passes through, so the flow can be followed on the sheet (M1-P02). Steps inside the backend are in-process calls; the protocol is given wherever a line leaves the application.

### 3.1 Sign-in (local and Google)

1. **Frontend → Request handling** — `POST /auth/login` · REST / HTTPS.
2. **Request handling → Security** — check the request; Security reads **Auth Redis** for the failed-login counter (lockout after 5 failures in 60 s).
3. **Security → Account module** — check email/phone + password against the core database.
   - *Google:* the browser opens `GET /auth/sso/google` and signs in on Google's page; Google sends it back to `GET /auth/sso/google/callback` in **Request handling**. **Account module → Google Identity** — swap the code for Google's tokens and verify the ID token · HTTPS (OIDC). The backend sends the browser to the frontend's sign-in result page with a one-time ticket (**Security** keeps it in **Auth Redis** for 10 minutes, with the sign-in state), which the frontend exchanges with `POST /auth/sso/session` (existing account) or `POST /auth/sso/register` (new account).
4. **Account module** issues a JWE access token + refresh token; the response goes back through **Request handling → Frontend**.
5. Later requests carry the JWE; **Security** rejects tokens listed as revoked in **Auth Redis** (logout, CP-LOGIN-M03).

### 3.2 Booking a room (pay first, then book)

1. **Frontend → Request handling → Booking & payment module** — the customer chooses a room. The module asks the **Premium module** for the membership tier ("Check entitlement").
2. **Booking & payment → Partner client → Message broker → Provider Portal** — `booking.quote.create` · Kafka. PP's quote comes back the same way and the module saves the order.
3. **Booking & payment → Stripe** — `POST /payments` creates a checkout session for the quote total · HTTPS / REST. The browser pays on Stripe's hosted page and returns to the frontend's result page. Only Stripe's signed webhook settles the payment: **Stripe → Request handling → Booking & payment** (`POST /webhooks/stripe`). The result page reads `GET /orders/{orderId}`.
4. Only after a successful payment: **Booking & payment → Partner client → Kafka → Provider Portal** — `booking.create` with the payment reference. PP replies `PENDING_APPROVAL`.
5. When the receptionist confirms or cancels, **Provider Portal → Kafka → Partner client → Booking & payment** — `booking.outcome.record` on `booking.outcome`, and payout updates as `payout.status.record` on `payout.status`.
6. **Booking & payment → Events & notifications** ("Booking outcomes") → **Request handling → Frontend** — live notification · WebSocket (WSS); plus a confirmation email via **Email & file clients → Mailtrap** · SMTP.
7. If PP fails to reply, **Background jobs** resend the request through the **Partner client** with the same `correlationId`.

### 3.3 Event reminder with provider suggestions

1. **Frontend → Request handling → Events & notifications module** — a Premium customer favourites an event; the module asks **Premium** ("Check Premium").
2. The module asks the **Search module** for the event city's time zone ("City time zone") and stores the reminder time: 00:00 city time on (start date − 2 months − 1 day), or immediately if that moment has passed.
3. At that time, **Background jobs → Events & notifications → Partner client → Kafka → Provider Portal** — `event.favorited` (Premium is checked again first).
4. **Provider Portal → Kafka (`cp.events`) → Partner client → Events & notifications** — `event.notification` with the top 2 providers, received by a dedicated consumer (CP-EVENT-U02).
5. Inside the same module, the suggestion becomes an inbox notification → **Request handling → Frontend** ("Push to browser") · WebSocket.

### 3.4 Writing a review, and PP reading rating statistics

1. **Frontend → Request handling → Review module** — submit a review.
2. **Review → Booking & payment** ("Eligibility") **→ Partner client → Kafka → Provider Portal** — `booking.eligibility.get`; reviewing is allowed from the first stay day.
3. **Review → Review shards** — write the review to the shard chosen by `provider_id` · SQL; the review index row goes to the core database.
4. Later, PP asks for statistics: **Provider Portal → Kafka → Partner client → Review module** — `rating.stats.get`.
5. **Review → Cache Redis** first (cache-aside); on a miss, **Review → Review shards**, then store the result for 60 s. The answer goes back through **Partner client → Kafka**.

---

## Open points

- **Component diagrams (#16)** are drawn: sheets "BE - Booking and Payment" and "BE-Noti & Event", both on the Spring Boot stack. Kiếm Minh still has to review Booking & payment.
- Their design, decisions and trade-offs are in [BE-component-diagrams.md](BE-component-diagrams.md) (rewritten 2 Dec; the drawing plan is in [Archive](../../../archive/BE-component-diagrams-plan.md)). The frontend booking endpoints it needs (`POST /orders`, `POST /orders/{orderId}/cancel`) and the Stripe webhook (`POST /webhooks/stripe`) were added to the Internal contract (§7g – 7i) on 30/11. `GET /orders/{orderId}` (7j) and the Google sign-in endpoints followed on 1/12, to match the frontend diagrams.
- **The frontend container diagram (#15)** uses the same two arrows: HTTPS / JSON down to the backend, WebSocket up to the frontend (checked 1 Dec). Its write-up is [CP-frontend-container.md](../FE%20docs/CP-frontend-container.md).
- **No Account → Premium line is needed.** `GET /customers/me` no longer returns the membership tier (removed from the contract on 2 Dec); the frontend reads it from `GET /subscriptions/me`, so Account never asks Premium.
- **Mailtrap and RustFS** are development defaults; replacing them later changes only the Email & file clients box.
- **MinIO → RustFS (12 Dec):** MinIO stopped publishing free Docker images in 2025 and removed `minio/minio` from Docker Hub in September 2026, so the stack could not download it. RustFS speaks the same S3 API, so the backend code is unchanged; only the image in `infra/docker-compose.yml` and the box label changed.
- **v1 is not kept in `CP-diagram.drawio`** — its sheet was removed before it was committed. This page is the record of what changed.
