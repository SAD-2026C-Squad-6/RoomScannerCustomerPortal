# Customer Portal: frontend walkthrough

**Diagrams first drawn by:** Edward, Nhật Anh · **Last updated:** 2027-01-02 (Milestone 2, from the code) · **Companion to:** [`FE-Container.drawio`](../FE-Container.drawio), [`FE-Booking.drawio`](../FE-Booking.drawio), [`FE-Payment.drawio`](../FE-Payment.drawio) · [traces](../Traces/) · [container write-up](CP-frontend-container.md) · [component diagrams](FE-component-diagrams.md)
**Same story, other views:** [data walkthrough](../ERD%20docs/CP-walkthrough.md) (the tables) · [backend walkthrough](../BE%20docs/CP-backend-walkthrough.md) (the backend boxes). The section numbers match: §6 is booking in all three.

## The system in one picture

The Customer Portal frontend is one **React 19 · Vite 8** single-page app, styled with Tailwind CSS. It's built in layers:
- **The app shell:** the main file, Main component, Route config, Security config and Pages.
- **13 feature modules** in `src/modules/`, one per feature: Auth, Profile, Search, Provider, Room, Booking, Payment, Membership, Event, Notification, Rating, Admin and Home. A module never imports another one; the pages put them together.
- **Shared parts** in `src/shared/`:
  - **Common UI and helpers**: fields, buttons, the result panel, polling, dates and money;
  - **URL configs**: the endpoint paths and page routes;
  - the **HTTP library** (Axios): every REST call;
  - the **Socket client**: live notices;
  - **Shared state** (6 Zustand stores): session, profile, membership, notices, booking draft, Premium purchase.

Inside every module, **UI components** render, **hooks** hold the behaviour, and **services** call the API through the HTTP library. Outside the frontend there is the **Customer Portal backend**, plus **Stripe** and **Google**, which are reached by sending the browser to their pages.

This file follows Liv through the app and names **every box each step passes through**. Open the container sheet next to it. Booking and payment (§6 – §8) go down to component level on the two component sheets.

How to read it:
- **Bold** = a box on a sheet. `code` = an endpoint or a state key.
- "→ backend" = **service → HTTP library → Customer Portal backend** "HTTPS / JSON, JWE token, refresh cookie", unless it says *redirect* or *socket*.
- 🟪 marks a read or write in **Shared state**.
- **What is built (2 Jan):** every page is on `dev` and works with the real backend.

---

## 0. The app starts

1. **main file** "Bootstraps" → **Main component**.
2. **Route config** "Configures" the URL → page map. **Security config** "Guards routes".
3. **Main component** "Renders" **Pages**, and each page "Composes modules".
4. 🟪 **Shared state** starts empty. In the background, the app gets a CSRF token (`GET /auth/csrf`) and tries `POST /auth/refresh`: if the refresh cookie is still good, the session is back. The booking draft and the Premium purchase come back from `sessionStorage`.
5. Reference lists are fetched when a form needs them:
   - `GET /countries` for the registration form (Auth);
   - `GET /cities` for the city pickers and city names (Home, Search, Event, Notification, Admin).

---

## 1. Sign up and log in

**Auth module** (pages: register, activate, login, Google result).

**Liv registers:** the register form → `POST /auth/register` → backend. The page says "check your email".

**She clicks the activation link:** the activate page → `GET /auth/activate?token=…` → backend → "account active, please sign in". If the link is too old, she asks for a new one: `POST /auth/activation/resend`.

**She logs in:** the login form → `POST /auth/login` → backend → the access token (900 s) and the role in the answer, and the refresh token in an HttpOnly cookie that our code can't read.
- 🟪 **Auth** writes the session.
- **Security config** reads the session and the role, and the customer pages open.
- **Socket client** opens the WebSocket (§11).
- **Wrong password five times in 60 s:** the backend answers 423, and the form shows how long to wait (the login is locked for 15 minutes).

**Or with Google (browser redirects):**
1. **Auth module → backend** "Starts Google sign-in": a page redirect to `GET /auth/sso/google`.
2. **Backend → Google Identity** "Redirects browser to SSO"; Liv signs in on Google's page.
3. **Google Identity → backend** "Returns authorization code".
4. **Backend → Auth module** "Returns to the sign-in result page": the browser lands on `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`.
5. **Auth module:**
   - with `next=LOGIN` → `POST /auth/sso/session { ticket }`;
   - with `next=REGISTER` → a short form (phone, country, birthday) → `POST /auth/sso/register`.

   Both return the same session. 🟪 **Auth** writes it.

