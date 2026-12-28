# Customer Portal — Frontend Container Diagram

**Team 12 · Milestone 1 (ARCH-D01, ARCH-D05, ARCH-D06, M1-P02; FE-L01 – L05, FE-M01 – M03) · Board card #15** · Last updated: 2026-12-02
**Diagram:** [`CP-diagram.drawio`](../CP-diagram.drawio), sheet **"FE Container"** · **Drawn by:** Edward, Nhật Anh · **This write-up:** drafted 2 Dec from the sheet and the contract, for Edward and Nhật Anh to check (see [To confirm](#to-confirm-with-edward-and-nhật-anh)).
**Related:** [frontend walkthrough](CP-frontend-walkthrough.md) (read first: the story) · [frontend component diagrams](FE-component-diagrams.md) · [backend container](../BE%20docs/CP-backend-container.md) · [API contract — internal](../../../api-contract/Team12_API_Contract_Internal.md) · [conflicts fixed on 1 Dec](../../../archive/FE-diagram-conflicts.md)

This page explains the frontend container diagram in three parts:
1. **What the sheet shows:** every box and what it does.
2. **Why it is built this way:** each design choice, with what it costs.
3. **How the main features run through it,** box by box.

Each choice uses the same three parts:
- **Choice:** what we did.
- **Why:** the reason, with the requirement ID where there is one.
- **Trade-off:** what it costs us.

---

## Contents

- [Part 1 — What the sheet shows](#part-1--what-the-sheet-shows)
- [Part 2 — Design choices](#part-2--design-choices)
- [Part 3 — Workflows through the diagram](#part-3--workflows-through-the-diagram)
- [Consistency with the backend](#consistency-with-the-backend)
- [Questions the lecturer may ask](#questions-the-lecturer-may-ask)
- [To confirm with Edward and Nhật Anh](#to-confirm-with-edward-and-nhật-anh)

---

## Part 1 — What the sheet shows

The frontend is one **React · Vite** single-page application: "Customer Portal frontend [Container: React · Vite]". Inside it are four kinds of boxes. Outside it are the backend and two external systems.

### 1.1 The app shell

| Box [kind] | Does |
|---|---|
| **main file** [Entry module: React] | Starts the application ("Bootstraps" → Main component) |
| **Main component** [Root UI component: React] | Builds the app shell and renders the Pages |
| **Route config** [Supporting module] | Maps each URL to a page ("Configures", dashed) |
| **Security config** [Supporting module] | Client-side route guards: signed in, the ADMIN role, Premium ("Guards routes", dashed). It reads role and Premium from Shared state |
| **Pages** [Page group: React] | Route-level screens. Each page **composes** the feature modules it needs ("Composes modules") |

### 1.2 Feature modules (`src/modules/`, one folder per feature)

| Module | On the sheet | Backend module it talks to | Main endpoints (contract) |
|---|---|---|---|
| **Auth** | Login, registration, social login | Account (+ Security) | `POST /auth/register`, `GET /auth/activate`, `GET /countries`, `POST /auth/login`, `POST /auth/logout`; Google: `GET /auth/sso/google` (browser redirect), `POST /auth/sso/session`, `POST /auth/sso/register` |
| **Profile** | Profile form, avatar upload | Account | `GET /customers/me`, `PUT /customers/me`, `POST /customers/me/avatar` |
| **Search** | Keyword, filters, room list | Search | `GET /search`, `GET /cities` |
| **Provider** | Rooms, rating stats, reviews | Search (+ Review) | `GET /providers/{id}/rooms` (rooms with their Premium discount; from PP) · `GET /providers/{providerId}/rating-stats` (rating stats and the newest comments; our own data, from the Review module) |
| **Room** | Room details, gallery, amenities | Search | The room data from `GET /providers/{id}/rooms` |
| **Booking** | Booking form, my bookings, cancel request | Booking & payment | `POST /orders`, `GET /bookings/me`, `GET /orders/{orderId}`, `POST /orders/{orderId}/cancel` |
| **Payment** | Checkout summary, gateway redirect, booking result | Booking & payment | `POST /payments`, `GET /orders/{orderId}` |
| **Membership** | Plans, buy Premium, Premium result | Premium | `POST /subscriptions`, `GET /subscriptions/me` |
| **Event** | Browse events, detail, event favourites | Events & notifications | `GET /events`, `POST /events/{id}/favorite`, `DELETE /events/{id}/favorite` |
| **Notification** | Bell, toast, notification list | Events & notifications | `GET /notifications`, `POST /notifications/{id}/read`, and live pushes from `WS /ws/notifications` (via the Socket client) |
| **Rating** | Review form, my reviews, rating stats | Review | `POST /reviews`, `GET /reviews/me`, `PUT /reviews/{id}`, `DELETE /reviews/{id}`; rating stats from `GET /providers/{providerId}/rating-stats` |
| **Admin** | Create and manage events | Events & notifications | `POST /admin/events`, `PUT /admin/events/{id}`, `GET /cities` |

Three lines link modules to each other: **Search → Provider** "Open provider", **Provider → Room** "Open room", and **Membership → Payment** "Premium checkout".

### 1.3 Shared parts (`src/shared/`, used by all modules)

| Box [kind] | Does | Requirement |
|---|---|---|
| **Common UI** [Reusable package: React] | Button, Input, Label, configurable | FE-M01 |
| **URL configs** [Supporting module] | The backend base URL and the endpoint paths ("Reads API paths") | FE-S02: configuration kept outside the layers |
| **HTTP library** [Infrastructure component] | Sends HTTPS / JSON with the token; the only way modules reach the backend's REST API ("Uses transport") | FE-S03 shared REST helper; FE-L04 |
| **Socket client** [Infrastructure component] | Keeps the WebSocket to the backend and hands each pushed notice to the Notification module ("Send Notification") | Live notifications (CP-EVENT-M03) |
| **Shared state** [Reusable state component: Zustand] | Auth, membership, notifications, booking draft | FE-L05 |

**Who reads and writes Shared state** (the table on the sheet):

| Reader / writer | Reads | Writes |
|---|---|---|
| Auth | — | The login session; clears it on logout |
| Membership | — | Membership status |
| Notification | Unread notices | Incoming notices |
| Booking | Booking notifications | The booking draft |
| Payment | The booking draft | Clears it after a successful payment |
| Event | Premium status | — |
| Profile | Membership status | — |
| Security config | Role and Premium | — |
| HTTP library | The token | The refreshed token |
| Socket client | The access token | — |

### 1.4 Outside the frontend

| Box | Role |
|---|---|
| **Customer Portal backend** [Container: Spring Boot / Java] | REST API and WebSocket. Drawn abstract, with no internals (ARCH-D04) |
| **Google Identity** [External · OpenID Connect] | Google's sign-in page |
| **Stripe** [External payment sandbox] | Hosted checkout page; test mode only, no real money |

The **key** on the sheet:
- **Colours:** blue = frontend modules and components; purple = supporting modules (routes, guards, URLs); grey = the backend; yellow = external systems.
- **Dashed shapes:** blue dashed = boundaries; red dashed = modules that use Shared state.
- **Arrows:** dashed arrows = configuration and route guards. Arrows show calls, browser redirects and replies, and the label is the purpose.

---

## Part 2 — Design choices

### 2.1 Level: Medium, "modularized components"

- **Choice:** the frontend targets **Medium** (FE-M01 – M03), on top of the layer rules that apply at every level (FE-L01 – L05). There are no headless components (Ultimo FE-U01/U02 is out of scope, as fixed in the [checklist](../../../archive/Team12_Milestone1_Checklist.md)).
- **Why:**
  - Medium groups code **by feature** (one folder per module), which matches how the backend is split, so one feature has one name on both sides;
  - Simplex N-tier groups code by layer across all features, which gets hard to navigate with 12 features;
  - headless components would cost a lot of time for little visible gain in our scope.
- **Trade-off:**
  - some code repeats across modules (each has its own hooks and services);
  - shared pieces must be moved into `src/shared/` deliberately, or they get copied.

### 2.2 Feature modules that mirror the backend

- **Choice:** 12 feature modules, each owning one feature's screens, hooks and services.
- **Why:**
  - a change to one feature touches one folder;
  - the module names follow the SRS features (Auth = CP-REG / CP-LOGIN, Booking = CP-BOOK, …);
  - each frontend module talks to one backend module (table 1.2);
  - two people can work on different modules without conflicts.
- **Trade-off:**
  - it's finer than the backend: Search, Provider and Room are three frontend modules over one backend Search module, and Booking and Payment are two over one Booking & payment module;
  - cross-module journeys (Search → Provider → Room → Booking → Payment) need explicit hand-offs, through navigation or Shared state.

### 2.3 Layers in every module: UI → hook → service → HTTP library

- **Choice:** inside each module there are three layers:
  - **UI components** only render and handle user input;
  - **hooks** hold behaviour and state access, and call services;
  - **services** hold the API calls and use the shared **HTTP library**.

  The component diagrams show this as UI / HOOK / SERVICE bands (FE-L01 – L04, FE-M03).
- **Why:**
  - UI code never talks to the backend directly (FE-L02);
  - a change to an endpoint touches one service file;
  - hooks can be tested without rendering.
- **Trade-off:**
  - more files per feature;
  - a simple screen still needs a hook and a service.

### 2.4 One shared HTTP library

- **Choice:** every REST call goes through one **HTTP library** (Axios, per the Booking sheet), which:
  - adds the access token;
  - reads paths from **URL configs**;
  - saves a refreshed token back to Shared state ("Read token, save refreshed token").
- **Why:**
  - FE-S03 asks for one REST helper that every service uses;
  - token handling, the refresh with `POST /auth/refresh` (the access token lasts 900 s), and turning the contract's `Error` object (`code`, `message`, `details`) into one shape all happen in one place.
- **Trade-off:**
  - every call depends on it, so a bug there breaks every call;
  - the refresh logic must handle many requests failing at once, refreshing once and then retrying them all.

### 2.5 Shared state in Zustand, as its own layer

- **Choice:** one **Shared state** store (Zustand), holding only what several modules need: the auth session, membership, notifications and the booking draft. Everything else stays local in hooks.
- **Why:**
  - FE-L05 asks for global state in a separate layer, reached through hooks;
  - Zustand is small and needs no providers or reducers;
  - the "who reads / writes" table on the sheet makes every dependency visible.
- **Instead of:** Redux (more boilerplate), or React Context (every reader re-renders on every change).
- **Trade-off:**
  - global state can turn into a dumping ground, so the table on the sheet is the rule for what may go in;
  - what survives a page reload has to be decided (see [To confirm](#to-confirm-with-edward-and-nhật-anh)).

### 2.6 Common UI package

- **Choice:** Button, Input and Label are configurable components in `src/shared/` (FE-M01). Each module packages its own UI, hook and service files separately (FE-M02).
- **Why:**
  - one look everywhere;
  - a style change is made once.
- **Trade-off:**
  - the shared components need a stable set of options;
  - a page that needs something special must extend them, not copy them.

### 2.7 Route guards help the user; the backend decides

- **Choice:** **Security config** guards routes on the client, by signed-in state, the ADMIN role and Premium, reading role and Premium from Shared state.
- **Why:** customers aren't shown pages they can't use. For example, events are Premium only (CP-EVENT), and admin screens need ADMIN.
- **Trade-off:**
  - a guard is not security; anyone can change the browser's state;
  - the backend checks the token, role and Premium on every call anyway (Security, Event controller "Active Premium access", Admin event controller), and the frontend must handle its 401 / 403 answers.

### 2.8 Live notifications over WebSocket; the inbox is the source of truth

- **Choice:**
  - the **Socket client** keeps one WebSocket open to `WS /ws/notifications`, sending the access token;
  - it hands each pushed notice to the **Notification module**, which shows a toast and updates the bell;
  - the list itself comes from `GET /notifications`.
- **Why:**
  - the SRS asks for real-time in-app notifications (CP-EVENT-M03, CP-MONEY-M02);
  - a socket gets them at once, without polling;
  - ARCH-D05 lists Socket as a protocol;
  - the backend → frontend arrow is the lecturer's feedback from squad meeting #1.
- **Trade-off:**
  - a socket can drop, and a push sent while it's down is lost;
  - so on reconnect the module reloads `GET /notifications`;
  - the socket needs a fresh token after a refresh.

### 2.9 Stripe and Google by browser redirect

- **Choice:** both external systems are reached by **sending the browser** to their page. The frontend never calls them directly.
  - **Stripe:**
    1. The Payment module asks the backend for a checkout session ("Requests checkout session (via HTTP library)").
    2. The browser goes to Stripe's page ("Redirects browser to Stripe").
    3. Stripe sends it back to our result page ("Returns browser to result page").
    4. The backend learns the result only from Stripe's webhook ("Sends payment webhook").
  - **Google:**
    1. The Auth module sends the browser to the backend's `GET /auth/sso/google` ("Initiates SSO login").
    2. The backend sends it on to Google ("Redirects browser to SSO").
    3. Google returns a code to the backend ("Returns authorization code").
    4. The backend sends the browser to our sign-in result page with a one-time ticket ("Returns authentication result"), which the Auth module exchanges for a session.
- **Why:**
  - card details and Google's tokens never touch our frontend;
  - Stripe handles 3-D Secure and card retries;
  - the backend keeps the Google client secret.
- **Trade-off:**
  - the customer leaves our app for a moment;
  - the result isn't known when the browser comes back, so the result page asks again: every 2 s for 30 s, then every 5 s, for at most 2 min, then a "Check again" button;
  - it pauses while the tab is hidden;
  - with `cancelled=true` it doesn't ask at all;
  - the result page addresses are fixed in the contract: `/payment/result?orderId=…`, `/premium/result` and `/auth/sso/result`.

### 2.10 Reading the arrows

The frontend sheet draws three kinds of arrow, and the key says so:
- **calls**, e.g. "Uses transport";
- **browser redirects**, e.g. "Redirects browser to Stripe";
- **replies**, e.g. "Returns checkout URL / payment status".

The backend sheets draw calls only. Replies are drawn here because three of them are real browser redirects, which are new requests rather than answers.

---

## Part 3 — Workflows through the diagram

Each step names the boxes it passes. "→ backend" always means **HTTP library → Customer Portal backend "HTTPS / JSON with token"**, unless it says redirect or socket.

### 3.1 Sign-in, local and Google

1. **Pages → Auth module.** The login form sends `POST /auth/login` → backend.
2. The answer has the access token, the refresh token and the role. **Auth → Shared state** "write login session".
3. **Security config** now reads the role from Shared state, and the guarded pages open.
4. *Google:*
   1. **Auth module → backend** "Initiates SSO login" (a page redirect to `GET /auth/sso/google`).
   2. **Backend → Google Identity** "Redirects browser to SSO".
   3. The customer signs in, then **Google Identity → backend** "Returns authorization code".
   4. **Backend → Auth module** "Returns authentication result": the browser lands on `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`.
   5. The Auth module sends `POST /auth/sso/session` (an existing account) or `POST /auth/sso/register` (a new one, with phone, country and birthday) → backend, then writes the session.
5. Later, when the access token expires, the **HTTP library** calls `POST /auth/refresh` and saves the refreshed token ("Read token, save refreshed token").
6. **Logout:** `POST /auth/logout` → backend; **Auth** clears the session from Shared state.

### 3.2 Search → room → book → pay → result

1. **Search module:** `GET /cities` for the city picker, then `GET /search` with the keyword and filters → backend → PP.
2. **Search → Provider** "Open provider" → `GET /providers/{id}/rooms` (the rooms, from PP) and `GET /providers/{providerId}/rating-stats` (the ratings and newest comments, our own data). **Provider → Room** "Open room" shows one room's details and Premium discount.
3. **Booking module** (on the room page): `POST /orders` → a DRAFT order with PP's quoted total and `expiresAt`. **Booking → Shared state** "write draft".
4. **Payment module:** reads the draft. **Payment → backend** "Requests checkout session (via HTTP library)" (`POST /payments` with an Idempotency-Key). **Backend → Payment** "Returns checkout URL".
5. **Payment → Stripe** "Redirects browser to Stripe". The customer pays. **Stripe → backend** "Sends payment webhook", and **Stripe → Payment** "Returns browser to result page".
6. The result page asks `GET /orders/{orderId}` until the payment is final ("Returns … payment status"). On success, **Payment** clears the draft.
7. Later, the provider confirms. **Backend → Socket client** "Pushes notification through WebSocket" → **Notification module** "Send Notification" shows a toast. **Booking**'s "my bookings" list refreshes on booking notifications.

### 3.3 Buying Premium

**Membership → Payment** "Premium checkout": the same path as 3.2 steps 4 – 6, with `POST /subscriptions` instead of `POST /payments`. Stripe returns the browser to `/premium/result`, which belongs to Membership (note 1 on the FE Payment sheet) and reads `GET /subscriptions/me`. **Membership → Shared state** "write membership status", and the Premium-only pages open.

### 3.4 Favouriting an event → live suggestion

1. **Security config** lets only Premium customers open the event pages (it reads Premium from Shared state).
2. **Event module:** `GET /events`, then `POST /events/{id}/favorite` → backend.
3. Two months before the event, the backend gets PP's top 2 providers. **Backend → Socket client → Notification module** shows the suggestion, which links to the providers (Provider module).

### 3.5 Writing a review

1. **Booking module:** "my bookings" shows the booking in *Not Reviewed*.
2. **Rating module:** the review form sends `POST /reviews` (Overall, Service, Friendliness, Room, preset feedback, comment) → backend. The backend checks eligibility with PP.
3. Editing sends `PUT /reviews/{id}` with the review's version. A 409 means it was changed in another tab, so the form reloads.

---

## Consistency with the backend

| Check | Frontend sheet | Backend sheets |
|---|---|---|
| Names | "Customer Portal backend [Container: Spring Boot / Java]"; "Stripe [External payment sandbox]"; "Google Identity [External · OpenID Connect]" | The same three names (aligned on 1 Dec) |
| Frontend ↔ backend | HTTP library → backend "HTTPS / JSON with token"; backend → Socket client "Pushes notification through WebSocket" | "REST / JSON · HTTPS (JWE access token)" and "Live notifications · WebSocket (WSS)": the same two one-way arrows |
| Stripe | Backend creates the checkout session; Stripe sends the webhook to the backend | Booking & payment → Stripe "Create checkout session"; Stripe → Request handling "Signed webhook" |
| Google | Code to the backend, ticket to the frontend | Account → Google "Exchange code, verify ID token · HTTPS (OIDC)" |
| Endpoints | Every service maps to a contract endpoint (table 1.2) | The same endpoints in the Internal contract |

---

## Questions the lecturer may ask

**Which frontend level is this, and how does the sheet show it?**
Medium, "modularized components":
- one folder per feature (`src/modules/`);
- a Common UI package (FE-M01);
- UI / hook / service files kept separate inside each module (FE-M02 / M03);
- global state in Zustand as its own layer (FE-L05).

**Where does the frontend talk to the backend?**
Only in the service files, always through the HTTP library. The only exceptions are page redirects ("Initiates SSO login") and the Socket client.

**Why Zustand and not Redux or Context?**
It's small, it needs no boilerplate, and only the components that read a value re-render. Only four things are global; everything else is local hook state (§2.5).

**Is the route guard your security?**
No. It only stops customers landing on pages they can't use. The backend checks the token, role and Premium on every call (§2.7).

**What happens if the WebSocket drops?**
Pushes are lost while it's down. On reconnect the Notification module reloads `GET /notifications`, so the inbox is complete again (§2.8).

**Why doesn't the frontend trust the return from Stripe?**
A return link can be faked or never arrive. The result page asks the backend, which only believes Stripe's signed webhook (§2.9).

**How does the token refresh work?**
1. The access token lasts 15 minutes (900 s).
2. On a 401, the HTTP library calls `POST /auth/refresh` once, saves the new pair in Shared state, and retries the call.
3. If the refresh token is invalid (`REFRESH_TOKEN_INVALID`), the customer has to sign in again.

**Where do the ratings on the provider page come from?**
From us. Reviews are our Primary Resource, and we calculate the statistics. The page calls `GET /providers/{providerId}/rating-stats` with the customer's token: the same endpoint and response the Provider Portal uses, served by our Review module from the cache or one shard. Only the rooms and prices on that page come from PP (`GET /providers/{id}/rooms`).

**Why are there reply arrows on this sheet but not on the backend ones?**
Three of them are browser redirects, which are new requests. The key says arrows show "calls, browser redirects and replies" (§2.10).

---

## To confirm with Edward and Nhật Anh

These choices aren't on the sheet. The write-up assumes the answers given here; please confirm or correct them:

1. **Rating stats and reviews on the provider page.** *Decided 2 Dec.*
   - **Was:** the sheet and the wireframe show them, but there was no endpoint for our frontend.
   - **Now:** the frontend calls `GET /providers/{providerId}/rating-stats` with the customer's JWE. This is the same endpoint and response we supply to PP. It's our own data, so there's no Kafka and nothing from PP.
   - **To check:** please compare the wireframe's provider page with that response (averages, feedback percentages, the 20 newest comments with stars and date). If the page shows more per review, such as a reviewer name or sub-scores, tell Ngọc Tài; that goes in a separate internal endpoint.
2. **Where the tokens are kept,** and what survives a page reload. Is it the session only in memory, with the refresh token in `localStorage`, or something else? This affects §2.4 and §2.5.
3. **The booking draft after a reload.** Is it persisted, or does the customer start the booking again? The order itself is safe on the backend: `GET /orders/{orderId}` gives it back.
4. **The Idempotency-Key.** Which hook creates it and keeps it (presumably `usePaymentCheckout`), so that "Back to payment" reuses it and "Try again" makes a new one?
5. **Lazy loading of search results** (CP-SEARCH-M02). How does the Search module load more results? The contract's `GET /search` returns pages with a cursor.
