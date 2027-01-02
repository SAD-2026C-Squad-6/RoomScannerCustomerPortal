# Account pages and the shared layout — components and API calls (#44)

**Card:** #44 · **Owner:** Edward · **Reviewer:** Nhật Anh
**Sources:** FE container diagram and walkthrough (`docs/diagram/m1_diagram/FE docs/CP-frontend-walkthrough.md` §1–§2), API
contract (Internal §1 registration, §2 login, §3 profile), wireframes §01 Sign-up & activation, §02 Login,
§04 Profile, and the headers on §03, §05, §06, §09, §11 (`docs/ui-ux/sections/`).
**Mocks:** `frontend/src/mocks/handlers/auth.js`, `frontend/src/mocks/handlers/profile.js`.
**Decisions:** the seven open questions were answered by the account/profile addendum, accepted by Tài on 13 Dec
(`docs/archive/api-contract/Account-Profile-Addendum-Proposed.md`, PR #58; team notes 13 Dec). It went into the Internal
contract through the contract sync (PR #59), with the #40 security plan. The pages, the backend and the mocks
follow it, with the refresh cookie (#82, #87).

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

- `/activate` is the link in the activation email (`<frontend origin>/activate?token=…`, addendum §5). The page
  calls `GET /auth/activate` only when the customer presses **Activate account** (§3.1).
- `/auth/sso/result` is fixed by the contract: the backend sends the browser there after Google.

---

## 2. Shared layout and navigation

### 2.1 What the wireframes show

| Frame type | Where | Header |
|---|---|---|
| **Main** | Search, My bookings, My reviews, Events, Profile, Notifications | Logo + **RoomScanner**; nav **Search · My bookings · My reviews · Events · Profile**; membership badge **[Premium]** / **[Standard]** (§09, not on a phone: the line is too short, and the profile page shows the membership); **bell** with unread count; **user avatar** |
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
| **UserMenu** | **Auth** module | Avatar (or the first letter of the email); menu with **Profile** and **Sign out** (`useLogout`) | `useSession()`; `profileStore.avatarUrl` (§2.3) |
| **BackLink** | `shared/ui` | "← Back to …" | — |

### 2.3 Data the layout needs, and who loads it

The layout does not call the backend itself. Each value has one writer (FE-M03):

| Value | Loaded by | When | Endpoint |
|---|---|---|---|
| Signed in, role | **useLogin** / **useSsoResult** (Auth) | sign in | `POST /auth/login`, `/auth/sso/*` |
| Membership tier | **useMembership** (Membership) | after sign in, on app start, after a Premium purchase | `GET /subscriptions/me` |
| Unread count | **useUnreadCount** (Notification) | after sign in, and with each live notice (#130) | `GET /notifications?unreadOnly=true`, `WS /ws/notifications` |
| Email and avatar for the header | **useProfileSummary** (Profile) into `profileStore` (`email`, `avatarUrl` only) | after a CUSTOMER signs in or the app starts signed in; after an avatar upload; once again when the avatar image fails to load | `GET /customers/me` |

**`profileStore` is a fifth global store, on purpose:** the header shows the avatar on every page. The M1 FE container
lists four global stores; the M2 diagram shows six, also with `premiumPurchaseStore`.

`profileStore` never holds the birthday or the passport, and nothing about the profile goes into localStorage or
sessionStorage. An admin has no customer profile, so it is not loaded for `ADMIN`. The avatar URL is a signed link
that expires after 15 minutes: when the image fails, `useProfileSummary` reloads the profile **once**; if the new
image also fails, the header shows the first letter of the email (addendum §7).

**Sign out** (UserMenu) → `useLogout` (Auth) → `POST /auth/logout` → `204` → `authStore.clearSession()`, then go to
`/login`. Because the refresh token is a cookie (below), clearing the page alone does **not** sign the customer out:
a reload would refresh from the cookie and sign them back in. So `useLogout` follows #40 §7 (PR #49) and the Internal
contract ("Expired access on logout", "Unconfirmed sign-out", "Refresh during sign-out"):

| Logout answer | What the page does |
|---|---|
| `204` | Clear the session and go to `/login` |
| `401 ACCESS_TOKEN_EXPIRED` | Refresh **once** from the cookie, then send logout **once** more with the new token (the only `/auth/` call that refreshes) |
| That refresh answers `401 REFRESH_TOKEN_INVALID` | The session is already unusable: clear it and go to `/login` |
| That refresh answers `503 AUTH_DEPENDENCY_UNAVAILABLE` or `429 AUTH_RATE_LIMITED` (CP confirms nothing changed, #82) | Hide the data; "Sign-out didn't finish. Try again." **Try again** is allowed |
| That refresh gets **no answer** (timeout, lost reply, a generic 503) | The refresh may have rotated the cookie, so it is **never retried**: hide the data and ask the customer to **sign in again** |
| Logout itself answers `503` or gets no answer | Hide the data; "Sign-out didn't finish. Try again." **Try again** repeats logout with the same token (it only repeats the revocation). Never show the customer as signed out |
| Any other error, or a second `401` | Stop; hide the data and ask the customer to sign in again |

While signing out, queued retries and late answers for the old session are ignored, and the session `generation`
stays the same until the sign-out ends.

Auth does **not** clear the other stores itself: that would make it a second writer of membership, notifications and
the booking draft (FE-M03). Instead, `clearSession()` changes the session `generation` (PR #47), and in
`src/shared/state/` each customer-specific store (`profileStore`, `membershipStore`, `notificationStore`,
`bookingDraftStore`) and the
socket client **reset themselves** when the generation changes. The same happens on an account switch, and when a
rejected refresh ends the session. A reply that arrives for the old session is dropped.

**Decided by #40 (PR #49, merged):** the refresh token is in an **HttpOnly cookie**, so the session survives a reload
and the return from Stripe. Built in Sprint 3 (#82, #87):

- On app start: `GET /auth/csrf`, then **one** refresh from the cookie, while the guards show a "restoring" state
  instead of sending the customer to `/login`.
- Refresh sends **no body**; its reply carries `role`. `XSRF-TOKEN` / `X-XSRF-TOKEN` are Axios's defaults, so the
  header is added by itself. `GET /auth/csrf` again after sign in, Google sign in and sign out.
- Login, logout, Google sign in and refresh go through **one queue**, so they never overlap. One browser tab is
  supported in Sprint 3.
- A refresh with no answer (network error) means "sign in again" instead of a retry; `503 AUTH_DEPENDENCY_UNAVAILABLE` and `429 AUTH_RATE_LIMITED` (#82: refused before the cookie is used) keep the session. Neither is sent again by itself: every request, sign-out and the live connection get the same error with the time that is left, until there is a new token or another session. Only the customer may try again, after `429` once `Retry-After` is over: with **Sign out**, with a request that changes something (**Save**), or with a button that reads again (**Try again**, **Check again**, **Load more**; `byHand` in `session.js`). Any other click, such as opening another page, doesn't count, and neither does a Premium payment that resumes by itself (`?resume=true`; request option `isAutomatic`).

The pages above do not change.

---

## 3. Sign up and activation (Auth module)

### 3.1 Components

| Layer | Component | Does |
|---|---|---|
| UI | **RegisterForm** *(exists)* | After success it shows **CheckEmailPanel** (frame 5). Email, phone (**PhoneInput**), country (**CountrySelect**), birthday, password + rule hint, repeat password, passport (optional), **Create account**, **Continue with Google**, "Already have an account? Sign in" |
| UI | **CheckEmailPanel** | "Check your email. We sent an activation link to [email]." + **ResendActivation** (opens after 60 s) + **Back to sign in** |
| UI | **ResendActivation** | "Send the activation email again" (`POST /auth/activation/resend`, §4.5). On the sign-in page after `403 ACCOUNT_NOT_ACTIVATED`, on an invalid activation link, and in **CheckEmailPanel** |
| Hook | **useResendActivation** | Sends it; after `202` the button waits a minute (the backend sends one email a minute); `429` waits `Retry-After` |
| UI | **ActivationStatus** *(exists)* | **Activate account** button (off while the call runs) → "Your account is active. Sign in now." + **Sign in** · or the error (§3.3). Differs from wireframe §01 frame 2 (spinner on open): an email scanner or a second render must not use up the link |
| UI (shared) | **PhoneInput** | Calling code + number; used by register, login, Google result, profile |
| UI (shared) | **CallingCodeSelect** | The calling code picker of **PhoneInput** and the sign-in form: every region with a code (245, from libphonenumber's metadata, the same source the backend checks with), shown by country name and sorted by it ("Vietnam +84"; the names come from the browser, `Intl.DisplayNames`), so typing the first letters finds the country. A fixed width keeps long names from pushing the number field away; in a narrow form (a phone) the number goes under it. Regions that share a code each have an entry ("Canada +1", "United States +1"); a saved `+1` shows as US. A saved code that isn't listed stays selectable. `shared/config/callingCodes.js` |
| UI (shared) | **CountrySelect** | Country list from `useCountries`; used by register, Google result, profile |
| UI | **GoogleButton** | Four states. Signed out: **Continue with Google** sends the browser to `GET /auth/sso/google` (a page change, not an API call). Signed in: **Sign out and continue with Google** (a normal sign-out first, §2.3). The previous session couldn't be confirmed, or a restart is asked for: **Restart Google sign-in**; if the tab can't save the restart mark, the red banner "Allow site storage in this tab to restart Google sign-in safely." and nothing is opened. While the session is still being restored: "Checking your session…"; if that restore failed: **SessionRetry** (§4.1) |
| Hook | **useRegister** | Checks the fields (§3.2), calls the service, maps errors to fields |
| Hook | **useActivate** | Reads `token` from the URL; calls the service when the button is pressed; then removes the token from the address bar (`navigate(…, { replace: true })`) |
| Hook | **useCountries** | `GET /countries` once per visit and keeps the list in memory |
| Service | **authService** | `register`, `activate`, `countries` (+ login, logout, SSO below) |

`PhoneInput` and `CountrySelect` go in `src/shared/ui/` because the Auth and Profile modules both use them, and
modules must not import each other (FE-M02). `GoogleButton` stays in the **Auth** module: only Auth's sign-in and
create-account pages use it, and `shared/ui` is only for parts two or more modules use (naming audit, 15 Dec).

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
| Email | valid email pattern (CP-REG-M02). Before the `@` only letters, digits, `_` and `-`: a dot there is refused, as the SRS asks | "Please enter a valid email address." |
| Phone | digits only, fewer than 13 after the calling code (CP-REG-M03) | "Use digits only, up to 12." |
| Country, birthday | required; no age limit (CP-REG-S04, M04) | "Required." |
| Password | ≥ 8 characters, 1 number, 1 special, 1 uppercase (CP-REG-M01) | the rule hint turns red |
| Repeat password | equals password | "Passwords do not match." |

### 3.3 Errors

| Response | Shown as |
|---|---|
| `400 VALIDATION_FAILED` + `details` | Each `details[].field` → the message under that field |
| `409 DUPLICATE_EMAIL` | Under Email: "This email is already registered." + **Sign in** link |
| `409 DUPLICATE_PHONE` | Under Phone: "This phone number is already registered." If both are taken, the email error comes first |
| Activate: `400 ACTIVATION_TOKEN_INVALID` | "This activation link is invalid, expired, or already used. If you have already activated your account, sign in." + **Sign in**. Links last 24 h and work once. Under it: **ResendActivation** with an empty email field (§4.5) |
| Activate: `503` or no answer | "We couldn't confirm the activation. It may have worked: try signing in." Never says it failed |
| Register or activate: `429 AUTH_RATE_LIMITED` (#82, before anything is checked or used) | **LockoutBanner** "Too many attempts. Try again in [m:ss]." from `Retry-After`; the form or the link is kept and the button turns on again at 0:00. Nothing is sent by itself |

---

## 4. Sign in (Auth module)

### 4.1 Components

| Layer | Component | Does |
|---|---|---|
| UI | **LoginForm** *(exists)* | The error banner (red outline) above the form; "Email or phone number" + hint "Phone login needs country code", password, **Sign in**, **Continue with Google**, **Create account** |
| UI | **LockoutBanner** | "Too many failed attempts. Try again in [m:ss]." + a countdown from `retryAfterSeconds`; the **Sign in** button is off until 0:00 |
| Hook | **useLogin** *(exists)* | Tells email from phone, calls the service, **writes the session** to `authStore`, maps errors (§4.3) and returns `retryAfterSeconds` for a 423; after sign in, returns to `location.state.from` (the guard's saved page) |
| UI | **SsoResult** *(exists)* | Google result: signs in, or shows the short form (#41). Its messages use the same red banner as the sign-in form (**FormBanner**) |
| UI | **SessionRetry** | The session restore at page start failed: the red banner "We couldn't check your existing session." + **Check session again**; after a `429` the button reads "Check again in [n]s" and turns on at 0 (`Retry-After`). Used by **GoogleButton** and **SsoResult** |
| Hook | **useLogout** | `POST /auth/logout`; on an expired token, one refresh and one retry; clears the session only when sign-out really happened (§2.3) |
| Hook | **useSsoResult** | Google result page: reads and removes the query first; `next=LOGIN` → session; `next=REGISTER` → the short form; errors in §4.4 (#41) |
| Service | **authService** *(exists)* | `login`, `logout`, `ssoSession`, `ssoRegister` |

### 4.2 Calls

```
POST /auth/login
{ identifier, callingCode|null, password }     // callingCode is required when identifier is a phone number
→ 200 { accessToken, tokenType: "Bearer", expiresIn: 900, role: "CUSTOMER|ADMIN" }

POST /auth/logout   (Authorization: Bearer …) → 204
```

Email or phone: an identifier with only digits is a phone number, so the form shows the calling-code picker and sends
`callingCode`. Anything with `@` is an email.

### 4.3 Errors (the four frames of §02)

| Response | Banner |
|---|---|
| `401 INVALID_CREDENTIALS` | "Email/phone or password is incorrect." (also for an unknown account, so the page never says which accounts exist) |
| `403 ACCOUNT_NOT_ACTIVATED` (only after the right password) | "Your account is not activated. Check your email for the activation link." Under the form: **ResendActivation**, with the email filled in when the customer signed in with an email (§4.5) |
| `423 ACCOUNT_LOCKED` (CP-LOGIN-M02) | **LockoutBanner**; the countdown length comes from the `Retry-After` header, which the HTTP library already parses into `ApiError.retryAfterSeconds` (seconds or a date; missing → "Please try again later.", no timer). 5 wrong passwords in 60 s lock the account for **15 minutes**; `Retry-After` is the time left. The countdown runs from a deadline (right after a tab comes back too); at 0:00 **Sign in** turns on again but nothing is sent by itself |
| `429 LOGIN_RATE_LIMITED` (proposed in #40; added to the Internal contract by the contract sync, PR #59) | Too many attempts from this network, before any account is checked: "Too many sign-in attempts. Try again in [m:ss]." The same **LockoutBanner** countdown from `Retry-After`; it is not an account lock and does not count as a wrong password |
| `503 AUTH_DEPENDENCY_UNAVAILABLE` | "Can't sign in right now. Try again in a moment." (not counted as a wrong password) |
| `400 VALIDATION_FAILED` (`phone`) | Under the calling-code field: "Phone login needs country code." when none was chosen, else "Check the country code and phone number." (a code the backend doesn't know, or more than 12 digits) |
| `NETWORK_ERROR` / 5xx | "Can't reach RoomScanner. Try again." |

### 4.5 Send the activation email again (`POST /auth/activation/resend`, #87)

The backend always answers `202`, so the page never says whether the email has an account. It sends one email a minute per
account, the first minute counted from the registration.

| Answer | Shown |
|---|---|
| `202` | "If this email has an account waiting for activation, a new link is on its way. It works for 24 hours, and the older links stop working." The button shows "Send again in 60s" for a minute |
| `429 AUTH_RATE_LIMITED` | "Too many attempts." The button counts down `Retry-After` |
| `400 VALIDATION_FAILED` | Under the email field: "Enter the email you registered with." |
| `503 AUTH_DEPENDENCY_UNAVAILABLE` | "We can't send emails right now. Your last link still works. Try again later." |
| No answer | "Can't reach RoomScanner. Try again." |

**The waits are kept for the tab, outside the form** (`useResendWaits`), so taking the form away and back (another
sign-in, a new address) never ends them early:
- after a `429`, every address waits: the limit counts per browser, not per account;
- after a `202`, only that address waits its minute (the backend may answer `202` again in that minute without sending).
- after **registering**, that address waits its first minute too (`useRegister` records it), also when the customer goes
  **Back to sign in** and is told the account is not activated.

The remaining time is counted from the clock when the form opens, so a wait that ended while the form was away shows
as over at once. An answer (sent, refused email, error) is shown only while the field holds the address it was for;
another address in the field shows none, and the `429` wait stays for every address.

On the sign-in page the form gets the address that was **submitted** with the refused sign-in, not what is in the field
later. It stays during the next sign-in, and is only replaced when another address is refused.

Mocks: any well-formed email → `202`; `rate-limited@example.com` → `429`, `Retry-After: 30`; `mail-down@example.com` → `503`.

### 4.4 Google result page (`/auth/sso/result`, #41)

**First, before anything else on the page** (also before the session is restored): read the query into memory, then
remove the **whole** query from the address bar with `history.replaceState`. The page accepts exactly one of:
`ticket` + `next=LOGIN|REGISTER`, or `error`. A missing, repeated, mixed (`ticket` and `error`) or unknown parameter
→ "Google sign-in didn't work. Start Google sign-in again." and **Continue with Google**. Nothing is sent.

**A reload** finds no query (it was removed), so the page shows the same "Start Google sign-in again" message. The ticket
is never kept in storage and never sent twice.

**Already signed in** as someone else: the page asks first ("You are signed in as [email]. Sign out and continue with
Google?"). Only after **Sign out and continue** (a normal sign-out, §2.3) is the ticket sent. **Cancel** goes home and
sends nothing.

**While the session is restored** the page shows "Signing you in…" and sends nothing. **If that restore failed**, the
ticket stays in memory and **SessionRetry** asks to check the session again; the ticket is sent only after a restore that
worked. **If the restore answer was lost** (it may have signed someone in), the ticket is never sent: "Your previous
session could not be confirmed. Start Google sign-in again." + **Restart Google sign-in**.

All messages below are shown in the red banner (**FormBanner**), like the errors of the sign-in form.

| Answer | Shown as |
|---|---|
| `?error=SSO_FAILED` | "Google sign-in didn't work or was cancelled." + **Continue with Google** |
| `?error=SSO_UNAVAILABLE`, or `503 SSO_UNAVAILABLE` | "Google sign-in is not available right now. Try again later." Never resent by itself |
| `?error=SSO_ACCOUNT_CONFLICT`, or `409 SSO_ACCOUNT_CONFLICT` on register | "This email already has a RoomScanner account. Sign in with your password." + **Sign in** |
| `401 SSO_TICKET_INVALID` | "Google sign-in has expired. Start again." + **Continue with Google** |
| `404 SSO_NOT_REGISTERED` (session) | "There's no account for this Google account yet." + **Continue with Google** (the ticket is used up) |
| `409 SSO_ALREADY_REGISTERED` (register) | "This Google account already has an account." + **Continue with Google** |
| `403 SSO_ACCOUNT_UNAVAILABLE` (session) | "This account can't sign in with Google." + **Sign in** |
| `400 VALIDATION_FAILED` (short form) | Under the fields; correct and send again with the **same** ticket |
| `409 DUPLICATE_PHONE`, `phone/already_registered` | Under the phone; correct and send again with the **same** ticket |
| `409 DUPLICATE_PHONE`, `phone/restart_sso` (or no hint) | "This phone number is already registered. Start Google sign-in again." |
| `429 AUTH_RATE_LIMITED` (session or register) | "Too many attempts. Try again later." + **Try again in [n]s** from `Retry-After`; at 0 the button turns on, nothing is sent by itself. **Try again** sends the same ticket (LOGIN) or reopens the filled form (REGISTER) |
| No CSRF token could be fetched before the call (`SsoBootstrapError`) | "Could not prepare sign-in. Check your connection and try again." + **Try again**; the ticket was not sent yet |
| `409 SSO_ACCOUNT_CONFLICT` after **Restart Google sign-in** (`RESTART_CONFLICT`) | "You may already be signed in. Open RoomScanner to check your current account, or sign in with your existing password." + **Open RoomScanner** (a full page load) and **Sign in** |
| The session restore answer was lost (`RESTORE_UNKNOWN`) | "Your previous session could not be confirmed. Start Google sign-in again." + **Restart Google sign-in**; the ticket is not sent |

---

## 5. My profile (Profile module)

### 5.1 Components

| Layer | Component | Does |
|---|---|---|
| UI | **ProfileForm** *(exists)* | The **Profile saved** banner with **Dismiss** (frame 2); email (read only), phone (**PhoneInput**), country (**CountrySelect**), birthday and passport (read only: `birthday`, `passportNumberMasked` such as `•••••1234`, or "Not provided"), **Save changes**, **Cancel** |
| UI | **AvatarUpload** | Picture, **Upload photo**, "JPEG or PNG, up to 5 MiB. Resized automatically."; checks type and size before sending (only to help: the backend decides) |
| Hook | **useProfile** | Loads the profile; keeps the form values; sends **only the changed fields**; **Cancel** puts the loaded values back |
| Hook | **useAvatarUpload** | Builds the form data, calls the service, shows the new picture and puts the new `avatarUrl` into `profileStore`; a failed upload keeps the old picture |
| Service | **profileService** | `getMe`, `updateMe`, `uploadAvatar` |

The side panel's membership box is **`MembershipCard`** from the **Membership** module (exists): "Standard" or "Premium,
valid until [date]"; for a Standard member a gold box with what Premium adds and the gold **Upgrade to Premium** button → `/premium` (the one thing to do there). `ProfilePage` puts it next to `ProfileForm` and
`AvatarUpload` (two columns, like `RoomDetailPage`), so the Profile module never imports Membership and never calls
`GET /subscriptions/me`.

### 5.2 Calls

```
GET /customers/me
→ 200 { customerId, email, phone: { callingCode, number }, countryOfResidence,
        birthday, passportNumberMasked|null, avatarUrl|null }      // birthday and passport: read only

PUT /customers/me       // only the changed fields
{ phone?: { callingCode, number }, countryOfResidence?: "TW" }
→ 200 the saved profile (same shape as GET)
→ 400 VALIDATION_FAILED, issue "not_editable", if any other field is sent

POST /customers/me/avatar     multipart/form-data, field "file"
→ 200 { avatarUrl }      // a signed link, valid 15 minutes; the stored image is 256 × 256 JPEG
```

The upload must send the header `Content-Type: multipart/form-data`. The HTTP library's default is JSON, and with JSON
Axios would turn the form data into JSON text. With `multipart/form-data` the browser adds the boundary itself.

### 5.3 Errors

| Response | Shown as |
|---|---|
| `400 VALIDATION_FAILED` + `details` | Under the field, as on the register form |
| `409 DUPLICATE_PHONE` | Under Phone: "This phone number is already registered." |
| Avatar `415 UNSUPPORTED_FILE_TYPE` | Under the picture: "Use a JPEG or PNG image." (WebP comes later) |
| Avatar `413 FILE_TOO_LARGE` | "The image must be 5 MiB or smaller." |
| Avatar `422 INVALID_IMAGE` | "This image can't be used. Try another one." (broken, animated, or too many pixels) |
| `503 PROFILE_DEPENDENCY_UNAVAILABLE`, another 5xx, or no answer | The change may be saved already, so `GET /customers/me` first (PR #97 review). Only the fields that were **sent** are compared; the others come from this read, so a new Save can't put back a value changed elsewhere. Sent fields there → "Profile saved". Not there → "Can't save right now. Try again.", the form keeps what was typed for them, and the next Save sends only those. That read fails too → "We can't tell if your change was saved. Reload your profile to check." with **Reload profile** ("Reloading…" while it runs). Save and Cancel stay off, also in the submit handler, until a read **works**. The phone and country fields are locked too while the save is open, so a read can't drop what was typed after it. A late answer is ignored once the page is closed or another account signed in |
| `401 ACCESS_TOKEN_EXPIRED`, then the refresh is refused (`503 AUTH_DEPENDENCY_UNAVAILABLE`, `429 AUTH_RATE_LIMITED`) | The session stays, and the save was refused before anything changed (`ApiError.notApplied`), so no read: "Can't save right now. Try again." and Save stays on |
| `401 ACCESS_TOKEN_EXPIRED`, then the refresh gets no answer | The refresh cookie may already be replaced, so `session.js` clears the session and the customer signs in again |

---

## 6. Mock responses (MSW)

Turn on with `VITE_USE_MOCKS=true`. Every mock account's password is **`Str0ng!pass`**.

**Sign in**

| Identifier | Result |
|---|---|
| `liv.parker@example.com`, or `912345678` with `+84` | 200, role `CUSTOMER` |
| `admin@example.com` | 200, role `ADMIN` |
| `pending@example.com` | 403 `ACCOUNT_NOT_ACTIVATED` (401 with a wrong password) |
| `locked@example.com` | 423 `ACCOUNT_LOCKED`, `Retry-After: 900` (just locked, 15:00) |
| `lock-ending@example.com` | 423 `ACCOUNT_LOCKED`, `Retry-After: 60` (a lock that is almost over, to try the end of the countdown) |
| any other, or a wrong password | 401 `INVALID_CREDENTIALS` |
| digits without a calling code, or more than 12 digits | 400 `VALIDATION_FAILED` (`phone`), as the backend |
| `rate-limited@example.com` | 429 `LOGIN_RATE_LIMITED`, `Retry-After: 30` (too many attempts from one network) |
| `expired-session@example.com` | Signs in; **logout** → 401 `ACCESS_TOKEN_EXPIRED`, the refresh works, logout again → 204 |
| `revoked-session@example.com` | Signs in; logout → 401 `ACCESS_TOKEN_EXPIRED`, then the refresh → 401 `REFRESH_TOKEN_INVALID` |
| `logout-down@example.com` | Signs in; logout → 503 `AUTH_DEPENDENCY_UNAVAILABLE` (sign-out not finished) |
| `no-passport@example.com` | Signs in; the profile has no passport ("Not provided") |

**Sign up and activation:** the register mock checks the rules in §3.2 and returns field `details`.
`taken@example.com` → 409 `DUPLICATE_EMAIL`; phone `999999999` → 409 `DUPLICATE_PHONE`.
`rate-limited@example.com` → 429 `AUTH_RATE_LIMITED`, `Retry-After: 30`.
`/activate?token=mock-token-rate-limited` → 429 `AUTH_RATE_LIMITED`, `Retry-After: 30` (not used up).
`/activate?token=mock-token-invalid` → 400; any other token → `ACTIVE` the first time and 400 after that (links work once).

**Google result** (the redirect to Google cannot be mocked, so open the result page directly):
`/auth/sso/result?ticket=mock-sso-login&next=LOGIN` signs in;
`/auth/sso/result?ticket=mock-sso-new&next=REGISTER` shows the short form, and its submit creates the account.
A ticket sent to the **other** endpoint → 401 `SSO_TICKET_INVALID` and is not used up (#41 §5).

| Ticket | Endpoint | Answer |
|---|---|---|
| `mock-sso-not-registered` | session | 404 `SSO_NOT_REGISTERED` |
| `mock-sso-unavailable-account` | session | 403 `SSO_ACCOUNT_UNAVAILABLE` |
| `mock-sso-already-registered` | register | 409 `SSO_ALREADY_REGISTERED` |
| `mock-sso-conflict` | register | 409 `SSO_ACCOUNT_CONFLICT` |
| `mock-sso-down` | both | 503 `SSO_UNAVAILABLE` |
| `mock-sso-new` + phone `999999999` / `888888888` | register | 409 `DUPLICATE_PHONE` with `already_registered` / `restart_sso` |

The `?error=` pages need no mock: open `/auth/sso/result?error=SSO_FAILED` (or the other two).

**Profile:** starts as Liv's profile from the contract example, with `birthday` `2001-04-06` and `passportNumberMasked`
`•••••1234`. Saved changes and the uploaded avatar are kept in sessionStorage until the tab is closed; the birthday and
passport never are. **This is only so the mocks remember a save: the real pages keep the profile in memory only**
(addendum §7; §2.3). A `PUT` with any field other than phone or country → 400 `not_editable`. Avatar: empty → 400;
not JPEG or PNG (also WebP, SVG) → 415; over 5 MiB → 413; a file named `corrupt.png` → 422.

Tests: `auth.test.js`, `profile.test.js` check the mocks against the contract. The avatar file checks are tested
directly, because the test browser (jsdom) cannot read multipart bodies.

---

## 7. Decisions (were the open questions)

Answered by the account/profile addendum (PR #58), accepted by Tài on 13 Dec with two changes (masked passport,
JPEG/PNG only). The codes are no longer "proposed"; they reach the Internal contract through the contract sync (PR #59).

| # | Question | Decision |
|---|---|---|
| 1 | Login errors and the countdown | `401 INVALID_CREDENTIALS`; `403 ACCOUNT_NOT_ACTIVATED` only after the right password; `423 ACCOUNT_LOCKED` with `Retry-After` = seconds left. 5 wrong passwords in 60 s → **15-minute** lock (§4.3) |
| 2 | Duplicate phone | `409 DUPLICATE_PHONE` on register, Google register and `PUT /customers/me` (§3.3, §5.3) |
| 3 | Bad or expired activation link | `400 ACTIVATION_TOKEN_INVALID` for unknown, expired or used links; a link lasts **24 h** and works **once** (§3.3) |
| 4 | Avatar size and types | **JPEG and PNG** in Sprint 3 (WebP later), up to **5 MiB**; `413`, `415`, `422 INVALID_IMAGE`; stored as a 256 × 256 JPEG (§5.3) |
| 5 | The activation email's link | `<frontend origin>/activate?token=…`; the page calls `GET /auth/activate` on **Activate account** (§3.1) |
| 6 | Header avatar | The frontend loads `GET /customers/me` after sign in and keeps only `email` and `avatarUrl` in `profileStore` (§2.3) |
| 7 | Birthday and passport on §04 | `birthday` and `passportNumberMasked` (last 4 characters) in `GET`/`PUT` replies, read only; the full passport is **never** returned (§5.2) |

**Decided later, by the security and Google plans (both merged):**

| # | Question | Decision |
|---|---|---|
| 8 | Where the refresh token is kept | HttpOnly cookie, CSRF with `XSRF-TOKEN` / `X-XSRF-TOKEN`, sign-out with one refresh and retry (#40, PR #49; §2.3) |
| 9 | Too many sign-in attempts from one network | `429 LOGIN_RATE_LIMITED` with `Retry-After`, 20 per minute per source: proposed in #40 (PR #49), in the Internal contract since the contract sync (PR #59; a proposed staging limit) (§4.3) |
| 10 | Errors on the Google result page | Only `?error=SSO_FAILED`, `SSO_UNAVAILABLE` or `SSO_ACCOUNT_CONFLICT`; the page removes the whole query first and rejects anything else; a reload or a wrong ticket means "start Google sign-in again"; an account switch is asked first. Every answer of the two ticket calls is in §4.4 (#41, PR #50) |

The button for `POST /auth/activation/resend` is §4.5 (#87, 28 Dec).