**Staying signed in:** when a call gets 401 because the access token expired:
1. The **HTTP library** calls `POST /auth/refresh` once.
2. 🟪 It saves the new access token ("Read token, save new token") and repeats the call. Calls that failed at the same moment wait for the same refresh.
3. If the refresh fails (`REFRESH_TOKEN_INVALID`), Liv is sent to the login page.

**Logout:** `POST /auth/logout` → backend. 🟪 **Auth** clears the session, and every customer store empties itself. The socket closes.

---

## 2. Profile

**Profile module:**
- **Loading and editing:** `GET /customers/me` → the profile form (contact info, country, avatar). Saving → `PUT /customers/me`.
- **Avatar:** choose an image → `POST /customers/me/avatar` (multipart) → the new avatar URL.
- 🟪 **Profile** writes the email and avatar, so the header shows a new avatar at once. The Premium badge in the header comes from **Membership**. The profile endpoint doesn't carry the tier: **Membership** loads it from `GET /subscriptions/me` after login and when the app starts, again after a Premium purchase, and every 60 s while Premium is active, so the badge goes away when Premium ends.

---

## 3. Search for somewhere to stay

1. **Search module** (search page): city, keyword, dates, and the filters (provider type, room type, the four amenities) → `GET /search` → backend. The backend asks PP and returns providers and room summaries.
2. **Lazy loading:** scrolling asks again with the `cursor` from `nextCursor` (CP-SEARCH-M02).
3. **Search → Provider module** "Open provider". The page makes two calls:
   - `GET /providers/{id}/rooms` → room listings with price, images, amenities and each room's Premium discount. This is PP's data, fetched by our backend.
   - `GET /providers/{providerId}/rating-stats` → the provider's ratings: the Overall and Service / Friendliness / Room averages, the feedback percentages, and the newest comments. This is our own data, from the Review module; the page loads older comments with `commentsCursor`.
4. **Provider → Room module** "Open room": the room's details, gallery and amenities, from the same data. The **Booking module**'s panel sits on this page (§6).

---

## 4. Becoming Premium

1. **Membership module** (plans page): "Buy Premium, USD 100 / year".
2. **Membership → Payment module** "Premium checkout": the Premium checkout page reads the plan from Membership and shows **PaymentCheckout** with it. **usePaymentCheckout**, without an order, buys Premium: **paymentCheckoutService** → `POST /subscriptions` (Idempotency-Key) → backend → `checkoutUrl`.
3. 🟪 The id of the purchase is saved (Premium purchase). **paymentCheckoutService → Stripe** "Browser goes to Stripe". Liv pays on Stripe's page.
4. **Stripe → backend** "Sends payment webhook" (this is what decides the result), and **Stripe → Payment module** "Returns browser to result page". For Premium, that page is `/premium/result`.
5. The Premium result page belongs to **Membership** (note 1 on the FE Payment sheet). It asks `GET /subscriptions/me` until the status is PAID, on the same schedule as §6. 🟪 **Membership** writes the membership.
6. The badge appears in the header, and the event pages show the events instead of "Upgrade to Premium".

---

## 5. Regional events (Premium only)

