# RoomScanner API Contract · Internal (inside CP)

The calls between **CP's own frontend and backend**, and Stripe's webhook. PP doesn't use any of them; what the two
portals ask each other is in [External](Team12_API_Contract_External.md).

- **Read first:** [Shared rules, parts 5–7](Team12_API_Shared_Rules.md#5-names-ids-dates-and-money) (names, IDs,
  dates, money, codes, common types).
- The frontend calls the backend over REST under `/api`; live notifications use a WebSocket.
- Each endpoint shows who may call it, the rules, a typed schema and an example.

| Part | Endpoints |
|---|---|
| [Rules for every browser call](#browser-errors) | sign-in, CSRF, common errors |
| [§1 Registration](#1-registration) | [register](#ep-register) · [activate](#ep-activate) · [resend activation](#ep-activation-resend) · [countries](#ep-countries) · [Google sign-in](#ep-sso-google) · [Google registration](#ep-sso-register) |
| [§2 Login and sessions](#2-login-and-sessions) | [CSRF](#ep-csrf) · [login](#ep-login) · [Google login](#ep-sso-session) · [logout](#ep-logout) · [refresh](#ep-refresh) |
| [§3 Profile](#3-profile) | [read](#ep-profile-get) · [edit](#ep-profile-put) · [avatar](#ep-avatar) |
| [§4 Search and rooms](#4-search-and-rooms) | [search and room list](#ep-search-rooms) |
| [§5 Premium and events](#5-premium-and-events) | [subscription](#ep-subscriptions) · [events, favourites, cities](#ep-events) |
| [§6 Reviews](#6-reviews) | [reviews](#ep-reviews) · [rating statistics](#ep-provider-rating) |
| [§7 Booking and payment](#7-booking-and-payment) | [my bookings](#ep-bookings-me) · [order](#ep-orders) · [payment](#ep-payments) · [cancel](#ep-order-cancel) · [Stripe webhook](#ep-stripe-webhook) · [one order](#ep-order-get) |
| [§9 Notifications](#9-notifications) | [live connection](#ep-ws-protocol) · [inbox and push](#ep-notifications) |

---

## <a id="browser-errors"></a>Rules for every browser call

**Who may call.** A signed-in call sends `Authorization: Bearer <access token>`. These work without signing in:
registration, activation, login, Google sign-in, `GET /auth/csrf`, `GET /countries`, `GET /cities`, `GET /search` and
the room list. `POST /auth/refresh` uses its cookie.

**Writes** need a valid CSRF token in `X-XSRF-TOKEN` and an exact trusted `Origin`, registration and sign-in included.
The only exception is `POST /webhooks/stripe`, which is checked by its signature.

**Errors** use the [`Error`](Team12_API_Shared_Rules.md#7-common-types) object with a safe message and a `details`
array (empty when no field is involved). A code listed at an endpoint comes first; otherwise:

| Status and code | Meaning |
|---|---|
| 400 `VALIDATION_FAILED` | Invalid fields. Each detail names the field and the issue. |
| 400 `MALFORMED_REQUEST` | The request can't be parsed (an id, date or query value of the wrong type; search and the room list answer `VALIDATION_FAILED` for those). Can also come with another 4xx status, such as 415 for an unsupported media type. |
| 401 `ACCESS_TOKEN_INVALID` | No access token on a call that needs one, or one that CP can't verify. Sign in again. |
| 401 `ACCESS_TOKEN_EXPIRED` | Refresh the session (`POST /auth/refresh`), then try once more. |
| 403 `CSRF_INVALID` | No valid CSRF token, or a missing or wrong `Origin`. Load a new CSRF cookie (`GET /auth/csrf`) and try once more. |
| 403 `FORBIDDEN` | This role can't use the call (e.g. a CUSTOMER on an admin call), or the route doesn't exist. Without a token, an unknown route gives `401 ACCESS_TOKEN_INVALID`. |
| 404 `NOT_FOUND` | No such resource. |
| 405 `METHOD_NOT_ALLOWED` | Unsupported method; the `Allow` header lists the right ones. |
| 429 `SEARCH_RATE_LIMITED` | More than 60 calls a minute from one address on `GET /cities`, `GET /search` and the room list together. Wait `Retry-After` seconds. |
| 500 `INTERNAL_ERROR` | Unexpected error, without internal details. |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | CP can't check the session, because Auth Redis or the database is down. Any signed-in call can return it. The customer stays signed in; try again. |
| 502 `PARTNER_UNAVAILABLE` | PP is unavailable, refused CP's own login, or sent an answer CP can't safely use. Never makes the customer sign in again. The review check has its own code, `REVIEW_ELIGIBILITY_UNAVAILABLE` (6a). |
| 504 `PARTNER_TIMEOUT` | PP didn't answer within 5 s while the customer waits (search, room list, quote, review check). |

- An error keeps the headers its status needs, such as `Allow` or `Retry-After`.
- Every response has `Cache-Control: no-store`, so browsers and proxies keep no account or booking data.
- The frontend must accept an empty or non-JSON error (from a proxy, for example), and never conclude that a change
  failed only because the answer couldn't be read.
- In local `dev` runs only: `503 DEV_CUSTOMER_UNAVAILABLE` when the fake signed-in customer can't be loaded.

---

## 1. Registration

### <a id="ep-register"></a>`POST /auth/register`: create a local account

**REST** · no sign-in · **SRS** CP-REG-S01, S02, M01–M04

Creates the account as `PENDING_ACTIVATION` and sends the activation email.

**Schema**

```jsonc
// Request
{
  "email": "string",                 // required · login email (CP-REG-M02 pattern)
  "phone": {
    "callingCode": "string",        // required · e.g. "+84"
    "number": "string"               // required · digits only, < 13 after code (CP-REG-M03)
  },
  "countryOfResidence": "string",  // required · a two-letter code from GET /countries; anything else → 400 VALIDATION_FAILED, issue "invalid" (CP-REG-S04)
  "birthday": "date",                // required · ISO-8601; no age constraint (CP-REG-M04)
  "passportNumber": "string|null",  // optional · at most 32 characters (else 400, issue "too_long")
  "password": "string",              // required · >=8, 1 number + 1 special + 1 upper (CP-REG-M01)
  "repeatPassword": "string"        // required · must equal password
}
// Response 201 → { customerId, status } · Response 409 → Error "DUPLICATE_EMAIL" or "DUPLICATE_PHONE"; database uniqueness is authoritative (CP-REG-S02).
// Response 400 → "VALIDATION_FAILED" (details name each field) or "MALFORMED_REQUEST" (e.g. a birthday that isn't a date)
// Response 403 → "CSRF_INVALID" (no valid CSRF token, or a missing or wrong Origin)
// Response 429 → "AUTH_RATE_LIMITED" with Retry-After: more than 20 registrations a minute from one source. Nothing was
//   saved: keep the form, show the wait, and let the customer try again after it (never automatically).
// Response 503 → "AUTH_DEPENDENCY_UNAVAILABLE": a service CP needs is down and nothing was saved, or the account was
//   saved but the activation email could not be sent. A new try may then get 409 DUPLICATE_EMAIL; the customer asks
//   for a new activation email instead (POST /auth/activation/resend), 60 seconds after this answer at the earliest.
```

**Example**

```json
// Request
{
  "email": "liv-parker@example.com",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "birthday": "2001-04-06",
  "passportNumber": null,
  "password": "Str0ng!pass",
  "repeatPassword": "Str0ng!pass"
}
```

```json
// Response 201
{ "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "status": "PENDING_ACTIVATION" }
```

### <a id="ep-activate"></a>`GET /auth/activate?token=…`: activate the account

**REST** · no sign-in · **SRS** CP-REG-S03

Login is refused until the account is activated.

- The email links to the frontend's `/activate?token=…` page, which waits until the customer presses **Activate**
  before it makes this call. Loading or prefetching the page never uses the token.
- A token works once and for 24 hours; exactly at the deadline it no longer works. Activating the account and
  cancelling its other activation tokens is one step, done before CP answers. It doesn't sign the customer in.
- **Errors:** a missing, malformed, unknown, expired or used token → `400 ACTIVATION_TOKEN_INVALID`. A service CP
  needs is down → `503 AUTH_DEPENDENCY_UNAVAILABLE`. More than 20 calls a minute from one source →
  `429 AUTH_RATE_LIMITED` with `Retry-After`; the token isn't used, so the customer can try again after the wait
  (never automatically).
- **Unclear result:** offer to sign in or open the original link again; don't say that activation failed.
- **Privacy:** never log the token; use no-store and no-referrer, hide URL queries in logs, and clear the token from
  the page's URL after a final result.
- It stays a `GET` for compatibility, which can't stop every automatic link scanner.

**Schema**

```jsonc
// Response 200
{ "customerId": "string", "status": "ACTIVE" }
```

**Example**

```json
{ "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "status": "ACTIVE" }
```

### <a id="ep-activation-resend"></a>`POST /auth/activation/resend`: send the activation email again

**REST** · no sign-in · **SRS** CP-REG-S03

For a customer whose email never came or whose link expired. Registering again would only give `409 DUPLICATE_EMAIL`.

- **Always `202` with no body**, whatever the email belongs to, so the answer never tells who has an account.
- Only a **pending local account** gets an email. Its unused tokens stop working, and a new one-use token is valid for
  24 hours. Every other case sends nothing, including an account that the daily cleanup already removed (the customer
  registers again; the cleanup comes with Google sign-in).
- **Order of work:** CP locks the account (the same lock as activation and the cleanup), checks the one-email-a-minute
  limit **before** cancelling anything, then replaces the token and saves the email request (`ACCOUNT_ACTIVATION`) in
  the same transaction. The email goes out after that.
- **If the email fails:** the answer stays `202`. CP retries it from its outbox; if it fails for good, the old link is
  already cancelled and the customer asks again after a minute.
- **Limits:** 20 calls a minute per source, counted apart from the other limits (`429 AUTH_RATE_LIMITED` with
  `Retry-After`, before anything is looked up), and one email a minute per account; a second call in that minute still
  answers `202` and sends nothing.
- **The first minute counts from the registration,** also when that first email failed. The page offers the button 60
  seconds after registering, or the customer sees `202` and gets no email.

**Schema**

```jsonc
// Request
{ "email": "string" }                // required · the email used at registration
// Response 202 — no body
// Response 400 → Error "VALIDATION_FAILED" (a missing or malformed email)
// Response 403 → Error "CSRF_INVALID" (no valid CSRF token, or a missing or wrong Origin)
// Response 429 → Error "AUTH_RATE_LIMITED" with Retry-After (nothing was looked up or sent)
// Response 503 → Error "AUTH_DEPENDENCY_UNAVAILABLE" (a service CP needs is down, or sending activation emails is switched
//   off or has no mail settings. Nothing was changed: the old link still works — try again later)
```

**Example**

```json
// Request
{ "email": "liv-parker@example.com" }
```

### <a id="ep-countries"></a>`GET /countries`: countries of residence

**REST** · no sign-in · **SRS** CP-REG-S04

Fills the country list in registration and profile. It isn't the phone code or the accommodation country.

**Schema**

```jsonc
// Response 200
{ "countries": [ { "code": "string", "name": "string" } ] }
```

**Example**

```json
{ "countries": [ { "code": "VN", "name": "Vietnam" }, { "code": "TW", "name": "Taiwan" } ] }
```

### <a id="ep-sso-google"></a>`GET /auth/sso/google` and `GET /auth/sso/google/callback`: Google sign-in

**REST, browser redirects** · CP frontend → CP backend → Google (OpenID Connect) · **SRS** CP-REG-U01, U02,
CP-LOGIN-U01

One flow for a first Google registration and a later Google login. It uses Google's **authorization-code flow**: the
backend talks to Google, and the browser never holds Google's tokens.

1. The frontend sends the browser to `GET /auth/sso/google`. CP creates a random `state`, a nonce, a browser binding
   and a PKCE verifier, keeps them in Auth Redis for 10 minutes, and redirects to Google with the nonce, `state`, S256
   challenge and `scope=openid email profile`. The verifier stays private.
2. Google sends the browser to the callback. CP checks and uses up the `state` in one step, then swaps the `code`
   (with the verifier and the client secret) for Google's tokens and verifies the ID token: signature, `iss`, `aud`,
   `exp`, nonce and verified identity.
3. CP looks up Google's `sub` in `sso_identity`. A match means `LOGIN`. A new one means `REGISTER`, which needs a
   verified email that no other account uses.
4. CP stores the identity, a digest of the browser binding and the purpose under a one-time **ticket** in Auth Redis
   for 10 minutes and redirects to the frontend. The ticket is exchanged with
   [`POST /auth/sso/session`](#ep-sso-session) or [`POST /auth/sso/register`](#ep-sso-register).

**Browser binding**

- `state` and ticket are tied to the cookie `__Host-rs-sso` (HttpOnly, Secure, SameSite=Lax, Path=/, no Domain; 10
  minutes, renewed by the callback). It isn't the refresh cookie.
- A matching `state` is used up even when the customer cancels. A callback from another browser never uses up a valid
  `state`.

**The result page**

- The only failure values are `SSO_FAILED`, `SSO_UNAVAILABLE` and `SSO_ACCOUNT_CONFLICT`. Google's own errors are
  never passed on, and a failure never gives a ticket. CP builds the redirect with a URI builder.
- Before the normal session start, the page keeps the result in memory, removes the whole query with
  `history.replaceState`, and rejects missing, repeated, mixed or unexpected parameters. Queries aren't logged, and
  referrers are off.

**Using the ticket**

- One at a time: CSRF start, refresh, logout and ticket exchange never overlap. With a session already open, the
  customer must choose to switch accounts.
- CP checks the ticket, the browser binding and the purpose first, and uses the ticket up once, before it changes the
  database. A mismatch leaves the ticket valid. After a used ticket or an unclear result, start again at Google.
- CP never trusts a role, account id, membership or Google identity sent by the browser. New accounts take the email
  Google verified, without CP's own email pattern. **Accounts are never linked by email.**

**Pending local registrations.** An expired activation link doesn't free its email or phone; the daily account cleanup
does, and the callback can't remove an account. The
[cleanup](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/50#pullrequestreview-6336183735) only
removes a local CUSTOMER that is still `PENDING_ACTIVATION`: under the account lock it checks that at least one link
was sent, all links expired, none was used, and there is no identity, session or other business record. Otherwise it
skips the account. A later registration gets a new identity. Don't promise the customer a time.

**Setup:** register the exact callback URI in Google Cloud first. The client secret stays on the backend.

**Schema**

```jsonc
// GET /auth/sso/google — no parameters
// Response 302 → Location: https://accounts.google.com/o/oauth2/v2/auth?client_id=…&redirect_uri=…/auth/sso/google/callback
//                &response_type=code&scope=openid%20email%20profile&state=…&nonce=…&code_challenge=…&code_challenge_method=S256

// GET /auth/sso/google/callback — query parameters from Google
{ "code": "string", "state": "string" }     // or { "error": "string", "state": "string" } when the customer cancels at Google
// Response 302 → Location: {frontend}/auth/sso/result?ticket=…&next=LOGIN|REGISTER   (the frontend's sign-in result page)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_UNAVAILABLE (provider/Redis outage)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_FAILED                (cancelled at Google, bad state, or the ID token failed the check)
// Response 302 → Location: {frontend}/auth/sso/result?error=SSO_ACCOUNT_CONFLICT (email in use, no ticket)
```

**Example**

```http
GET /auth/sso/google/callback?code=4/0AeanS0b...&state=st_7f3a9c
→ 302 Location: https://app.roomscanner.example/auth/sso/result?ticket=sso_01HQ9AB222&next=REGISTER
```

### <a id="ep-sso-register"></a>`POST /auth/sso/register`: register with Google

**REST** · no sign-in, needs the ticket · **SRS** CP-REG-U01, U02

The frontend calls it when the result page has `next=REGISTER`, with the fields Google doesn't give. The new account
is `ACTIVE`, has **no local password**, and the customer is signed in straight away.

**Schema**

```jsonc
// Request
{
  "ticket": "string",                      // one-time ticket from GET /auth/sso/google/callback (next=REGISTER)
  "phone": {                                // prompted · Google gives no phone number; validated as in POST /auth/register (CP-REG-M03)
    "callingCode": "string",              // required · e.g. "+84"
    "number": "string"                     // required · digits only, < 13 after the code
  },
  "countryOfResidence": "string",         // required country code
  "birthday": "date"                        // required
}
// Response 201 → { customerId, status, authMethod: "SSO", accessToken, tokenType, expiresIn, role }
//   the session fields are the same as in POST /auth/login
// Response 400: VALIDATION_FAILED before consumption permits correction with the same ticket until original expiry.
// Response 503: SSO_UNAVAILABLE; no automatic ticket retry after unknown/consumed outcome.
// Wrong-purpose or browser-binding mismatch: SSO_TICKET_INVALID without consuming a valid record.
// Response 401 → Error "SSO_TICKET_INVALID" (unknown, already used or older than 10 minutes — sign in with Google again)
// Response 409 → SSO_ACCOUNT_CONFLICT on an email race. Never link by email.
// Response 409 → DUPLICATE_PHONE with one phone detail. Rate-limit the preflight and check the bound REGISTER ticket before disclosing a conflict.
//   {"field":"phone","issue":"already_registered"} only after confirming the ticket is still live. Correct and resubmit before expiry.
//   {"field":"phone","issue":"restart_sso"} for a collision after consumption, including a database uniqueness race.
//   If the hint is missing or the result is uncertain, restart. A country invalidated after consumption gives 401 SSO_TICKET_INVALID.
// Response 409 → Error "SSO_ALREADY_REGISTERED" (this Google account already has a CP account — start a fresh Google flow; the consumed ticket cannot be reused)
```

**Example**

```json
// Request
{ "ticket": "sso_01HQ9AB222", "phone": { "callingCode": "+84", "number": "912345678" }, "countryOfResidence": "VN", "birthday": "2001-04-06" }
```

```json
// Response 201
{
  "customerId": "81d601d9-b891-5da1-be40-01c7def42b7a", "status": "ACTIVE", "authMethod": "SSO",
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "role": "CUSTOMER"
}
```

---

## 2. Login and sessions

**Tokens**

- The **access token** (JWE) lives in the frontend's memory only and is sent as `Authorization: Bearer`. `expiresIn`
  is at most 900 seconds and never longer than the session.
- The **refresh token** is only in the cookie `__Host-rs-refresh` (HttpOnly, Secure, SameSite=Lax, Path=/, no Domain),
  set by login and both Google exchanges. It never appears in JSON. On localhost over HTTP the cookie has a different
  name.
- A session ends **7 days** after login at the latest.
- No access or refresh token in URLs, browser storage or logs.

**One session change at a time.** In a tab, login, refresh, logout and ticket exchange run one after another. An
answer from an earlier session is ignored, and a request is never sent again under another account; this doesn't undo
a cookie that was already set. Several tabs at once: later work.

**Starting the page:** `GET /auth/csrf`, then one `POST /auth/refresh`.

| Result of that refresh | What the frontend does |
|---|---|
| 200 | Signed in. |
| 401 | Guest. Public pages keep working; protected pages ask to sign in. |
| A service is down | Doesn't know who the customer is, so protected pages stay closed. |
| Unclear | Stops, and asks for a fresh sign-in. |

**An expired access token** (`401 ACCESS_TOKEN_EXPIRED`): refresh once, then send the original request once more with
the same body and `Idempotency-Key`. Only when it was refused before its handler ran and the session is still the
same. Requests that expire together **share one refresh**, because using an old refresh token again ends the session.

**Never repeated automatically:** a `401 ACCESS_TOKEN_INVALID`, a ticket exchange, a 403, 423 or 429 (also not on
`POST /auth/refresh`: the customer tries again after `Retry-After`), and any request with an unclear network result, even
after the sign-in recovered. **One exception:** `403 CSRF_INVALID` is refused before anything happens, so the frontend loads
a new CSRF cookie and sends that request once more. Never for a ticket exchange, because a ticket works only once.
The only sign-in call with its own recovery is [logout](#ep-logout).

**After Stripe:** keep the payment's `Idempotency-Key`, and read the payment and the order again.

### <a id="ep-csrf"></a>`GET /auth/csrf`: CSRF cookie

**REST** · no sign-in · decisions S1 and S5 in the [security plan](../plans/security/40-security-plan.md)

Sets the CSRF cookie before the first write. It doesn't sign anyone in.

- CP sets a readable `XSRF-TOKEN` cookie for this host only (Secure when deployed, Path=/), using Spring's
  `CookieCsrfTokenRepository` with its handler for single-page apps, and makes Spring create the token at once instead
  of later. The frontend copies the **plain cookie value** into `X-XSRF-TOKEN`.
- Login, a successful ticket exchange and logout end the old CSRF token: call this again before the next write.
- A missing or wrong token or `Origin` → `403 CSRF_INVALID`, before anything happens.

**Schema**

```jsonc
// Response 200
{ "headerName": "string", "cookieName": "string" }
```

**Example**

```json
{ "headerName": "X-XSRF-TOKEN", "cookieName": "XSRF-TOKEN" }
```

### <a id="ep-login"></a>`POST /auth/login`: sign in

**REST** · no sign-in · **SRS** CP-LOGIN-S01, S02, M01, M02

Signs in an activated local account with **email or phone** and password. Answers with the access token and role, and
sets the refresh cookie.

**Schema**

```jsonc
// Request
{
  "identifier": "string",            // required · registered email OR phone number
  "callingCode": "string|null",     // required when identifier is a phone (CP-LOGIN-S01)
  "password": "string"               // required
}
// Response 200 → { accessToken, tokenType, expiresIn, role } · the access token is a JWE (CP-LOGIN-S02/M01)
//   accessToken: short-lived, valid expiresIn seconds (900)
//   Set-Cookie: refresh credential, absolute family lifetime 7 days; rotated by POST /auth/refresh
// Response 423 → account locked: 5 fails / 60s, email+phone combined (CP-LOGIN-M02)
```

| Status and code | Meaning |
|---|---|
| 400 `VALIDATION_FAILED` | `identifier` or `password` is missing or malformed. A phone number without `callingCode` is reported on `phone`. |
| 401 `INVALID_CREDENTIALS` | Unknown account, wrong password, disabled account, or a Google-only account. One general message. |
| 403 `ACCOUNT_NOT_ACTIVATED` | Correct password, but still `PENDING_ACTIVATION` (and not locked). No session, and it doesn't count as a failure. |
| 423 `ACCOUNT_LOCKED` | Five wrong passwords within 60 seconds, email and phone together. Locked for 900 seconds from the fifth; tries during the lock don't extend it. |
| 429 `LOGIN_RATE_LIMITED` | More than 20 tries from one source within 60 seconds (the source as the trusted proxy reports it). Checked before the account is looked up, so it never counts as a failure. |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | A service CP needs is down. No session, and no failure counted. |

- 423 and 429 carry `Retry-After` in whole seconds; the frontend counts down from it. After a lock ends, counting
  starts again.
- Register, activate, resend activation and refresh each have their own limit of the same size
  (`429 AUTH_RATE_LIMITED`), so one never uses up another.
- A lock looks like this: `Retry-After: 900` with
  `{ "code": "ACCOUNT_LOCKED", "message": "Try again later", "details": [] }`.

**Example**

```json
// Request (email)
{ "identifier": "liv.parker@example.com", "callingCode": null, "password": "Str0ng!pass" }
```

```json
// Request (phone) — same account, either identifier works
{ "identifier": "912345678", "callingCode": "+84", "password": "Str0ng!pass" }
```

```json
// Response 200
{
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "role": "CUSTOMER"
}
```

### <a id="ep-sso-session"></a>`POST /auth/sso/session`: sign in with Google

**REST** · no sign-in, needs the ticket · **SRS** CP-LOGIN-U01, U02

The frontend calls it when the [Google sign-in](#ep-sso-google) result page has `next=LOGIN`. Gives the same session
as `POST /auth/login`.

**Schema**

```jsonc
// Request
{ "ticket": "string" }                  // one-time ticket from GET /auth/sso/google/callback (next=LOGIN)
// Response 200 → { accessToken, tokenType, expiresIn, role } — same as POST /auth/login
// Response 401 → Error "SSO_TICKET_INVALID" (unknown, already used or older than 10 minutes — sign in with Google again)
// Response 403 → Error "SSO_ACCOUNT_UNAVAILABLE" (disabled/non-SSO account; no session)
// Response 503 → Error "SSO_UNAVAILABLE" (dependency unavailable; no automatic ticket replay)
// Response 404 → Error "SSO_NOT_REGISTERED" (no CP account for this Google account — start a fresh Google flow; the consumed ticket cannot be reused)
```

**Example**

```json
// Request
{ "ticket": "sso_01HQ9AC333" }
```

```json
// Response 200
{
  "accessToken": "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0...", "tokenType": "Bearer", "expiresIn": 900,
  "role": "CUSTOMER"
}
```

### <a id="ep-logout"></a>`POST /auth/logout`: sign out

**REST** · signed-in · bearer token → `204`, no body · **SRS** CP-LOGIN-M03, M04

Ends the current session. The access token stops working (checked in a separate Redis), and because it carries its
session id, the session's refresh token does too. CP first ends the session in the database, then in Auth Redis, and
clears only the matching cookie, with the same attributes it was set with. If one part fails, it answers `503`.

**The access token has expired.** `401 ACCESS_TOKEN_EXPIRED`, sent before the logout ran, allows one refresh and one
more logout, with the new token and a freshly read CSRF cookie.

- Meanwhile the frontend stops reconnecting the live connection, hides protected data, drops requests waiting to be
  repeated and ignores late answers.
- Before CP sends that code, it checks that the token is genuine and belongs to the refresh cookie's session. A
  mismatch → `401 ACCESS_TOKEN_INVALID`, and the cookies stay. An expired token never authorizes a sign-out.
- It stops if the session changes meanwhile, or at a second 401.

**Sign-out not confirmed** (`503`, or no answer): show that it isn't finished and keep protected data hidden.

- The customer can try again with the same token while it is still valid, after a new CSRF call. For a session that
  already ended, this only repeats the clean-up.
- A refresh that surely failed before saving can be tried again by hand; an unclear one needs a fresh sign-in.
- Never report a sign-out that only happened in the browser.

### <a id="ep-refresh"></a>`POST /auth/refresh`: keep the session

**REST** · refresh cookie, no body · **SRS** CP-LOGIN-U01, U02

Gives a new access token and **replaces** the refresh cookie. The old refresh token stops working; using it again ends
the whole session, and CP saves that before it answers 401. Google sessions work the same way: their access token is
CP's own JWE with the identity from Google, the user id and the role.

It checks `Origin` and CSRF and keeps the `XSRF-TOKEN` cookie (or sends its replacement), so no second
`GET /auth/csrf` is needed; read the cookie again before repeating a request.

| Result | What the frontend does |
|---|---|
| 200, same session | Reads the CSRF cookie again. During a sign-out: tries logout once more and keeps protected data hidden. |
| 401, or the session changed | Stops. Never sends an old request under another session. |
| 429 `AUTH_RATE_LIMITED` | The cookie wasn't used, so the session is kept. Never tries again by itself; the customer may, after `Retry-After`. |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | Nothing was saved and the session is unchanged. The customer may try again by hand. |
| 503 `REFRESH_OUTCOME_UNKNOWN`, another 503, or no answer | Unclear. Stops and asks for a fresh sign-in, with protected data hidden. |

In the unclear case the frontend stops restoring in the background and cancels or finishes the open refresh request
before it offers a new sign-in, because a late answer could still set a cookie. A failed logout follows
[Sign-out not confirmed](#ep-logout).

**Schema**

```jsonc
// Request
// No request body; refresh credential comes only from the HttpOnly cookie.
// Response 200 → { accessToken, tokenType, expiresIn, role }   // Set-Cookie rotates the refresh credential; JSON contains no refresh token
// Response 401 → Error "REFRESH_TOKEN_INVALID" (unknown, expired, revoked or already used; an already-used
//                token also ends its login session — log in again)
// Response 400 → Error "MALFORMED_REQUEST" (a request body was sent: refresh uses the cookie only)
// Response 403 → Error "CSRF_INVALID" (no valid CSRF token, or a missing or wrong Origin)
// Response 429 → Error "AUTH_RATE_LIMITED" with Retry-After (session unchanged; the customer may try again after the wait)
// Response 503 → Error "AUTH_DEPENDENCY_UNAVAILABLE" (nothing changed; retry by hand) or "REFRESH_OUTCOME_UNKNOWN"
//                (the outcome is unknown; sign in again, never resend the old cookie)
```

**Example**

```http
POST /auth/refresh
Cookie: __Host-rs-refresh=<opaque-refresh>; XSRF-TOKEN=<csrf>
X-XSRF-TOKEN: <csrf>

```

```json
// Response 200
{ "accessToken": "eyJhbGciOiJkaXIi...", "tokenType": "Bearer", "expiresIn": 900, "role": "CUSTOMER" }
```

---

## 3. Profile

### <a id="ep-profile-get"></a>`GET /customers/me`: own profile

**REST** · signed-in CUSTOMER · **SRS** CP-PROFILE-S01

- The membership tier isn't here: the frontend reads it from [`GET /subscriptions/me`](#ep-subscriptions).
- `birthday` and the passport can't be edited. `passportNumberMasked` shows only the last four characters, the rest as
  `•` (e.g. `•••••1234`), or null when there is none. The full or encrypted passport is never sent.
- Profile data is no-store and isn't copied into tokens, partner data, header data or browser storage.
- A signed-in account without a customer record → `404 NOT_FOUND`, here and on `PUT`.

**Schema**

```jsonc
// Response 200
{
  "customerId": "string",
  "email": "string",
  "phone": { "callingCode": "string", "number": "string" },
  "countryOfResidence": "string",
  "birthday": "date",
  "passportNumberMasked": "string|null",
  "avatarUrl": "string|null"
}
```

**Example**

```json
{
  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
  "email": "liv.parker@example.com",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "birthday": "2001-04-06",
  "passportNumberMasked": null,
  "avatarUrl": "https://cdn.roomscanner.example/avatars/457dc4b2-c157-57ca-8516-15ec868bbb99.jpg"
}
```

### <a id="ep-profile-put"></a>`PUT /customers/me`: edit the profile

**REST** · signed-in CUSTOMER · **SRS** CP-PROFILE-S01

Changes the phone and the country of residence; everything is saved together or not at all. A Google account still
gets no local password. Phone numbers are checked and compared in the same form as at registration (the column name
`phone_e164` doesn't mean that every number worldwide is converted).

**Schema**

```jsonc
// Request — partial update: only phone and countryOfResidence are editable. Empty object is a no-op. Reject null/unknown/non-editable fields with 400 VALIDATION_FAILED (a non-editable field gives issue "not_editable", also a sub-field of phone other than callingCode and number, reported as phone.<name>); duplicate phone is 409 DUPLICATE_PHONE. Commit all changes atomically.
{
  "phone": { "callingCode": "string", "number": "string" }, // optional
  "countryOfResidence": "string"                           // optional
}
// Response 200 → the saved profile (same shape as GET /customers/me)
```

**Example**

```json
// Request
{ "countryOfResidence": "TW" }
```

### <a id="ep-avatar"></a>`POST /customers/me/avatar`: upload an avatar

**REST, `multipart/form-data`** · signed-in CUSTOMER · **SRS** CP-PROFILE-M01

- **Exactly one part** named `file`, with a file name, and no query string; otherwise `400 VALIDATION_FAILED`, issue
  `one_file_required`. Any customer or object key in the request is refused: the signed-in customer is the only owner.
- **JPEG or PNG only** (no WebP, GIF, SVG or animation). The name must end in `.png`, `.jpg` or `.jpeg` and match the
  content; send a real name such as `avatar.jpg`, also for a cropped canvas image. The MIME type must match too; a
  missing or general one is accepted only when the content is really JPEG or PNG.
- **Size:** the file up to 5,242,880 bytes, the request up to 6,291,456; at most 8,192 pixels a side and 16,000,000 in
  all.
- **CP** turns the image upright, crops the centre, resizes it to 256×256 JPEG and removes its metadata.
- **Stored** in private RustFS under a generated key; the key is in the database. `avatarUrl` is a signed link for 15
  minutes that the browser can open, never an internal address or a storage password, and it isn't logged. The new
  image is uploaded before the profile points to it: after a failure the old one stays, and the clean-up never deletes
  an image that is still in use.
- **Frontend:** send plain `FormData` and set no content type. After an unclear result, read the profile again. If an
  image fails to load, read the profile once, then show the fallback until an image loads or the customer tries again.

| Status and code | When |
|---|---|
| 400 `VALIDATION_FAILED` | Wrong shape |
| 413 `FILE_TOO_LARGE` | Too many bytes |
| 415 `UNSUPPORTED_FILE_TYPE` | Wrong type, or name, MIME type and content don't match |
| 422 `INVALID_IMAGE` | Damaged, animated or too many pixels |
| 503 `PROFILE_DEPENDENCY_UNAVAILABLE` | The database or the storage is down, or two uploads are already being processed. Always with `Retry-After: 1`. `GET` and `PUT /customers/me` can answer it too. A change may have been saved, so read the profile before trying again |

**Schema**

```jsonc
// Response 200
{ "avatarUrl": "string" }
```

**Example**

```json
{ "avatarUrl": "https://cdn.roomscanner.example/avatars/457dc4b2-c157-57ca-8516-15ec868bbb99.jpg" }
```

---

## 4. Search and rooms

### <a id="ep-search-rooms"></a>`GET /search` and `GET /providers/{providerId}/rooms`

**REST** · no sign-in · **SRS** CP-SEARCH-S01–S03, M01–M03

CP's backend checks the request, asks PP over Kafka and returns PP's answer. The query parameters and the response are
**the same fields** as in [`catalogue.search`](Team12_API_Contract_External.md#ep-search) and
[`catalogue.provider.get`](Team12_API_Contract_External.md#ep-provider-rooms); the schemas and examples are there.

- **Lists** (`providerTypes`, `roomTypes`, `amenities`) can be joined with commas (`roomTypes=BUNK,DOUBLE`) or
  repeated (`roomTypes=BUNK&roomTypes=DOUBLE`). Empty entries are ignored, so `providerTypes=,` means no filter.
- **PP's order stays:** the frontend never sorts the providers again, so pages never repeat or skip one.
- **No room or guest count:** the customer picks a room first; the numbers go into the order ([7g](#ep-orders)).
- **Limit:** 60 calls a minute per address over `GET /cities`, `GET /search` and the room list, signed in or not.
  Rating statistics and checkout need a signed-in customer.

| Status and code | When |
|---|---|
| 400 `VALIDATION_FAILED` | A blank `cityId`, no `checkIn` or `checkOut`, or a `pageSize` other than 20. Also when PP answers `INVALID_REQUEST` (a past check-in, more than 30 nights, a bad cursor), with PP's field details. |
| 404 `NOT_FOUND` | PP doesn't know the provider, or it has no room on sale. |
| 429 `SEARCH_RATE_LIMITED` | Over the limit; wait `Retry-After`. |
| 502 `PARTNER_UNAVAILABLE` | PP is unavailable or refused CP's login. The customer isn't asked to sign in again. |
| 504 `PARTNER_TIMEOUT` | PP didn't answer within 5 s. |

---

## 5. Premium and events

The exchanges with PP (event suggestions, the Premium discount) are in
[External §5](Team12_API_Contract_External.md#5-events-and-premium-discounts).

### <a id="ep-subscriptions"></a>5a. `POST /subscriptions` and `GET /subscriptions/me`: Premium membership

**REST** · signed-in CUSTOMER · **SRS** CP-SUB-S01, S02

Sells the yearly membership for USD 100. The customer pays on **Stripe's page**, as for a booking
([7b](#ep-payments)); the membership starts only when Stripe confirms the payment to CP's server
([7i](#ep-stripe-webhook)) and ends after a year.

- **Every Premium call checks the paid period on the server.** A token or the frontend's own state never gives
  Premium. The frontend reads `/subscriptions/me` again after Stripe, on reload and after `403 PREMIUM_REQUIRED`.
  `activeTo` is a date, not an exact end time.
- **Expired, with a new purchase waiting** (third example): the last paid dates stay visible, and the current tier
  decides what the customer can open. Compare the saved `subscriptionId` of this account with the returned one; coming
  back from the earlier purchase must not show the new one as its own.

**Schema**

```jsonc
// POST /subscriptions
// Header: Idempotency-Key: <uuid> — required. The browser preserves this purchase key on retry.
//         CP derives a stable Premium payment-attempt key from it and forwards the derived key to Stripe.
//         Reuse the existing purchase and Checkout Session when available.
//         Missing → 400 VALIDATION_FAILED (field Idempotency-Key, issue "required"); not a UUID → issue
//         "invalid_format"; a key another customer already used → issue "already_used" (use a new key).
// Request — no body (the price is fixed: USD 100/year)
// Response 201
{
  "subscriptionId": "string",
  "purchaseStatus": "PENDING_PAYMENT|PAID|FAILED", // PAID or FAILED only when this key's purchase has already finished
  "checkoutUrl": "string|null",          // Stripe's hosted checkout page — send the browser here; null for a finished purchase
  "checkoutExpiresAt": "date-time|null"  // planned closure after 30 minutes. Wait for a confirmed unpaid expiry before reporting FAILED; null for a finished purchase
}
// The same key again on a purchase that has already finished answers 201 with its real status and
// no checkout page: there is nothing to pay. Go to the result page (or read GET /subscriptions/me).
// A customer who is already Premium may buy again: the new year starts when the current one ends.
// Response 409 → Error "PAYMENT_IN_PROGRESS": another purchase of this customer is still PENDING_PAYMENT.
//   - CP has recorded its checkout link: it blocks until the payment result is known (paid, or Stripe confirms the
//     page expired unpaid). A past checkoutExpiresAt alone proves nothing: a late webhook can still report a payment.
//   - CP has recorded no checkout link (for example, Stripe's answer was lost): it blocks for 35 minutes from its
//     creation. After that it is closed as FAILED with failureReason "checkout_not_opened", and the new purchase starts.
//   Read GET /subscriptions/me.
// Resume only with that purchase's original key. If it was lost, show the pending state and offer Check again.
// The original key again: if CP has saved the Stripe page, it gives that page again, at any time while the page is open.
// If CP has saved none, the key can still open one until 3 minutes after the first try. After that it ends the purchase as
// FAILED ("checkout_not_opened"), without a page: nothing was paid, and a new key can start another one at once.
// Response 502 → PAYMENT_GATEWAY_UNAVAILABLE when Checkout cannot be reached or confirmed.
// Recheck GET /subscriptions/me. Retry this same purchase explicitly with the original key only.
// Reconcile any uncertain Session before another purchase. A 502 does not establish payment failure.
// Stripe sends the browser back to {frontend}/premium/result, or to {frontend}/premium/result?cancelled=true when the
// customer leaves Stripe's page. Match lastPurchase.subscriptionId to this account's saved subscriptionId before
// using the result. Missing or mismatched IDs leave this purchase unresolved. See 7b for recovery.
// For a matching PENDING_PAYMENT, use the bounded checks in 7b. The browser returning from Stripe is
// never taken as proof of payment.

// GET /subscriptions/me — Response 200
{
  "membershipTier": "STANDARD|PREMIUM",
  "activeFrom": "date|null",       // last paid period start (UTC date); null only when never Premium
  "activeTo": "date|null",         // last paid period end (UTC date), retained with STANDARD after expiry; after a renewal, the end of the latest paid year
  "pricePaid": {},                  // Money — always { 10000, "USD" } (USD 100/year, CP-SUB-S01); null when not Premium
  "paymentRef": "string|null",       // current paid period only, null when STANDARD
  "lastPurchase": {                 // latest purchase for this customer, null if none
    "subscriptionId": "string",
    "purchaseStatus": "PENDING_PAYMENT|PAID|FAILED",   // PENDING_PAYMENT until Stripe's webhook (7i) settles it
    "failureReason": "string|null"  // exact gateway cause when FAILED; "checkout_not_opened" when CP never recorded a checkout link
  }
}
```

**Example**

```json
// POST /subscriptions · Idempotency-Key: 6f1c2a9e-1b7d-4c3e-9a51-2f0d8c7b4e10 — Response 201
{
  "subscriptionId": "759f8c90-9a4f-5097-8b93-3f89ae106353", "purchaseStatus": "PENDING_PAYMENT",
  "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_b5C6d7E8...", "checkoutExpiresAt": "2026-11-21T09:30:00Z"
}
```

```json
// GET /subscriptions/me — Response 200, after Stripe's webhook confirmed the payment
{
  "membershipTier": "PREMIUM", "activeFrom": "2026-11-21", "activeTo": "2027-11-21",
  "pricePaid": { "amount": 10000, "currency": "USD" }, "paymentRef": "pi_01HQsub01",
  "lastPurchase": { "subscriptionId": "759f8c90-9a4f-5097-8b93-3f89ae106353", "purchaseStatus": "PAID", "failureReason": null }
}
```

```json
// GET /subscriptions/me after the previous period expired and a new Checkout started
{
  "membershipTier": "STANDARD", "activeFrom": "2026-11-21", "activeTo": "2027-11-21",
  "pricePaid": null, "paymentRef": null,
  "lastPurchase": { "subscriptionId": "759f8c90-9a4f-5097-8b93-3f89ae106354", "purchaseStatus": "PENDING_PAYMENT", "failureReason": null }
}
```

### <a id="ep-events"></a>5b. Events, favourites and cities

**REST** · **SRS** CP-EVENT-S01, M01, U03

| Call | Who | What it does |
|---|---|---|
| `GET /admin/events` | admin | Every event that hasn't ended, published **and cancelled**, soonest first (#134, the admin page). Only `cursor`. No `isFavorite`. |
| `POST /admin/events` | admin | Creates an event with its information and location. |
| `PUT /admin/events/{eventId}` | admin | Edits an event or cancels it (`status: "CANCELLED"`). Send the `version` you last read; an old one → `409 VERSION_CONFLICT`. |
| `GET /events` | active Premium | Published events, ongoing and upcoming, by `startsAt`. |
| `GET /events/favorites` | active Premium | All the customer's favourites in every city, by `startsAt`, with cancelled and ended events and their `status`. Only `cursor`; no city or date filter. `isFavorite` is always true. |
| `POST /events/{eventId}/favorite` | active Premium | Saves an **event** (not a city) as a favourite. A second time returns the same favourite. |
| `DELETE /events/{eventId}/favorite` | signed-in CUSTOMER, also without Premium | Removes the customer's own favourite. **204**, also when there is none. Notifications already sent stay. |
| `GET /cities` | no sign-in | CP's copy of PP's [city list](Team12_API_Contract_External.md#ep-pp-cities), sorted by name: 20 cities now. It is kept in CP's own database, and CP fetches PP's list over Kafka each time the backend starts. Used by the search and to pick an event's city; the same ids go to PP. |

- **Events are never deleted**, only cancelled, so favourites and sent notifications keep their event. A new
  `startsAt` moves the favourites' notification.
- **Which events `GET /events` shows:** those with `endsAt` later than `from` (left out: the server's time now). An
  event from 09:00 to 11:00 UTC is there at 10:00 and gone at exactly 11:00.
- **Pages** hold 20 events, and `total` is always `null`. A `cursor` CP didn't make → `400 VALIDATION_FAILED`; a
  `from` that isn't an instant → `400 MALFORMED_REQUEST`.
- **Favouriting:** an unknown or cancelled event → `404 EVENT_NOT_FOUND`, and nothing is saved. An ongoing event gets
  `notifyAt` now. An event that ended but is still published can be saved, with `notifyAt` now, but no suggestion is
  sent.
- Without Premium → `403 PREMIUM_REQUIRED`.

**Schema**

```jsonc
// POST /admin/events — Request
{
  "name": "string",                 // required · at most 200 characters
  "cityId": "string",               // required · from GET /cities; same id PP uses, e.g. "VN-VTR"
  "location": "string",              // required · venue / address within the city, at most 300 characters
  "startsAt": "date-time",          // required · ISO-8601 UTC
  "endsAt": "date-time",            // required · ISO-8601 UTC, after startsAt — tells CP when an event is ongoing (CP-EVENT-U03)
  "description": "string|null"       // optional · at most 4000 characters; left out = saved as empty text
}
// Response 201 → Event (status "PUBLISHED", version 1)
// Response 400 → Error "VALIDATION_FAILED", naming the field: issue "required" (missing or blank), "too_long",
//   "unknown_city" (a cityId CP doesn't know), "must_be_after_startsAt" (endsAt not after startsAt)

// PUT /admin/events/{eventId} — Request · send only the fields being changed, plus version
{
  "version": "integer",              // required · the version you last read (optimistic lock)
  "name": "string",
  "cityId": "string",
  "location": "string",
  "startsAt": "date-time",
  "endsAt": "date-time",
  "description": "string",
  "status": "PUBLISHED|CANCELLED"    // CANCELLED = cancel the event
}
// Response 200 → Event (version + 1) · Response 409 → Error "VERSION_CONFLICT"
// Response 400 → Error "VALIDATION_FAILED" as for POST, plus a missing version (issue "required")
// Response 403 → Error "FORBIDDEN" (not an admin) · Response 404 → Error "EVENT_NOT_FOUND" (no such event)

// Event — returned by the admin calls and listed by GET /events
{
  "eventId": "string",
  "version": "integer",              // increases on every edit
  "name": "string",
  "cityId": "string",
  "timeZone": "string",             // IANA zone of the city
  "location": "string",
  "startsAt": "date-time",
  "endsAt": "date-time",
  "description": "string",
  "status": "PUBLISHED|CANCELLED",
  "isFavorite": "boolean"           // only in GET /events and GET /events/favorites (true there) — has the caller favorited it; left out of the admin responses
}

// GET /admin/events — Response 200 → Page of Event: every event with endsAt later than now, also CANCELLED, by startsAt
// (20 a page, total null, optional cursor). Response 403 → Error "FORBIDDEN" (not an admin)

// GET /events — Response 200 → Page of Event (published only)
// Optional cityId, from (ISO-8601 instant) and cursor. Omit from to use server time.
// GET /events/favorites — same response shape, optional cursor only
// Response 403 → Error "PREMIUM_REQUIRED"

// POST /events/{eventId}/favorite — no body · Response 201 (200 when already favorited)
{
  "favoriteId": "string",
  "eventId": "string",
  "favoritedAt": "date-time",
  "notifyAt": "date-time"           // when the suggestion notification is due: now if the event is ongoing or
                                     // the 2-month mark has passed, else 00:00 city time on
                                     // (start date − 2 calendar months − 1 day) (CP-EVENT-U03)
}
// Response 403 → Error "PREMIUM_REQUIRED"
// Response 404 → Error "EVENT_NOT_FOUND" for an unknown or cancelled event

// DELETE /events/{eventId}/favorite — Response 204

// GET /cities — Response 200
{ "cities": [ { "cityId": "string", "name": "string", "countryCode": "AU|VN", "timeZone": "string" } ] }
```

**Example**

```json
// POST /admin/events — Request
{
  "name": "Hùng King's Temple Festival", "cityId": "VN-VTR",
  "location": "Hùng Temple, Phú Thọ",
  "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings."
}
```

```json
// Response 201
{
  "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "version": 1, "name": "Hùng King's Temple Festival",
  "cityId": "VN-VTR", "timeZone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ",
  "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
  "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED"
}
```

`startsAt` 2027-04-11T17:00Z is 12 April 00:00 in Vietnam, as in the SRS example.

```json
// PUT /admin/events/2bff4741-5548-5c50-8846-5fd48e114218 — Request (move the location; version 1 was last read)
{ "version": 1, "location": "Hùng Temple, Phú Thọ (main gate)" }
```

```json
// GET /events?cityId=VN-VTR — Response 200
{
  "items": [
    { "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "version": 2, "name": "Hùng King's Temple Festival",
      "cityId": "VN-VTR", "timeZone": "Asia/Ho_Chi_Minh", "location": "Hùng Temple, Phú Thọ (main gate)",
      "startsAt": "2027-04-11T17:00:00Z", "endsAt": "2027-04-14T17:00:00Z",
      "description": "Annual commemoration of the Hùng Kings.", "status": "PUBLISHED", "isFavorite": false }
  ],
  "nextCursor": null, "total": null
}
```

```json
// POST /events/2bff4741-5548-5c50-8846-5fd48e114218/favorite — Response 201 (favorited on 20 Jan; the event is more than
// 2 months away; it starts 12 Apr, so the notification is due at 00:00 Hồ Chí Minh time on 11 Feb)
{
  "favoriteId": "6859f622-f58c-516c-8bcb-deb1aa3f8e46", "eventId": "2bff4741-5548-5c50-8846-5fd48e114218",
  "favoritedAt": "2027-01-20T08:30:00Z", "notifyAt": "2027-02-10T17:00:00Z"
}
```

```json
// GET /cities — Response 200
{
  "cities": [
    { "cityId": "VN-HCM", "name": "Ho Chi Minh City", "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "VN-VTR", "name": "Viet Tri",         "countryCode": "VN", "timeZone": "Asia/Ho_Chi_Minh" },
    { "cityId": "AU-SYD", "name": "Sydney",           "countryCode": "AU", "timeZone": "Australia/Sydney" },
    { "cityId": "AU-MEL", "name": "Melbourne",        "countryCode": "AU", "timeZone": "Australia/Melbourne" }
  ]
}
```

---

## 6. Reviews

CP owns the reviews. The statistics for PP and the check whether a customer may review are in
[External §6](Team12_API_Contract_External.md#6-reviews-and-ratings), with the 18
[feedback codes](Team12_API_Contract_External.md#feedback-catalogue).

### <a id="ep-reviews"></a>6a. `POST`, `GET`, `PUT` and `DELETE /reviews`: the customer's reviews

**REST** · signed-in CUSTOMER, own reviews only · **SRS** CP-RATING-S01–S04, M01, M02

**Writing a review** is possible from the first day of the stay. CP checks the fields, then asks PP about the
`bookingRef` and the signed-in customer ([6c](Team12_API_Contract_External.md#ep-review-eligibility)), ignoring
replies that don't belong to the question and keeping the first deadline.

| Result | Answer |
|---|---|
| A field is missing or wrong | `400 VALIDATION_FAILED`, before PP is asked |
| PP doesn't answer in time | `504 PARTNER_TIMEOUT` |
| PP says `NOT_FOUND` for the booking | `404 NOT_FOUND`, general message |
| PP can't be reached, sends another error, or its answer is incomplete or doesn't fit | `502 REVIEW_ELIGIBILITY_UNAVAILABLE`. PP's raw answer is never shown, and the customer isn't asked to sign in again. |
| A complete "not eligible" | `403 REVIEW_NOT_ELIGIBLE` on `bookingRef`, issue `STAY_NOT_STARTED`, `BOOKING_CANCELLED`, `NOT_CONFIRMED` or `NOT_OWNER`, general message |
| "Eligible", but for another provider than the frontend sent | `400 VALIDATION_FAILED` on `providerId`, issue `booking_provider_mismatch`, without the right id |

**What CP checks in PP's answer** (anything missing or different → `502`):

- **Always:** `bookingRef` is the one asked about, `customerId` is the signed-in customer, `providerId` is a valid
  provider of PP, and all other fields of 6c are there.
- **"Eligible":** it also matches CP's own confirmed booking (owner, provider, check-in date, property time zone), and
  both `checkedAt` and CP's own clock have reached the first stay day.
- **"Not eligible":** `reason` is one of the four above, and `STAY_NOT_STARTED` fits the dates.

Only after a valid "eligible" CP saves the review, with **PP's** provider id (it decides the shard) and PP's answer as
evidence. A refused request never saves a review or changes statistics.

**Editing and deleting.** CP looks up the customer's active review first. An unknown, archived or someone else's
review → `404 REVIEW_NOT_FOUND`. Only an old `version` of the customer's own active review → `409 VERSION_CONFLICT`.
Deleting moves the review to the archive.

**Schema**

```jsonc
// POST /reviews — Request · a field that isn't listed here → 400 VALIDATION_FAILED
{
  "providerId": "string",           // UUID with hyphens
  "bookingRef": "string",           // at most 64 characters, no line breaks or tabs; CP asks PP to verify this stay for the signed-in customer
  "overall": "integer",              // 1..5, entered independently, no presets (CP-RATING-S02)
  "comment": "string|null",          // optional, <= 1000 words (CP-RATING-S03)
  "subcategories": {                 // M: CP-RATING-M01/M02
    "service":      { "stars": "integer", "feedbackOptions": ["string"] }, // all three required; stars 1..5; 0–2 codes from the matching star group
                                     // (feedback catalogue). A code from another star group → 400 VALIDATION_FAILED
    "friendliness": { "stars": "integer", "feedbackOptions": ["string"] },
    "room":         { "stars": "integer", "feedbackOptions": ["string"] }
  }
}
// Response 201 → Review (version 1)
// Response 400 → Error "VALIDATION_FAILED" if providerId differs from the eligible booking's provider
// Response 403 → Error "REVIEW_NOT_ELIGIBLE" with the bookingRef issue shown above
// Response 404 → Error "NOT_FOUND" for an unknown booking
// Response 409 → Error "REVIEW_EXISTS" (one active review per booking)
// Response 502 → Error "REVIEW_ELIGIBILITY_UNAVAILABLE" · 504 → "PARTNER_TIMEOUT" when PP's check fails or doesn't answer in 5 s

// PUT /reviews/{reviewId} — Request · own review only; send version plus at least one field to change (else 400)
{
  "version": "integer",              // required · the version you last read
  "overall": "integer",
  "comment": "string|null",          // null removes the comment; left out, it stays
  "subcategories": {}                // same shape as POST; when sent, all three subcategories are replaced
}
// Response 200 → Review (version + 1) · 409 → Error "VERSION_CONFLICT" (edited elsewhere — reload and retry)

// PUT and DELETE → 404 REVIEW_NOT_FOUND when the caller has no active review with this ID
// DELETE /reviews/{reviewId} — own review only · Response 204
// The review moves to the archive: it leaves GET /reviews/me and the rating statistics (CP-RATING-S04)

// GET /reviews/me?cursor= — Response 200 → Page of Review (active reviews only), newest first, 20 a page; total is always null
// Response 400 → Error "INVALID_CURSOR": not a cursor of this customer, or older than 15 minutes. Start again from the first page.

// All four calls → 503 "REVIEW_READ_UNAVAILABLE" when CP can't reach the database that holds the review. Never shown as an
// empty list. After a write, read GET /reviews/me before trying again: the change may already be saved.

// Review
{
  "reviewId": "string",
  "version": "integer",              // increases on every edit
  "providerId": "string",
  "bookingRef": "string",
  "overall": "integer",
  "comment": "string|null",
  "subcategories": {
    "service":      { "stars": "integer", "feedbackOptions": ["string"] },
    "friendliness": { "stars": "integer", "feedbackOptions": ["string"] },
    "room":         { "stars": "integer", "feedbackOptions": ["string"] }
  },
  "createdAt": "date-time",
  "updatedAt": "date-time"
}
```

**Example**

```json
// POST /reviews — Request
{
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "17-3f9a0b27c4e1",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
    "friendliness": { "stars": 5, "feedbackOptions": [] },
    "room":         { "stars": 4, "feedbackOptions": ["ROOM_HIGH_1"] }
  }
}
```

```json
// Response 201
{
  "reviewId": "be5befb8-9cda-5131-8b0a-3a8dbce296bd", "version": 1, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "17-3f9a0b27c4e1",
  "overall": 4, "comment": "Great stay, clean rooms by the river.",
  "subcategories": {
    "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
    "friendliness": { "stars": 5, "feedbackOptions": [] },
    "room":         { "stars": 4, "feedbackOptions": ["ROOM_HIGH_1"] }
  },
  "createdAt": "2027-04-13T10:00:00Z", "updatedAt": "2027-04-13T10:00:00Z"
}
```

```json
// PUT /reviews/be5befb8-9cda-5131-8b0a-3a8dbce296bd — Request (raise Overall; version 1 was last read)
{ "version": 1, "overall": 5, "comment": "Great stay, clean rooms by the river. Lovely breakfast too." }
```

```json
// PUT — Response 409 (someone saved a newer version first)
{ "code": "VERSION_CONFLICT", "message": "This review was changed elsewhere. Reload it and try again.", "details": [] }
```

```json
// GET /reviews/me — Response 200
{
  "items": [
    { "reviewId": "be5befb8-9cda-5131-8b0a-3a8dbce296bd", "version": 2, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "bookingRef": "17-3f9a0b27c4e1",
      "overall": 5, "comment": "Great stay, clean rooms by the river. Lovely breakfast too.",
      "subcategories": {
        "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
        "friendliness": { "stars": 5, "feedbackOptions": [] },
        "room":         { "stars": 4, "feedbackOptions": ["ROOM_HIGH_1"] }
      },
      "createdAt": "2027-04-13T10:00:00Z", "updatedAt": "2027-04-14T08:12:00Z" }
  ],
  "nextCursor": null, "total": null
}
```

The stay hasn't started yet (`403`):

```json
{
  "code": "REVIEW_NOT_ELIGIBLE",
  "message": "This booking cannot be reviewed.",
  "details": [{ "field": "bookingRef", "issue": "STAY_NOT_STARTED" }]
}
```

### <a id="ep-provider-rating"></a>`GET /providers/{providerId}/rating-stats`: ratings on the provider page

**REST** · signed-in CUSTOMER · **SRS** CP-RATING-M03, U02

Shows a provider's ratings and newest comments. CP reads its own data; PP isn't asked, and PP gets the same statistics
over Kafka ([6b](Team12_API_Contract_External.md#ep-rating-stats)).

- **Same response, rules and errors as 6b for one provider,** with the optional query parameters `scope`,
  `commentsLimit` (1–20, default 20) and `commentsCursor`. The schema and the full example are there. Here `scope` is a
  list with commas (`scope=OVERALL,ROOM`).
- **Status codes:** `INVALID_PROVIDER_ID`, `INVALID_SCOPE`, `INVALID_COMMENTS_LIMIT` and `INVALID_CURSOR` come with
  `400`, `COMMENTS_CHANGED` with `409`.
- Guests can search and see rooms, with a sign-in prompt instead of the ratings; the frontend doesn't make this call
  before sign-in.
- **How CP reads it:** one read-only snapshot of the provider's shard. It reads `statistics_version`, then looks in
  Cache Redis (`rating:{provider_id}:{statistics_version}`, 60 s), and reads the comments and anything missing from
  the same snapshot. Archived reviews don't count.
- **When something is down:** without Redis, CP calculates on the shard. If the shard is down or its data can't be
  trusted → `503 REVIEW_READ_UNAVAILABLE`, even if an older result is in the cache. Details:
  [rating read plan](../plans/review/36-rating-read-plan.md).
- The response stays as agreed with PP. If the page needs more per review, that becomes a separate internal endpoint.

---

## 7. Booking and payment

The steps with PP (quote, booking, cancellation, outcomes) are in
[External §7](Team12_API_Contract_External.md#7-booking-and-payment).

1. `POST /orders` (7g): CP gets the quote from PP and saves a draft order.
2. `POST /payments` (7b): the customer pays on Stripe's page.
3. `POST /webhooks/stripe` (7i): Stripe confirms the payment, and CP sends the booking to PP.
4. `GET /orders/{orderId}` (7j) shows the result, `GET /bookings/me` (7f) lists the bookings.
5. `POST /orders/{orderId}/cancel` (7h): CP asks PP to cancel.

### <a id="ep-bookings-me"></a>7f. `GET /bookings/me`: my bookings

**REST** · signed-in CUSTOMER · **SRS** CP-BOOK-S02

Lists the bookings in three groups. Orders without a confirmed payment are never listed.

| Group | Order |
|---|---|
| Pending & Active | check-in, soonest first |
| Not Reviewed | check-out, latest first |
| Past | check-out, latest first |

**Schema**

```jsonc
// GET /bookings/me — Response 200
{
  "pendingActive": [],   // BookingSummary — paid and before the final booking date (check-out), incl. awaiting approval
  "notReviewed":   [],   // BookingSummary — confirmed, stay has started, no active review yet
  "past":           []    // BookingSummary — reviewed and after the final booking date; cancelled/rejected orders, and ones never confirmed before check-out
}
// A booking can appear in both pendingActive and notReviewed (during the stay, before a review is written).
// reviewId=null alone never proves review eligibility; a missing bookingRef cannot be used to create a review.
// Response 503 → Error "REVIEW_READ_UNAVAILABLE": the customer has a stay that already started, and CP can't read its
// review data. It is never shown as "not reviewed"

// BookingSummary
{
  "orderId": "string",
  "bookingRef": "string|null",          // null while PP has not answered yet, or when PP rejected the order
  "providerId": "string",
  "providerName": "string",             // copy taken at order time
  "roomName": "string",
  "checkIn": "date",
  "checkOut": "date",
  "quantity": "integer",
  "total": {},                           // Money charged
  "status": "AWAITING_PP|PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
  "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
  "cancellationStatus": "REQUESTED|REJECTED|null",  // the latest cancellation (7h); REJECTED = PP refused it, the booking keeps its status
  "reviewId": "string|null"             // current active review id; null after archive or when none exists
}
```

**Example**

```json
// Response 200
{
  "pendingActive": [
    { "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "17-3f9a0b27c4e1", "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512",
      "providerName": "Saigon Garden Homestay", "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14",
      "quantity": 1, "total": { "amount": 12600, "currency": "USD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": null }
  ],
  "notReviewed": [
    { "orderId": "8bb8dc82-b28e-57f5-a404-5649c49e05d2", "bookingRef": "05-2b7e6a1c3d03", "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428",
      "providerName": "Muong Thanh Hotel", "roomName": "Superior Double", "checkIn": "2027-01-01", "checkOut": "2027-01-03",
      "quantity": 1, "total": { "amount": 9200, "currency": "USD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": null }
  ],
  "past": [
    { "orderId": "c221b465-43c1-5abc-b51b-a3ea34a880e4", "bookingRef": "12-8c1d4e2f9a01", "providerId": "09276ace-c4b5-50f0-8028-9d84632def01",
      "providerName": "Bondi Beach House", "roomName": "Ocean Double", "checkIn": "2026-09-01", "checkOut": "2026-09-04",
      "quantity": 1, "total": { "amount": 36900, "currency": "USD" }, "status": "CONFIRMED",
      "returnPayoutStatus": null, "cancellationStatus": null, "reviewId": "c6aca201-f062-5112-9449-25527205f296" }
  ]
}
```

### <a id="ep-orders"></a>7g. `POST /orders`: quote and draft order

**REST** · signed-in CUSTOMER · **SRS** CP-BOOK-S01, S02, CP-MONEY-M01 / PP-DISCOUNT-S02

CP asks PP for the quote ([7a](Team12_API_Contract_External.md#ep-booking-quote), up to 5 s) and saves it in its own
**draft order**, so the customer sees the exact price before paying. A draft reserves no rooms.

- The customer and the membership tier come from the access token and the Premium module, never from the request.
- **`guestName`** is the person who checks in, often but not always the customer. CP sends it to PP with the booking
  (7c), where the receptionist sees it and searches by it. To change it, the customer requests a new order.
- **`cityId`** only tells CP where to look first. PP's quote has no names, so CP reads the hotel, the room and the pictures
  from PP's search and room list (7a). Without `cityId`, or with a wrong one, CP tries its cities in the quote's time zone
  one by one, which takes longer. A wrong one is never refused.
- **After `expiresAt`** the frontend stops offering payment and reads the order ([7j](#ep-order-get)). An expired
  draft can still have a payment under way; if that succeeds, the order goes on to the booking (7c) and its outcome
  (7e).
- **A new order** is offered only when CP confirms that no payment was started or that it failed, with no payment
  request still unclear.
- **Words:** the frontend's "booking draft" is this order (`orderId`, total, `expiresAt`). Its "booking order" is the
  booking that CP sends to PP after the payment (7c).

**Schema**

```jsonc
// POST /orders — Request · every field is required, except cityId
{
  "providerId": "string",              // not blank; from the search result; CP passes it to PP in the quote (7a)
  "roomId": "string",                  // not blank
  "checkIn": "date",
  "checkOut": "date",                  // after checkIn
  "quantity": "integer",               // >= 1, and quantity <= adults + children (CP-BOOK-S02)
  "adults": "integer",                 // >= 1
  "children": "integer",               // >= 0
  "guestName": "string",               // not blank, at most 100 characters, with at least one letter and on one line;
                                       // saved without the spaces around it
  "cityId": "string"                   // optional: the city of the customer's search
}
// Response 201 — Order
{
  "orderId": "string",                 // CP-minted; PP stores it as cpOrderId
  "status": "DRAFT",
  "providerId": "string",
  "providerName": "string",            // copy taken at order time
  "roomId": "string",
  "roomName": "string",                // copy taken at order time
  "checkIn": "date",
  "checkOut": "date",
  "nights": "integer",
  "quantity": "integer",
  "adults": "integer",
  "children": "integer",
  "timeZone": "string",                // the property's IANA zone, from the quote — used for the cancellation window
  "membershipAtQuote": "STANDARD|PREMIUM",
  "price": {
    "subtotal": {},                    // Money
    "discount": {},                    // Money — the Premium package PP applied; 0 otherwise
    "total": {}                        // Money — exactly what 7b charges
  },
  "expiresAt": "date-time"             // pay before this time (a quote is valid 15 minutes)
}
// Response 400 → Error "VALIDATION_FAILED" (e.g. quantity > adults + children, checkOut not after checkIn)
// Response 400 → Error "VALIDATION_FAILED" when a rule above is broken (details name the field: checkOut, quantity, …),
//   and also when PP answers INVALID_REQUEST (one code for "fix your input", as in §4)
// Response 404 → Error "NOT_FOUND" (PP doesn't know the provider or room)
// Response 409 → Error "INSUFFICIENT_AVAILABILITY" (from PP's quote)
// Response 502 → Error "PARTNER_UNAVAILABLE" (PP unavailable, or a quote CP can't safely save: for another provider or
//   room, missing or mixed amounts, a total that isn't subtotal − discount, an unknown currency or time zone, a quote id
//   already used, a discount for a Standard customer, missing room names, other nights than asked, fewer rooms than asked,
//   an expiry that has already passed, a total of 0 or less). Nothing is saved; try again.
// Response 504 → Error "PARTNER_TIMEOUT" (PP did not answer in time; no order was created — try again)
```

**Example**

```json
// Request
{ "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1, "adults": 2, "children": 0, "guestName": "Trần Thị Lan", "cityId": "VN-HCM" }
```

```json
// Response 201 (Premium customer; PP applied the 10% package — same quote as the 7a example)
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "status": "DRAFT",
  "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Saigon Garden Homestay",
  "roomId": "5b1e7c2a-3d4f-4a6b-9c8d-0e1f2a3b4c5d", "roomName": "Deluxe Twin",
  "checkIn": "2027-04-12", "checkOut": "2027-04-14", "nights": 2,
  "quantity": 1, "adults": 2, "children": 0,
  "timeZone": "Asia/Ho_Chi_Minh", "membershipAtQuote": "PREMIUM",
  "price": {
    "subtotal": { "amount": 14000, "currency": "USD" },
    "discount": { "amount": 1400, "currency": "USD" },
    "total":    { "amount": 12600, "currency": "USD" }
  },
  "expiresAt": "2027-03-05T04:05:00Z"
}
```

### <a id="ep-payments"></a>7b. `POST /payments`: pay for the order

**REST** · signed-in CUSTOMER · CP → Stripe · **SRS** CP-MONEY-S01, M01 / PP-MONEY-M01

Opens **Stripe's own checkout page** for the order; card details go only to Stripe. The booking is sent to PP **only
after** the payment succeeded, and a failure shows Stripe's exact reason. PP isn't called here; it gets the
`paymentRef` with the booking.

**How a payment runs**

1. The frontend calls `POST /payments` and sends the browser to `checkoutUrl`.
2. The customer pays on Stripe's page. After a declined card they can try another one there; CP keeps the last reason.
3. Stripe sends the browser back to `{frontend}/payment/result?orderId=…`, with `&cancelled=true` when the customer
   left the page. **This is never proof of a payment.**
4. Stripe's webhook ([7i](#ep-stripe-webhook)) decides: `SUCCEEDED`, and CP sends the booking by itself, or `FAILED`
   when the page closes unpaid. If the webhook doesn't come, CP asks Stripe.
5. CP closes the page at the order's `expiresAt` (15 minutes). A payment can still arrive at that moment, so CP
   confirms the result separately. PP compares `paidAt` with the quote's deadline: too late means `QUOTE_EXPIRED` and
   a return payout.
6. To close the page and to give the same page to a retry, CP keeps its id and end time with the payment attempt
   (`checkout_session_id`, `checkout_expires_at`).
7. Stripe's page shows the order's own amount and currency; Stripe's currency conversion is off.

**The result page**

- After a normal return, while `paymentStatus` is `PENDING`, it reads [`GET /orders/{orderId}`](#ep-order-get) every
  **2 seconds** for the first 30 seconds, then every **5 seconds**, for at most **2 minutes**. It stops at `SUCCEEDED`
  or `FAILED`. The webhook usually comes within seconds.
- After 2 minutes it says that the payment is still being confirmed, with a **Check again** button. If a webhook got
  lost, the result can take until just after `checkoutExpiresAt`; a paid booking then also shows in
  `GET /bookings/me`.
- In a hidden tab it pauses, and asks once when the tab is shown again.
- **After `cancelled=true`:** restore the session, read the order once, and show what the order says, even if it
  contradicts the redirect. Never start another payment automatically.

| The order says | The customer sees |
|---|---|
| `SUCCEEDED` | Payment received, with the booking status and any payout shown separately. |
| `PENDING` | Payment still being checked, with **Check again** for this order. |
| `FAILED` or `NOT_STARTED`, but another payment request is still unclear | Still checking this order. No new payment. |
| `FAILED`, nothing unclear | The reason. A retry only while the order can still be paid. |
| `NOT_STARTED`, nothing unclear | No payment was started. Back to checkout only while the quote is valid. |
| No reliable answer | Not confirmed yet. Restore access or read again before offering payment. |

**Back to payment.** Sending the original order and `Idempotency-Key` again reopens the same page while the order can
be paid. Another key gets `409 PAYMENT_IN_PROGRESS` while the page is open. If the key is lost, don't make a new one
to continue that payment. A new key needs a confirmed `FAILED`, no unclear request and an order that can still be
paid.

**The quote ran out.** Stop offering payment and read the order first. A passed deadline or `409 ORDER_EXPIRED` alone
doesn't mean that the payment failed. While it is pending or unclear, keep checking as above. If it succeeded, show
that order with any refusal or return payout. Offer a new order only under the rule in [7g](#ep-orders).

**Premium (5a)** follows the same rules with `GET /subscriptions/me`, also after `cancelled=true`:

- Use `lastPurchase.purchaseStatus` only when `lastPurchase.subscriptionId` is the one saved for this account. A
  missing or different id leaves the purchase open; a later purchase says nothing about it.
- A matching `PAID` confirms the purchase; what the customer can open comes from `membershipTier`.
- Use the original key only to continue that purchase. If it is lost, check the status and don't make a new one. Don't
  start another purchase while the result is unclear.
- Premium has no quote deadline.

**Schema**

```jsonc
// POST /payments — Request
// Header: Idempotency-Key: <uuid> — required; one key per payment attempt, forwarded to Stripe. A retry with the same
//         key reuses the same attempt and existing Session when available.
//         After failure, use a new key only if no creation request is unresolved and the order remains payable.
{
  "orderId": "string"               // CP checkout order holding the quote (7a)
}                                    // amount = the quote total, read server-side, never from the client
// Response 201
{
  "orderId": "string",
  "paymentStatus": "PENDING|FAILED", // PENDING: the result comes later (7i); read it with GET /orders/{orderId} (7j).
                                     // FAILED only when this key's attempt has already failed
  "amount": {},                      // Money to be charged = the quote total
  "checkoutUrl": "string|null",     // Stripe's hosted checkout page — send the browser here; null when FAILED
  "checkoutExpiresAt": "date-time|null" // planned CP closure deadline = order expiresAt. Verify actual closure separately; null when FAILED
}
// The same key again on an attempt that has already failed answers 201 with "FAILED" and no checkout page (as 5a does):
// go to the result page. To pay again, use a new key under the rule above.
// Response 400 → VALIDATION_FAILED, field Idempotency-Key: missing → issue "required"; not a UUID → "invalid_format";
//   already used for another order or purchase → "already_used" (use a new key)
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "ORDER_EXPIRED" (quote deadline passed, or the order's total isn't in USD). Check the existing order and attempt as above.
// Response 409 → Error "ALREADY_PAID" (the order already has a successful payment)
// Response 409 → Error "PAYMENT_IN_PROGRESS" (an attempt with another key is still open — resend that key to get its page back)
// Response 502 → PAYMENT_GATEWAY_UNAVAILABLE when Checkout cannot be reached or confirmed.
// Recheck GET /orders/{orderId}. Retry the same payable attempt explicitly with the original key and order.
// Resolve any uncertain Session first. A 502 alone never proves failure or authorizes a fresh charge.
```

**Example**

```json
// Request  ·  Idempotency-Key: 0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e
{ "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae" }
```

```json
// Response 201
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "paymentStatus": "PENDING",
  "amount": { "amount": 12600, "currency": "USD" },
  "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_a1B2c3D4...",
  "checkoutExpiresAt": "2027-03-05T04:05:00Z"
}
```

The final result (`SUCCEEDED`, or `FAILED` with the exact reason, e.g. `"card_declined: insufficient_funds"`) is in
[`GET /orders/{orderId}`](#ep-order-get).

### <a id="ep-order-cancel"></a>7h. `POST /orders/{orderId}/cancel`: cancel a booking

**REST** · signed-in CUSTOMER · **SRS** CP-MONEY-M02, M03 / PP-MONEY-M02, M03, PP-BOOK-S02

The frontend only needs CP's `orderId`. CP checks the rules, answers `202`, and sends
[`booking.cancel`](Team12_API_Contract_External.md#ep-booking-cancel) to PP. The result shows in 7f and as a
[notification](#9-notifications).

**CP checks first:**

- the order belongs to the customer;
- PP accepted it (it has a `bookingRef`) and it is `PENDING_APPROVAL` or `CONFIRMED`;
- the first stay day hasn't started in the property's time zone;
- no other cancellation is open for it.

**PP can still refuse** (`CANCELLATION_CLOSED`, when the request arrives just after midnight). The booking then keeps
its status, and the customer sees `cancellationStatus: "REJECTED"` and a notification. That notification has its own
identity (`CANCEL_REFUSED:{commandId}`), because a refusal has no new booking version; it never reuses
`BOOKING:{orderId}:{version}`.

| Latest cancel command | `cancellationStatus` | Booking status |
|---|---|---|
| none | `null` | unchanged |
| `QUEUED`, `SENT` or `UNKNOWN` (waiting for PP) | `REQUESTED` | unchanged |
| `REJECTED` (PP refused) | `REJECTED` | unchanged |
| `ACCEPTED` | `null` | `CANCELLED` (from PP) |

In the seed data, B11 was cancelled by the customer and B12 by the receptionist (no cancel command). Both show
`CANCELLED` with `cancellationStatus: null`.

**Schema**

```jsonc
// POST /orders/{orderId}/cancel — Request  ·  orderId is in the path
{ "reason": "string|null" }            // optional note, at most 500 characters, passed to PP; the whole body may be left out
// Response 202
{
  "orderId": "string",
  "bookingRef": "string",
  "cancellationStatus": "REQUESTED"    // the booking keeps its status until PP replies; the result shows in 7f and §9
}
// Response 400 → Error "VALIDATION_FAILED" (the reason is longer than 500 characters)
// Response 404 → Error "ORDER_NOT_FOUND" (no such order for this customer)
// Response 409 → Error "NOT_CANCELLABLE" (not accepted by PP yet, already cancelled or rejected, or a cancellation is already open)
// Response 409 → Error "CANCELLATION_WINDOW_CLOSED" (the first stay day has started in the property's time zone)
```

**Example**

```json
// POST /orders/89105267-fc78-5eed-98e4-85e09ed719ae/cancel — Request
{ "reason": "Change of plans" }
```

```json
// Response 202
{ "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "17-3f9a0b27c4e1", "cancellationStatus": "REQUESTED" }
```

### <a id="ep-stripe-webhook"></a>7i. `POST /webhooks/stripe`: payment results

**REST** · Stripe → CP, checked by the `Stripe-Signature` header (no bearer token) · **SRS** CP-MONEY-M01, CP-SUB-S01

Stripe reports the result of a checkout page from 7b or 5a. A final result comes **only from Stripe**. CP applies each
event once, by its event id, and never charges again.

| Event | What CP does |
|---|---|
| `checkout.session.completed` with `payment_status = "paid"` | The attempt is `SUCCEEDED`, and `paymentRef` is the PaymentIntent id. `paidAt` (7c) is the time of the charge, not of the event. A booking is sent to PP; a Premium purchase becomes `PAID` and the membership starts. |
| `payment_intent.payment_failed` | CP keeps the reason as `failureReason`. The attempt stays `PENDING`, because the customer can try another card. For a lost, stolen or fraud decline CP keeps only `card_declined`, as Stripe advises. |
| `checkout.session.expired` | The attempt is `FAILED`, with the last reason or `checkout_expired`. A Premium purchase becomes `FAILED`. No booking is sent. |
| `metadata.system` is `pp` (PP's own payments, in the shared Stripe account), an unknown payment, or any other event | `200`, nothing changes. |
| The signature is missing, wrong or too old | `400`, nothing changes. |
| CP can't save the result | `5xx`, nothing is saved, and Stripe sends it again. |

**If the webhook doesn't come,** CP asks Stripe for the page's state and applies the answer by the same rules: when
the page's time is up (`checkoutExpiresAt`, checked every minute), and when the customer sends the same
`Idempotency-Key` again. A webhook after that changes nothing.

**On your own computer** Stripe can't reach `localhost`: run
`stripe listen --forward-to localhost:<port>/webhooks/stripe` and use the signing secret it prints.

**Schema** (the fields CP uses or sets, with Stripe's names). For a paid page CP also asks Stripe for the page itself, and
takes the amount, the currency and the time of the charge from that answer.

```jsonc
// POST /webhooks/stripe — Request (Stripe's event format)
// Header: Stripe-Signature: t=…,v1=… — verified with the webhook signing secret; otherwise 400 INVALID_SIGNATURE and nothing changes
{
  "id": "string",                      // Stripe event id — an event already applied is acknowledged and ignored
  "type": "checkout.session.completed|checkout.session.expired|payment_intent.payment_failed",
  "data": {
    "object": {                        // a Checkout Session for checkout.session.*, a PaymentIntent for payment_intent.*
      "id": "string",                  // the session id (cs_…) or the PaymentIntent id (pi_…); a session id is matched to the stored checkout_session_id
      "payment_intent": "string|null", // session only — the PaymentIntent id = the paymentRef CP stores and passes to PP (7c)
      "payment_status": "paid|unpaid", // session only — CP records SUCCEEDED only on "paid"
      "amount_total": "integer",       // session only, minor units — the charged amount must equal the stored attempt's amount, or CP answers 500
      "currency": "string",            // lower-case in Stripe, e.g. "usd"
      "metadata": {                    // set by CP on the checkout session and on its PaymentIntent
        "system": "cp",                // each team labels its own Stripe objects: cp or pp
        "purpose": "BOOKING|PREMIUM",
        "cpOrderId": "string|null",    // BOOKING only
        "customerId": "string|null",   // BOOKING only
        "quoteId": "string|null",      // BOOKING only
        "subscriptionId": "string|null", // PREMIUM only
        "idempotencyKey": "string"     // payment-attempt key (7b direct, 5a derived from the purchase key)
      },
      "last_payment_error": {          // payment_intent.payment_failed only → failureReason "code: decline_code" (as in 7j)
        "code": "string",
        "decline_code": "string|null",
        "message": "string"
      }
    }
  }
}
// Response 200 — {} (also for an event already applied)
// Response 400 — "INVALID_SIGNATURE": bad or missing signature · "MALFORMED_REQUEST": a message over 256 KB
// Response 500 — CP could not apply the event (e.g. a database error): nothing is saved, and Stripe sends it again
```

**Example**

```json
// Request — the customer paid on Stripe's checkout page
// (example ids; the PaymentIntent id is the paymentRef of 7c, and the amount is the order's in 7g / 7j, USD 126.00)
{
  "id": "2f8a58b9-8d6c-5b16-93d8-6c793acf4754",
  "type": "checkout.session.completed",
  "data": { "object": {
    "id": "cs_test_a1B2c3D4", "payment_intent": "pi_01HQd90X", "payment_status": "paid",
    "amount_total": 12600, "currency": "usd",
    "metadata": { "system": "cp", "purpose": "BOOKING", "cpOrderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
                  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99", "quoteId": "e17a2c4b-8d3f-4e6a-9b1c-2d3e4f5a6b7c",
                  "subscriptionId": null, "idempotencyKey": "0b9e7d4c-58a2-4f61-8d3e-7c1a2b3c4d5e" }
  } }
}
```

### <a id="ep-order-get"></a>7j. `GET /orders/{orderId}`: one order

**REST** · signed-in CUSTOMER · **SRS** CP-BOOK-S02, CP-MONEY-M01

For the payment result page and the booking details: the fields of one booking in 7f, plus `paymentStatus`,
`failureReason` and `expiresAt`. CP answers from its own data; PP isn't asked.

**`paymentStatus`** is the latest saved attempt: `NOT_STARTED` without one; `PENDING` while CP has it as `CREATED`,
`PENDING` or `UNKNOWN`; then `SUCCEEDED` or `FAILED`.

- A decline on an open page, an expired quote or a lost answer alone never makes it `FAILED`.
- While a payment request is unclear, neither `NOT_STARTED` nor `FAILED` allows another payment. For example: attempt
  A failed, and the answer to B got lost, so the order can still show A's `FAILED`. Continue B with its own key and
  order while it can be paid. If the key is lost, check the order and settle B before making a new key.

**Schema**

```jsonc
// GET /orders/{orderId} — Response 200  ·  orderId is in the path
{
  "orderId": "string",
  "bookingRef": "string|null",          // null until PP accepts the booking
  "providerId": "string",
  "providerName": "string",             // copy taken at order time
  "roomName": "string",
  "checkIn": "date",
  "checkOut": "date",
  "quantity": "integer",
  "total": {},                           // Money — the quote total (charged once paid)
  "status": "DRAFT|AWAITING_PP|PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",  // as in 7f, plus DRAFT = no confirmed payment yet
  "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
  "cancellationStatus": "REQUESTED|REJECTED|null",  // the latest cancellation; REJECTED = PP refused it, the booking keeps its status
  "reviewId": "string|null",
  "paymentStatus": "NOT_STARTED|PENDING|SUCCEEDED|FAILED",  // the latest attempt; PENDING until Stripe's webhook (7i) settles it
  "failureReason": "string|null",       // exact gateway cause when FAILED (CP-MONEY-M01)
  "expiresAt": "date-time"              // quote deadline. Check paymentStatus before offering a replacement (7g)
}
// Response 404 → Error "ORDER_NOT_FOUND" (no such order, it belongs to another customer, or the id isn't a valid order id)
// Response 503 → Error "REVIEW_READ_UNAVAILABLE", as in 7f: only for a booking whose stay has started
```

**Example**

```json
// Response 200 — paid; CP has sent the booking to PP and waits for its answer
{
  "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": null, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Saigon Garden Homestay",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 12600, "currency": "USD" }, "status": "AWAITING_PP", "returnPayoutStatus": null,
  "cancellationStatus": null, "reviewId": null, "paymentStatus": "SUCCEEDED", "failureReason": null, "expiresAt": "2027-03-05T04:05:00Z"
}
```

```json
// Response 200 — the checkout page expired after a declined card; no booking was sent
{
  "orderId": "d32c801f-9b42-5c13-911a-ad69d321b1aa", "bookingRef": null, "providerId": "9daf4ec4-f022-5c60-857c-7075316d9512", "providerName": "Saigon Garden Homestay",
  "roomName": "Deluxe Twin", "checkIn": "2027-04-12", "checkOut": "2027-04-14", "quantity": 1,
  "total": { "amount": 12600, "currency": "USD" }, "status": "DRAFT", "returnPayoutStatus": null,
  "cancellationStatus": null, "reviewId": null, "paymentStatus": "FAILED", "failureReason": "card_declined: insufficient_funds",
  "expiresAt": "2027-03-05T04:20:00Z"
}
```

---

## 9. Notifications

One inbox for event suggestions, booking outcomes and membership, plus a live connection. PP's messages arrive over
Kafka ([5c](Team12_API_Contract_External.md#ep-event-suggestions),
[7e](Team12_API_Contract_External.md#ep-booking-outcome)), and CP turns them into notifications.

### <a id="ep-ws-protocol"></a>9a.1 `WS /ws/notifications`: the live connection

**WebSocket** · CUSTOMER, signs in with the first message · **SRS** CP-EVENT-M03, U02, U03, CP-MONEY-M02

The message formats and close codes, `notification.created` included, are the Sprint 4 contract. They can still change
until the sending worker, the reconnect and WSS are tested together; a change is written here first.

**Connecting**

- Path `/ws/notifications` outside and inside, through its own Upgrade proxy (REST uses `/api`). WSS when deployed,
  and only from the allowed `Origin`.
- The connection opens without a sign-in. Within 5 seconds the first text message must carry a valid CUSTOMER access
  token; before that CP sends nothing and registers nobody.
- Tokens never go into the URL, subprotocol or cookie, and CP never accepts a customer id from the browser: it comes
  from the checked session. If Auth Redis or the database is down, nobody gets in.
- CP checks the account and session again before it sends and at each heartbeat, and closes at token expiry and at
  logout. One connection can't switch accounts.
- CP limits message and queue sizes and sends one message at a time. For now there is one backend process.

**Schema and example**

```jsonc
// Client first frame; accessToken is a string
{ "type": "auth", "accessToken": "<opaque CP JWE>" }
// Server confirms readiness before sending business frames
{ "type": "auth.ok", "expiresAt": "2027-01-01T10:15:00Z" }
// Heartbeat: server then client
{ "type": "ping" }
{ "type": "pong" }
```

| Close code | Meaning | Client |
|---|---|---|
| 1000, 1001 | Normal close or shutdown | |
| 1008 | Protocol violation | Stops. |
| 1009 | Message too large | |
| 1011 | Internal error or a service is down | Reconnects and reads the inbox over REST. |
| 4401 | Token invalid, expired or revoked | Refreshes once through the shared sign-in code, then reconnects. |
| 4403 | Wrong role | Stops. |
| 4408 | No sign-in within 5 seconds | |
| 4410 | Missed heartbeat, e.g. a suspended tab | Reconnects, without refreshing the session only for that. |
| 4429 | Reserved for a later limit | Waits before it reconnects. |

- Reasons never contain tokens. A refused connection can look like a general network error in the browser.
- **Reconnecting:** wait longer each time, with some randomness and a maximum. Only one refresh for 4401 in a row; it
  counts again after a stable signed-in connection or a new login. Stop after logout.
- The browser sends no receipt and no "read" message; marking as read stays REST.

**Reading the inbox next to the live messages**

- After every `auth.ok`, hold back live messages while loading the newest inbox page, then merge by `notificationId`
  and keep a confirmed `readAt`. A toast doesn't mark anything as read. Older pages load as usual.
- Load again on reconnect, on focus, when the inbox opens and on a manual refresh, with the unread total for the bell.
  There is no regular polling, so a lost message on a tab that stays in focus can wait until then.
- Payment and booking pages read the order again.
- **Membership:** check it each time the inbox is loaded again (as above). While Premium content is visible, also
  check it every 60 seconds, and only the membership; this is until CP knows the exact end time. If the check fails,
  hide that content and drop old counts. When Premium ends, remove EVENT notifications, toasts and cached pages, and
  load the counts again. Messages and answers from an earlier account, session or membership never bring hidden data
  back.

**When a notification becomes visible**

- An in-app notification is saved with a fixed `published_at` in the same transaction as the change it reports. It is
  visible once that is saved, whether or not the live message arrives. Emails have no publication time. Reading or
  sending never publishes anything.
- **EVENT notifications:** CP ties the request to PP to the exact favourite and event version, and checks that, the
  Premium status, the event's status and the timing until it is saved. Surely not allowed: no notification. Not known
  yet: CP tries again.
- **Before the live message:** the worker asks `NotificationPushEligibility.mayPush(customerId, notificationId)`. "No"
  stops the live message and keeps the saved notification and its read state; if the check is unavailable, it tries
  again.
- **Right before sending,** the connection checks once more. "No" drops the message. If the check fails, it sends
  nothing and closes only that connection with 1011, so the browser reads the inbox. Neither changes the worker's
  result, the publication time or the read state.
- **What the customer sees:** only their own published in-app notifications, the same in pages, totals, counts and
  mark-as-read. EVENT notifications stay after the favourite is removed, are hidden without Premium, and can come back
  after a renewal. BOOKING and SUBSCRIPTION are for everyone. How they were sent and checked stays private.
- **Event times:** find the city's `timeZone` in `GET /cities` by `event.cityId` and show `event.startsAt` in it,
  because the browser's zone can be different. Until the city is found, show the time marked as UTC. Events from
  `GET /events` already have their zone.

### <a id="ep-notifications"></a>9a. `GET /notifications`, `POST /notifications/{notificationId}/read` and the live message

**REST + WebSocket** · signed-in CUSTOMER · **SRS** CP-EVENT-M03, U02, U03, CP-MONEY-S01, M02, CP-SUB-S02

- **Inbox:** the 20 newest visible notifications per page, by `created_at`, then `notification_id`, newest first.
  `createdAt` is when the notification was published. `total` counts all visible matches and is always a number.
  `unreadOnly` is false by default; `unreadOnly=true` gives the unread count.
- **Cursor:** belongs to the customer and the filter. Malformed, someone else's, or from the other `unreadOnly` →
  `400 VALIDATION_FAILED` (field `cursor`, issue `invalid`). An `unreadOnly` that isn't `true` or `false` →
  `400 MALFORMED_REQUEST`.
- **Mark as read:** `204` each time, and the first `readAt` stays. An unknown, someone else's, email or hidden
  notification → `404 NOTIFICATION_NOT_FOUND`; an id that isn't a UUID → `400 MALFORMED_REQUEST`.
- **Live message** (`notification.created`): sent after the notification is saved, with every required field. It can
  get lost; the inbox always has it.
- **Emails** (booking confirmed, CP-MONEY-S01; Premium ending, CP-SUB-S02) are sent by the backend and have no
  endpoint.

**Schema**

```jsonc
// GET /notifications?unreadOnly=false&cursor=… — Response 200 → Page of Notification
// POST /notifications/{notificationId}/read — no body · 204 for a visible notice, otherwise 404 NOTIFICATION_NOT_FOUND
// WS /ws/notifications frame — authenticate in the first frame. Server → client after auth.ok
{
  "type": "notification.created",
  "notification": {
    "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca",
    "kind": "BOOKING",
    "title": "Booking cancelled",
    "body": "Your booking was cancelled. Return payout is pending.",
    "createdAt": "2027-03-20T02:10:05Z",
    "readAt": null,
    "booking": {
      "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
      "bookingRef": "17-3f9a0b27c4e1",
      "bookingStatus": "CANCELLED",
      "returnPayoutStatus": "PENDING",
      "cancellationStatus": null
    }
  }
}

// Notification
{
  "notificationId": "string",
  "kind": "EVENT|BOOKING|SUBSCRIPTION",
  "title": "string",
  "body": "string",
  "createdAt": "date-time",
  "readAt": "date-time|null",
  "event": {                         // kind = EVENT only (CP-EVENT-M03): brief info + location
    "eventId": "string", "name": "string", "cityId": "string",
    "location": "string", "startsAt": "date-time"
  },
  "suggestions": [                   // kind = EVENT only: the top-2 providers PP returned (CP-EVENT-M02)
    { "providerId": "string", "name": "string", "logoUrl": "string",
      "type": "RESORT|HOTEL|MOTEL_HOSTEL|HOMESTAY",
      "overallRating": "number|null",   // null = no ratings yet; the frontend shows "no ratings yet"
      "pricePerNight": {} /* Money */,  // lowest base (undiscounted) nightly price
      "roomName": "string", "roomType": "BUNK|SINGLE_TWIN|DOUBLE" }
  ],                                 // 0–2 providers; may be empty when the city has none
  "searchLink": "string",           // EVENT only, /search?cityId=…
  "booking": {                       // kind = BOOKING only
    "orderId": "string", "bookingRef": "string|null",
    "bookingStatus": "PENDING_APPROVAL|CONFIRMED|CANCELLED|REJECTED",
    "returnPayoutStatus": "PENDING|SUCCEEDED|FAILED|null",
    "cancellationStatus": "REJECTED|null"  // REJECTED only on the notice for a refused cancellation (7h): the booking
                                           // keeps its status, so bookingStatus alone would read like a confirmation
  },
  "subscription": {                  // kind = SUBSCRIPTION only
    "activeTo": "date"
  }
}
// Fields for other kinds are omitted.
```

**Example**

```json
// GET /notifications — Response 200
{
  "items": [
    {
      "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca", "kind": "BOOKING",
      "title": "Booking cancelled", "body": "Your booking was cancelled. Return payout is pending.",
      "createdAt": "2027-03-20T02:10:05Z", "readAt": null,
      "booking": { "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae", "bookingRef": "17-3f9a0b27c4e1",
                   "bookingStatus": "CANCELLED", "returnPayoutStatus": "PENDING",
                   "cancellationStatus": null }
    },
    {
      "notificationId": "c1e954ac-4831-5592-8966-ea03bc500bc4", "kind": "EVENT",
      "title": "Hùng King's Temple Festival is coming up", "body": "Two top-rated places to stay in Viet Tri.",
      "createdAt": "2027-02-10T17:00:02Z", "readAt": "2027-02-11T01:00:00Z",
      "event": { "eventId": "2bff4741-5548-5c50-8846-5fd48e114218", "name": "Hùng King's Temple Festival", "cityId": "VN-VTR",
                 "location": "Hùng Temple, Phú Thọ", "startsAt": "2027-04-11T17:00:00Z" },
      "suggestions": [
        { "providerId": "85ee2be6-6f09-5676-ad45-b7e7c1f85428", "name": "Muong Thanh Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/muong.png",
          "type": "HOTEL", "overallRating": 4.7, "pricePerNight": { "amount": 4600, "currency": "USD" },
          "roomName": "Deluxe Twin", "roomType": "SINGLE_TWIN" },
        { "providerId": "0ee03124-f0c4-5858-a254-775885da0d66", "name": "Viet Tri Riverside Hotel", "logoUrl": "https://cdn.roomscanner.example/logos/vtr_riverside.png",
          "type": "HOTEL", "overallRating": 4.6, "pricePerNight": { "amount": 3700, "currency": "USD" },
          "roomName": "Standard Double", "roomType": "DOUBLE" }
      ],
      "searchLink": "/search?cityId=VN-VTR"
    }
  ],
  "nextCursor": null, "total": 2
}
```

```json
// WS /ws/notifications frame — server → client
{
  "type": "notification.created",
  "notification": {
    "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca",
    "kind": "BOOKING",
    "title": "Booking cancelled",
    "body": "Your booking was cancelled. Return payout is pending.",
    "createdAt": "2027-03-20T02:10:05Z",
    "readAt": null,
    "booking": {
      "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
      "bookingRef": "17-3f9a0b27c4e1",
      "bookingStatus": "CANCELLED",
      "returnPayoutStatus": "PENDING",
      "cancellationStatus": null
    }
  }
}
```
