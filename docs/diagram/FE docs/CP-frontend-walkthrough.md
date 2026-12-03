# Customer Portal: frontend walkthrough

**Diagrams by:** Edward, Nhật Anh · **Walkthrough drafted:** 2026-12-02, for them to check · **Companion to:** [`CP-diagram.drawio`](../CP-diagram.drawio) (sheets "FE Container", "FE Booking Component", "FE Payment Component") · [container write-up](CP-frontend-container.md) · [component diagrams](FE-component-diagrams.md)
**Same story, other views:** [data walkthrough](../ERD%20docs/CP-walkthrough.md) (the tables) · [backend walkthrough](../BE%20docs/CP-backend-walkthrough.md) (the backend boxes). The section numbers match: §6 is booking in all three.

## The system in one picture

The Customer Portal frontend is one **React · Vite** single-page app. It's built in layers:
- **The app shell:** the main file, Main component, Route config, Security config and Pages.
- **12 feature modules** in `src/modules/`, one per feature: Auth, Profile, Search, Provider, Room, Booking, Payment, Membership, Event, Notification, Rating and Admin.
- **Shared parts** in `src/shared/`:
  - **Common UI**: Button, Input, Label;
  - **URL configs**: the endpoint paths;
  - the **HTTP library** (Axios): every REST call;
  - the **Socket client**: live notices;
  - **Shared state** (Zustand): the session, membership, notifications and the booking draft.

Inside every module, **UI components** render, **hooks** hold the behaviour, and **services** call the API through the HTTP library. Outside the frontend there is the **Customer Portal backend**, plus **Stripe** and **Google**, which are reached by sending the browser to their pages.

This file follows Liv through the app and names **every box each step passes through**. Open the "FE Container" sheet next to it. Booking and payment (§6 – §8) go down to component level on the two component sheets.

How to read it:
- **Bold** = a box on a sheet. `code` = an endpoint or a state key.
- "→ backend" = **service → HTTP library → Customer Portal backend** "HTTPS / JSON with token", unless it says *redirect* or *socket*.
- 🟪 marks a read or write in **Shared state**.

---

## 0. The app starts