**The admin creates the festival** (**Admin module**, guarded by the ADMIN role; an admin goes to `/admin` after sign-in and from `/`):
- the list → `GET /admin/events`: every event that hasn't ended, cancelled ones too;
- the form → `POST /admin/events` (city from `GET /cities`, location, start and end typed in the **city's** time, sent in UTC);
- **editing** → `PUT /admin/events/{id}` with the event's `version` and only the changed fields. A 409 means someone else changed it, so the form closes and the list reloads;
- **cancelling** → the same `PUT` with `status: "CANCELLED"`, after a second press. Events are never deleted.

**Liv browses and favourites** (**Event module**):
1. **Event** asks for the events. The backend checks Premium on every call: a Standard customer gets `403` and sees "Upgrade to Premium" on the same page.
2. `GET /events` (city and date filters) → the list → the detail page.
3. ♥ → `POST /events/{id}/favorite` → backend → saved, with the reminder time. Un-♥ → `DELETE /events/{id}/favorite`.

**Two months before the event:** the backend gets PP's top 2 hotels in that city.
1. **Customer Portal backend → Socket client** "Pushes notices through WebSocket".
2. **Socket client → Notification module** "Live notices": the bell count goes up, and the notice shows at the top right.
3. 🟪 **Notification** writes the notice.
4. Clicking a suggestion opens the hotel in the **Provider module**.

---

## 6. Booking and paying: pay first, then book

Sheets [Booking](../FE-Booking.drawio) and [Payment](../FE-Payment.drawio).

**1. Choose and quote** (room page, **Booking module**, group *Booking Request*):
- **Pages** "Composes" **BookingPanel**: dates, rooms, guests, price and the pay button. 🟪 Without a session it asks Liv to sign in first.
- **BookingPanel** "Uses" **useBookingForm**: form values, input rules (rooms ≤ guests), number of nights.
- To get the price: **BookingPanel** → **useBookingQuote** "Call API services" → **bookingQuoteService** "Read API paths" (**URL configs**) → "Uses transport" (**HTTP library**) → `POST /orders` → backend. The backend asks PP for the quote.
- The answer is a DRAFT order: `orderId`, subtotal / discount / total, and `expiresAt` (15 minutes). All amounts are in USD. **useCountdown** shows the time left.
- 🟪 **useBookingQuote** "Write booking draft".
- If the rooms are no longer free, the panel shows the error and no draft is saved.

**2. Pay** (checkout page, **Payment module**):
- **Pages** "Composes" **PaymentCheckout**: what she pays, and the pay button.
- **PaymentCheckout** "Uses" **usePaymentCheckout**. 🟪 It reads the booking draft.
- **usePaymentCheckout → paymentAttempt** "Saves key": the Idempotency-Key is kept in `sessionStorage` before the call.
- "Pay" → **paymentCheckoutService** "Calls API service" → `POST /payments { orderId }` with an **Idempotency-Key** → backend → `{ paymentStatus: PENDING, checkoutUrl, checkoutExpiresAt }`.
- **paymentCheckoutService → Stripe** "Browser goes to Stripe (checkoutUrl)". Liv enters her card on **Stripe's** page; our app never sees it.

**3. Come back to the result page:**
- Stripe sends the browser to `/payment/result?orderId=…`. If Liv pressed cancel on Stripe's page, `&cancelled=true` is added.
- **PaymentResult** "Uses" **usePaymentStatus**, which reads the `orderId` from the URL and shows "processing".
- **paymentStatusService** → `GET /orders/{orderId}`, asked again every 2 s for 30 s, then every 5 s, for at most 2 min; then "Check again". It pauses while the tab is hidden.
- **SUCCEEDED:** the success screen (**Common UI**). 🟪 **usePaymentStatus** "Clears the draft when paid", and the key is forgotten. The order is now *Pending* in "my bookings".
- **FAILED:** shows the exact cause (`failureReason`) and keeps the draft (note 3). "Try again" → a new `POST /payments` with a **new** key.
- **`cancelled=true`:** it asks only once, and "Check again" asks again. "Back to payment" resends with the **same** key, which reopens the same Stripe page.

**4. What the frontend doesn't see:** the backend sends the booking to PP only after Stripe's webhook (note 2). The frontend just reads the result.

**5. Later, the receptionist confirms:**
1. **Backend → Socket client → Notification module:** a "Booking confirmed" notice. 🟪 **Notification** writes it.
2. **useMyBookings** "Read booking notices" and loads "my bookings" again.

---

## 7. Cancellation and getting the money back

On "my bookings" (**Booking module**, group *My Bookings → Booking Card*):
1. **BookingCard** "Uses" **useCancelBooking** "Call API services" → **bookingCancelService** → `POST /orders/{orderId}/cancel` → backend.
2. **202 REQUESTED:** the card shows "cancellation requested".
3. **Too late:** the backend refuses after the first stay day in the property's time zone. **useCancelBooking** keeps the error, and the card shows why.
4. **Later:** the outcome arrives as a notification (cancelled, and the return payout status: pending, then succeeded or failed). **useMyBookings** reloads, and the card shows the new status and the payout.

---

## 8. "My bookings"

**Booking module**, group *My Bookings*:
1. **Pages** "Composes" **BookingTable** "Uses" **useMyBookings** "Call API services" → **myBookingsService** → `GET /bookings/me` → the three groups, already sorted by the backend: *Pending & Active*, *Not Reviewed*, *Past*.
2. **BookingTable** "Renders" one **BookingCard** per booking: its status and actions (cancel, write a review).
3. **BookingCard** "Opens" **BookingDetail**, a window. **BookingDetail** "Uses" **useBookingDetails** → **bookingDetailService** → `GET /orders/{orderId}`: the full booking, with its payment status. 🟪 When a notice about this booking arrives while the window is open, it loads again.

---

## 9. Writing a review

**Rating module**, starting from a booking in *Not Reviewed*:
1. **The form:**
   - Overall stars (1 – 5);
   - Service, Friendliness and Room stars, each with two preset feedback phrases that match the star group;
   - an optional comment, up to 1,000 words.
2. `POST /reviews` → backend. The backend asks PP whether the stay has started. If not, the form shows "you can review from *(first stay day)*".
3. **My reviews:** `GET /reviews/me`.
4. **Editing:** `PUT /reviews/{id}` with the review's version. A 409 means it was changed in another tab, so the form reloads.
5. **Deleting:** `DELETE /reviews/{id}`. The review disappears from the list; the backend archives it.

---

## 10. Ratings shown on PP

The Provider Portal reads our statistics straight from the backend (over Kafka, `rating.stats.get`), with no frontend involved.

Our own provider page shows **the same numbers** (§3). The **Provider** module calls `GET /providers/{providerId}/rating-stats` over REST with Liv's access token, and gets the same response as the Provider Portal.

---

## 11. Notifications inbox

**Live:**
1. After login, the **Socket client** connects to `WS /ws/notifications` and sends the access token in the first message (🟪 "Read session"). No token goes in the URL.
2. **Customer Portal backend → Socket client** "Pushes notices through WebSocket".
3. **Socket client → Notification module** "Live notices": the bell count goes up, and the notice shows at the top right for a few seconds. 🟪 **Notification** writes the notice.
4. After each connect, and when Liv comes back to the tab, the module also loads the newest notices and the unread count (`GET /notifications`).
5. Event notices are only for Premium. 🟪 **Notification** reads the membership, and removes the event notices when Premium has ended.

**The list:**
- **Notification module:** the bell opens the list → `GET /notifications` (unread filter, cursor). 🟪 The unread count is written for the bell.
- Opening a notice → `POST /notifications/{id}/read`.

**If the socket drops:** pushes sent meanwhile are lost. The **Socket client** connects again by itself. On reconnect, the module reloads `GET /notifications`, so the list is complete again.

**Who reacts to notices:**
- **Booking** reloads "my bookings" and the open details window on booking notices (§6, §7, §8);
- event suggestions link to the **Provider** module (§5).

---

## 12. The plumbing (shared parts)

| Box | What it does | Used in |
|---|---|---|
| **HTTP library** [Axios] | Every REST call: adds the access token and the CSRF token, refreshes once on 401 (`POST /auth/refresh`), turns the contract's `Error` object (`code`, `message`, `details`) into one shape | every section |
| **URL configs** | Base URL and endpoint paths; services "Read API paths" | every section |
| **Shared state** [6 Zustand stores] | Session, profile, membership, notices, booking draft, Premium purchase; who reads or writes what is in the table on the container sheet | §1, §4 – §8, §11 |
| **Socket client** | One WebSocket for live notices | §1, §5, §6, §7, §11 |
| **Security config** | Route guards: signed in, and ADMIN. A convenience only: the backend checks again | §1, §5 |
| **Route config** | URL → page, including the result pages `/payment/result`, `/premium/result`, `/auth/sso/result` | §0, §1, §4, §6 |
| **Common UI and helpers** | Fields, buttons, result panel, polling, dates and money | every page |

---

## Checklist: every box and where it appears

| Box | Sections |
|---|---|
| main file · Main component · Route config · Security config · Pages | §0, §1, §4, §5 |
| Auth module | §0, §1 |
| Profile module | §2 |
| Search module · Provider module · Room module | §3, §5, §6 |
| Booking module: BookingPanel · useBookingForm · useBookingQuote · useCountdown · bookingQuoteService · BookingTable · useMyBookings · myBookingsService · BookingCard · BookingDetail · useCancelBooking · useBookingDetails · bookingCancelService · bookingDetailService | §6, §7, §8 |
| Payment module: PaymentCheckout · usePaymentCheckout · paymentAttempt · paymentCheckoutService · PaymentResult · usePaymentStatus · paymentStatusService | §4, §6 |
| Membership module | §2, §4, §5 |
| Home module | §0 (the first page) |
| Event module · Admin module | §5 |
| Notification module · Socket client | §5, §6, §7, §11 |
| Rating module | §9, §10 |
| HTTP library · URL configs · Shared state · Common UI | §12 (and throughout) |
| Customer Portal backend · Stripe · Google Identity | §1, §4, §6 |

---

## Changes since Milestone 1

- The boxes, hooks and stores have the names from the code, and a note at the top says which parts are built.
- The access token is kept in memory and the refresh token in an HttpOnly cookie. After a reload the app signs in again with the cookie.
- The booking draft and the Premium purchase survive a reload, and the payment key is kept so that "Back to payment" never pays twice.
- All prices are in USD, and there are four amenity filters.
- The home page is a new module.
- The Milestone 1 version is in [m1_diagram](../../m1_diagram/FE%20docs/CP-frontend-walkthrough.md).
