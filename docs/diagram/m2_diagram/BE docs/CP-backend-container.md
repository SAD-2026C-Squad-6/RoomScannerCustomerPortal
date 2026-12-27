# Customer Portal — Backend Container Diagram (Milestone 2)

**Team 12 · Milestone 2 (ARCH-D01, ARCH-D05, ARCH-D06)** · Last updated: 2026-12-25
**Diagram:** [`BE-Container.drawio`](../BE-Container.drawio) · **Traces:** [`Traces/`](../Traces/) · **Related:** [backend walkthrough](CP-backend-walkthrough.md) · [component diagrams](BE-component-diagrams.md) · [data dictionary](../ERD%20docs/CP-data-dictionary.md) · [data walkthrough](../ERD%20docs/CP-walkthrough.md) · [API contract](../../../api-contract/Team12_API_Contract_External.md) · [CP–PP agreement](../../../api-contract/PP-Agreement/CP-PP-Agreement.md)

This page does three things:
1. **What changed since Milestone 1** and why.
2. **How the backend is designed**: the choices behind each part.
3. **The main feature workflows**, traced box by box.

The Milestone 1 version, with the changes from the first draft, is in [m1_diagram](../../m1_diagram/BE%20docs/CP-backend-container.md).

---

## Contents

- [Part 1 — Changes since Milestone 1](#part-1--changes-since-milestone-1)
- [Part 2 — Design choices](#part-2--design-choices)
- [Part 3 — Workflows through the diagram](#part-3--workflows-through-the-diagram)
- [Open points](#open-points)

---

## Part 1 — Changes since Milestone 1

The shape is the same: one modular monolith, the same six modules, the same stores and external systems. The sheet now shows what the code does, and which parts are built.

### What changed

| # | Area | Milestone 1 | Now | Why |
|---|---|---|---|---|
| 1 | **Build status** | Design only | Every box has a tag: **On dev**, **PR open / partly merged**, or **Planned** (Sprint 4 card) | The sheet can be compared with the running system |
| 2 | **Versions** | Spring Boot / Java; PostgreSQL; Redis | Spring Boot 4.2 / Java 25; PostgreSQL 17; Redis 7; RustFS (was MinIO); React 19 | The versions we run. MinIO stopped publishing free Docker images; RustFS speaks the same S3 API |
| 3 | **Module boxes** | "[Spring Boot module]" | Each box names its external interface: `AccountApi`, `PremiumApi`, `EventApi`, `NotificationApi`, `SearchApi`, `BookingPaymentApi`, `RatingReadApi` | Other modules may use only a module's `api` package. An ArchUnit test checks this (PR #142) |
| 4 | **New line: Events & notifications → Account** "Customer email" | — | `AccountApi.emailOf` | A notice email needs the customer's address. It is asked for just before sending, and never stored in the module |
| 5 | **Removed line: Background jobs → Email & file clients** "Dispatch work" | Drawn | Removed | The modules send their own emails and store their own files. Background jobs only start due work through the modules' interfaces |
| 6 | **Security → Account** | "Load account" | "Check session" (`SessionLookup`) | On every request Security asks Account if the session is still valid (status, role, `auth_version`) |
| 7 | **Premium → Events & notifications** | "Expiry notices" | "Premium notices" | The customer is told when Premium starts, too |
| 8 | **Sessions** | Access + refresh token in the answer | JWE access token in the answer, refresh token in an HttpOnly cookie, CSRF token on the calls that use the cookie | JavaScript can never read the refresh token |
| 9 | **Money** | AUD, VND and USD | Every price between the portals and the Premium fee are in **USD cents** | Agreed with Team 11 in December |
| 10 | **Review shards** | "Routed by `provider_id`" | `provider_id` → one of 128 buckets → `review_bucket_map` → `review_shard` | A shard can be added later by moving buckets, without changing the code |
| 11 | **Message broker** | "Request / response topic pair per portal + CP events topic" | 7 topics; a local broker for development, Team 11's broker for the joint test and the demo | Nobody needs Team 11's broker to develop |

### Build status on 25 December 2026

| State | Parts |
|---|---|
| **On dev** | Security, Account, Premium (with a payment stub), events and favourites, Auth Redis, Core database with migrations and seed data, RustFS, a stub that answers for the Provider Portal |
| **PR open** | Search (#110), orders and My Bookings (#114), inbox, delivery and Mailtrap (#111), Kafka setup (#141), ArchUnit (#142), draft PRs for reviews (#99), Google sign-in (#100) and the live socket (#101) |
| **Planned, Sprint 4** | Stripe (#79), the Kafka client (#117), the fake Provider Portal (#118, #119), outcomes, cancellation and payouts (#120), Premium expiry (#124), event messages (#132), event reminder (#136), the joint test (#139) |

---

## Part 2 — Design choices

### 2.1 One modular monolith (BE-M01 – BE-M06)

- **Choice:** one Spring Boot application, deployed as one container, split into modules by business feature.
- **Why:** our backend level is **Medium**, whose required style is a *modular monolith* (Common Requirements §5.2). Microservices (Ultimo backend) were not chosen; our Ultimo scope is Kafka integration, Google SSO, the event timing and the review shards.
- **How the rules show on the diagram:**
  - Every module is a box inside **Business Modules**, with its own controller → internal API → service → repository layers (BE-M02).
  - Modules talk only through each other's **external interface**, the module's `api` package (BE-M03 / BE-M04), e.g. "Check entitlement", "Pay subscription", "Booking outcomes". An ArchUnit test fails the build if a module uses another module's internal code (PR #142).
  - Frontend responses use DTOs; internal DTOs stay inside their module (BE-M05 / BE-M06).
  - Each module reads and writes only its **own tables** in the core database ("Owned tables · SQL (JDBC)").

### 2.2 The modules (bounded contexts)

The modules follow the SRS feature groups and the data dictionary groups, so one idea has one name everywhere.

| Module (interface) | Owns | SRS | Data dictionary group |
|---|---|---|---|
| Account (`AccountApi`, `SessionLookup`) | Registration + activation, local login, sessions, Google sign-in, profile, avatar | CP-REG, CP-LOGIN, CP-PROFILE | §4 Identity |
| Premium (`PremiumApi`) | USD 100 annual subscription, entitlement, expiry | CP-SUB | §6 Premium |
| Events & notifications (`EventApi`, `NotificationApi`) | Admin events, Premium favourites, 2-month reminder timing; inbox, live push, notification emails | CP-EVENT; CP-MONEY-S01/M02, CP-SUB-S02 (notices) | §7 Events + §8 Notifications |
| Search (`SearchApi`) | Room search, provider rooms, city list copy and its time zones | CP-SEARCH | §5 Reference data |
| Booking & payment (`BookingPaymentApi`) | Quote → order, My Bookings, Stripe checkout, booking after payment, cancellation, PP outcomes and return payouts; the Premium payment | CP-BOOK, CP-MONEY, CP-SUB-S01 (payment) | §9 Booking and payment |
| Review (`RatingReadApi`) | Reviews (Primary Resource), archive, rating statistics | CP-RATING | §10 Reviews |

**Why two of the modules combine two features.** BE-M01 allows a module per "business feature or related feature group".

- **Booking & payment:** a payment exists only for a booking or the Premium fee, and both live in the same data group (§9).
- **Events & notifications:** the SRS defines the real-time notification as part of the Event feature (CP-EVENT-M03/U02).
- Other modules still reach them only through their external service interfaces (BE-M03), for example Premium → "Pay subscription" and Booking & payment → "Booking outcomes".
- These two are also the modules zoomed into by the two backend component diagrams (ARCH-D02): each reaches the Provider Portal (Kafka) **and** an external system (Stripe; Mailtrap).

**Shared support** is not a business feature, so it sits in its own boundary:
- **Partner client:** the only place that talks to Kafka.
- **Background jobs:** timers that start due work through the modules' interfaces, and resend unanswered Kafka messages.
- **Email & file clients:** `EmailSender` (Mailtrap) and `AvatarStore` (RustFS, S3 API; its code is in the Account module, the only one that stores files). The modules call them directly.

**Request handling** and **Security** sit above the modules because every request passes through them first.

### 2.3 Data stores

| Store | Technology | Why |
|---|---|---|
| Core database | PostgreSQL 17 | All non-review data; one transaction can change an order and write its outbox message together, so nothing is lost if the app crashes |
| Review shards | PostgreSQL 17 × 2 | Reviews are our Primary Resource and must be sharded (BE-M07). The shard key is `provider_id`, so one provider's reviews, scores, archive and statistics stay on one shard and rating queries touch only one shard. `provider_id` gives one of 128 buckets; the core tables `review_bucket_map` and `review_shard` say which shard holds the bucket |
| Auth Redis | Redis 7, dedicated instance | CP-LOGIN-M04 requires a *dedicated* Redis for JWE revocation. It also holds the lockout (5 failures in 60 s lock the login for 15 minutes, CP-LOGIN-M02), the request limits per source for register, activate, login and refresh, and, for Google sign-in, the sign-in state and one-time tickets (10 minutes each) |
| Cache Redis | Redis 7 | BE-M08 caching: rating statistics are cached for 60 s under a key that includes `statistics_version`, so a new or edited review makes the old entry unused immediately |
| RustFS | S3-compatible object storage | Avatars are files, not table data; the database keeps only the object key (`customer.avatar_object_key`) |

### 2.4 Integration with the Provider Portal

- **Choice:** every CP ↔ PP interaction goes through **Kafka** via the Partner client. No direct REST calls between the portals.
- **Why:** our integration level is Ultimo (INT-U01). Common Requirements §7 says Ultimo uses Kafka request/response *instead of* duplicating the same interactions over REST.
- **How:**
  - each request carries a `correlationId` and has its own send and receive topic (INT-U02);
  - a request with no answer after 5 seconds is sent again after 1, 3 and 9 seconds; a change (booking, cancellation) is then tried every 60 seconds for up to an hour (INT-U03);
  - a repeated `messageId` is ignored, using the inbox table.
- **The 7 topics:** `pp.requests` / `pp.responses` (we ask, PP answers) · `booking.outcome` and `payout.status` (PP reports) · `cp.requests` / `cp.responses` (PP asks, we answer and confirm) · `cp.events` (event suggestions). Team 11 creates the first six; we create `cp.events`.
- **Where the broker runs:** a local broker in Docker for development (`confluentinc/cp-kafka` 8.3.3, compose profile `kafka`, PR #141), and Team 11's broker (SASL SCRAM-SHA-512) for the joint test and the demo. Until the real client is merged (#117), a stub on dev answers with sample data.
- PP also **sends to CP** through Kafka: rating-statistics requests, and booking outcomes and payout updates on their own channels. That is why the Kafka lines are two-way ("Publish / consume").

### 2.5 External systems

| System | Used for | Protocol on the diagram |
|---|---|---|
| Google Identity | Google sign-in with the authorization-code flow (CP-REG-U01, CP-LOGIN-U01) | Exchange code, verify ID token · HTTPS (OIDC) |
| Stripe | Booking and Premium payments in USD on Stripe's hosted checkout page; sandbox mode only (B10) | Create checkout session · HTTPS / REST; Stripe → Request handling: signed webhook · HTTPS |
| Mailtrap | Activation, booking-confirmed and Premium-ended emails | Send email · SMTP / TLS |
| RustFS | Resized avatar images | Read / write avatars · S3 API |

### 2.6 Protocols and reading the arrows

- ARCH-D05 allows REST, Socket and Kafka. All three appear:
  - **REST** between the frontend and backend, and to Stripe;
  - **WebSocket** for the live push to the browser;
  - **Kafka** to the Provider Portal.
- Every arrow points in the **direction of the call** and is labelled **purpose · protocol**. Inside the application, module-to-module arrows are in-process method calls through interfaces, so they show only the purpose.

---

## Part 3 — Workflows through the diagram

Each step names the box it passes through, so the flow can be followed on the sheet. Workflows 3.2, 3.3 and 3.4 are also drawn as [traces](../Traces/). Steps inside the backend are in-process calls; the protocol is given wherever a line leaves the application.

### 3.1 Sign-in (local and Google)

1. **Frontend → Request handling** — `POST /auth/login` · REST / HTTPS. The call carries a CSRF token.
2. **Request handling → Security → Auth Redis** — is this source over its request limit, and is this account locked (15 minutes after 5 failures in 60 s)?
3. **Account module** checks the email or phone and the password against the core database.
   - *Google (#128, draft PR #100):* the browser opens `GET /auth/sso/google` and signs in on Google's page; Google sends it back to `GET /auth/sso/google/callback` in **Request handling**. **Account module → Google Identity** — swap the code for Google's tokens and verify the ID token · HTTPS (OIDC). The backend sends the browser to the frontend's sign-in result page with a one-time ticket (kept in **Auth Redis** for 10 minutes, like the sign-in state). The frontend exchanges it with `POST /auth/sso/session` (existing account) or `POST /auth/sso/register` (new account).
4. **Account module** creates the session. The JWE access token goes back in the answer, the refresh token in an HttpOnly cookie.
5. On every later request, **Security** decrypts the JWE, rejects it if it is listed as ended in **Auth Redis** (logout, CP-LOGIN-M03), and asks **Account** ("Check session") if the session is still valid.

### 3.2 Booking a room (pay first, then book)

1. **Frontend → Request handling → Booking & payment module** — the customer chooses a room. `POST /orders`: the module asks the **Premium module** for the membership tier ("Check entitlement").
2. **Booking & payment → Partner client → Message broker → Provider Portal** — `booking.quote.create` · Kafka. PP's quote (USD cents) comes back the same way and the module saves a `DRAFT` order that is valid until the quote's `expiresAt`.
3. **Booking & payment → Stripe** — `POST /payments` creates a checkout session for the quote total · HTTPS / REST. The browser pays on Stripe's hosted page and returns to the frontend's result page. Only Stripe's signed webhook settles the payment: **Stripe → Request handling → Booking & payment** (`POST /webhooks/stripe`). The result page reads `GET /orders/{orderId}`.
4. Only after a successful payment: **Booking & payment → Partner client → Kafka → Provider Portal** — `booking.create` with the payment reference. PP replies `PENDING_APPROVAL`.
5. When the receptionist confirms or cancels, **Provider Portal → Kafka → Partner client → Booking & payment** — `booking.outcome.record` on `booking.outcome`, and payout updates as `payout.status.record` on `payout.status`.
6. **Booking & payment → Events & notifications** ("Booking outcomes") → **Request handling → Frontend** — live notification · WebSocket (WSS); plus, for a confirmed booking, an email: the module asks **Account** for the address ("Customer email") and sends it via **Email & file clients → Mailtrap** · SMTP.
7. If PP does not answer, **Background jobs** resend the request through the **Partner client** with the same `correlationId`.
8. Every 5 minutes, **Background jobs** also ask the module to close payments that never got their Stripe page (`FAILED` after 35 minutes, cause `checkout_not_opened`).

*Built so far:* the tier check is on dev; steps 1–2 are in PR #114, with the Provider Portal stub. Steps 3 and 8 are #79, step 4 and 7 #117, step 5 #120, step 6 PR #111 and draft PR #101.

### 3.3 Event reminder with provider suggestions

1. **Frontend → Request handling → Events & notifications module** — a Premium customer favourites an event; the module asks **Premium** ("Check Premium").
2. The module asks the **Search module** for the event city's time zone ("City time zone") and stores the reminder time: 00:00 city time on (start date − 2 months − 1 day), or immediately if that moment has passed.
3. At that time, **Background jobs → Events & notifications → Partner client → Kafka → Provider Portal** — `event.favorited` on `pp.requests` (Premium is checked again first).
4. **Provider Portal → Kafka (`cp.events`) → Partner client → Events & notifications** — `event.notification` with the top 2 providers, received by a dedicated consumer (CP-EVENT-U02).
5. Inside the same module, the suggestion becomes an inbox notification → **Request handling → Frontend** ("Push to browser") · WebSocket. Right before the push, the module checks again that the favourite is still valid and the customer is still Premium.

*Built so far:* steps 1–2 are on dev. Step 3 is #136 and #132, step 4 #132, step 5 PR #111 (inbox) and draft PR #101 (socket).

### 3.4 Writing a review, and PP reading rating statistics

1. **Frontend → Request handling → Review module** — submit a review.
2. **Review → Booking & payment** ("Eligibility") **→ Partner client → Kafka → Provider Portal** — `booking.eligibility.get`; reviewing is allowed from the first stay day.
3. **Review → Review shards** — write the review to the shard chosen by `provider_id` (bucket → `review_bucket_map` → shard) · SQL; the review index row (`review_locator`) goes to the core database.
4. Later, PP asks for statistics: **Provider Portal → Kafka → Partner client → Review module** — `rating.stats.get`.
5. **Review → Cache Redis** first (cache-aside); on a miss, **Review → Review shards**, then store the result for 60 s. The answer goes back through **Partner client → Kafka** (`cp.responses`).

*Built so far:* the shards and Cache Redis run on dev. The Review module is draft PR #99 (#125); the answer to PP is #126.

---

## Open points

- **Eligibility interface:** the sheet shows Review asking Booking & payment through `BookingPaymentApi`; draft PR #99 calls the interface `BookingEligibilityApi`. The two names are joined when #125 is built.
- **Local broker and Team 11's broker** differ in sign-in (none and SASL). The settings are environment variables, so the code is the same. The joint test (#139) proves it.
- **Mailtrap and RustFS** are development choices; replacing them later changes only the Email & file clients box.
- **No Account → Premium line is needed.** `GET /customers/me` does not return the membership tier; the frontend reads it from `GET /subscriptions/me`.
- When a Sprint 4 card is merged, change its tag on the sheet from *Planned* to *On dev*.
