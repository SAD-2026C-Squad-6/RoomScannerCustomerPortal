# Customer Portal — Frontend Container Diagram

**Team 12 · Milestone 2 (ARCH-D01, ARCH-D05, ARCH-D06; FE-L01 – L05, FE-M01 – M03)** · Last updated: 2027-01-02
**Diagram:** [`FE-Container.drawio`](../FE-Container.drawio) · **Traces:** [`Traces/`](../Traces/) · **First drawn by:** Edward, Nhật Anh; updated from the code for Milestone 2. The Milestone 1 version is in [m1_diagram](../../m1_diagram/FE%20docs/CP-frontend-container.md).
**Related:** [frontend walkthrough](CP-frontend-walkthrough.md) (read first: the story) · [frontend component diagrams](FE-component-diagrams.md) · [backend container](../BE%20docs/CP-backend-container.md) · [API contract — internal](../../../api-contract/Team12_API_Contract_Internal.md)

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
- [Changes since Milestone 1](#changes-since-milestone-1)

---

## Part 1 — What the sheet shows

The frontend is one **React 19 · Vite 8** single-page application, styled with **Tailwind CSS 4**. In Docker, nginx serves the built files. Inside it are four kinds of boxes. Outside it are the backend and two external systems.

Each box has a tag for its state on 2 January 2027. Every box is **On dev**, and every page works with the real backend.

### 1.1 The app shell

| Box [kind] | Does |
|---|---|
| **main file** [Entry module: main.jsx] | Asks the backend if there is still a session, then starts the application ("Bootstraps" → Main component). In development it can start the mock server first |
| **Main component** [App shell: AppLayout, Headers] | The header (main, task, account or admin), the page and the sign-out state |
| **Route config** [Supporting module: routeConfig.jsx] | Maps each URL to a page, its header and its guard ("Configures", dashed) |
| **Security config** [Supporting module: guards.jsx] | Client-side route guards: signed in, and the ADMIN role ("Guards routes", dashed). It reads the session and the role from Shared state. Premium is not a guard: the page shows the Premium offer |
| **Pages** [Page group: src/pages] | Route-level screens. Each page **composes** the feature modules it needs ("Composes modules") |

### 1.2 Feature modules (`src/modules/`, one folder per feature)

| Module | On the sheet | Backend module it talks to | Main endpoints (contract) |
|---|---|---|---|
| **Auth** | Register, activate, login, Google sign-in, sign-out | Account (+ Security) | `POST /auth/register`, `GET /auth/activate`, `POST /auth/activation/resend`, `GET /countries`, `POST /auth/login`, `POST /auth/logout`, `GET /auth/csrf`; Google: `GET /auth/sso/google` (browser redirect), `POST /auth/sso/session`, `POST /auth/sso/register` |
| **Profile** | Profile form, avatar upload | Account | `GET /customers/me`, `PUT /customers/me`, `POST /customers/me/avatar`, `GET /countries` |
| **Search** | City, dates, filters, provider results | Search | `GET /search`, `GET /cities` |
| **Provider** | Rooms, rating grid, reviews | Search (+ Review) | `GET /providers/{id}/rooms` (rooms with their Premium discount; from PP) · `GET /providers/{providerId}/rating-stats` (rating stats and the newest comments; our own data, from the Review module) |
| **Room** | Room details, gallery, amenities | Search | The room data from `GET /providers/{id}/rooms` |
| **Booking** | Booking panel, My Bookings, details, cancel request | Booking & payment | `POST /orders`, `GET /bookings/me`, `GET /orders/{orderId}`, `POST /orders/{orderId}/cancel` |
| **Payment** | Order summary, go to Stripe, booking payment result | Booking & payment (+ Premium) | `POST /payments`, `GET /orders/{orderId}`; for Premium `POST /subscriptions` |
| **Membership** | Plans, my membership, Premium result, badge | Premium | `GET /subscriptions/me` |
| **Event** | Browse events, favourites | Events & notifications | `GET /events`, `GET /events/favorites`, `POST /events/{id}/favorite`, `DELETE /events/{id}/favorite`, `GET /cities` |
| **Notification** | Bell with unread count, live notices, notification list | Events & notifications | `GET /notifications`, `POST /notifications/{id}/read`, `GET /cities`, and live pushes from `WS /ws/notifications` (via the Socket client) |
| **Rating** | Review form, my reviews | Review (+ Booking & payment) | `POST /reviews`, `GET /reviews/me`, `PUT /reviews/{id}`, `DELETE /reviews/{id}`, and `GET /bookings/me` for the stays to review. The rating stats (`GET /providers/{providerId}/rating-stats`) are called by the Provider module |
| **Admin** | List, create, edit and cancel events | Events & notifications | `GET /admin/events`, `POST /admin/events`, `PUT /admin/events/{id}`, `GET /cities` |
| **Home** | Hero, featured stays, how it works, Premium band | Search | `GET /cities`, `GET /search` (the featured stays). It also reads the session and the membership from Shared state, and the page adds the search box from the Search module |

Three lines link modules to each other: **Search → Provider** "Open provider", **Provider → Room** "Open room", and **Membership → Payment** "Premium checkout". They show where the customer goes next. In the code, **a module never imports another module**: the pages put modules together and pass what is needed.

### 1.3 Shared parts (`src/shared/`, used by all modules)

| Box [kind] | Does | Requirement |
|---|---|---|
| **Common UI and helpers** [shared/ui · hooks · format] | Fields, buttons, the result panel, polling, dates and money | FE-M01 |
| **URL configs** [Supporting module: shared/config] | API paths, page routes and fixed lists such as the four amenities ("Reads API paths") | FE-S02: configuration kept outside the layers |
| **HTTP library** [Axios: httpClient, session] | Sends HTTPS / JSON with the token, refreshes the token once when it has expired, and sends the CSRF token; the only way modules reach the backend's REST API ("Uses transport") | FE-S03 shared REST helper; FE-L04 |
| **Socket client** [Infrastructure component] | Keeps one WebSocket to the backend and hands each pushed notice to the Notification module ("Live notices") | Live notifications (CP-EVENT-M03) |
| **Shared state** [6 stores: Zustand] | Auth, profile, membership, notices, booking draft, Premium purchase | FE-L05 |

**Who reads and writes Shared state** (the table on the sheet):

| Reader / writer | Reads | Writes |
|---|---|---|
| Auth | The email and the avatar (for the header) | The session |
| Profile | The session | The email and the avatar |
| Membership | The session, the Premium purchase | The membership |
| Notification | The session, the membership (event notices are only for Premium) | The unread count and the notices |
| Booking | The session, booking notices | The booking draft |
| Payment | The booking draft | Clears the draft after a successful payment or "Cancel booking"; writes the Premium purchase |
| Home | The session, the membership | — |
| Event | Nothing: the backend answers `403` without Premium, and the page then shows the upgrade card | — |
| Provider | The session | — |
| App shell, Security config | The session and the role | — |
| HTTP library | The access token | The new access token after a refresh |
| Socket client | The session | — |

Each customer store empties itself when somebody signs in, signs out or changes account, so the next customer on the same tab never sees the old data.

### 1.4 Outside the frontend

| Box | Role |
|---|---|
| **Customer Portal backend** [Container: Spring Boot 4.2 / Java 25] | REST API and WebSocket. Drawn abstract, with no internals (ARCH-D04) |
| **Google Identity** [External · OpenID Connect] | Google's sign-in page |
| **Stripe** [External payment sandbox] | Hosted checkout page; test mode only, no real money |

The **key** on the sheet:
- **Colours:** blue = frontend modules and components; purple = supporting modules (routes, guards, URLs); grey = the backend; yellow = external systems.
- **Dashed shapes:** blue dashed = boundaries; red dashed = modules that use Shared state.
- **Arrows:** dashed arrows = configuration and route guards. Arrows show calls, browser redirects and replies, and the label is the purpose.

---

## Part 2 — Design choices

### 2.1 Level: Medium, "modularized components", plus headless components

- **Choice:** the frontend targets **Medium** (FE-M01 – M03), on top of the layer rules that apply at every level (FE-L01 – L05). Sprint 5 adds the Ultimo point FE-U01/U02 (#135): four headless parts, written from scratch with React only (no headless library):
  - two common elements in `src/headless/`: **HeadlessTable** (rows from a template, the layout, the empty text and "Load more") and **Dialog** (Escape, a click outside, Tab kept inside the window, the focus going back to the button that opened it);
  - two business components that share the table's template contract `{ item, actions, context }` and its "Load more": **EventList** and **MyReviews**. A page may pass its own `RowTemplate` and `layout`.
  - Used by: the search results, the events list, My reviews, and the three windows All reviews, Booking details and Delete review.
- **Why:**
  - Medium groups code **by feature** (one folder per module), which matches how the backend is split, so one feature has one name on both sides;
  - Simplex N-tier groups code by layer across all features, which gets hard to navigate with 13 features;
  - the same list and window behaviour was written again in several modules (three windows each closed with Escape in their own way, and none kept the keyboard focus inside); one headless part fixes it once.
- **Trade-off:**
  - some code repeats across modules (each has its own hooks and services);
  - shared pieces must be moved into `src/shared/` deliberately, or they get copied;
  - headless parts add one more layer, and the props contract (`{ item, actions, context }`, `onClose`, `canClose`) must stay stable. Rule: modules import `src/headless/`; headless code never imports a module, a service or the HTTP library.

### 2.2 Feature modules that mirror the backend

- **Choice:** 13 feature modules, each owning one feature's screens, hooks and services.
- **Why:**
  - a change to one feature touches one folder;
  - the module names follow the SRS features (Auth = CP-REG / CP-LOGIN, Booking = CP-BOOK, …);
  - each frontend module talks to one backend module (table 1.2);
  - two people can work on different modules without conflicts.
- **Trade-off:**
  - it's finer than the backend: Search, Provider and Room are three frontend modules over one backend Search module, and Booking and Payment are two over one Booking & payment module;
  - cross-module journeys (Search → Provider → Room → Booking → Payment) need explicit hand-offs, through the page, the URL or Shared state.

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

- **Choice:** every REST call goes through one **HTTP library** (Axios), which:
  - adds the access token;
  - reads paths from **URL configs**;
  - sends the CSRF token on the calls that need it;
  - saves a new access token to Shared state ("Read token, save new token").
- **Why:**
  - FE-S03 asks for one REST helper that every service uses;
  - token handling, the refresh with `POST /auth/refresh` (the access token lasts 900 s), and turning the contract's `Error` object (`code`, `message`, `details`) into one shape all happen in one place;
  - the refresh token is an HttpOnly cookie, so JavaScript, and a script attack, can never read it.
- **Trade-off:**
  - every call depends on it, so a bug there breaks every call;
  - many requests can fail at the same moment, so they all wait for **one** refresh and are then repeated;
  - a refresh with a lost answer is never sent again, because the old cookie may already be replaced. The customer signs in again.

### 2.5 Shared state in Zustand, as its own layer

- **Choice:** **Shared state** is six small Zustand stores, holding only what several modules need: the session, the email and avatar, the membership, the notices, the booking draft and the Premium purchase. Everything else stays local in hooks. Each store has one writing module.
- **Why:**
  - FE-L05 asks for global state in a separate layer, reached through hooks;
  - Zustand is small and needs no providers or reducers;
  - the "who reads / writes" table on the sheet makes every dependency visible.
- **Instead of:** Redux (more boilerplate), or React Context (every reader re-renders on every change).
- **Trade-off:**
  - global state can turn into a dumping ground, so the table on the sheet is the rule for what may go in;
  - what survives a page reload had to be decided for each store:
    - the access token lives in memory only; after a reload the app gets a new one with the refresh cookie;
    - the booking draft, the Premium purchase and the Idempotency-Key are kept in `sessionStorage`, so they survive the trip to Stripe;
    - the rest is loaded again.

### 2.6 Common UI package

- **Choice:** the common components (`Button`, `FormField`, `Label`, `ErrorBox`, `ResultStatePanel`, `Spinner` and others) are configurable and live in `src/shared/ui` (FE-M01). Shared hooks (`usePolling`, `useCountries`, `useAllCities`) and formats (dates, money, payment failures) sit next to them. Each module packages its own UI, hook and service files separately (FE-M02).
- **Why:**
  - one look everywhere;
  - a style change is made once.
- **Trade-off:**
  - the shared components need a stable set of options;
  - a page that needs something special must extend them, not copy them.

### 2.7 Route guards help the user; the backend decides

- **Choice:** **Security config** guards routes on the client, by signed-in state and the ADMIN role, both read from Shared state.
- **Why:** customers aren't shown pages they can't use, and are sent to sign in first.
- **Premium is not a guard (changed in December):** a Standard customer who opens the events page sees "Upgrade to Premium" there, as in the wireframe. A guard would only send them away without saying why.
- **Trade-off:**
  - a guard is not security; anyone can change the browser's state;
  - the backend checks the token, role and Premium on every call anyway, and the frontend must handle its 401 / 403 answers, for example `PREMIUM_REQUIRED` when Premium ended while the tab was open.

### 2.8 Live notifications over WebSocket; the inbox is the source of truth

- **Choice:**
  - the **Socket client** keeps one WebSocket open to `WS /ws/notifications` while a customer is signed in;
  - it sends the access token in the first message; no token goes in the URL, because a URL can end up in a log;
  - it hands each pushed notice to the **Notification module**, which updates the bell and the list and shows it at the top right for a few seconds;
  - the list itself comes from `GET /notifications`.
- **Why:**
  - the SRS asks for real-time in-app notifications (CP-EVENT-M03, CP-MONEY-M02);
  - a socket gets them at once, without polling;
  - ARCH-D05 lists Socket as a protocol;
  - the backend → frontend arrow is the lecturer's feedback from squad meeting #1.
- **Trade-off:**
  - a socket can drop, and a push sent while it's down is lost;
  - so the client connects again by itself, waiting longer after each failure (1 s up to 30 s), and on every reconnect the module reloads `GET /notifications`;
  - event notices are only for Premium, so the membership is read again after connecting and every 60 s while Premium is active.

### 2.9 Stripe and Google by browser redirect

- **Choice:** both external systems are reached by **sending the browser** to their page. The frontend never calls them directly.
  - **Stripe:**
    1. The Payment module asks the backend for a checkout session ("Requests checkout session (via HTTP library)").
    2. The browser goes to Stripe's page ("Redirects browser to Stripe").
    3. Stripe sends it back to our result page ("Returns browser to result page").
    4. The backend learns the result only from Stripe's webhook ("Sends payment webhook").
  - **Google:**
    1. The Auth module sends the browser to the backend's `GET /auth/sso/google` ("Starts Google sign-in").
    2. The backend sends it on to Google ("Redirects browser to SSO").
    3. Google returns a code to the backend ("Returns authorization code").
    4. The backend sends the browser to our sign-in result page with a one-time ticket ("Returns to the sign-in result page"), which the Auth module exchanges for a session.
- **Why:**
  - card details and Google's tokens never touch our frontend;
  - Stripe handles 3-D Secure and card retries;
  - the backend keeps the Google client secret.
- **Trade-off:**
  - the customer leaves our app for a moment;
  - the result isn't known when the browser comes back, so the result page asks again: every 2 s for 30 s, then every 5 s, for at most 2 min, then a "Check again" button;
  - it pauses while the tab is hidden;
  - with `cancelled=true` it asks only once, because nobody is paying. "Check again" asks again, and "Back to payment" opens the same Stripe page;
  - the result page addresses are fixed in the contract: `/payment/result?orderId=…`, `/premium/result` and `/auth/sso/result`.

### 2.10 Reading the arrows

The frontend sheet draws three kinds of arrow, and the key says so:
- **calls**, e.g. "Uses transport";
- **browser redirects**, e.g. "Redirects browser to Stripe";
- **replies**, e.g. "Returns checkout URL / payment status".

The backend sheets draw calls only. Replies are drawn here because three of them are real browser redirects, which are new requests rather than answers.

---

## Part 3 — Workflows through the diagram

Each step names the boxes it passes. "→ backend" always means **HTTP library → Customer Portal backend "HTTPS / JSON, JWE token, refresh cookie"**, unless it says redirect or socket. Workflows 3.1 – 3.4 are also drawn as [traces](../Traces/).

### 3.1 Sign-in, local and Google

1. **Pages → Auth module.** The login form sends `POST /auth/login` → backend.
2. The answer has the access token and the role; the refresh token comes as an HttpOnly cookie. **Auth → Shared state** writes the session.
3. **Security config** now reads the role from Shared state, and the guarded pages open.
4. *Google:*
   1. **Auth module → backend** "Starts Google sign-in" (a page redirect to `GET /auth/sso/google`).
   2. **Backend → Google Identity** "Redirects browser to SSO".
   3. The customer signs in, then **Google Identity → backend** "Returns authorization code".
   4. **Backend → Auth module** "Returns to the sign-in result page": the browser lands on `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`.
   5. The Auth module sends `POST /auth/sso/session` (an existing account) or `POST /auth/sso/register` (a new one, with phone, country and birthday) → backend, then writes the session.
5. Later, when the access token expires, the **HTTP library** calls `POST /auth/refresh` (cookie and CSRF token) and saves the new access token ("Read token, save new token").
6. **Logout:** `POST /auth/logout` → backend; **Auth** clears the session from Shared state.

### 3.2 Search → room → book → pay → result

1. **Search module:** `GET /cities` for the city picker, then `GET /search` with the dates and filters → backend → PP. Scrolling down loads the next page (`nextCursor`).
2. **Search → Provider** "Open provider" → `GET /providers/{id}/rooms` (the rooms, from PP) and `GET /providers/{providerId}/rating-stats` (the ratings and newest comments, our own data). **Provider → Room** "Open room" shows one room's details and Premium discount. All prices are in USD.
3. **Booking module** (on the room page): `POST /orders` → a DRAFT order with PP's quoted total and `expiresAt`. **Booking → Shared state** writes the draft.
4. **Payment module:** reads the draft. **Payment → backend** "Requests checkout session (via HTTP library)" (`POST /payments` with an Idempotency-Key). **Backend → Payment** "Returns checkout URL".
5. **Payment → Stripe** "Redirects browser to Stripe". The customer pays. **Stripe → backend** "Sends payment webhook", and **Stripe → Payment** "Returns browser to result page".
6. The result page asks `GET /orders/{orderId}` until the payment is final ("Returns … payment status"). On success, **Payment** clears the draft.
7. Later, the provider confirms. **Backend → Socket client** "Pushes notices through WebSocket" → **Notification module** "Live notices" updates the bell and the list. **Booking**'s "my bookings" list loads again when a booking notice arrives.

### 3.3 Buying Premium

**Membership → Payment** "Premium checkout": the same path as 3.2 steps 4 – 6, with `POST /subscriptions` instead of `POST /payments`. Stripe returns the browser to `/premium/result`, which belongs to Membership (note 1 on the FE Payment sheet) and reads `GET /subscriptions/me`. **Membership → Shared state** writes the membership, so the badge changes at once, and the event pages now show the events.

### 3.4 Favouriting an event → live suggestion

1. **Event module** asks the backend for the events. A Standard customer gets `403` and sees "Upgrade to Premium"; a Premium customer sees the events.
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
| Names | "Customer Portal backend [Container: Spring Boot 4.2 / Java 25]"; "Stripe [External payment sandbox]"; "Google Identity [External · OpenID Connect]" | The same three names |
| Frontend ↔ backend | HTTP library → backend "HTTPS / JSON, JWE token, refresh cookie"; backend → Socket client "Pushes notices through WebSocket" | "REST / JSON · HTTPS · JWE access token" and "Live notifications · WebSocket (WSS)": the same two one-way arrows |
| Stripe | Backend creates the checkout session; Stripe sends the webhook to the backend | Booking & payment → Stripe "Create checkout session"; Stripe → Request handling "Signed webhook" |
| Google | Code to the backend, ticket to the frontend | Account → Google "Exchange code, verify ID token · HTTPS (OIDC)" |
| Endpoints | Every service maps to a contract endpoint (table 1.2) | The same endpoints in the Internal contract |

---

## Questions the lecturer may ask

**Which frontend level is this, and how does the sheet show it?**
Medium, "modularized components":
- one folder per feature (`src/modules/`);
- a Common UI package (FE-M01);
- no module imports another module;
- UI / hook / service files kept separate inside each module (FE-M02 / M03);
- global state in Zustand as its own layer (FE-L05).

**Where does the frontend talk to the backend?**
Only in the service files, always through the HTTP library. The only exceptions are page redirects ("Starts Google sign-in"), the token refresh inside the HTTP library, and the Socket client.

**Why Zustand and not Redux or Context?**
It's small, it needs no boilerplate, and only the components that read a value re-render. Only six things are global; everything else is local hook state (§2.5).

**Is the route guard your security?**
No. It only stops customers landing on pages they can't use. The backend checks the token, role and Premium on every call (§2.7).

**Where do you keep the tokens?**
The access token is in memory only. The refresh token is an HttpOnly cookie, which JavaScript can't read, and the calls that use it also need a CSRF token (§2.4).

**What happens if the WebSocket drops?**
Pushes are lost while it's down. On reconnect the Notification module reloads `GET /notifications`, so the inbox is complete again (§2.8).

**Why doesn't the frontend trust the return from Stripe?**
A return link can be faked or never arrive. The result page asks the backend, which only believes Stripe's signed webhook (§2.9).

**How does the token refresh work?**
1. The access token lasts 15 minutes (900 s).
2. On a 401, the HTTP library calls `POST /auth/refresh` once with the cookie, saves the new access token in Shared state, and repeats the call.
3. If the refresh token is invalid (`REFRESH_TOKEN_INVALID`), the customer has to sign in again.

**Where do the ratings on the provider page come from?**
From us. Reviews are our Primary Resource, and we calculate the statistics. The page calls `GET /providers/{providerId}/rating-stats` with the customer's token: the same endpoint and response the Provider Portal uses, served by our Review module from the cache or one shard. Only the rooms and prices on that page come from PP (`GET /providers/{id}/rooms`).

**Why are there reply arrows on this sheet but not on the backend ones?**
Three of them are browser redirects, which are new requests. The key says arrows show "calls, browser redirects and replies" (§2.10).

---

## Changes since Milestone 1

**On the sheet:**
- New **Home module**, and a tag with the build state on every box.
- **Security config** reads "session and role"; Premium is no longer a guard (§2.7).
- **Shared state** is 6 stores (it was 4 topics), and the "who reads / writes" table follows the code.
- **Common UI** covers `shared/ui`, `shared/hooks` and `shared/format`.
- The labels follow the code: "Starts Google sign-in", "Returns to the sign-in result page", "Live notices", "HTTPS / JSON, JWE token, refresh cookie".

**The five questions that were open on 2 December are answered:**

| Question | Answer |
|---|---|
| Rating stats on the provider page | `GET /providers/{providerId}/rating-stats` with the customer's token: our own data, no Kafka |
| Where are the tokens kept? | Access token in memory, refresh token in an HttpOnly cookie. After a reload the app gets a new access token with the cookie |
| Does the booking draft survive a reload? | Yes, it is in `sessionStorage`. It is cleared after a successful payment, after "Cancel booking" on the result page, and when the account changes |
| Who keeps the Idempotency-Key? | `usePaymentCheckout` makes it, and `paymentAttempt` keeps it in `sessionStorage`. "Back to payment" sends the same key; "Try again" after a failed payment sends a new one |
| How does the search load more results? | `useProviderSearch` asks for the next page with `nextCursor` when the customer scrolls near the end of the list |
