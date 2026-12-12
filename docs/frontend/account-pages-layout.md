# Account pages and the shared layout — components and API calls (#44)

**Card:** #44 · **Owner:** Edward · **Reviewer:** Nhật Anh
**Sources:** FE container diagram and walkthrough (`docs/diagram/FE docs/CP-frontend-walkthrough.md` §1–§2), API
contract (Internal §1 registration, §2 login, §3 profile), wireframes §01 Sign-up & activation, §02 Login,
§04 Profile, and the headers on §03, §05, §06, §09, §11 (`docs/ui-ux/sections/`).
**Mocks:** `frontend/src/mocks/handlers/auth.js`, `frontend/src/mocks/handlers/profile.js`.

This is the plan the pages are built from in Sprint 3. Each page lists its components by layer, the API calls it
makes, what it reads or writes in Shared state, and the states the wireframe shows.
The Google sign-in flow itself is designed in card #41; this card lists its pages and mocks only.

---

## 1. Pages at a glance

Every URL has one thin page in `src/pages/` that composes module components (frontend README, PR #47).
A module exports components, never pages, and never imports another module (FE-M02).

| Page (`src/pages/`) | Route | Composes | Wireframe | API calls |
|---|---|---|---|---|
| **RegisterPage** | `/register` | `RegisterForm` (Auth); after submit it shows its **Check your email** panel (§01 frame 5) | §01 frames 1, 5 | `GET /countries`, `POST /auth/register` |
| **ActivatePage** | `/activate?token=…` | `ActivationStatus` (Auth) | §01 frame 2 | `GET /auth/activate` |
| **LoginPage** | `/login` | `LoginForm` (Auth) | §02 (4 frames) | `POST /auth/login` |
| **SsoResultPage** | `/auth/sso/result?ticket=…&next=…` | `SsoResult` (Auth) | §01 frames 3, 4 | `POST /auth/sso/session` or `POST /auth/sso/register` (#41) |
| **ProfilePage** | `/profile` | `ProfileForm` + `AvatarUpload` (Profile), `MembershipCard` (Membership) | §04 (2 frames) | `GET /customers/me`, `PUT /customers/me`, `POST /customers/me/avatar`, `GET /countries` |
| *(every page)* | — | `AppLayout` (`src/app/layout/`) with module components in the header (§2.2) | headers on all sections | `GET /subscriptions/me`, `GET /notifications`, `POST /auth/logout` |

- `/activate` is the link in the activation email; the backend decides its exact address (open question 5).
- `/auth/sso/result` is fixed by the contract: the backend sends the browser there after Google.

---

## 2. Shared layout and navigation

### 2.1 What the wireframes show

| Frame type | Where | Header |
|---|---|---|
| **Main** | Search, My bookings, My reviews, Events, Profile, Notifications | Logo + **RoomScanner**; nav **Search · My bookings · My reviews · Events · Profile**; membership badge **[Premium]** / **[Standard]** (§09); **bell** with unread count; **user avatar** |
| **Task** | Room, Payment, Premium checkout, event detail | **RoomScanner**, a **Back to …** link (e.g. "Back to Search", "Back to Profile"), bell, avatar |
| **Account** | Sign up, activate, sign in, Google result | Logo + **RoomScanner** only: no nav, no bell (the customer is not signed in) |
| **Admin** | Admin pages | **RoomScanner [Admin Portal]**, its own nav (§11) |

### 2.2 Components

The layout is part of the app shell (`src/app/layout/`, FE-L01), like the pages: it may **compose** components that
modules export, but holds no data logic. The header pieces that belong to a feature live in that feature's module,
so the modules still never import each other.

| Component | Where | Does | Reads |
|---|---|---|---|
| **AppLayout** | `app/layout` | Picks the header for the frame type; renders the page in `<Outlet />` | route `handle.layout` (`main`, `task`, `account`, `admin`) |
| **MainHeader** | `app/layout` | Logo, **MainNav**, `MembershipBadge`, `NotificationBell`, `UserMenu` | — |
| **TaskHeader** | `app/layout` | Logo, **BackLink**, `NotificationBell`, `UserMenu` | route `handle.back` (`{ to, label }`) |
| **AccountHeader** | `app/layout` | Logo only | — |
| **MainNav** | `app/layout` | The 5 links; the current page is marked (`NavLink`) | `useSession().role` (Admin sees an **Admin** link) |
| **MembershipBadge** | **Membership** module | **[Premium]** or **[Standard]** | `membershipStore` |
| **NotificationBell** | **Notification** module | Bell + unread count; opens `/notifications` | `notificationStore.unreadCount` |
| **UserMenu** | **Auth** module | Avatar (or the first letter of the email); menu with **Profile** and **Sign out** (`useLogout`) | `authStore`; the avatar URL (open question 6) |
| **BackLink** | `shared/ui` | "← Back to …" | — |

### 2.3 Data the layout needs, and who loads it

The layout does not call the backend itself. Each value has one writer (FE-M03):

| Value | Loaded by | When | Endpoint |
|---|---|---|---|
| Signed in, role | **useLogin** / **useSsoResult** (Auth) | sign in | `POST /auth/login`, `/auth/sso/*` |
| Membership tier | **useMembership** (Membership) | after sign in, on app start, after a Premium purchase | `GET /subscriptions/me` |
| Unread count | **useNotifications** (Notification) | after sign in; each WebSocket push | `GET /notifications`, `WS /ws/notifications` |

**Sign out** (UserMenu) → `useLogout` (Auth) → `POST /auth/logout` → `authStore.clearSession()`, then go to `/login`.
The session is cleared **even if** the call fails, so a customer is never stuck signed in.

Auth does **not** clear the other stores itself: that would make it a second writer of membership, notifications and
the booking draft (FE-M03). Instead, `clearSession()` changes the session `generation` (PR #47), and in
`src/shared/state/` each customer-specific store (`membershipStore`, `notificationStore`, `bookingDraftStore`) and the
socket client **reset themselves** when the generation changes. The same happens on an account switch, and when a
rejected refresh ends the session.

---

## 3. Sign up and activation (Auth module)

### 3.1 Components

| Layer | Component | Does |
|---|---|---|
| UI | **RegisterForm** *(exists)* | After success it shows **CheckEmailPanel** (frame 5). Email, phone (**PhoneInput**), country (**CountrySelect**), birthday, password + rule hint, repeat password, passport (optional), **Create account**, **Continue with Google**, "Already have an account? Sign in" |
| UI | **CheckEmailPanel** | "Check your email. We sent an activation link to [email]." + **Back to sign in** |
| UI | **ActivationStatus** *(exists)* | Activating spinner → "Your account is active. Sign in now." + **Sign in** · or the error (§3.3) |
| UI (shared) | **PhoneInput** | Calling code + number; used by register, login, Google result, profile |
| UI (shared) | **CountrySelect** | Country list from `useCountries`; used by register, Google result, profile |
| UI (shared) | **GoogleButton** | "Continue with Google": sends the browser to `GET /auth/sso/google` (a page change, not an API call) |
| Hook | **useRegister** | Checks the fields (§3.2), calls the service, maps errors to fields |
| Hook | **useActivate** | Reads `token` from the URL, calls the service once |
| Hook | **useCountries** | `GET /countries` once per visit and keeps the list in memory |
| Service | **authService** | `register`, `activate`, `countries` (+ login, logout, SSO below) |

`PhoneInput`, `CountrySelect` and `GoogleButton` go in `src/shared/ui/` because the Auth and Profile modules both
use them, and modules must not import each other (FE-M02).

### 3.2 Calls and checks

```
GET /countries → 200 { countries: [ { code, name } ] }

POST /auth/register
{ email, phone: { callingCode, number }, countryOfResidence, birthday, passportNumber|null, password, repeatPassword }
→ 201 { customerId, status: "PENDING_ACTIVATION" }

GET /auth/activate?token=… → 200 { customerId, status: "ACTIVE" }
```

The form checks the same rules as the backend before sending, so most mistakes show at once:

| Field | Rule (SRS) | Message under the field |
|---|---|---|
| Email | valid email pattern (CP-REG-M02) | "Please enter a valid email address." |
| Phone | digits only, fewer than 13 after the calling code (CP-REG-M03) | "Use digits only, up to 12." |
| Country, birthday | required; no age limit (CP-REG-S04, M04) | "Required." |
| Password | ≥ 8 characters, 1 number, 1 special, 1 uppercase (CP-REG-M01) | the rule hint turns red |
| Repeat password | equals password | "Passwords do not match." |

### 3.3 Errors

| Response | Shown as |
|---|---|
| `400 VALIDATION_FAILED` + `details` | Each `details[].field` → the message under that field |
| `409 DUPLICATE_EMAIL` | Under Email: "This email is already registered." + **Sign in** link |
| `409 DUPLICATE_PHONE` *(proposed, open question 2)* | Under Phone: "This phone number is already registered." |
| Activate: `400 ACTIVATION_TOKEN_INVALID` *(proposed, open question 3)* | "This activation link is invalid or has expired." + **Back to sign in** |

---

## 4. Sign in (Auth module)

### 4.1 Components

| Layer | Component | Does |
|---|---|---|
| UI | **LoginForm** *(exists)* | The error banner (red outline) above the form; "Email or phone number" + hint "Phone login needs country code", password, **Sign in**, **Continue with Google**, **Create account** |
| UI | **LockoutBanner** | "Too many failed attempts. Try again in [m:ss]." + a countdown from `retryAfterSeconds`; the **Sign in** button is off until 0:00 |
| Hook | **useLogin** *(exists)* | Tells email from phone, calls the service, **writes the session** to `authStore`, maps errors (§4.3) and returns `retryAfterSeconds` for a 423; after sign in, returns to `location.state.from` (the guard's saved page) |
| UI | **SsoResult** *(exists)* | Google result: signs in, or shows the short form (#41) |
| Hook | **useLogout** | `POST /auth/logout`, then `clearSession()` even if the call fails (§2.3) |
| Hook | **useSsoResult** | Google result page: `next=LOGIN` → session; `next=REGISTER` → the short form (#41) |
| Service | **authService** *(exists)* | `login`, `logout`, `ssoSession`, `ssoRegister` |

### 4.2 Calls

```
POST /auth/login
{ identifier, callingCode|null, password }     // callingCode is required when identifier is a phone number
→ 200 { accessToken, tokenType: "Bearer", expiresIn: 900, refreshToken, role: "CUSTOMER|ADMIN" }

POST /auth/logout   (Authorization: Bearer …) → 204
```

Email or phone: an identifier with only digits is a phone number, so the form shows the calling-code picker and sends
`callingCode`. Anything with `@` is an email.

### 4.3 Errors (the four frames of §02)

| Response | Banner |
|---|---|
| `401 INVALID_CREDENTIALS` *(proposed, open question 1)* | "Email/phone or password is incorrect." |
| `403 ACCOUNT_NOT_ACTIVATED` *(proposed, open question 1)* | "Your account is not activated. Check your email for the activation link." |
| `423 ACCOUNT_LOCKED` (CP-LOGIN-M02) | **LockoutBanner**; the countdown length comes from the `Retry-After` header, which the HTTP library already parses into `ApiError.retryAfterSeconds` (seconds or a date; missing → "Please try again later.") *(header proposed, open question 1)* |
| `400 VALIDATION_FAILED` (`callingCode`) | Under the field: "Phone login needs country code." |
| `NETWORK_ERROR` / 5xx | "Can't reach RoomScanner. Try again." |

---

## 5. My profile (Profile module)

### 5.1 Components

| Layer | Component | Does |
|---|---|---|
| UI | **ProfileForm** *(exists)* | The **Profile saved** banner with **Dismiss** (frame 2); email (read only), phone (**PhoneInput**), country (**CountrySelect**), birthday and passport (read only, open question 7), **Save changes**, **Cancel** |
| UI | **AvatarUpload** | Picture, **Upload photo**, "Image is resized automatically"; checks type and size before sending |
| Hook | **useProfile** | Loads the profile; keeps the form values; sends **only the changed fields**; **Cancel** puts the loaded values back |
| Hook | **useAvatarUpload** | Builds the form data, calls the service, shows the new picture |
| Service | **profileService** | `getMe`, `updateMe`, `uploadAvatar` |

The side panel's membership box is **`MembershipCard`** from the **Membership** module (exists): "Standard" or "Premium,
valid until [date]"; **Upgrade to Premium** → `/premium`. `ProfilePage` puts it next to `ProfileForm` and
`AvatarUpload` (two columns, like `RoomDetailPage`), so the Profile module never imports Membership and never calls
`GET /subscriptions/me`.

### 5.2 Calls

```
GET /customers/me
→ 200 { customerId, email, phone: { callingCode, number }, countryOfResidence, avatarUrl|null }

PUT /customers/me       // only the changed fields
{ phone?: { callingCode, number }, countryOfResidence?: "TW" }
→ 200 the saved profile (same shape as GET)

POST /customers/me/avatar     multipart/form-data, field "file"
→ 200 { avatarUrl }
```

The upload must send the header `Content-Type: multipart/form-data`. The HTTP library's default is JSON, and with JSON
Axios would turn the form data into JSON text. With `multipart/form-data` the browser adds the boundary itself.

### 5.3 Errors

| Response | Shown as |
|---|---|
| `400 VALIDATION_FAILED` + `details` | Under the field, as on the register form |
| `409 DUPLICATE_PHONE` *(proposed)* | Under Phone: "This phone number is already registered." |
| Avatar `415 UNSUPPORTED_FILE_TYPE` / `413 FILE_TOO_LARGE` *(proposed, open question 4)* | Under the picture: "The file must be an image." / "The image must be 5 MB or smaller." |

---

## 6. Mock responses (MSW)

Turn on with `VITE_USE_MOCKS=true`. Every mock account's password is **`Str0ng!pass`**.

**Sign in**

| Identifier | Result |
|---|---|
| `liv.parker@example.com`, or `912345678` with `+84` | 200, role `CUSTOMER` |
| `admin@example.com` | 200, role `ADMIN` |
| `pending@example.com` | 403 `ACCOUNT_NOT_ACTIVATED` |
| `locked@example.com` | 423 `ACCOUNT_LOCKED`, `Retry-After: 60` |
| any other, or a wrong password | 401 `INVALID_CREDENTIALS` |
| digits without a calling code | 400 `VALIDATION_FAILED` (`callingCode`) |

**Sign up and activation:** the register mock checks the rules in §3.2 and returns field `details`.
`taken@example.com` → 409 `DUPLICATE_EMAIL`; phone `999999999` → 409 `DUPLICATE_PHONE`.
`/activate?token=mock-token-invalid` → 400; any other token → `ACTIVE`.

**Google result** (the redirect to Google cannot be mocked, so open the result page directly):
`/auth/sso/result?ticket=mock-sso-login&next=LOGIN` signs in;
`/auth/sso/result?ticket=mock-sso-new&next=REGISTER` shows the short form, and its submit creates the account.

**Profile:** starts as Liv's profile from the contract example. Saved changes and the uploaded avatar are kept in
sessionStorage until the tab is closed. Avatar: not an image → 415; over 5 MB → 413.

Tests: `auth.test.js`, `profile.test.js` check the mocks against the contract. The avatar file checks are tested
directly, because the test browser (jsdom) cannot read multipart bodies.

---

## 7. Open questions

Codes marked *proposed* are used by the mocks now and changed in one place (`mocks/handlers/*.js`) once agreed.

| # | Question | Ask | Proposal |
|---|---|---|---|
| 1 | The contract gives only `423` for login. The §02 frames also show **wrong password** and **not activated**, and a **countdown** | Kiếm Minh (account & security) | `401 INVALID_CREDENTIALS`, `403 ACCOUNT_NOT_ACTIVATED`; `423` sends `Retry-After` in seconds (the frontend already reads it). Also: how long is the lock? The wireframe shows 04:59; the contract says "5 fails / 60 s" (the window, not the lock time) |
| 2 | `POST /auth/register` lists only `DUPLICATE_EMAIL`, but `POST /auth/sso/register` says "phone must be unique, as for email" | Kiếm Minh | Add `409 DUPLICATE_PHONE` to register and to `PUT /customers/me` |
| 3 | No error for a bad or expired activation link | Kiếm Minh | `400 ACTIVATION_TOKEN_INVALID`; and how long a link lasts |
| 4 | Avatar: largest size and allowed types | Kiếm Minh / Ngọc Tài | 5 MB; JPEG, PNG, WebP; `413 FILE_TOO_LARGE`, `415 UNSUPPORTED_FILE_TYPE` |
| 5 | The activation email's link | Kiếm Minh | Points to the frontend `/activate?token=…`, which calls `GET /auth/activate` |
| 6 | The header avatar needs `avatarUrl`, but the profile is loaded only on `/profile` | team (frontend) | Load `GET /customers/me` once after sign in and keep `avatarUrl` in `authStore`; until then show the first letter of the email |
| 7 | §04 shows **Birthday** and **Passport number**, but `GET /customers/me` returns neither, and `PUT` cannot change them | Kiếm Minh | Add `birthday` and `passportNumber` to `GET /customers/me` (read only). Otherwise drop the two rows from the page |