1. **main file** "Bootstraps" → **Main component**.
2. **Route config** "Configures" the URL → page map. **Security config** "Guards routes".
3. **Main component** "Renders" **Pages**, and each page "Composes modules".
4. 🟪 **Shared state** starts empty, or restores the saved session (see [container: To confirm](CP-frontend-container.md#to-confirm-with-edward-and-nhật-anh)).
5. Reference lists are fetched when a form needs them:
   - `GET /countries` for the registration form (Auth);
   - `GET /cities` for the search and admin event city pickers (Search, Admin).

---

## 1. Sign up and log in

**Auth module** (pages: register, activate, login, Google result).

**Liv registers:** the register form → `POST /auth/register` → backend. The page says "check your email".

**She clicks the activation link:** the activate page → `GET /auth/activate?token=…` → backend → "account active, please sign in".

**She logs in:** the login form → `POST /auth/login` → backend → `{ accessToken, expiresIn: 900, refreshToken, role }`.
- 🟪 **Auth** "write login session".
- **Security config** reads the role, and Customer pages open.
- **Socket client** reads the access token and opens the WebSocket (§11).
- **Wrong password five times in 60 s:** the backend answers 423 and the form shows "locked, try again later".

**Or with Google (browser redirects):**
1. **Auth module → backend** "Initiates SSO login": a page redirect to `GET /auth/sso/google`.
2. **Backend → Google Identity** "Redirects browser to SSO"; Liv signs in on Google's page.
3. **Google Identity → backend** "Returns authorization code".
4. **Backend → Auth module** "Returns authentication result": the browser lands on `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`.
5. **Auth module:**
   - with `next=LOGIN` → `POST /auth/sso/session { ticket }`;
   - with `next=REGISTER` → a short form (phone, country, birthday) → `POST /auth/sso/register`.

   Both return the same session. 🟪 "write login session".

**Staying signed in:** when a call gets 401 because the access token expired:
1. The **HTTP library** calls `POST /auth/refresh` once.
2. 🟪 It saves the new token pair ("Read token, save refreshed token") and retries the call.
3. If the refresh fails (`REFRESH_TOKEN_INVALID`), Liv is sent to the login page.

**Logout:** `POST /auth/logout` → backend. 🟪 **Auth** "clear on logout". The socket closes.

---

## 2. Profile

**Profile module:**
- **Loading and editing:** `GET /customers/me` → the profile form (contact info, country, avatar). Saving → `PUT /customers/me`.
- **Avatar:** choose an image → `POST /customers/me/avatar` (multipart) → the new avatar URL.
- 🟪 It reads the membership status from Shared state to show the Premium badge. The profile endpoint doesn't carry the tier: **Membership** loads it from `GET /subscriptions/me` after login and when the app starts, and again after a Premium purchase or an expiry notice.

---

## 3. Search for somewhere to stay

1. **Search module** (search page): city, keyword and service filters → `GET /search` → backend. The backend asks PP and returns providers and room summaries.
2. **Lazy loading:** scrolling asks again with the `cursor` from `nextCursor` (CP-SEARCH-M02).
3. **Search → Provider module** "Open provider". The page makes two calls:
   - `GET /providers/{id}/rooms` → room listings with price, images, amenities and each room's Premium discount. This is PP's data, fetched by our backend.
   - `GET /providers/{providerId}/rating-stats` → the provider's ratings: the Overall and Service / Friendliness / Room averages, the feedback percentages, and the newest comments. This is our own data, from the Review module; the page loads older comments with `commentsCursor`.
4. **Provider → Room module** "Open room": the room's details, gallery and amenities, from the same data. The **Booking module**'s panel sits on this page (§6).

---

## 4. Becoming Premium

1. **Membership module** (plans page): "Buy Premium, USD 100 / year".
2. **Membership → Payment module** "Premium checkout": **usePaymentCheckout** reads the Premium plan (not a booking draft), then **paymentCheckoutService** → `POST /subscriptions` (Idempotency-Key) → backend → `checkoutUrl`.
3. **paymentCheckoutService → Stripe** "HTTPS redirect to sandbox". Liv pays on Stripe's page.
4. **Stripe → backend** "Sends payment webhook" (this is what decides the result), and **Stripe → Payment module** "Returns browser to result page". For Premium, that page is `/premium/result`.
5. The Premium result page belongs to **Membership** (note 1 on the FE Payment sheet). It asks `GET /subscriptions/me` until the status is PAID, on the same schedule as §6. 🟪 **Membership** "write membership status".
6. **Security config** reads Premium from Shared state, and the event pages open.

---

## 5. Regional events (Premium only)

**The admin creates the festival** (**Admin module**, guarded by the ADMIN role):
- the form → `POST /admin/events` (city from `GET /cities`, location, start and end);
- **editing** → `PUT /admin/events/{id}` with the event's `version`. A 409 means someone else changed it, so the form reloads.

**Liv browses and favourites** (**Event module**, guarded by Premium):
1. 🟪 **Event** "read Premium status".
2. `GET /events` (city and date filters) → the list → the detail page.
3. ♥ → `POST /events/{id}/favorite` → backend → saved, with the reminder time. Un-♥ → `DELETE /events/{id}/favorite`.

**Two months before the event:** the backend gets PP's top 2 hotels in that city.
1. **Customer Portal backend → Socket client** "Pushes notification through WebSocket".
2. **Socket client → Notification module** "Send Notification": a toast and the bell count.
3. 🟪 **Notification** "write incoming".
4. Clicking a suggestion opens the hotel in the **Provider module**.

---

## 6. Booking and paying: pay first, then book

Sheets "FE Booking Component" and "FE Payment Component".

**1. Choose and quote** (room page, **Booking module**, group *Booking Request*):
- **Pages** "Composes" **BookingPanel**: dates, rooms, guests, price and a request button.
- **BookingPanel** "Uses" **useBookingForm**: form values, input rules (rooms ≤ guests), number of nights.
- On "Request booking": **BookingPanel** → **useBookingQuote** "Call API services" → **bookingQuoteService** "Read API paths" (**URL configs**) → "Uses transport" (**HTTP library**) → `POST /orders` → backend. The backend asks PP for the quote.
- The answer is a DRAFT order: `orderId`, subtotal / discount / total, and `expiresAt` (15 minutes).
- 🟪 **useBookingQuote** "Write booking draft".
- If the rooms are no longer free, the panel shows the error and no draft is saved.

**2. Pay** (checkout page, **Payment module**):
- **Pages** "Composes" **PaymentPage**: the checkout summary and the pay button.
- **PaymentPage** "Uses" **usePaymentCheckout**. 🟪 "Reads booking draft".
- "Pay" → **paymentCheckoutService** "Calls API service" → `POST /payments { orderId }` with an **Idempotency-Key** → backend → `{ paymentStatus: PENDING, checkoutUrl, checkoutExpiresAt }`.
- **paymentCheckoutService → Stripe** "HTTPS redirect to sandbox". Liv enters her card on **Stripe's** page; our app never sees it.

**3. Come back to the result page:**
- Stripe sends the browser to `/payment/result?orderId=…`. If Liv pressed cancel on Stripe's page, `&cancelled=true` is added.
- **PaymentResult** "Uses" **usePaymentStatus**, which "Reads orderId from URL" and shows PROCESSING.
- **paymentStatusService** → `GET /orders/{orderId}`, asked again every 2 s for 30 s, then every 5 s, for at most 2 min; then "Check again". It pauses while the tab is hidden.
- **SUCCEEDED:** the success screen (Common UI "Uses Button, Label"). 🟪 **usePaymentStatus** "Clears draft on success". The order is now *Pending* in "my bookings".
- **FAILED:** shows the exact cause (`failureReason`) and keeps the draft (note 3). "Try again" → a new `POST /payments` with a **new** key.
- **`cancelled=true`:** no polling. "Back to payment" resends with the **same** key, which reopens the same Stripe page.

**4. What the frontend doesn't see:** the backend sends the booking to PP only after Stripe's webhook (note 2). The frontend just reads the result.

**5. Later, the receptionist confirms:**
1. **Backend → Socket client → Notification module:** a "Booking confirmed" toast. 🟪 "write incoming".
2. **useMyBookings** "Read booking notifications" and reloads "my bookings".

---

## 7. Cancellation and getting the money back

On "my bookings" (**Booking module**, group *My Bookings → Booking Card*):
1. **BookingCard** "Uses" **useCancelBooking** "Call API services" → **bookingCancelService** → `POST /orders/{orderId}/cancel` → backend.
2. **202 REQUESTED:** the card shows "cancellation requested".
3. **Too late:** the backend refuses after the first stay day in the property's time zone. **useCancelBooking** "Keeps error", and the card shows why.
4. **Later:** the outcome arrives as a notification (cancelled, and the return payout status: pending, then succeeded or failed). **useMyBookings** reloads, and the card shows the new status and the payout.

---

## 8. "My bookings"

**Booking module**, group *My Bookings*:
1. **Pages** "Composes" **BookingTable** "Uses" **useMyBookings** "Call API services" → **myBookingsService** → `GET /bookings/me` → the three groups, already sorted by the backend: *Pending & Active*, *Not Reviewed*, *Past*.
2. **BookingTable** "Renders" one **BookingCard** per booking: its status and actions (cancel, write a review).
3. **BookingCard** "Opens" **BookingDetail**, a modal. **BookingDetail** "Uses" **useBookingDetails** → **bookingDetailService** → `GET /orders/{orderId}`: the full booking, with its payment status.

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

Our own provider page shows **the same numbers** (§3). The **Provider** and **Rating** modules call `GET /providers/{providerId}/rating-stats` over REST with Liv's access token, and get the same response the Provider Portal gets.

---

## 11. Notifications inbox

**Live:**
1. After login, the **Socket client** 🟪 "Read access token" and connects to `WS /ws/notifications`.
2. **Customer Portal backend → Socket client** "Pushes notification through WebSocket".
3. **Socket client → Notification module** "Send Notification": a toast, and the bell count goes up. 🟪 **Notification** "write incoming".

**The list:**
- **Notification module:** the bell opens the list → `GET /notifications` (unread filter, cursor). 🟪 "read unread".
- Opening a notice → `POST /notifications/{id}/read`.

**If the socket drops:** pushes sent meanwhile are lost. On reconnect, the module reloads `GET /notifications`, so the list is complete again. After a token refresh, the socket reconnects with the new token.

**Who reacts to notices:**
- **Booking** reloads "my bookings" on booking notices (§6, §7);
- event suggestions link to the **Provider** module (§5).

---

## 12. The plumbing (shared parts)

| Box | What it does | Used in |
|---|---|---|
| **HTTP library** [Axios] | Every REST call: adds the token, refreshes it once on 401 (`POST /auth/refresh`), turns the contract's `Error` object (`code`, `message`, `details`) into one shape | every section |
| **URL configs** | Base URL and endpoint paths; services "Read API paths" | every section |
| **Shared state** [Zustand] | The session, membership, notifications and the booking draft; who reads or writes what is in the table on the FE Container sheet | §1, §4 – §8, §11 |
| **Socket client** | One WebSocket for live notices | §1, §5, §6, §7, §11 |
| **Security config** | Route guards: signed in, ADMIN, Premium. A convenience only: the backend checks again | §1, §4, §5 |
| **Route config** | URL → page, including the result pages `/payment/result`, `/premium/result`, `/auth/sso/result` | §0, §1, §4, §6 |
| **Common UI** | Button, Input, Label | every page |

---

## Checklist: every box and where it appears

| Box | Sections |
|---|---|
| main file · Main component · Route config · Security config · Pages | §0, §1, §4, §5 |
| Auth module | §0, §1 |
| Profile module | §2 |
| Search module · Provider module · Room module | §3, §5, §6 |
| Booking module: BookingPanel · useBookingForm · useBookingQuote · bookingQuoteService · BookingTable · useMyBookings · myBookingsService · BookingCard · BookingDetail · useCancelBooking · useBookingDetails · bookingCancelService · bookingDetailService | §6, §7, §8 |
| Payment module: PaymentPage · usePaymentCheckout · paymentCheckoutService · PaymentResult · usePaymentStatus · paymentStatusService | §4, §6 |
| Membership module | §4 |
| Event module · Admin module | §5 |
| Notification module · Socket client | §5, §6, §7, §11 |
| Rating module | §9, §10 |
| HTTP library · URL configs · Shared state · Common UI | §12 (and throughout) |
| Customer Portal backend · Stripe · Google Identity | §1, §4, §6 |
